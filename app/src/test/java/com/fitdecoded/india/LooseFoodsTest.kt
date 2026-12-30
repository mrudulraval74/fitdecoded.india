package com.fitdecoded.india

import com.fitdecoded.india.ai.FoodJson
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.seed.FoodSeed
import com.fitdecoded.india.data.seed.FoodSeedExtra
import com.fitdecoded.india.domain.LooseFoods
import com.fitdecoded.india.domain.MealTextParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LooseFoodsTest {
    private val foods = (FoodSeed.foods + FoodSeedExtra.foods).mapIndexed { i, s ->
        FoodItem(id = i + 1L, name = s.name, categoryId = null, kcalPer100 = s.kcal, proteinPer100 = s.protein, carbsPer100 = s.carbs, fatPer100 = s.fat, fibrePer100 = s.fibre,
            servingName = s.serving, servingGrams = s.servingGrams, source = s.source)
    }

    private fun typed(text: String) = MealTextParser.parse(text, foods).matched.single()

    @Test fun sameKatoriWeighsDifferentlyForEachFood() {
        assertEquals(12.0, LooseFoods.grams("Mamra (plain puffed rice)", "katori")!!, 0.0)
        assertEquals(45.0, LooseFoods.grams("Ratlami sev", "katori")!!, 0.0)
        assertEquals(75.0, LooseFoods.grams("Roasted chana", "katori")!!, 0.0)
        assertEquals(20.0, LooseFoods.grams("Sev mamra", "katori")!!, 1.0)
        assertEquals(31.0, LooseFoods.grams("Peanuts, roasted (salted)", "handful")!!, 0.0)
    }

    @Test fun cookedAndMixedDishesAreNotLoose() {
        listOf("Sev tameta nu shaak (Kathiyawadi, rich)", "Chana nu shaak (kala chana sabzi)", "Peanut butter", "Boiled chana (salted)", "Mamra ladoo",
            "Chana / chickpeas (boiled)", "Almond milk (unsweetened)", "Dal tadka (homemade)", "Makhana kheer", "Chicken popcorn", "Sev puri", "Bhel puri",
            "Chana masala (restaurant)", "Water chestnut / singhara", "Murukku", "Rice, white (cooked)").forEach { assertNull(it, LooseFoods.of(it)) }
        listOf("Kaju karela", "Shev bhaji", "Kaju masala", "Aloo bhujia (dry potato)", "Surti ghari (pista)").forEach { assertNull(it, LooseFoods.of(it)) }
    }

    @Test fun typedKatoriOfMamraIsNot150Grams() {
        val m = typed("1 katori mamra")
        assertTrue(m.food.name, m.food.name.contains("mamra", true))
        assertEquals(12.0, m.grams, 0.0)
        assertEquals("1 katori (12 g)", m.servingLabel)
        assertEquals(12.0, typed("1 vatki mamra").grams, 0.0)
        // Everything else keeps the usual 150 g katori.
        assertEquals(150.0, typed("1 katori dal tadka").grams, 0.0)
    }

    @Test fun handfulsWorkInEnglishHindiAndGujarati() {
        for (t in listOf("1 handful chana", "handful of chana", "a handful of chana", "mutthi chana", "ek mutthi bhar chana")) {
            val m = typed(t)
            assertEquals(t, "Roasted chana", m.food.name)
            assertEquals(t, 30.0, m.grams, 5.0)
        }
        assertEquals(8.0, typed("2 handfuls mamra").grams, 0.0)
        assertTrue(LooseFoods.of(typed("2 mutthi sev").food.name) != null)
    }

    @Test fun photoWeightComesFromTheSpaceThePileTakes() {
        val raw = """{"items":[{"name":"Mamra","portion":"1 bowl","grams":150,"kcal":600,"protein":10,"carbs":130,"fat":1,"fibre":2,"confidence":0.9,"volume_ml":300,"count":0},
            {"name":"Almonds","grams":30,"kcal":174,"protein":6,"carbs":6,"fat":15,"fibre":3,"confidence":0.9,"volume_ml":0,"count":10},
            {"name":"Dal tadka","grams":150,"kcal":180,"protein":8,"carbs":22,"fat":7,"fibre":5,"confidence":0.9,"volume_ml":150,"count":0},
            {"name":"Sev","grams":20,"kcal":110,"protein":3,"carbs":8,"fat":7,"fibre":1,"confidence":0.9}]}"""
        val r = FoodJson.withLooseWeights(FoodJson.parse(raw))
        assertEquals(24.0, r[0].grams, 0.0)
        assertEquals(96.0, r[0].kcal, 0.01)
        assertEquals(12.0, r[1].grams, 0.0)
        assertEquals(150.0, r[2].grams, 0.0)
        assertEquals(20.0, r[3].grams, 0.0) // no volume given: the AI's own weight stays
    }

    @Test fun plainRoastedChanaInAPhotoUsesTheDatabase() {
        val r = FoodJson.withDatabase(FoodJson.parse("""{"items":[{"name":"roasted chana","grams":25,"kcal":10,"confidence":0.9}]}"""), foods)
        assertNotNull(r.single().foodId)
        assertEquals("Roasted chana", r.single().name)
        assertEquals(92.5, r.single().kcal, 0.1)
    }

    @Test fun everyLooseFoodIsLighterThanWater() {
        foods.filter { LooseFoods.of(it.name) != null }.forEach { assertTrue(it.name, LooseFoods.grams(it.name, "katori")!! < 130) }
    }

    @Test fun quickAmountsOnlyForLooseFoods() {
        assertEquals(listOf("Handful" to 4.0, "Katori" to 12.0, "Cup" to 19.0), LooseFoods.quickAmounts("Mamra (plain puffed rice)"))
        assertEquals(listOf("Katori", "Cup"), LooseFoods.quickAmounts("Roasted chana", "1 handful (30 g)").map { it.first })
        assertTrue(LooseFoods.quickAmounts("Dal tadka (homemade)").isEmpty())
    }
}
