package com.fitdecoded.india.data.repo

import com.fitdecoded.india.AppContainer
import com.fitdecoded.india.ai.MealPlanAi
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.db.UserProfile
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.domain.HealthScreening
import com.fitdecoded.india.domain.MealPlanner

/** True if this food fits the user's diet (strict vegetarian never sees meat/fish/egg). */
fun FoodItem.fitsDiet(p: UserProfile?): Boolean = when (DietType.of(p?.dietType)) {
    DietType.VEGAN -> isVegan
    DietType.VEGETARIAN -> isVegetarian && !containsEgg
    DietType.EGGETARIAN -> isVegetarian || containsEgg
    else -> true
}

/**
 * Asks the AI for a 7-day meal plan sized to the user's current targets, from foods that fit their diet, allergies and
 * health. Nothing is saved here. Throws a message the user can read if there are no targets, AI is off, or it fails.
 */
suspend fun AppContainer.aiMealPlan(request: String = ""): MealPlanner.SavedPlan {
    val t = repo.profileDao.targets() ?: throw ValidationException("Set your calorie targets first")
    val p = repo.profileDao.get()
    val health = HealthScreening.load(repo)
    val allowed = MealPlanAi.candidates(repo.foodDao.allFoods(), { f ->
        f.fitsDiet(p) && MealPlanner.fitsPreferences(f, p?.allergies.orEmpty(), p?.intolerances.orEmpty(), p?.foodsToAvoid.orEmpty()) && health.foodOk(f)
    })
    return ai.generateMealPlan(request, DietType.of(p?.dietType), allowed, t.calories, if (health.noProteinBoost) null else t.proteinG, health.mealNotes)
}
