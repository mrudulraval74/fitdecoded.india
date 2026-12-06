package com.fitdecoded.india.domain

import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.db.MealItem
import kotlin.math.roundToInt

/**
 * Micronutrient tracking (key vitamins, minerals and caution nutrients for Indian & fitness diets).
 * Missing values remain null ("not tracked") and are never fabricated as zero.
 */
object Micronutrients {
    data class Spec(
        val key: String,
        val label: String,
        val unit: String,
        val dailyRef: Double,
        val isUpperLimit: Boolean = false,
        val note: String,
    )

    val SPECS = listOf(
        Spec("sodium", "Sodium", "mg", 2000.0, isUpperLimit = true, "WHO upper guideline < 2,000 mg/day (~5 g salt)"),
        Spec("sugar", "Sugars", "g", 50.0, isUpperLimit = true, "Includes natural & added sugars; keep added sugars low"),
        Spec("sat_fat", "Saturated fat", "g", 22.0, isUpperLimit = true, "Aim under ~10% of total calories"),
        Spec("calcium", "Calcium", "mg", 1000.0, isUpperLimit = false, "Dairy, ragi, tofu, leafy greens (ICMR-NIN adult ref.)"),
        Spec("iron", "Iron", "mg", 19.0, isUpperLimit = false, "Pulses, spinach, dates, meat (adult reference)"),
        Spec("vit_b12", "Vitamin B12", "mcg", 2.4, isUpperLimit = false, "Commonly low in strict vegetarian/vegan diets; dairy, eggs, fortified foods"),
        Spec("vit_d", "Vitamin D", "IU", 600.0, isUpperLimit = false, "Sunlight, fortified dairy, eggs, fatty fish"),
    )

    data class Values(
        val sodiumMg: Double? = null,
        val sugarG: Double? = null,
        val satFatG: Double? = null,
        val calciumMg: Double? = null,
        val ironMg: Double? = null,
        val vitB12Mcg: Double? = null,
        val vitDIu: Double? = null,
    ) {
        fun scale(factor: Double) = Values(
            sodiumMg = sodiumMg?.times(factor),
            sugarG = sugarG?.times(factor),
            satFatG = satFatG?.times(factor),
            calciumMg = calciumMg?.times(factor),
            ironMg = ironMg?.times(factor),
            vitB12Mcg = vitB12Mcg?.times(factor),
            vitDIu = vitDIu?.times(factor),
        )
    }

    data class Aggregate(
        val key: String,
        val label: String,
        val unit: String,
        val dailyRef: Double,
        val isUpperLimit: Boolean,
        val total: Double?,
        val trackedItemsCount: Int,
        val totalItemsCount: Int,
    )

    fun summarize(items: List<MealItem>, days: Int = 1): List<Aggregate> {
        val d = days.coerceAtLeast(1)
        fun agg(spec: Spec, get: (MealItem) -> Double?): Aggregate {
            val present = items.mapNotNull(get)
            return Aggregate(
                key = spec.key,
                label = spec.label,
                unit = spec.unit,
                dailyRef = spec.dailyRef,
                isUpperLimit = spec.isUpperLimit,
                total = if (present.isEmpty()) null else present.sum() / d,
                trackedItemsCount = present.size,
                totalItemsCount = items.size,
            )
        }
        return listOf(
            agg(SPECS[0]) { it.sodiumMg },
            agg(SPECS[1]) { it.sugarG },
            agg(SPECS[2]) { it.satFatG },
            agg(SPECS[3]) { it.calciumMg },
            agg(SPECS[4]) { it.ironMg },
            agg(SPECS[5]) { it.vitB12Mcg },
            agg(SPECS[6]) { it.vitDIu },
        )
    }

    /** Enrich built-in staple foods with approximate IFCT/USDA micronutrient values per 100 g. */
    fun seedValuesFor(foodName: String): Values? = SEED_BY_NAME[foodName.trim().lowercase()]

    fun applySeedMicros(f: FoodItem): FoodItem {
        if (f.sodiumMg != null || f.calciumMg != null || f.ironMg != null || f.vitB12Mcg != null) return f
        val m = seedValuesFor(f.name) ?: return f
        return f.copy(
            sodiumMg = m.sodiumMg, sugarG = m.sugarG, satFatG = m.satFatG,
            calciumMg = m.calciumMg, ironMg = m.ironMg, vitB12Mcg = m.vitB12Mcg, vitDIu = m.vitDIu,
        )
    }

    private fun v(na: Double? = null, sug: Double? = null, sf: Double? = null, ca: Double? = null, fe: Double? = null, b12: Double? = null, vd: Double? = null) =
        Values(na, sug, sf, ca, fe, b12, vd)

    // Per 100 g / 100 ml approximate reference values (USDA FDC / IFCT 2017 estimates).
    private val SEED_BY_NAME: Map<String, Values> = mapOf(
        "roti / chapati (plain, whole wheat)" to v(na = 350.0, sug = 0.8, sf = 0.6, ca = 34.0, fe = 3.2, b12 = 0.0, vd = 0.0),
        "rice, white (cooked)" to v(na = 1.0, sug = 0.1, sf = 0.1, ca = 10.0, fe = 0.2, b12 = 0.0, vd = 0.0),
        "rice, brown (cooked)" to v(na = 4.0, sug = 0.2, sf = 0.2, ca = 10.0, fe = 0.5, b12 = 0.0, vd = 0.0),
        "oats, rolled (dry)" to v(na = 2.0, sug = 1.0, sf = 1.2, ca = 54.0, fe = 4.7, b12 = 0.0, vd = 0.0),
        "poha (cooked, with vegetables)" to v(na = 260.0, sug = 1.2, sf = 0.8, ca = 18.0, fe = 2.4, b12 = 0.0, vd = 0.0),
        "idli" to v(na = 290.0, sug = 0.3, sf = 0.1, ca = 15.0, fe = 0.7, b12 = 0.0, vd = 0.0),
        "dosa (plain)" to v(na = 320.0, sug = 0.5, sf = 0.6, ca = 18.0, fe = 0.9, b12 = 0.0, vd = 0.0),
        "paneer (full fat)" to v(na = 22.0, sug = 1.0, sf = 13.0, ca = 480.0, fe = 0.2, b12 = 0.8, vd = 12.0),
        "paneer (low fat)" to v(na = 25.0, sug = 1.8, sf = 7.0, ca = 500.0, fe = 0.2, b12 = 0.8, vd = 10.0),
        "tofu (firm)" to v(na = 14.0, sug = 0.7, sf = 1.3, ca = 350.0, fe = 2.7, b12 = 0.0, vd = 0.0),
        "soy chunks (dry)" to v(na = 18.0, sug = 3.0, sf = 0.1, ca = 350.0, fe = 15.0, b12 = 0.0, vd = 0.0),
        "dal / lentils (boiled, plain)" to v(na = 2.0, sug = 1.8, sf = 0.1, ca = 19.0, fe = 3.3, b12 = 0.0, vd = 0.0),
        "dal tadka (homemade)" to v(na = 310.0, sug = 1.2, sf = 1.2, ca = 25.0, fe = 2.1, b12 = 0.0, vd = 0.0),
        "rajma / kidney beans (boiled)" to v(na = 2.0, sug = 0.3, sf = 0.1, ca = 28.0, fe = 2.9, b12 = 0.0, vd = 0.0),
        "chana / chickpeas (boiled)" to v(na = 7.0, sug = 4.8, sf = 0.3, ca = 49.0, fe = 2.9, b12 = 0.0, vd = 0.0),
        "moong sprouts (raw)" to v(na = 6.0, sug = 4.1, sf = 0.05, ca = 13.0, fe = 0.9, b12 = 0.0, vd = 0.0),
        "whey protein (generic)" to v(na = 220.0, sug = 4.0, sf = 3.5, ca = 450.0, fe = 0.5, b12 = 1.5, vd = 0.0),
        "milk, whole (≈3.3% fat)" to v(na = 43.0, sug = 5.0, sf = 1.9, ca = 113.0, fe = 0.03, b12 = 0.45, vd = 40.0),
        "milk, toned (3% fat)" to v(na = 44.0, sug = 4.8, sf = 1.8, ca = 118.0, fe = 0.03, b12 = 0.45, vd = 40.0),
        "milk, double toned (1.5% fat)" to v(na = 45.0, sug = 4.9, sf = 0.9, ca = 120.0, fe = 0.03, b12 = 0.45, vd = 40.0),
        "curd / dahi (whole milk)" to v(na = 46.0, sug = 4.7, sf = 2.1, ca = 121.0, fe = 0.05, b12 = 0.37, vd = 0.0),
        "curd / dahi (toned milk)" to v(na = 50.0, sug = 4.5, sf = 1.9, ca = 130.0, fe = 0.05, b12 = 0.4, vd = 0.0),
        "greek yoghurt (plain, non-fat)" to v(na = 36.0, sug = 3.2, sf = 0.1, ca = 110.0, fe = 0.07, b12 = 0.75, vd = 0.0),
        "buttermilk / chaas (plain)" to v(na = 105.0, sug = 4.8, sf = 0.5, ca = 116.0, fe = 0.05, b12 = 0.22, vd = 0.0),
        "banana" to v(na = 1.0, sug = 12.2, sf = 0.1, ca = 5.0, fe = 0.26, b12 = 0.0, vd = 0.0),
        "apple" to v(na = 1.0, sug = 10.4, sf = 0.03, ca = 6.0, fe = 0.12, b12 = 0.0, vd = 0.0),
        "spinach / palak" to v(na = 70.0, sug = 0.4, sf = 0.1, ca = 136.0, fe = 3.6, b12 = 0.0, vd = 0.0),
        "almonds" to v(na = 1.0, sug = 4.4, sf = 3.8, ca = 269.0, fe = 3.7, b12 = 0.0, vd = 0.0),
        "peanuts (raw)" to v(na = 18.0, sug = 4.7, sf = 6.3, ca = 92.0, fe = 4.6, b12 = 0.0, vd = 0.0),
        "chia seeds" to v(na = 16.0, sug = 0.0, sf = 3.3, ca = 631.0, fe = 7.7, b12 = 0.0, vd = 0.0),
        "ghee" to v(na = 0.0, sug = 0.0, sf = 62.0, ca = 0.0, fe = 0.0, b12 = 0.0, vd = 0.0),
        "egg, whole (boiled)" to v(na = 124.0, sug = 1.1, sf = 3.3, ca = 50.0, fe = 1.2, b12 = 1.1, vd = 87.0),
        "egg white (boiled)" to v(na = 166.0, sug = 0.7, sf = 0.0, ca = 7.0, fe = 0.1, b12 = 0.09, vd = 0.0),
        "omelette (2 eggs, with oil)" to v(na = 250.0, sug = 1.0, sf = 4.0, ca = 50.0, fe = 1.5, b12 = 1.0, vd = 80.0),
        "chicken breast (cooked)" to v(na = 74.0, sug = 0.0, sf = 1.0, ca = 15.0, fe = 1.0, b12 = 0.34, vd = 5.0),
        "fish, rohu (cooked)" to v(na = 60.0, sug = 0.0, sf = 1.2, ca = 45.0, fe = 1.0, b12 = 2.5, vd = 180.0),
        "fish, salmon (cooked)" to v(na = 59.0, sug = 0.0, sf = 2.5, ca = 15.0, fe = 0.5, b12 = 3.2, vd = 526.0),
        "sattu (roasted gram flour)" to v(na = 20.0, sug = 2.0, sf = 0.8, ca = 80.0, fe = 6.0, b12 = 0.0, vd = 0.0),
        "dates (dried)" to v(na = 2.0, sug = 63.0, sf = 0.03, ca = 39.0, fe = 1.0, b12 = 0.0, vd = 0.0),
        "palak paneer" to v(na = 320.0, sug = 2.0, sf = 5.5, ca = 210.0, fe = 1.8, b12 = 0.3, vd = 4.0),
        "paneer bhurji (homemade)" to v(na = 310.0, sug = 2.5, sf = 8.0, ca = 260.0, fe = 0.8, b12 = 0.4, vd = 6.0),
        "samosa" to v(na = 420.0, sug = 1.8, sf = 5.5, ca = 22.0, fe = 1.4, b12 = 0.0, vd = 0.0),
        "potato chips" to v(na = 520.0, sug = 0.4, sf = 11.0, ca = 24.0, fe = 1.6, b12 = 0.0, vd = 0.0),
        "cola / soft drink" to v(na = 10.0, sug = 10.6, sf = 0.0, ca = 2.0, fe = 0.0, b12 = 0.0, vd = 0.0),
    )
}
