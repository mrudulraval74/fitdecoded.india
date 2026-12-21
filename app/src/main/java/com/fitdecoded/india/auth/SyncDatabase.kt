package com.fitdecoded.india.auth

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/** Reads SQLite databases into [DbSnapshot]s for [SyncMerge] and writes merge results back. */
internal object SyncDatabase {
    private val SKIP = setOf("android_metadata", "room_master_table")

    /** Tables, keys, unique indexes and links of a database, plus the app's [SyncMerge.IMPLICIT_REFS]. */
    fun schemas(query: (String) -> Cursor): List<TableSchema> {
        val tables = query("SELECT name, sql FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'").use { c ->
            buildList { while (c.moveToNext()) if (c.getString(0) !in SKIP) add(c.getString(0) to c.getString(1).orEmpty()) }
        }
        return tables.map { (name, sql) ->
            val cols = ArrayList<String>()
            val pk = ArrayList<Pair<Int, String>>()
            query("PRAGMA table_info(`$name`)").use { c ->
                val n = c.getColumnIndexOrThrow("name"); val p = c.getColumnIndexOrThrow("pk")
                while (c.moveToNext()) { cols += c.getString(n); if (c.getInt(p) > 0) pk += c.getInt(p) to c.getString(n) }
            }
            val uniqueNames = query("PRAGMA index_list(`$name`)").use { c ->
                val n = c.getColumnIndexOrThrow("name"); val u = c.getColumnIndexOrThrow("unique"); val o = c.getColumnIndex("origin")
                buildList { while (c.moveToNext()) if (c.getInt(u) == 1 && (o < 0 || c.getString(o) != "pk")) add(c.getString(n)) }
            }
            val uniques = uniqueNames.map { idx ->
                query("PRAGMA index_info(`$idx`)").use { c ->
                    val s = c.getColumnIndexOrThrow("seqno"); val n = c.getColumnIndexOrThrow("name")
                    buildList { while (c.moveToNext()) add(c.getInt(s) to c.getString(n)) }.sortedBy { it.first }.map { it.second }
                }
            }.filter { u -> pk.map { it.second } != u }
            val fks = query("PRAGMA foreign_key_list(`$name`)").use { c ->
                val t = c.getColumnIndexOrThrow("table"); val f = c.getColumnIndexOrThrow("from"); val d = c.getColumnIndexOrThrow("on_delete")
                buildList {
                    while (c.moveToNext()) {
                        val onDelete = when (c.getString(d)?.uppercase()) {
                            "CASCADE" -> OnDelete.CASCADE
                            "SET NULL" -> OnDelete.SET_NULL
                            else -> OnDelete.RESTRICT // RESTRICT / NO ACTION: SQLite would refuse an orphan
                        }
                        add(Ref(c.getString(f), c.getString(t), onDelete))
                    }
                }
            }
            TableSchema(
                name = name,
                columns = cols,
                pk = pk.sortedBy { it.first }.map { it.second },
                autoId = pk.size == 1 && sql.contains("AUTOINCREMENT", ignoreCase = true),
                uniques = uniques,
                refs = fks + SyncMerge.IMPLICIT_REFS[name].orEmpty(),
            )
        }
    }

    /** Reads every row of [schemas]' tables. [transform] may rewrite a value (e.g. image paths). */
    fun snapshot(schemas: List<TableSchema>, query: (String) -> Cursor, transform: ((table: String, column: String, value: Any?) -> Any?)? = null): DbSnapshot =
        DbSnapshot(schemas.associate { s -> s.name to tableRows(s, query, transform) })

    /**
     * Reads one table's rows only when the merge asks for it, so the merge never holds the whole database.
     * The last table read is kept, so asking for the same table twice (this phone's rows as the base too) reads it once.
     */
    fun source(schemas: List<TableSchema>, query: (String) -> Cursor, transform: ((table: String, column: String, value: Any?) -> Any?)? = null): TableSource {
        val byName = schemas.associateBy { it.name }
        var lastName: String? = null
        var last: Map<Key, Row> = emptyMap()
        return TableSource { table ->
            if (table != lastName) {
                last = emptyMap() // let the previous table go before reading the next
                last = byName[table]?.let { tableRows(it, query, transform) } ?: emptyMap()
                lastName = table
            }
            last
        }
    }

    /** Reads every row of one table. */
    fun tableRows(s: TableSchema, query: (String) -> Cursor, transform: ((table: String, column: String, value: Any?) -> Any?)? = null): Map<Key, Row> {
        val sql = "SELECT " + s.columns.joinToString(",") { "`$it`" } + " FROM `${s.name}`"
        val rows = LinkedHashMap<Key, Row>()
        query(sql).use { c ->
            while (c.moveToNext()) {
                val row = HashMap<String, Any?>(s.columns.size * 2)
                s.columns.forEachIndexed { i, col ->
                    val v: Any? = when (c.getType(i)) {
                        Cursor.FIELD_TYPE_NULL -> null
                        Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                        Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
                        Cursor.FIELD_TYPE_BLOB -> Blob(c.getBlob(i))
                        else -> c.getString(i)
                    }
                    row[col] = if (transform != null) transform(s.name, col, v) else v
                }
                rows[s.keyOf(row)] = row
            }
        }
        return rows
    }

    /** Applies [diffs] (from [SyncMerge.diff]): deletes children first, then updates and inserts parents first. */
    fun apply(db: SupportSQLiteDatabase, diffs: List<TableDiff>) {
        diffs.asReversed().forEach { d ->
            val where = d.schema.pk.joinToString(" AND ") { "`$it` = ?" }
            d.deletes.forEach { k -> db.delete("`${d.schema.name}`", where, k.toTypedArray()) }
        }
        diffs.forEach { d ->
            val where = d.schema.pk.joinToString(" AND ") { "`$it` = ?" }
            d.updates.forEach { (k, r) -> db.update("`${d.schema.name}`", SQLiteDatabase.CONFLICT_ABORT, values(r), where, k.toTypedArray()) }
            d.inserts.forEach { r ->
                if (db.insert("`${d.schema.name}`", SQLiteDatabase.CONFLICT_ABORT, values(r)) == -1L) {
                    throw IllegalStateException("Couldn't add a merged row to ${d.schema.name}")
                }
            }
        }
    }

    private fun values(row: Row) = ContentValues(row.size).apply {
        row.forEach { (k, v) ->
            when (v) {
                null -> putNull(k)
                is Long -> put(k, v)
                is Double -> put(k, v)
                is Blob -> put(k, v.bytes)
                else -> put(k, v.toString())
            }
        }
    }
}
