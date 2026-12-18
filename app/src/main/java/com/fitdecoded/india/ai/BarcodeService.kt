package com.fitdecoded.india.ai

import android.content.Context
import android.net.Uri
import com.fitdecoded.india.data.db.FoodItem
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.intOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** On-device barcode reading + optional Open Food Facts lookup (sends only the barcode number). */
class BarcodeService(private val context: Context) {
    private val http by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }

    suspend fun scan(image: Uri): String? {
        val input = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, image) }
        val scanner = BarcodeScanning.getClient(BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E).build())
        return try {
            suspendCancellableCoroutine<List<Barcode>> { cont ->
                scanner.process(input).addOnSuccessListener { cont.resume(it) }.addOnFailureListener { cont.resumeWithException(it) }
            }.firstNotNullOfOrNull { it.rawValue?.filter(Char::isDigit)?.takeIf { v -> v.length in 8..14 } }
        } finally { scanner.close() }
    }

    suspend fun lookupOpenFoodFacts(code: String): FoodItem? = withContext(Dispatchers.IO) {
        require(code.all(Char::isDigit)) { "Invalid barcode" }
        val req = Request.Builder()
            .url("https://world.openfoodfacts.org/api/v2/product/$code.json?fields=$OFF_FIELDS")
            .header("User-Agent", USER_AGENT).build()
        try {
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val root = lenientJson.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                if (root["status"]?.jsonPrimitive?.intOrNull != 1) return@withContext null
                root["product"]?.jsonObject?.let { productToFood(it, code) }
            }
        } catch (e: java.io.IOException) { throw AiException("Couldn't reach Open Food Facts. Check your connection or enter the label values manually.") }
    }

    /**
     * Text search on Open Food Facts (worldwide, millions of products) for foods missing from the offline
     * library. Sends only the search words. Results are community data and say so in their source.
     */
    suspend fun searchOpenFoodFacts(query: String, limit: Int = 25): List<FoodItem> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        val url = okhttp3.HttpUrl.Builder().scheme("https").host("world.openfoodfacts.org").addPathSegments("cgi/search.pl")
            .addQueryParameter("search_terms", q.take(80)).addQueryParameter("search_simple", "1")
            .addQueryParameter("action", "process").addQueryParameter("json", "1")
            .addQueryParameter("page_size", limit.coerceIn(1, 50).toString()).addQueryParameter("fields", OFF_FIELDS + ",code")
            .build()
        try {
            http.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).execute().use { resp ->
                if (resp.code == 429 || resp.code == 503) throw AiException("Open Food Facts is busy. Try again in a minute.")
                if (!resp.isSuccessful) throw AiException("Open Food Facts search failed (${resp.code}).")
                val root = lenientJson.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                val products = root["products"] as? kotlinx.serialization.json.JsonArray ?: return@withContext emptyList()
                products.mapNotNull { el ->
                    val p = el as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                    val code = p["code"]?.jsonPrimitive?.content?.filter(Char::isDigit).orEmpty()
                    productToFood(p, code.takeIf { it.length in 8..14 })
                }.distinctBy { it.barcode ?: it.name.lowercase() }
            }
        } catch (e: java.io.IOException) { throw AiException("Couldn't reach Open Food Facts. Check your connection.") }
    }

    /** Maps an Open Food Facts product (API shape) to a food; null without usable energy and macros. */
    private fun productToFood(p: kotlinx.serialization.json.JsonObject, code: String?): FoodItem? {
        val n = p["nutriments"] as? kotlinx.serialization.json.JsonObject ?: return null
        fun d(k: String) = (n[k] as? kotlinx.serialization.json.JsonPrimitive)?.doubleOrNull?.takeIf { it >= 0 && !it.isNaN() }
        fun s(k: String) = (p[k] as? kotlinx.serialization.json.JsonPrimitive)?.content?.trim()?.takeIf { it.isNotBlank() }
        val kcal = d("energy-kcal_100g") ?: d("energy_100g")?.let { it / 4.184 } ?: return null
        val protein = d("proteins_100g"); val carbs = d("carbohydrates_100g"); val fat = d("fat_100g")
        if (code == null && (protein == null || carbs == null || fat == null)) return null // search results need real macros
        val product = s("product_name_en") ?: s("product_name")
        val brand = s("brands")?.split(",")?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
        val name = when {
            product == null -> brand?.let { "$it product" } ?: "Product ${code.orEmpty()}"
            brand == null || product.contains(brand, ignoreCase = true) -> product
            else -> "$brand $product"
        }
        val serving = (p["serving_quantity"] as? kotlinx.serialization.json.JsonPrimitive)?.doubleOrNull?.takeIf { it in 1.0..2000.0 }
        fun mg(k: String, max: Double) = d(k)?.times(1000.0)?.takeIf { it <= max }
        fun mcg(k: String, max: Double) = d(k)?.times(1_000_000.0)?.takeIf { it <= max }
        fun tags(k: String) = (p[k] as? kotlinx.serialization.json.JsonArray)?.joinToString(",") { (it as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty() }.orEmpty()
        val diet = offDiet("$name ${s("categories").orEmpty()}", "${tags("ingredients_analysis_tags")},${tags("labels_tags")}")
        return FoodItem(name = name.take(80), categoryId = null, kcalPer100 = kcal.coerceIn(0.0, 950.0),
            proteinPer100 = (protein ?: 0.0).coerceIn(0.0, 100.0), carbsPer100 = (carbs ?: 0.0).coerceIn(0.0, 100.0),
            fatPer100 = (fat ?: 0.0).coerceIn(0.0, 100.0), fibrePer100 = (d("fiber_100g") ?: 0.0).coerceIn(0.0, 100.0),
            servingName = serving?.let { "1 serving (${it.toInt()} g)" } ?: "100 g", servingGrams = serving ?: 100.0,
            barcode = code, source = "Open Food Facts (community data, verify with label)", isCustom = true,
            isVegetarian = diet.first, isVegan = diet.second, containsEgg = diet.third,
            sodiumMg = (d("sodium_100g")?.times(1000.0) ?: d("salt_100g")?.times(400.0))?.coerceIn(0.0, 15_000.0),
            sugarG = d("sugars_100g")?.coerceIn(0.0, 100.0),
            satFatG = d("saturated-fat_100g")?.coerceIn(0.0, 100.0),
            calciumMg = mg("calcium_100g", 5_000.0), ironMg = mg("iron_100g", 500.0),
            vitB12Mcg = mcg("vitamin-b12_100g", 1_000.0), vitDIu = mcg("vitamin-d_100g", 2_500.0)?.times(40.0),
            brand = brand, potassiumMg = mg("potassium_100g", 15_000.0), cholesterolMg = mg("cholesterol_100g", 5_000.0),
            vitCMg = mg("vitamin-c_100g", 5_000.0), vitAMcg = mcg("vitamin-a_100g", 30_000.0), zincMg = mg("zinc_100g", 500.0),
            magnesiumMg = mg("magnesium_100g", 3_000.0), folateMcg = mcg("vitamin-b9_100g", 5_000.0),
            phosphorusMg = mg("phosphorus_100g", 5_000.0))
    }

    companion object {
        private const val USER_AGENT = "FitDecoded-Android/1.0"
        private const val OFF_FIELDS = "product_name,product_name_en,brands,nutriments,serving_quantity,serving_size," +
            "categories,ingredients_analysis_tags,labels_tags"

        private val MEAT_ALT = Regex("\\b(meat|chicken|mutton|keema)[- ](alternatives?|analogues?|substitutes?|free)\\b|" +
            "\\b(mock|vegan|veg|plant[- ]based|soya?|vegetarian)[- ](meat|chicken|mutton|keema|kheema|chaap|nuggets?)\\b", RegexOption.IGNORE_CASE)
        private val MEAT = Regex("\\b(chickens?|murgh?|mutton|lamb|goat|beef|pork|ham|bacon|fish|prawns?|shrimps?|crab|lobster|keema|" +
            "meat|turkey|duck|salami|sausages?|pepperoni|anchov\\w*|tuna|salmon|sardines?|mackerel|squid|seafood|gelatine?|lard|" +
            "steaks?|jerky|liver|poultry|shellfish|meatballs?|hot ?dogs?|chorizo|prosciutto)\\b", RegexOption.IGNORE_CASE)
        private val EGG = Regex("\\b(eggs?|omelett?e|quiche|frittata|anda|egg-?white|yolk|mayonnaise|meringue)\\b", RegexOption.IGNORE_CASE)
        private val NOT_EGG = Regex("\\b(eggplant|eggless|egg-?free|without egg|no egg)\\b", RegexOption.IGNORE_CASE)

        /**
         * (vegetarian, vegan, egg) for an Open Food Facts product from its label tags, else its name and
         * categories, using the same rules as the bundled library (tools/fooddb/build_food_db.py).
         */
        fun offDiet(text: String, tags: String): Triple<Boolean, Boolean, Boolean> {
            val meat = MEAT.containsMatchIn(MEAT_ALT.replace(text, " ")) || "en:non-vegetarian" in tags
            val egg = EGG.containsMatchIn(text) && !NOT_EGG.containsMatchIn(text)
            return when {
                meat || egg -> Triple(false, false, egg)
                "en:vegan" in tags && "en:non-vegan" !in tags -> Triple(true, true, false)
                else -> Triple(true, false, false)
            }
        }
    }
}
