package com.fitdecoded.india

import com.fitdecoded.india.ai.MealPlanAi
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.seed.FoodSeed
import com.fitdecoded.india.data.seed.FoodSeedAdded
import com.fitdecoded.india.data.seed.FoodSeedExtra
import com.fitdecoded.india.data.seed.FoodSeedMeals
import com.fitdecoded.india.data.seed.FoodSeedMore
import com.fitdecoded.india.data.seed.FoodSeedRegional
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.domain.HealthScreening
import com.fitdecoded.india.domain.MealPlanner
import com.fitdecoded.india.domain.MealType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MealPlanAiTest {
    private val foods = (FoodSeed.foods + FoodSeedAdded.foods + FoodSeedExtra.foods + FoodSeedMeals.foods + FoodSeedRegional.foods + FoodSeedMore.foods)
        .distinctBy { it.name.lowercase() }.mapIndexed { i, f ->
            FoodItem(id = i + 1L, name = f.name, categoryId = null, kcalPer100 = f.kcal, proteinPer100 = f.protein, carbsPer100 = f.carbs,
                fatPer100 = f.fat, fibrePer100 = f.fibre, isVegetarian = f.veg, isVegan = f.vegan, containsEgg = f.egg, source = f.source)
        }
    private val byName = foods.associateBy { it.name.lowercase() }
    private val vegetarian: (FoodItem) -> Boolean = { it.isVegetarian && !it.containsEgg }

    private val day = """{"BREAKFAST":[["Poha (cooked, with vegetables)",200],["Curd / dahi (toned milk)",100]],"MORNING_SNACK":[["Apple",150]],""" +
        """"LUNCH":[["Roti / Chapati (plain, whole wheat)",80],["Rajma curry",200]],"EVENING_SNACK":[["Roasted chana",30]],"DINNER":[["Palak paneer",150],["Rice, white (cooked)",150]]}"""
    private fun week(d: String = day, n: Int = 7) = "{\"days\":[" + List(n) { d }.joinToString(",") + "]}"
    private fun resolved(p: MealPlanner.SavedPlan, i: Int = 0, fits: (FoodItem) -> Boolean = { true }) = MealPlanner.resolve(p.days[i], byName, fits)

    @Test fun parsesAWeek() {
        val p = MealPlanAi.parse("```json\n${week()}\n```", MealPlanAi.candidates(foods, vegetarian), 2000, 100, "Gujarati food")!!
        assertEquals(7, p.days.size)
        assertEquals("Gujarati food", p.request)
        assertEquals(listOf(MealType.BREAKFAST, MealType.MORNING_SNACK, MealType.LUNCH, MealType.EVENING_SNACK, MealType.DINNER), resolved(p).meals.map { it.type })
    }

    @Test fun portionsAreSizedToTheTarget() {
        listOf(1500, 2000, 2400).forEach { target ->
            val p = MealPlanAi.parse(week(), foods, target, 100)!!
            val kcal = resolved(p).meals.sumOf { it.kcal }
            assertTrue("$target: $kcal", kcal in target * 0.95..target * 1.05)
        }
    }

    @Test fun onlyAllowedFoodsGetIntoThePlan() {
        val meat = day.replace("[\"Rajma curry\",200]", "[\"Chicken curry (home-style)\",200],[\"Made up food\",100]")
        val p = MealPlanAi.parse(week(meat), MealPlanAi.candidates(foods, vegetarian), 2000, 100)!!
        assertEquals(listOf("Roti / Chapati (plain, whole wheat)"), resolved(p).meals.first { it.type == MealType.LUNCH }.items.map { it.food.name })

        val health = HealthScreening.screen(HealthScreening.Input(conditions = "type 2 diabetes"))
        assertTrue(MealPlanAi.candidates(foods, { health.foodOk(it) }).none { it.name.contains("jalebi", true) })
    }

    @Test fun unusableAnswersAreRejected() {
        assertNull(MealPlanAi.parse("sorry, I can't", foods, 2000, 100))
        assertNull("only 5 days", MealPlanAi.parse(week(n = 5), foods, 2000, 100))
        assertNull("cut off", MealPlanAi.parse(week().dropLast(60), foods, 2000, 100))
        assertNull("no dinner", MealPlanAi.parse(week(day.replace("DINNER", "SUPPER")), foods, 2000, 100))
    }

    @Test fun savedPlanDropsFoodsThatNoLongerFit() {
        val made = MealPlanAi.parse(week(), foods, 2000, 100)!!
        val p = MealPlanner.SavedPlan.decode(made.encode())!!
        assertEquals(made, p)
        val d = resolved(p) { MealPlanner.fitsPreferences(it, allergies = "dairy, gluten") }
        assertEquals(listOf("Curd / dahi (toned milk)", "Roti / Chapati (plain, whole wheat)", "Palak paneer"), d.removed)
        assertTrue(d.meals.flatMap { it.items }.none { it.food.name in d.removed })
    }

    @Test fun noPlanUntilOneIsSaved() {
        assertNull(MealPlanner.SavedPlan.decode(null))
        assertNull(MealPlanner.SavedPlan.decode("broken"))
        assertNull(com.fitdecoded.india.data.prefs.Settings().mealPlan)
    }

    @Test fun weekStartsOnTheDayItWasMadeAndRepeats() {
        val p = MealPlanAi.parse(week(), foods, 2000, 100)!!
        assertEquals(listOf(0, 6, 0, 3), listOf(100L, 106L, 107L, 110L).map { p.dayIndex(it) })
    }

    @Test fun requestFitsTheServerLimit() {
        // The server refuses more than 60,000 characters; the health context is added on top of this.
        val allowed = MealPlanAi.candidates(foods, { true })
        assertTrue("${allowed.size}", allowed.size > 400)
        val size = MealPlanAi.system(DietType.NON_VEGETARIAN).length + MealPlanAi.prompt("x".repeat(300), 2000, 100, listOf("y".repeat(1000)), allowed).length
        assertTrue("$size", size < 45_000)
        listOf(DietType.VEGAN to { f: FoodItem -> f.isVegan }, DietType.VEGETARIAN to vegetarian).forEach { (d, ok) ->
            assertTrue("$d", MealPlanAi.candidates(foods, ok).size > 80)
        }
        assertNotNull(allowed.firstOrNull { it.name == "Palak paneer" })
    }

    @Test fun weekAggregatesIntoAGroceryList() {
        val p = MealPlanAi.parse(week(), foods, 2000, 100)!!
        val list = MealPlanner.groceryList(p.days.indices.map { resolved(p, it).meals })
        assertEquals(8, list.size)
        assertEquals(resolved(p).meals.flatMap { it.items }.first { it.food.name == "Apple" }.grams * 7, list.first { it.name == "Apple" }.grams, 0.01)
    }

    @Test fun allergyWordsFilterFoods() {
        val ok = foods.filter { MealPlanner.fitsPreferences(it, allergies = "dairy, gluten") }.map { it.name.lowercase() }
        assertTrue(ok.isNotEmpty() && ok.none { "paneer" in it || "curd" in it || "chapati" in it || "paratha" in it || "bread" in it })
        // Millet, maize and rice rotis have no gluten, so they stay. Every other roti goes.
        assertTrue(ok.filter { "roti" in it }.all { r -> listOf("bajra", "bajre", "jowar", "makki", "ragi", "rice", "kuttu").any { it in r } })
    }

    @Test fun repeatedFoodsAndMealsAreMergedAndCapped() {
        val names = foods.take(12).map { it.name }
        val saved = listOf(
            MealPlanner.SavedMeal("BREAKFAST", listOf(MealPlanner.SavedItem(names[0], 100.0), MealPlanner.SavedItem(names[0], 50.0))),
            MealPlanner.SavedMeal("BREAKFAST", listOf(MealPlanner.SavedItem(names[1], 80.0))),
            MealPlanner.SavedMeal("LUNCH", names.map { MealPlanner.SavedItem(it, 10.0) }),
        )
        val d = MealPlanner.resolve(saved, byName) { true }
        assertEquals(2, d.meals.size)
        val breakfast = d.meals.first { it.type == MealType.BREAKFAST }
        assertEquals(listOf(150.0, 80.0), breakfast.items.map { it.grams })
        assertEquals(MealPlanner.MAX_MEAL_ITEMS, d.meals.first { it.type == MealType.LUNCH }.items.size)
    }
}
