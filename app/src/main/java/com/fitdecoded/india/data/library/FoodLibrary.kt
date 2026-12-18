package com.fitdecoded.india.data.library

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.domain.MealTextParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.zip.GZIPInputStream
import java.io.File

/**
 * A food from the bundled, read-only food library (assets/foodlib.db, built by tools/fooddb/build_food_db.py
 * from INDB, USDA FoodData Central and Open Food Facts India). Values are per 100 g / 100 ml; null = not recorded.
 */
data class LibraryFood(
    val id: Long, val name: String, val brand: String?, val category: String?, val source: String, val barcode: String?,
    val kcal: Double, val protein: Double, val carbs: Double, val fat: Double, val fibre: Double?,
    val sugar: Double?, val satFat: Double?, val sodium: Double?, val calcium: Double?, val iron: Double?,
    val b12: Double?, val vitDIu: Double?, val potassium: Double?, val cholesterol: Double?, val vitC: Double?,
    val vitA: Double?, val zinc: Double?, val magnesium: Double?, val folate: Double?, val phosphorus: Double?,
    val servingName: String, val servingGrams: Double, val veg: Boolean, val vegan: Boolean, val egg: Boolean,
) {
    /** Name shown and stored in "your foods": brand first for packaged products ("Haldiram's Bhujia Sev"). */
    val displayName: String
        get() = if (brand.isNullOrBlank() || name.contains(brand, ignoreCase = true)) name else "$brand $name"

    fun toFoodItem(): FoodItem = FoodItem(
        name = displayName.take(120), categoryId = null,
        kcalPer100 = kcal, proteinPer100 = protein, carbsPer100 = carbs, fatPer100 = fat, fibrePer100 = fibre ?: 0.0,
        servingName = servingName, servingGrams = servingGrams,
        isVegetarian = veg, isVegan = vegan, containsEgg = egg, barcode = barcode, source = source, isCustom = false,
        sodiumMg = sodium, sugarG = sugar, satFatG = satFat, calciumMg = calcium, ironMg = iron, vitB12Mcg = b12, vitDIu = vitDIu,
        brand = brand, potassiumMg = potassium, cholesterolMg = cholesterol, vitCMg = vitC, vitAMcg = vitA, zincMg = zinc,
        magnesiumMg = magnesium, folateMcg = folate, phosphorusMg = phosphorus,
    )
}

/**
 * Offline search over the bundled food library. The asset is copied once to the databases folder (and again
 * only when an app update ships a newer library) and opened read-only, so it never touches the user's data.
 */
class FoodLibrary(private val context: Context) {
    private val lock = Any()
    @Volatile private var db: SQLiteDatabase? = null
    @Volatile private var unavailable = false

    private fun open(): SQLiteDatabase? {
        db?.let { return it }
        if (unavailable) return null
        synchronized(lock) {
            db?.let { return it }
            return try {
                val shipped = context.assets.open(VERSION_ASSET).bufferedReader().use { it.readText().trim().toInt() }
                val file = context.getDatabasePath(DB_FILE)
                if (!file.exists() || installedVersion(file) != shipped) copyAsset(file)
                SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).also { db = it }
            } catch (e: Exception) {
                unavailable = true // no library in this build: search simply shows the user's own foods
                null
            }
        }
    }

    private fun installedVersion(file: File): Int = try {
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { it.version }
    } catch (e: Exception) { -1 }

    private fun copyAsset(target: File) {
        target.parentFile?.mkdirs()
        val tmp = File(target.path + ".tmp")
        GZIPInputStream(context.assets.open(ASSET_DB_FILE)).use { input -> tmp.outputStream().use { input.copyTo(it, 64 * 1024) } }
        File(target.path + "-journal").delete()
        if (!tmp.renameTo(target)) { target.delete(); tmp.renameTo(target) }
    }

    /** Total foods in the library (0 when the build has none). */
    suspend fun count(): Int = withContext(Dispatchers.IO) {
        open()?.rawQuery("SELECT COUNT(*) FROM foods", null)?.use { if (it.moveToFirst()) it.getInt(0) else 0 } ?: 0
    }

    /**
     * Foods whose name, brand or category contain every query word (word prefixes, so "panee" finds paneer),
     * also trying Indian regional spellings. Falls back to typo-tolerant matching when nothing matches.
     * Best matches first: exact name, name starting with the query, Indian recipes, Indian products, generic foods.
     */
    suspend fun search(query: String, limit: Int = 60): List<LibraryFood> = withContext(Dispatchers.IO) {
        val d = open() ?: return@withContext emptyList()
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        val found = LinkedHashMap<Long, LibraryFood>()
        for (variant in MealTextParser.expandSearchQueries(q).take(6)) {
            val match = ftsQuery(variant) ?: continue
            d.rawQuery(searchSql(limit), arrayOf(match, variant.lowercase(), variant, variant)).use { c ->
                while (c.moveToNext()) read(c).let { found.putIfAbsent(it.id, it) }
            }
            if (found.size >= limit) break
        }
        if (found.isEmpty()) {
            // Typos ("jalebo", "dhoklaa"): widen to the first letters of each word, then keep near spellings.
            val loose = tokens(q).filter { it.length >= 3 }.joinToString(" ") { "${it.take(3)}*" }
            if (loose.isNotEmpty()) d.rawQuery(searchSql(1500), arrayOf(loose, q.lowercase(), q, q)).use { c ->
                while (c.moveToNext()) {
                    val f = read(c)
                    if (MealTextParser.fuzzyMatches(q, f.displayName)) found.putIfAbsent(f.id, f)
                    if (found.size >= limit) break
                }
            }
        }
        found.values.take(limit)
    }

    suspend fun byBarcode(code: String): LibraryFood? = withContext(Dispatchers.IO) {
        val digits = code.filter(Char::isDigit)
        if (digits.isEmpty()) return@withContext null
        open()?.rawQuery("SELECT $COLS FROM foods WHERE barcode = ? LIMIT 1", arrayOf(digits))?.use { if (it.moveToFirst()) read(it) else null }
    }

    private fun tokens(s: String) = s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    /** FTS4 query with only letters/digits (no operators can be injected); every word as a prefix. */
    private fun ftsQuery(s: String): String? = tokens(s).takeIf { it.isNotEmpty() }?.joinToString(" ") { "$it*" }

    private fun read(c: Cursor): LibraryFood {
        fun d(i: Int) = if (c.isNull(i)) null else c.getDouble(i)
        fun s(i: Int) = if (c.isNull(i)) null else c.getString(i)
        return LibraryFood(
            id = c.getLong(0), name = c.getString(1), brand = s(2), category = s(3), source = c.getString(4), barcode = s(5),
            kcal = c.getDouble(6), protein = c.getDouble(7), carbs = c.getDouble(8), fat = c.getDouble(9), fibre = d(10),
            sugar = d(11), satFat = d(12), sodium = d(13), calcium = d(14), iron = d(15), b12 = d(16), vitDIu = d(17),
            potassium = d(18), cholesterol = d(19), vitC = d(20), vitA = d(21), zinc = d(22), magnesium = d(23),
            folate = d(24), phosphorus = d(25), servingName = c.getString(26), servingGrams = c.getDouble(27),
            veg = c.getInt(28) == 1, vegan = c.getInt(29) == 1, egg = c.getInt(30) == 1,
        )
    }

    companion object {
        const val DB_FILE = "foodlib.db"
        const val ASSET_DB_FILE = "foodlib.db.gzip"
        const val VERSION_ASSET = "foodlib.version"
        const val ATTRIBUTION = "Food library: INDB 2024.11 (Anuvaad Solutions), USDA FoodData Central, and " +
            "Open Food Facts contributors (ODbL 1.0, openfoodfacts.org)."
        private const val COLS = "id, name, brand, category, source, barcode, kcal, protein, carbs, fat, fibre, sugar, satfat, " +
            "sodium, calcium, iron, b12, vitd_iu, potassium, cholesterol, vitc, vita, zinc, magnesium, folate, phosphorus, " +
            "serving_name, serving_g, veg, vegan, egg"
        private fun searchSql(limit: Int) = """
            SELECT ${COLS.split(", ").joinToString(", ") { "f.$it" }} FROM foods f
            JOIN (SELECT docid FROM foods_fts WHERE foods_fts MATCH ?) m ON f.id = m.docid
            ORDER BY CASE WHEN LOWER(f.name) = ? THEN 0 WHEN f.name LIKE ? || '%' THEN 1 WHEN f.name LIKE '%' || ? || '%' THEN 2 ELSE 3 END,
                     f.rank, LENGTH(f.name)
            LIMIT ${limit.coerceIn(1, 2000)}
        """.trimIndent()
    }
}
