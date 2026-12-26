package com.fitdecoded.india

import com.fitdecoded.india.ai.RecipeAi
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.seed.RecipeLibrary
import com.fitdecoded.india.data.seed.FoodSeed
import com.fitdecoded.india.data.seed.FoodSeedAdded
import com.fitdecoded.india.data.seed.FoodSeedExtra
import com.fitdecoded.india.data.seed.FoodSeedMore
import com.fitdecoded.india.data.seed.FoodSeedRegional
import com.fitdecoded.india.data.seed.FoodSeedSupplements
import com.fitdecoded.india.domain.DietType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeAiTest {
    private fun food(id: Long, name: String, veg: Boolean = true, vegan: Boolean = false, egg: Boolean = false) =
        FoodItem(id = id, name = name, categoryId = null, kcalPer100 = 100.0, proteinPer100 = 10.0, carbsPer100 = 10.0, fatPer100 = 2.0, fibrePer100 = 1.0,
            isVegetarian = veg, isVegan = vegan, containsEgg = egg, source = "test")

    private val tofu = food(1, "Tofu (firm)", vegan = true)
    private val paneer = food(2, "Paneer (low fat)")
    private val egg = food(3, "Egg, whole (boiled)", veg = false, egg = true)
    private val chicken = food(4, "Chicken breast (cooked)", veg = false)
    private val all = listOf(tofu, paneer, egg, chicken)

    private fun json(vararg foods: String) =
        """{"name":"Test bowl","meal":"Dinner","minutes":15,"ingredients":[${foods.joinToString { "{\"food\":\"$it\",\"grams\":100}" }}],"steps":["Cook it."],"tip":"Enjoy"}"""

    @Test fun allowedFoodsFollowTheDiet() {
        assertEquals(listOf(tofu), RecipeAi.allowedFoods(all, DietType.VEGAN))
        assertEquals(listOf(tofu, paneer), RecipeAi.allowedFoods(all, DietType.VEGETARIAN))
        assertEquals(listOf(tofu, paneer, egg), RecipeAi.allowedFoods(all, DietType.EGGETARIAN))
        assertEquals(all, RecipeAi.allowedFoods(all, DietType.NON_VEGETARIAN))
    }

    @Test fun foodsOutsideTheAllowedListAreDropped() {
        val r = RecipeAi.parse(json("Tofu (firm)", "Chicken breast (cooked)", "Paneer (low fat)"), RecipeAi.allowedFoods(all, DietType.VEGAN), DietType.VEGAN, null)
        assertNotNull(r)
        assertEquals(listOf("Tofu (firm)"), r!!.items.map { it.first.name })
        assertEquals(RecipeLibrary.Diet.VEGAN, r.diet)
    }

    @Test fun unusableAnswersAreRejected() {
        assertNull(RecipeAi.parse(json("Chicken breast (cooked)"), RecipeAi.allowedFoods(all, DietType.VEGETARIAN), DietType.VEGETARIAN, null))
        assertNull(RecipeAi.parse("sorry, I can't", all, DietType.NON_VEGETARIAN, null))
        // Even if a wrong list slipped through, the diet check still refuses meat for a vegetarian.
        assertNull(RecipeAi.parse(json("Chicken breast (cooked)"), all, DietType.VEGETARIAN, null))
    }

    @Test fun parsesAGoodRecipe() {
        val r = RecipeAi.parse(json("Paneer (low fat)", "Egg, whole (boiled)"), all, DietType.EGGETARIAN, "Lunch")!!
        assertEquals("Dinner", r.meal)
        assertEquals(2, r.items.size)
        assertEquals(20.0, r.total { it.proteinPer100 }, 0.01)
        assertTrue(r.steps.isNotEmpty())
    }

    /** Every built-in food, in the order the app stores them. */
    private fun builtInFoods() = (FoodSeed.foods + FoodSeedExtra.foods + FoodSeedRegional.foods + FoodSeedSupplements.foods + FoodSeedAdded.foods)
        .distinctBy { it.name.lowercase() }.mapIndexed { i, f -> food(i + 1L, f.name, f.veg, f.vegan, f.egg) }

    @Test fun requestFitsTheServerLimitForEveryDiet() {
        val foods = builtInFoods() + food(9999, "My own laddoo", vegan = true).copy(isCustom = true)
        DietType.entries.forEach { diet ->
            val allowed = RecipeAi.allowedFoods(foods, diet)
            val offered = RecipeAi.offered(allowed, "tofu dinner")
            // The server's limit is 60,000 characters, and the health context is added on top of this.
            val size = RecipeAi.system(diet).length + RecipeAi.prompt("x".repeat(300), null, offered).length
            assertTrue("$diet: $size", size < 50_000)
            assertEquals("My own laddoo", offered.first().name)
            assertTrue("$diet", allowed.filter { it.name.contains("tofu", true) }.all { it in offered })
        }
    }

    @Test fun rarerFoodsAreLeftOutBeforeEverydayOnes() {
        val rarer = FoodSeedMore.foods.map { it.name.lowercase() }.toSet()
        val allowed = RecipeAi.allowedFoods(builtInFoods(), DietType.NON_VEGETARIAN)
        val left = allowed - RecipeAi.offered(allowed, "").toSet()
        assertTrue(left.isNotEmpty())
        val supplements = FoodSeedSupplements.foods.map { it.name.lowercase() }.toSet()
        left.forEach { assertTrue(it.name, it.name.lowercase() in rarer || it.name.lowercase() in supplements) }
    }

    @Test fun shortAndPluralFoodWordsInTheRequestCount() {
        val allowed = RecipeAi.allowedFoods(builtInFoods(), DietType.NON_VEGETARIAN)
        fun has(word: String, f: com.fitdecoded.india.data.db.FoodItem) = Regex("\\b$word", RegexOption.IGNORE_CASE).containsMatchIn(f.name)
        val dal = RecipeAi.offered(allowed, "Quick dal for dinner")
        assertTrue(allowed.filter { has("dal", it) }.all { it in dal })
        val eggs = RecipeAi.offered(allowed, "2 eggs and toast")
        assertTrue(allowed.filter { has("egg", it) }.all { it in eggs })
    }
}
