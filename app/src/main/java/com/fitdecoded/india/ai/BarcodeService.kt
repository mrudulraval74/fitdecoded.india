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
            .url("https://world.openfoodfacts.org/api/v2/product/$code.json?fields=product_name,brands,nutriments,serving_quantity,serving_size")
            .header("User-Agent", "FitDecoded-Android/1.0").build()
        try {
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val root = lenientJson.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                if (root["status"]?.jsonPrimitive?.intOrNull != 1) return@withContext null
                val p = root["product"]?.jsonObject ?: return@withContext null
                val n = p["nutriments"]?.jsonObject ?: return@withContext null
                fun d(k: String) = n[k]?.jsonPrimitive?.doubleOrNull
                val kcal = d("energy-kcal_100g") ?: d("energy_100g")?.let { it / 4.184 } ?: return@withContext null
                val name = listOfNotNull(p["brands"]?.jsonPrimitive?.content?.split(",")?.firstOrNull()?.trim(), p["product_name"]?.jsonPrimitive?.content?.trim())
                    .filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Product $code" }
                val serving = p["serving_quantity"]?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0 }
                val sodiumMg = d("sodium_100g")?.times(1000.0) ?: d("salt_100g")?.times(400.0)
                FoodItem(name = name.take(80), categoryId = null, kcalPer100 = kcal.coerceIn(0.0, 950.0),
                    proteinPer100 = (d("proteins_100g") ?: 0.0).coerceIn(0.0, 100.0), carbsPer100 = (d("carbohydrates_100g") ?: 0.0).coerceIn(0.0, 100.0),
                    fatPer100 = (d("fat_100g") ?: 0.0).coerceIn(0.0, 100.0), fibrePer100 = (d("fiber_100g") ?: 0.0).coerceIn(0.0, 100.0),
                    servingName = serving?.let { "1 serving (${it.toInt()} g)" } ?: "100 g", servingGrams = serving ?: 100.0,
                    barcode = code, source = "Open Food Facts (community data, verify with label)", isCustom = true,
                    sodiumMg = sodiumMg?.coerceIn(0.0, 15_000.0),
                    sugarG = d("sugars_100g")?.coerceIn(0.0, 100.0),
                    satFatG = d("saturated-fat_100g")?.coerceIn(0.0, 100.0))
            }
        } catch (e: java.io.IOException) { throw AiException("Couldn't reach Open Food Facts. Check your connection or enter the label values manually.") }
    }
}
