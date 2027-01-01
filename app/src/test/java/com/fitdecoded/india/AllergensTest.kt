package com.fitdecoded.india

import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.seed.FoodSeed
import com.fitdecoded.india.data.seed.FoodSeedAdded
import com.fitdecoded.india.data.seed.FoodSeedExtra
import com.fitdecoded.india.data.seed.FoodSeedMeals
import com.fitdecoded.india.data.seed.FoodSeedMore
import com.fitdecoded.india.data.seed.FoodSeedRegional
import com.fitdecoded.india.domain.Allergens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** FIT-58 case 5: a person with an allergy is never offered a dish that normally contains it. */
class AllergensTest {
    private val foods = (FoodSeed.foods + FoodSeedAdded.foods + FoodSeedExtra.foods + FoodSeedMeals.foods + FoodSeedRegional.foods + FoodSeedMore.foods).distinctBy { it.name.lowercase() }.map {
        FoodItem(name = it.name, categoryId = null, kcalPer100 = it.kcal, proteinPer100 = 0.0, carbsPer100 = 0.0, fatPer100 = 0.0, fibrePer100 = 0.0,
            isVegetarian = it.veg, isVegan = it.vegan, containsEgg = it.egg, source = it.source)
    }
    private fun food(n: String) = FoodItem(name = n, categoryId = null, kcalPer100 = 1.0, proteinPer100 = 0.0, carbsPer100 = 0.0, fatPer100 = 0.0, fibrePer100 = 0.0, source = "User", isCustom = true)
    private fun blocked(typed: String, vararg names: String) { val ok = Allergens.filterFor(typed); assertEquals(typed, emptyList<String>(), names.filter { ok(food(it)) }) }
    private fun allowed(typed: String, vararg names: String) { val ok = Allergens.filterFor(typed); assertEquals(typed, emptyList<String>(), names.filterNot { ok(food(it)) }) }

    @Test fun dishesThatHideTheAllergen() {
        blocked("dairy", "Gulab jamun", "Rasmalai", "Kheer / payasam", "Boondi raita", "Shrikhand", "Ice cream (vanilla)", "Dal makhani", "Butter chicken", "Khoya / mawa", "Greek yogurt (plain)", "Milkshake", "Cappuccino")
        blocked("gluten", "Chapati", "Phulka (no oil)", "Samosa", "Pasta, red sauce", "Hakka noodles (veg)", "Pav / bun", "Biscuits (glucose)", "Sooji halwa / sheera", "Chicken momos (steamed)", "Veg burger", "Kerala parotta")
        blocked("peanuts", "Shing chutney", "Sabudana khichdi (farali)", "Peanut chikki", "Masala peanuts")
        blocked("nuts", "Kaju katli", "Badam milk", "Shahi paneer", "Pistachios")
        blocked("soy", "Tofu (firm)", "Soya chunk curry", "Veg manchurian (gravy)")
        blocked("egg", "Omelette (2 eggs, with oil)", "Anda ghotala", "Mayonnaise (regular)", "French toast (2 slices)")
        blocked("fish", "Hilsa / ilish (cooked)", "Tuna sandwich", "Bengali macher jhol")
        blocked("shellfish", "Prawn biryani", "Crab masala", "Chingri malai curry")
        blocked("sesame", "Til ladoo / til chikki", "Hummus")
    }

    @Test fun safeFoodsStay() {
        allowed("dairy", "Banana", "Coconut milk", "Peanut butter", "Soy milk (unsweetened)", "Dal / lentils (boiled, plain)", "Rice, white (cooked)", "Almond milk (unsweetened)")
        allowed("gluten", "Rice, white (cooked)", "Jowar roti / bhakri", "Makki di roti", "Dal tadka", "Kolhapuri chicken", "Idli", "Poha (cooked, with vegetables)", "Rice noodles (cooked)")
        allowed("nuts", "Coconut chutney", "Makhana / fox nuts (roasted)", "Banana")
        allowed("egg", "Eggless cake", "Mayonnaise (eggless)", "Eggplant curry", "Sitaphal / custard apple")
    }

    @Test fun peopleWriteItInManyWays() {
        for (t in listOf("milk", "Milk products", "lactose intolerant", "DAIRY", "allergic to milk", "eggs and dairy", "nuts; dairy", "no dairy")) blocked(t, "Paneer tikka", "Kheer")
        blocked("gluten free", "Naan"); blocked("wheat/soy", "Puri", "Tofu")
        for (t in listOf("", "none", "None", "NA", "N/A", "nil", "no", "-")) allowed(t, "Banana", "Paneer", "Naan (plain)", "None-such")
        blocked("brinjal, mushrooms", "Bharela ringan (stuffed brinjal)", "Mushroom soup"); allowed("brinjal", "Banana")
        allowed("coconut milk", "Paneer"); blocked("coconut milk", "Thai curry with coconut milk")
    }

    /** The built-in list has checked diet marks: a vegetarian dish without egg that isn't vegan has milk in it. */
    @Test fun everyBuiltInDishIsChecked() {
        val ok = Allergens.filterFor("dairy")
        val wrong = foods.filter { it.isVegetarian && !it.containsEgg && !it.isVegan && ok(it) }.map { it.name }
        assertEquals(emptyList<String>(), wrong)
        val left = foods.count(ok)
        assertTrue("plenty of food is left: $left of ${foods.size}", left > foods.size / 3)
        assertTrue(foods.count(Allergens.filterFor("gluten")) > foods.size / 3)
    }
}
