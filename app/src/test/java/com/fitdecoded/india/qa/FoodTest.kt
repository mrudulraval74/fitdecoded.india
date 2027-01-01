package com.fitdecoded.india.qa

import com.fitdecoded.india.billing.ProPlans
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.db.Recipe
import com.fitdecoded.india.data.db.RecipeIngredient
import com.fitdecoded.india.data.repo.fitsDiet
import com.fitdecoded.india.domain.AdaptiveCoach
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.HealthScreening
import com.fitdecoded.india.domain.MealPlanner
import com.fitdecoded.india.domain.MealTextParser
import com.fitdecoded.india.domain.MealType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** FIT-56 and FIT-58 on the simulated phone: the real app, its database and its food list. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FoodTest {
    private val r get() = Phone.repo
    private val t get() = Phone.today
    private suspend fun kcal(d: Long = t) = r.mealDao.dailyTotals(d, d).firstOrNull()?.kcal ?: 0.0
    private suspend fun food(name: String) = r.foodDao.byName(name)!!
    private suspend fun log(f: FoodItem, g: Double, type: String = "BREAKFAST", day: Long = t) = r.addToMeal(day, type, "", listOf(r.itemFor(f, g, "$g g")))

    @Before fun setUp() = Phone.setUp()

    @Test fun logChangeDeleteAndUndo() = runBlocking {
        val f = food("Poha (cooked, with vegetables)")
        val id = log(f, 100.0); assertEquals(f.kcalPer100, kcal(), 0.1)
        val i = r.mealDao.items(id).single()
        r.updateMealItem(r.itemFor(f, 250.0, "250 g", id).copy(id = i.id)); assertEquals(2.5 * f.kcalPer100, kcal(), 0.1)
        Phone.refused("0 g") { r.updateMealItem(i.copy(grams = 0.0)) }
        Phone.refused("5,001 g") { log(f, 5001.0) }
        val last = r.mealDao.items(id).single(); val meal = r.mealDao.meal(id)!!
        r.deleteMealItem(last); assertEquals(0.0, kcal(), 0.1); assertNull("empty meal is removed", r.mealDao.meal(id))
        // Undo adds the same item to the same meal again.
        r.addToMeal(meal.epochDay, meal.mealType, meal.customName, listOf(last)); assertEquals(2.5 * f.kcalPer100, kcal(), 0.1)
    }

    @Test fun pastDayCopyAndCombo() = runBlocking {
        val f = food("Poha (cooked, with vegetables)"); val banana = food("Banana")
        log(f, 100.0, "LUNCH", t - 1); assertEquals(0.0, kcal(), 0.1)
        log(banana, 100.0, "LUNCH"); assertEquals(f.kcalPer100, kcal(t - 1), 0.1)
        r.copyMeal(t - 1, t, "LUNCH", "")
        assertEquals("copy adds and removes nothing", f.kcalPer100 + banana.kcalPer100, kcal(), 0.1)
        val lunch = r.mealDao.find(t, "LUNCH", "")!!
        val combo = r.saveMealCombo("My lunch", "LUNCH", r.mealDao.items(lunch.id))
        r.logSavedMeal(combo, t, "DINNER")
        assertEquals(2, r.mealDao.items(r.mealDao.find(t, "DINNER", "")!!.id).size)
        assertEquals(2 * (f.kcalPer100 + banana.kcalPer100), kcal(), 0.1)
    }

    @Test fun spokenMeals() = runBlocking {
        val foods = r.foodDao.allFoods()
        for (said in listOf("2 roti and 1 katori dal", "do roti and ek katori dal", "2 रोटी और 1 कटोरी दाल", "दो रोटी और एक कटोरी दाल", "૨ રોટલી અને ૧ વાટકી દાળ")) {
            val got = MealTextParser.parse(said, foods)
            assertTrue("$said: not understood ${got.unmatched}", got.unmatched.isEmpty())
            assertEquals("$said -> ${got.matched.map { it.food.name }}", 2, got.matched.size)
            assertTrue("$said: ${got.matched[0].food.name}", got.matched[0].food.name.contains("roti", true))
            assertTrue("$said: ${got.matched[1].food.name}", got.matched[1].food.name.contains("dal", true))
            assertTrue("$said: two rotis are ${got.matched[0].grams} g", got.matched[0].grams in 50.0..120.0)
            assertTrue("$said: one katori is ${got.matched[1].grams} g", got.matched[1].grams in 100.0..220.0)
        }
        assertEquals(listOf("zzqx"), MealTextParser.parse("zzqx", foods).unmatched)
    }

    @Test fun ownFoodsOnTheFreePlan() = runBlocking {
        repeat(ProPlans.FREE_CUSTOM_FOODS) { n -> r.saveFood(own("Own $n")) }
        assertEquals("the 11th save opens the Pro page", ProPlans.FREE_CUSTOM_FOODS, r.foodDao.customFoodCount())
        val first = food("Own 0"); r.saveFood(first.copy(kcalPer100 = 222.0)); assertEquals(222.0, food("Own 0").kcalPer100, 0.1)
        log(first, 100.0); assertTrue(kcal() > 0)
    }

    private fun own(n: String) = FoodItem(name = n, categoryId = null, kcalPer100 = 100.0, proteinPer100 = 5.0, carbsPer100 = 10.0, fatPer100 = 2.0, fibrePer100 = 1.0, source = "User", isCustom = true)

    @Test fun recipeServingsAndDeletingTheRecipe() = runBlocking {
        val f = food("Poha (cooked, with vegetables)")
        val id = r.saveRecipe(Recipe(name = "My poha", servings = 2.0), listOf(RecipeIngredient(recipeId = 0, foodId = f.id, name = f.name, grams = 400.0, kcalPer100 = f.kcalPer100, proteinPer100 = f.proteinPer100, carbsPer100 = f.carbsPer100, fatPer100 = f.fatPer100, fibrePer100 = f.fibrePer100)))
        val recipe = r.recipeDao.get(id)!!
        r.logRecipe(recipe, 2.0, t - 1, "LUNCH"); assertEquals(4 * f.kcalPer100, kcal(t - 1), 0.5)
        r.logRecipe(recipe, 0.5, t, "LUNCH"); assertEquals(f.kcalPer100, kcal(), 0.5)
        r.recipeDao.delete(recipe); assertNull(r.recipeDao.get(id))
        assertEquals("the logged meal stays", f.kcalPer100, kcal(), 0.5)
        assertEquals("My poha", r.mealDao.items(r.mealDao.find(t, "LUNCH", "")!!.id).single().name.substringBefore(" ("))
    }

    @Test fun logAPlannedMeal() = runBlocking {
        val foods = r.foodDao.allFoods().associateBy { it.name.lowercase() }
        val day = listOf(MealPlanner.SavedMeal(MealType.LUNCH.name, listOf(MealPlanner.SavedItem("Dal tadka (homemade)", 180.0), MealPlanner.SavedItem("Rice, white (cooked)", 150.0))))
        val plan = MealPlanner.SavedPlan(t - 8, days = List(7) { day })
        assertEquals("day 9 of a 7-day plan is its second day", 1, plan.dayIndex(t))
        assertEquals(0, plan.dayIndex(t - 8)); assertEquals(6, plan.dayIndex(t - 2))
        val meal = MealPlanner.resolve(plan.days[1], foods) { true }.meals.single()
        r.addToMeal(t, meal.type.name, "", meal.items.map { r.itemFor(it.food, it.grams, "${it.grams} g") })
        val logged = r.mealDao.items(r.mealDao.find(t, "LUNCH", "")!!.id)
        assertEquals(listOf(180.0, 150.0), logged.map { it.grams }); assertEquals(meal.kcal, kcal(), 0.5)
    }

    @Test fun dietsAllergyAndBloodSugar() = runBlocking {
        val all = r.foodDao.allFoods(); val p = r.profileDao.get()!!
        fun left(diet: String) = all.filter { it.fitsDiet(p.copy(dietType = diet)) }
        assertTrue(left("VEGETARIAN").none { it.containsEgg || !it.isVegetarian || "chicken" in it.name.lowercase() || "fish" in it.name.lowercase().split(' ') })
        assertTrue(left("VEGAN").all { it.isVegan }); assertTrue(left("EGGETARIAN").any { it.containsEgg })
        assertTrue(left("EGGETARIAN").none { "mutton" in it.name.lowercase() || "prawn" in it.name.lowercase() })
        assertEquals(all.size, left("NON_VEGETARIAN").size)
        // Dairy allergy: nothing vegetarian with milk in it is offered anywhere.
        val noDairy = left("VEGETARIAN").filter { MealPlanner.fitsPreferences(it, allergies = "Dairy") }
        assertEquals(emptyList<String>(), noDairy.filter { !it.isVegan }.map { it.name })
        assertTrue("enough food for a plan: ${noDairy.size}", noDairy.size > 300)
        // High blood sugar.
        val h = HealthScreening.screen(HealthScreening.Input(age = 30, conditions = "type 2 diabetes"))
        assertEquals("Rice, brown (cooked)", h.foodSwaps["Rice, white (cooked)"])
        for (sweet in listOf("Gulab jamun", "Jalebi", "Kaju katli", "Besan ladoo", "Rasgulla", "Rasmalai", "Kesar peda", "Ice cream (vanilla)", "Mysore pak", "Cola / soft drink")) assertFalse(sweet, h.foodNameOk(sweet))
        for (ok in listOf("Dal tadka (homemade)", "Bajra roti / rotla", "Banana", "Oats (dry)", "Masala chaas")) assertTrue(ok, h.foodNameOk(ok))
        assertTrue(h.mealNotes.any { "brown rice" in it })
    }

    @Test fun targetsAndCheckIn() = runBlocking {
        val x = r.profileDao.targets()!!
        Phone.refused("799 kcal") { r.saveCustomTargets(x.copy(calories = 799)) }
        Phone.refused("6,001 kcal") { r.saveCustomTargets(x.copy(calories = 6001)) }
        assertEquals("a refused target changes nothing", x.calories, r.profileDao.targets()!!.calories)
        val base = 2000
        assertEquals(2250, AdaptiveCoach.effectiveDailyCalories(base, true, true, 250, null, 0))
        assertEquals(1900, AdaptiveCoach.effectiveDailyCalories(base, false, true, 250, null, 0))
        assertEquals("Base 2,000 +250 training day", AdaptiveCoach.targetBreakdown(base, true, true, 250, null, 0))
        assertNull(AdaptiveCoach.targetBreakdown(base, true, false, 250, null, 0))
        val c = AdaptiveCoach.evaluate(Goal.FAT_LOSS, "female", 70.0, x, null, t, 0L)
        assertFalse(c.canCheckIn); assertEquals(0, c.deltaKcal); assertTrue("10 logged food days" in c.rationale && "2 weigh-ins" in c.rationale)
        assertNotNull(c.headline)
    }
}
