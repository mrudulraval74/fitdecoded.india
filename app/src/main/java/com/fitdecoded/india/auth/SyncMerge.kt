package com.fitdecoded.india.auth

/**
 * Row-level three-way merge of two copies of the app database (this phone and the cloud), so that changes
 * made on both devices are kept instead of one copy replacing the other.
 *
 * Pure Kotlin (no Android types) so it can be unit tested on the JVM. [CloudSync] reads the databases into
 * [DbSnapshot]s, calls [SyncMerge.merge], then writes the [SyncMerge.diff] back into the local database.
 *
 * Rules, per row (matched by primary key) against the last copy both sides agreed on ("base"):
 * - Added on one side only: kept.
 * - Added on both sides with the same auto-generated id but different content (two devices each created
 *   "meal 101"): both kept; the cloud row gets a fresh id and every row that points at it is re-pointed.
 * - Changed on one side only: that side's version wins. Changed on both: merged column by column; where both
 *   changed the same column, this phone wins.
 * - Deleted on one side and untouched on the other: deleted. Deleted on one side but edited on the other:
 *   the edit is kept, with the rows that belong to it (a meal keeps its items), so nothing typed in is lost.
 * - A new cloud row identical (apart from its id) to a new row on this phone is the same entry that already
 *   reached the other device under another id; it isn't added twice. This also makes the merge safe to repeat.
 * - A cloud row that would break a unique rule (e.g. the same habit logged on the same day on both phones)
 *   is matched to the existing row instead of being duplicated.
 * - Rows left pointing at a deleted parent are removed (or cleared, for "set null" links), like SQLite would.
 *
 * Without a base (the first merge on a device) two different rows with the same id are treated as one entry
 * edited on one device when they share a creation time (or parent), and this phone's copy is kept; otherwise
 * both are kept. Built-in library rows are always treated as one entry.
 */
object SyncMerge {

    /** Links the schema doesn't declare as foreign keys but that still hold row ids. */
    val IMPLICIT_REFS: Map<String, List<Ref>> = mapOf(
        "workout_sessions" to listOf(Ref("planDayId", "plan_days")),
        "personal_records" to listOf(Ref("sessionId", "workout_sessions")),
        "medication_intake" to listOf(Ref("scheduleId", "item_schedules")),
        "item_schedules" to listOf(
            Ref("itemId", "medications", whenColumn = "itemType", whenValue = "medication"),
            Ref("itemId", "supplements", whenColumn = "itemType", whenValue = "supplement"),
        ),
    )

    /** Built-in reference data seeded on every install; never duplicated when there's no base to compare with. */
    val LIBRARY_TABLES = setOf("muscle_groups", "exercises", "food_categories", "food_items")

    class Result(
        val tables: Map<String, Map<Key, Row>>,
        /** Rows that came from the cloud copy (new or changed). */
        val fromCloud: Int,
        /** Rows both devices created independently with the same id, now both kept. */
        val keptBoth: Int,
        /** True when the merged data differs from this phone's data (local database must be updated). */
        val changedLocal: Boolean,
        /** True when the merged data differs from the cloud copy (merged data must be uploaded). */
        val changedCloud: Boolean,
    )

    /** Merges three whole snapshots; keeps every merged table in memory (tests and small data). */
    fun merge(schemas: List<TableSchema>, base: DbSnapshot?, local: DbSnapshot, cloud: DbSnapshot): Result {
        val out = LinkedHashMap<String, Map<Key, Row>>()
        val r = mergeTables(schemas, base, local, cloud) { s, merged, _ -> out[s.name] = merged }
        return Result(out, r.fromCloud, r.keptBoth, r.changedLocal, r.changedCloud)
    }

    /** What [mergeTables] found: the changes to make locally (parents first) and the counts. */
    class TablesResult(
        val diffs: List<TableDiff>,
        val fromCloud: Int,
        val keptBoth: Int,
        val changedLocal: Boolean,
        val changedCloud: Boolean,
    )

    /**
     * Merges one table at a time, parents before children, and keeps only what later tables need (final ids of
     * parent tables, re-pointed ids, revived rows) plus the changes to apply locally. Each table's rows are read
     * from [base], [local] and [cloud] when its turn comes and dropped after it, so a phone with years of data
     * holds a single table in memory instead of three copies of the whole database.
     * [onTable] sees each merged table and this phone's rows for it, before they are dropped.
     */
    fun mergeTables(
        schemas: List<TableSchema>,
        base: TableSource?,
        local: TableSource,
        cloud: TableSource,
        onTable: ((TableSchema, merged: Map<Key, Row>, local: Map<Key, Row>) -> Unit)? = null,
    ): TablesResult {
        val ordered = topoSort(schemas)
        val parentTables = schemas.flatMap { s -> s.refs.map { it.parent } }.toSet()
        val finalKeys = HashMap<String, Set<Key>>()
        val remap = HashMap<String, HashMap<Long, Long>>()
        val revived = HashMap<String, HashSet<Key>>()
        val diffs = ArrayList<TableDiff>()
        var fromCloud = 0
        var keptBoth = 0
        var changedLocal = false
        var changedCloud = false

        for (s in ordered) {
            val b = base?.rows(s.name)
            val l = local.rows(s.name)
            val c = cloud.rows(s.name)
            val merged = LinkedHashMap(l)
            val tableRemap = remap.getOrPut(s.name) { HashMap() }

            /** Re-points a cloud row's links at parents that were given new ids earlier in this merge. */
            fun mapCloud(row: Row): Row {
                if (s.refs.isEmpty()) return row
                var m: MutableMap<String, Any?>? = null
                for (r in s.refs) {
                    if (!r.appliesTo(row)) continue
                    val v = row[r.column] as? Long ?: continue
                    val nv = remap[r.parent]?.get(v) ?: continue
                    (m ?: row.toMutableMap().also { m = it })[r.column] = nv
                }
                return m ?: row
            }

            val tableRevived = revived.getOrPut(s.name) { HashSet() }
            /** True when a parent this row belongs to (cascade link) was deleted on one side but kept by the merge. */
            fun parentRevived(row: Row) = s.refs.any { r ->
                r.onDelete == OnDelete.CASCADE && r.appliesTo(row) && row[r.column]?.let { listOf(it) in revived[r.parent].orEmpty() } == true
            }

            // Cloud rows to add once same-id rows are settled: key to keep (null for a fresh id), row, new since base.
            val pending = ArrayList<Triple<Key?, Row, Boolean>>()
            // Local rows new since base already paired with the cloud row of the same id.
            val paired = HashSet<Key>()
            val keys = LinkedHashSet<Key>().apply { b?.let { addAll(it.keys) }; addAll(l.keys); addAll(c.keys) }
            for (k in keys) {
                val br = b?.get(k)
                val lr = l[k]
                val cr = c[k]
                if (cr == null) {
                    // Deleted in the cloud: delete here too unless this phone edited it (or a parent was kept) since.
                    if (br != null && lr != null) {
                        if (lr != br || parentRevived(lr)) tableRevived += k else merged.remove(k)
                    }
                    continue
                }
                if (br == null) {
                    val mc = mapCloud(cr)
                    when {
                        lr == null -> pending += Triple(k, cr, true)
                        lr == mc -> paired += k
                        s.autoId && (base != null || !sameEntityWithoutBase(s, lr, mc)) -> { pending += Triple(null, cr, true); keptBoth++ }
                        else -> Unit // same row, this phone's copy wins
                    }
                } else {
                    when {
                        // Deleted here but edited there (or its parent is being kept): keep it.
                        lr == null -> if (cr != br || parentRevived(cr)) { pending += Triple(k, cr, false); tableRevived += k }
                        cr == br -> Unit
                        lr == br -> { merged[k] = mapCloud(cr); fromCloud++ }
                        else -> {
                            val mc = mapCloud(cr)
                            merged[k] = s.columns.associateWith { col -> if (cr[col] == br[col]) lr[col] else if (lr[col] == br[col]) mc[col] else lr[col] }
                            fromCloud++
                        }
                    }
                }
            }

            if (pending.isNotEmpty()) {
                var nextId = (sequenceOf(l.keys, c.keys, b?.keys.orEmpty()).flatten().mapNotNull { it.singleOrNull() as? Long }.maxOrNull() ?: 0L) + 1
                val uniqueIdx = s.uniques.map { cols ->
                    HashMap<List<Any?>, Key>().apply { merged.forEach { (k, r) -> uniqueValue(r, cols)?.let { put(it, k) } } }
                }
                // This phone's new rows by content, so a row that already reached the other device under another id
                // (or a merge that was interrupted and runs again) is recognised instead of added twice.
                val localNew = HashMap<Row, ArrayDeque<Key>>()
                if (s.autoId) l.forEach { (k, r) -> if (b?.containsKey(k) != true && k !in paired) localNew.getOrPut(content(s, r)) { ArrayDeque() }.addLast(k) }
                for ((key, raw, isNew) in pending) {
                    val row = mapCloud(raw)
                    val cloudId = s.idOf(raw)
                    val match = (if (isNew && s.autoId) localNew[content(s, row)]?.removeFirstOrNull() else null)
                        ?: s.uniques.indices.firstNotNullOfOrNull { i -> uniqueValue(row, s.uniques[i])?.let { uniqueIdx[i][it] } }
                    if (match != null) {
                        // Same real-world entry on both devices (e.g. one habit per day): point cloud links at ours.
                        val localId = match.singleOrNull() as? Long
                        if (cloudId != null && localId != null && localId != cloudId) tableRemap[cloudId] = localId
                        if (key == null) keptBoth--
                        continue
                    }
                    val newKey: Key
                    val newRow: Row
                    if (key != null) {
                        newKey = key; newRow = row
                    } else {
                        val id = nextId++
                        newKey = listOf(id)
                        newRow = row.toMutableMap().apply { put(s.pk.single(), id) }
                        if (cloudId != null) tableRemap[cloudId] = id
                    }
                    merged[newKey] = newRow
                    s.uniques.forEachIndexed { i, cols -> uniqueValue(newRow, cols)?.let { uniqueIdx[i][it] = newKey } }
                    fromCloud++
                }
            }
            removeOrphans(s, merged, finalKeys)
            if (merged != l) {
                changedLocal = true
                diffTable(s, l, merged)?.let { diffs += it }
            }
            if (merged != c) changedCloud = true
            if (s.name in parentTables) finalKeys[s.name] = HashSet(merged.keys)
            onTable?.invoke(s, merged, l)
        }
        return TablesResult(diffs, fromCloud, keptBoth, changedLocal, changedCloud)
    }

    /** Rows to delete, update and insert to turn [from] into [to], parents before children. */
    fun diff(schemas: List<TableSchema>, from: DbSnapshot, to: Map<String, Map<Key, Row>>): List<TableDiff> =
        topoSort(schemas).mapNotNull { s -> diffTable(s, from.rows(s.name), to[s.name].orEmpty()) }

    private fun diffTable(s: TableSchema, a: Map<Key, Row>, b: Map<Key, Row>): TableDiff? {
        val deletes = a.keys.filter { it !in b }
        val updates = b.filter { (k, r) -> a[k] != null && a[k] != r }.toList()
        val inserts = b.filter { (k, _) -> k !in a }.values.toList()
        return if (deletes.isEmpty() && updates.isEmpty() && inserts.isEmpty()) null else TableDiff(s, deletes, updates, inserts)
    }

    /**
     * Mirrors SQLite's ON DELETE behaviour for rows of [s] whose parent no longer exists in the merged data.
     * Parent tables come earlier in the merge order, so their final ids are already in [finalKeys].
     */
    private fun removeOrphans(s: TableSchema, rows: LinkedHashMap<Key, Row>, finalKeys: Map<String, Set<Key>>) {
        for (r in s.refs) {
            if (r.onDelete == OnDelete.NONE) continue
            val parent: Set<Key> = if (r.parent == s.name) rows.keys else finalKeys[r.parent] ?: continue
            val it = rows.entries.iterator()
            while (it.hasNext()) {
                val e = it.next()
                val v = e.value[r.column] ?: continue
                if (listOf(v) in parent) continue
                if (r.onDelete == OnDelete.SET_NULL) e.setValue(e.value.toMutableMap().apply { put(r.column, null) }) else it.remove()
            }
        }
    }

    /** Columns set once when an entry is created; equal values mean both copies are the same entry. */
    private val CREATED_COLUMNS = listOf("createdAt", "startedAt", "startAt", "timestamp")

    /**
     * With no base to compare against, guesses whether two different rows with the same id are one entry edited
     * on one device (true) or two entries created separately (false): same creation time, or, for rows without
     * one (meal items, sets), the same parent entry. Built-in library rows are always the same entry.
     */
    private fun sameEntityWithoutBase(s: TableSchema, local: Row, cloud: Row): Boolean {
        if (s.name in LIBRARY_TABLES) return true
        CREATED_COLUMNS.firstOrNull { it in s.columns }?.let { return local[it] == cloud[it] }
        val parents = s.refs.filter { it.onDelete != OnDelete.NONE }
        return parents.isNotEmpty() && parents.all { local[it.column] == cloud[it.column] }
    }

    private fun content(s: TableSchema, row: Row): Row = row.filterKeys { it !in s.pk }

    private fun uniqueValue(row: Row, cols: List<String>): List<Any?>? =
        cols.map { row[it] ?: return null } // SQLite allows any number of NULLs in a unique index

    /** Parents before children, keeping the original order where links don't decide it. */
    internal fun topoSort(schemas: List<TableSchema>): List<TableSchema> {
        val byName = schemas.associateBy { it.name }
        val done = LinkedHashSet<String>()
        val visiting = HashSet<String>()
        fun visit(s: TableSchema) {
            if (s.name in done || !visiting.add(s.name)) return
            s.refs.forEach { r -> if (r.parent != s.name) byName[r.parent]?.let(::visit) }
            visiting.remove(s.name)
            done += s.name
        }
        schemas.forEach(::visit)
        return done.map { byName.getValue(it) }
    }
}

typealias Row = Map<String, Any?>
typealias Key = List<Any?>

/** BLOB value that compares by content. */
class Blob(val bytes: ByteArray) {
    override fun equals(other: Any?) = other is Blob && bytes.contentEquals(other.bytes)
    override fun hashCode() = bytes.contentHashCode()
}

enum class OnDelete { CASCADE, SET_NULL, RESTRICT, NONE }

/** A column holding the id of a row in [parent]; only for rows where [whenColumn] equals [whenValue], if set. */
data class Ref(
    val column: String,
    val parent: String,
    val onDelete: OnDelete = OnDelete.NONE,
    val whenColumn: String? = null,
    val whenValue: Any? = null,
) {
    fun appliesTo(row: Row) = whenColumn == null || row[whenColumn] == whenValue
}

data class TableSchema(
    val name: String,
    val columns: List<String>,
    val pk: List<String>,
    /** Single INTEGER AUTOINCREMENT key, so a clashing cloud row can be given a fresh id. */
    val autoId: Boolean,
    val uniques: List<List<String>> = emptyList(),
    val refs: List<Ref> = emptyList(),
) {
    fun keyOf(row: Row): Key = pk.map { row[it] }
    fun idOf(row: Row): Long? = if (pk.size == 1) row[pk[0]] as? Long else null
}

/** Gives a table's rows when asked, so a merge can read one table at a time. */
fun interface TableSource {
    fun rows(table: String): Map<Key, Row>
}

class DbSnapshot(val tables: Map<String, Map<Key, Row>>) : TableSource {
    override fun rows(table: String): Map<Key, Row> = tables[table].orEmpty()
}

class TableDiff(val schema: TableSchema, val deletes: List<Key>, val updates: List<Pair<Key, Row>>, val inserts: List<Row>)
