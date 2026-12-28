package com.fitdecoded.india

import com.fitdecoded.india.auth.DbSnapshot
import com.fitdecoded.india.auth.Key
import com.fitdecoded.india.auth.OnDelete
import com.fitdecoded.india.auth.Ref
import com.fitdecoded.india.auth.Row
import com.fitdecoded.india.auth.SyncMerge
import com.fitdecoded.india.auth.TableSchema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cloud ↔ phone sync must keep changes made on both devices instead of making the user pick one copy. */
class SyncMergeTest {
    private val meals = TableSchema("meals", listOf("id", "name", "kcal"), listOf("id"), autoId = true)
    private val items = TableSchema(
        "meal_items", listOf("id", "mealId", "food"), listOf("id"), autoId = true,
        refs = listOf(Ref("mealId", "meals", OnDelete.CASCADE)),
    )
    private val habits = TableSchema("habit_logs", listOf("id", "epochDay", "habit"), listOf("id"), autoId = true, uniques = listOf(listOf("epochDay", "habit")))
    private val profile = TableSchema("user_profile", listOf("id", "name", "heightCm", "weightKg"), listOf("id"), autoId = false)
    private val foods = TableSchema("food_items", listOf("id", "name", "fav"), listOf("id"), autoId = true)
    // Children listed before parents on purpose: the merge must order them itself.
    private val schemas = listOf(items, meals, habits, profile, foods)

    private fun meal(id: Long, name: String, kcal: Long = 500) = mapOf("id" to id, "name" to name, "kcal" to kcal)
    private fun item(id: Long, mealId: Long, food: String) = mapOf("id" to id, "mealId" to mealId, "food" to food)
    private fun snap(vararg tables: Pair<TableSchema, List<Row>>) =
        DbSnapshot(tables.associate { (s, rows) -> s.name to rows.associateBy { s.keyOf(it) } })
    private fun rows(r: SyncMerge.Result, t: TableSchema): Map<Key, Row> = r.tables[t.name].orEmpty()

    @Test fun newEntriesOnBothDevicesWithSameIdsAreAllKept() {
        val base = snap(meals to listOf(meal(1, "Oats")), items to listOf(item(1, 1, "oats")))
        // Both phones logged a different meal as id 2, each with one item as id 2.
        val local = snap(meals to listOf(meal(1, "Oats"), meal(2, "Dal rice")), items to listOf(item(1, 1, "oats"), item(2, 2, "dal")))
        val cloud = snap(meals to listOf(meal(1, "Oats"), meal(2, "Paneer wrap")), items to listOf(item(1, 1, "oats"), item(2, 2, "paneer")))

        val r = SyncMerge.merge(schemas, base, local, cloud)

        val m = rows(r, meals).values.map { it["name"] }.toSet()
        assertEquals(setOf("Oats", "Dal rice", "Paneer wrap"), m)
        val wrapId = rows(r, meals).values.single { it["name"] == "Paneer wrap" }["id"]
        assertEquals(3L, wrapId)
        // The cloud item follows its meal to the new id.
        assertEquals(wrapId, rows(r, items).values.single { it["food"] == "paneer" }["mealId"])
        assertEquals(2L, rows(r, items).values.single { it["food"] == "dal" }["mealId"])
        assertEquals(2, r.keptBoth) // the meal and its item
        assertTrue(r.changedLocal); assertTrue(r.changedCloud)
    }

    @Test fun sameItemInTwoNewMealsIsNotMistakenForOne() {
        val base = snap(meals to emptyList(), items to emptyList())
        val local = snap(meals to listOf(meal(1, "Lunch A")), items to listOf(item(1, 1, "rice")))
        val cloud = snap(meals to listOf(meal(1, "Lunch B")), items to listOf(item(1, 1, "rice")))
        val r = SyncMerge.merge(schemas, base, local, cloud)
        assertEquals(2, rows(r, items).size)
        assertEquals(setOf(1L, 2L), rows(r, items).values.map { it["mealId"] }.toSet())
    }

    /** The Today order is one column of the profile row, so it reaches a second phone and survives an edit made there (FIT-185). */
    @Test fun todayOrderReachesTheOtherPhoneAlongsideItsOwnProfileEdit() {
        val table = TableSchema("user_profile", listOf("id", "name", "todayLayout"), listOf("id"), autoId = false)
        val base = mapOf("id" to 1L, "name" to "Asha", "todayLayout" to "")
        val order = com.fitdecoded.india.domain.TodayLayout.run { encode(move(standard(null), 0, 2), null) }
        assertTrue(order.isNotEmpty())
        val r = SyncMerge.merge(listOf(table), snap(table to listOf(base)),
            local = snap(table to listOf(base + ("name" to "Asha R"))),
            cloud = snap(table to listOf(base + ("todayLayout" to order))))
        val merged = rows(r, table).getValue(listOf(1L))
        assertEquals(order, merged["todayLayout"])
        assertEquals("Asha R", merged["name"])
        assertTrue(r.changedLocal)
    }

    @Test fun editsOnDifferentFieldsAreCombined() {
        val p = mapOf("id" to 1L, "name" to "Asha", "heightCm" to 160.0, "weightKg" to 70.0)
        val r = SyncMerge.merge(
            schemas, snap(profile to listOf(p)),
            snap(profile to listOf(p + ("weightKg" to 68.5))),
            snap(profile to listOf(p + ("name" to "Asha R"))),
        )
        assertEquals(mapOf("id" to 1L, "name" to "Asha R", "heightCm" to 160.0, "weightKg" to 68.5), rows(r, profile)[listOf(1L)])
    }

    @Test fun sameFieldEditedOnBothKeepsThisPhone() {
        val base = snap(meals to listOf(meal(1, "Oats", 300)))
        val r = SyncMerge.merge(schemas, base, snap(meals to listOf(meal(1, "Oats", 350))), snap(meals to listOf(meal(1, "Oats", 400))))
        assertEquals(350L, rows(r, meals)[listOf(1L)]!!["kcal"])
    }

    @Test fun cloudOnlyEditIsTakenAndLocalOnlyEditIsKept() {
        val base = snap(meals to listOf(meal(1, "A"), meal(2, "B")))
        val local = snap(meals to listOf(meal(1, "A edited here"), meal(2, "B")))
        val cloud = snap(meals to listOf(meal(1, "A"), meal(2, "B edited there")))
        val r = SyncMerge.merge(schemas, base, local, cloud)
        assertEquals("A edited here", rows(r, meals)[listOf(1L)]!!["name"])
        assertEquals("B edited there", rows(r, meals)[listOf(2L)]!!["name"])
    }

    @Test fun deletionsOnEitherSideAreApplied() {
        val base = snap(meals to listOf(meal(1, "A"), meal(2, "B")), items to listOf(item(1, 1, "a"), item(2, 2, "b")))
        val local = snap(meals to listOf(meal(2, "B")), items to listOf(item(2, 2, "b")))
        val cloud = snap(meals to listOf(meal(1, "A")), items to listOf(item(1, 1, "a")))
        val r = SyncMerge.merge(schemas, base, local, cloud)
        assertTrue(rows(r, meals).isEmpty())
        assertTrue(rows(r, items).isEmpty())
    }

    @Test fun deletedHereButEditedThereKeepsTheEditWithItsChildren() {
        val base = snap(meals to listOf(meal(1, "A")), items to listOf(item(1, 1, "a")))
        val local = snap(meals to emptyList(), items to emptyList())
        val cloud = snap(meals to listOf(meal(1, "A (renamed)")), items to listOf(item(1, 1, "a")))
        val r = SyncMerge.merge(schemas, base, local, cloud)
        assertEquals("A (renamed)", rows(r, meals)[listOf(1L)]!!["name"])
        assertEquals(1, rows(r, items).size)
    }

    @Test fun childAddedToMealDeletedElsewhereIsDropped() {
        val base = snap(meals to listOf(meal(1, "A")), items to emptyList())
        val local = snap(meals to listOf(meal(1, "A")), items to listOf(item(5, 1, "new")))
        val cloud = snap(meals to emptyList(), items to emptyList())
        val r = SyncMerge.merge(schemas, base, local, cloud)
        // The meal was untouched here so the cloud's deletion wins, and its new item goes with it.
        assertTrue(rows(r, meals).isEmpty())
        assertTrue(rows(r, items).isEmpty())
    }

    @Test fun uniqueEntriesAreMatchedNotDuplicated() {
        val base = snap(habits to emptyList())
        val local = snap(habits to listOf(mapOf("id" to 1L, "epochDay" to 20000L, "habit" to "water")))
        val cloud = snap(habits to listOf(mapOf("id" to 1L, "epochDay" to 20000L, "habit" to "water"), mapOf("id" to 2L, "epochDay" to 20000L, "habit" to "steps")))
        val r = SyncMerge.merge(schemas, base, local, cloud)
        assertEquals(setOf("water", "steps"), rows(r, habits).values.map { it["habit"] }.toSet())
        assertEquals(2, rows(r, habits).size)
    }

    @Test fun noBaseKeepsBothForUserDataButNotForBuiltInLibrary() {
        val local = snap(meals to listOf(meal(1, "Mine")), foods to listOf(mapOf("id" to 1L, "name" to "Roti", "fav" to 1L)))
        val cloud = snap(meals to listOf(meal(1, "Theirs")), foods to listOf(mapOf("id" to 1L, "name" to "Roti", "fav" to 0L)))
        val r = SyncMerge.merge(schemas, null, local, cloud)
        assertEquals(setOf("Mine", "Theirs"), rows(r, meals).values.map { it["name"] }.toSet())
        assertEquals(1, rows(r, foods).size)
        assertEquals(1L, rows(r, foods)[listOf(1L)]!!["fav"])
    }

    @Test fun identicalCopiesChangeNothing() {
        val s = snap(meals to listOf(meal(1, "A")), items to listOf(item(1, 1, "a")))
        val r = SyncMerge.merge(schemas, s, s, s)
        assertFalse(r.changedLocal); assertFalse(r.changedCloud)
        assertTrue(SyncMerge.diff(schemas, s, r.tables).isEmpty())
    }

    @Test fun updateOnlyFromCloudNeedsNoUpload() {
        val base = snap(meals to listOf(meal(1, "A")))
        val cloud = snap(meals to listOf(meal(1, "A"), meal(2, "B")))
        val r = SyncMerge.merge(schemas, base, base, cloud)
        assertTrue(r.changedLocal); assertFalse(r.changedCloud)
    }

    @Test fun diffOrdersParentsBeforeChildren() {
        val local = snap(meals to emptyList(), items to emptyList())
        val target = mapOf("meals" to mapOf(listOf<Any?>(1L) to meal(1, "A")), "meal_items" to mapOf(listOf<Any?>(1L) to item(1, 1, "a")))
        val d = SyncMerge.diff(schemas, local, target)
        assertEquals(listOf("meals", "meal_items"), d.map { it.schema.name })
        assertNull(d.firstOrNull { it.deletes.isNotEmpty() })
    }

    @Test fun mergingAgainIsHarmless() {
        val base = snap(meals to listOf(meal(1, "Oats")), items to listOf(item(1, 1, "oats")))
        val local = snap(meals to listOf(meal(1, "Oats"), meal(2, "Dal rice")), items to listOf(item(1, 1, "oats"), item(2, 2, "dal")))
        val cloud = snap(meals to listOf(meal(1, "Oats"), meal(2, "Paneer wrap")), items to listOf(item(1, 1, "oats"), item(2, 2, "paneer")))
        val first = SyncMerge.merge(schemas, base, local, cloud)
        // e.g. the app closed before the upload: the same cloud copy is merged into the already-merged data.
        val again = SyncMerge.merge(schemas, base, DbSnapshot(first.tables), cloud)
        assertFalse(again.changedLocal)
        assertEquals(first.tables, again.tables)
    }

    @Test fun twoPhonesEndUpWithTheSameDataWithoutDuplicates() {
        val base = snap(meals to listOf(meal(1, "Oats")), items to listOf(item(1, 1, "oats")))
        val phoneA = snap(meals to listOf(meal(1, "Oats"), meal(2, "Dal rice")), items to listOf(item(1, 1, "oats"), item(2, 2, "dal")))
        val phoneB = snap(meals to listOf(meal(1, "Oats"), meal(2, "Paneer wrap")), items to listOf(item(1, 1, "oats"), item(2, 2, "paneer")))
        // B uploaded first; A merges and uploads the result.
        val a = SyncMerge.merge(schemas, base, phoneA, phoneB)
        val uploadedByA = DbSnapshot(a.tables)
        // B merges A's upload (its base is still the old one).
        val b = SyncMerge.merge(schemas, base, phoneB, uploadedByA)
        assertEquals(2, rows(b, meals).values.count { it["name"] != "Oats" })
        assertEquals(setOf("Oats", "Dal rice", "Paneer wrap"), rows(b, meals).values.map { it["name"] }.toSet())
        assertEquals(3, rows(b, items).size)
        // Every item still belongs to the right meal.
        val mealName = rows(b, meals).values.associate { it["id"] to it["name"] }
        assertEquals(mapOf("oats" to "Oats", "dal" to "Dal rice", "paneer" to "Paneer wrap"), rows(b, items).values.associate { it["food"] to mealName[it["mealId"]] })
        // A then merges B's upload against what it uploaded: both phones now hold identical data.
        val a2 = SyncMerge.merge(schemas, uploadedByA, uploadedByA, DbSnapshot(b.tables))
        assertEquals(b.tables, a2.tables)
        assertFalse(a2.changedCloud)
    }

    @Test fun twoIdenticalNewCloudRowsAreBothKept() {
        val base = snap(meals to emptyList())
        val local = snap(meals to listOf(meal(1, "Tea", 50)))
        val cloud = snap(meals to listOf(meal(1, "Tea", 50), meal(2, "Tea", 50), meal(3, "Tea", 50)))
        val r = SyncMerge.merge(schemas, base, local, cloud)
        assertEquals(3, rows(r, meals).size)
    }

    @Test fun noBaseTreatsSameCreationTimeAsOneEntry() {
        val water = TableSchema("water_entries", listOf("id", "ml", "timestamp"), listOf("id"), autoId = true)
        val local = snap(water to listOf(mapOf("id" to 1L, "ml" to 300L, "timestamp" to 1000L), mapOf("id" to 2L, "ml" to 250L, "timestamp" to 2000L)))
        val cloud = snap(water to listOf(mapOf("id" to 1L, "ml" to 250L, "timestamp" to 1000L), mapOf("id" to 2L, "ml" to 500L, "timestamp" to 3000L)))
        val r = SyncMerge.merge(listOf(water), null, local, cloud)
        // Id 1: same entry edited here (kept as 300 ml). Id 2: two separate drinks, both kept.
        assertEquals(3, rows(r, water).size)
        assertEquals(300L, rows(r, water)[listOf(1L)]!!["ml"])
        assertEquals(setOf(250L, 500L), rows(r, water).values.filter { it["id"] != 1L }.map { it["ml"] }.toSet())
    }

    @Test fun tableByTableMergeGivesTheSameChangesAsTheWholeMerge() {
        val base = snap(meals to listOf(meal(1, "Oats"), meal(5, "Gone")), items to listOf(item(1, 1, "oats"), item(5, 5, "gone")))
        val local = snap(meals to listOf(meal(1, "Oats"), meal(2, "Dal rice"), meal(5, "Gone")), items to listOf(item(1, 1, "oats"), item(2, 2, "dal"), item(5, 5, "gone")))
        // The cloud deleted meal 5 (its item goes with it) and added its own meal 2.
        val cloud = snap(meals to listOf(meal(1, "Oats"), meal(2, "Paneer wrap")), items to listOf(item(1, 1, "oats"), item(2, 2, "paneer"), item(5, 5, "gone")))
        val whole = SyncMerge.merge(schemas, base, local, cloud)
        val byTable = SyncMerge.mergeTables(schemas, base, local, cloud)
        val expected = SyncMerge.diff(schemas, local, whole.tables)
        assertEquals(expected.map { Triple(it.schema.name, it.deletes, it.inserts) }, byTable.diffs.map { Triple(it.schema.name, it.deletes, it.inserts) })
        assertEquals(expected.map { it.updates }, byTable.diffs.map { it.updates })
        assertEquals(whole.changedLocal, byTable.changedLocal)
        assertEquals(whole.changedCloud, byTable.changedCloud)
        assertEquals(whole.keptBoth, byTable.keptBoth)
        assertFalse(rows(whole, items).values.any { it["food"] == "gone" })
    }

    @Test fun tableByTableMergeAsksForEachTableOnceInParentOrder() {
        val asked = mutableListOf<String>()
        val s = snap(meals to listOf(meal(1, "A")), items to listOf(item(1, 1, "a")))
        val local = com.fitdecoded.india.auth.TableSource { t -> asked += t; s.rows(t) }
        SyncMerge.mergeTables(schemas, s, local, s)
        assertEquals(asked.distinct(), asked)
        assertTrue(asked.indexOf("meals") < asked.indexOf("meal_items"))
    }
}
