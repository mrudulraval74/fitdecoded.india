package com.fitdecoded.india

import com.fitdecoded.india.ai.RecipeAi
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.seed.RecipeLibrary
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
}
