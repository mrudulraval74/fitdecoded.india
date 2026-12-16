package com.fitdecoded.india.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.ui.nav.R as Routes

/**
 * The photo that belongs to the feature on screen. [com.fitdecoded.india.ui.nav.AppNav] provides it
 * for each destination, and the hero components ([FDHeroBanner], [FDHeroCoverCard], [FDHeroHeader])
 * show it instead of the generic photo a screen passes in. So every feature gets its own picture
 * (a water bottle on Water, a barbell on Log workout) without each screen having to know about it.
 * Null on the tab roots, which pick their photos themselves.
 */
val LocalFeatureHero = staticCompositionLocalOf<Int?> { null }

@Composable
fun FeatureHero(route: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalFeatureHero provides FeatureHeroes.forRoute(route), content = content)
}

object FeatureHeroes {
    /** Feature photo for a navigation route pattern (as declared in the nav graph), or null to keep the screen's own. */
    @DrawableRes
    fun forRoute(route: String): Int? = byRoute[route]

    private val byRoute: Map<String, Int> = buildMap {
        // Today & health
        put(Routes.FEATURES, AppR.drawable.hero_f_all_tools)
        put(Routes.ACTIVITY_LOG, AppR.drawable.hero_f_reminders)
        put(Routes.EDIT_PROFILE, AppR.drawable.hero_f_profile)
        put(Routes.GOALS, AppR.drawable.hero_f_goals)
        put(Routes.WATER, AppR.drawable.hero_f_water)
        put(Routes.SLEEP, AppR.drawable.hero_f_sleep)
        put(Routes.FASTING, AppR.drawable.hero_f_fasting)
        put(Routes.CYCLE, AppR.drawable.hero_f_cycle)
        put(Routes.BIOMARKERS, AppR.drawable.hero_f_vitals)
        put(Routes.MEDICAL_PROFILE, AppR.drawable.hero_f_medical_id)
        put(Routes.MEDICATIONS, AppR.drawable.hero_f_medical_id)
        put(Routes.MEDICATION, AppR.drawable.hero_f_medical_id)
        put(Routes.CARE, AppR.drawable.hero_f_medical_id)
        put(Routes.CARE_TOPIC, AppR.drawable.hero_f_medical_id)
        put(Routes.HEALTH, AppR.drawable.hero_f_health_insights)
        put(Routes.REPORTS, AppR.drawable.hero_f_health_insights)
        put(Routes.BREATHWORK, AppR.drawable.hero_f_recovery)
        put(Routes.RECOVERY, AppR.drawable.hero_f_recovery)
        put(Routes.SUPPLEMENTS, AppR.drawable.hero_f_supplements)
        put(Routes.SUPPLEMENT, AppR.drawable.hero_f_supplements)
        // Food
        put(Routes.FOOD_ADD, AppR.drawable.hero_f_add_food)
        put(Routes.FOOD_PHOTO, AppR.drawable.hero_f_snap_meal)
        put(Routes.BARCODE, AppR.drawable.hero_f_barcode)
        put(Routes.FOOD_EDIT, AppR.drawable.hero_f_custom_food)
        put(Routes.SAVED_MEALS, AppR.drawable.hero_f_meal_combos)
        put(Routes.RECIPE_LIBRARY, AppR.drawable.hero_f_recipes)
        put(Routes.LIBRARY_RECIPE, AppR.drawable.hero_f_recipes)
        put(Routes.RECIPES, AppR.drawable.hero_f_create_recipe)
        put(Routes.RECIPE_EDIT, AppR.drawable.hero_f_create_recipe)
        put(Routes.RECIPE_AI, AppR.drawable.hero_f_create_recipe)
        put(Routes.MEAL_PLAN, AppR.drawable.hero_f_food_diary)
        put(Routes.GROCERY, AppR.drawable.hero_f_grocery)
        put(Routes.NUTRITION_INSIGHTS, AppR.drawable.hero_f_nutrition_insights)
        put(Routes.TARGETS, AppR.drawable.hero_f_nutrition_insights)
        // Training
        put(Routes.PLANS, AppR.drawable.hero_f_workout_plans)
        put(Routes.PLAN, AppR.drawable.hero_f_workout_plans)
        put(Routes.PLAN_BUILDER, AppR.drawable.hero_f_ai_plan_builder)
        put(Routes.HYROX, AppR.drawable.hero_f_hyrox)
        put(Routes.EXERCISES, AppR.drawable.hero_f_exercise_library)
        put(Routes.EXERCISE, AppR.drawable.hero_f_exercise_details)
        put(Routes.EXERCISE_EDIT, AppR.drawable.hero_f_exercise_details)
        put(Routes.HISTORY, AppR.drawable.hero_f_workout_history)
        put(Routes.SESSION_DETAIL, AppR.drawable.hero_f_workout_history)
        put(Routes.RECORDS, AppR.drawable.hero_f_workout_history)
        put(Routes.COACH_WORKOUT, AppR.drawable.hero_f_active_workout)
        put(Routes.ACTIVITY, AppR.drawable.hero_f_challenges)
        // Coach, progress, app
        put(Routes.COACH_CHAT, AppR.drawable.hero_f_ai_coach)
        put(Routes.WEIGHT, AppR.drawable.hero_f_weight)
        put(Routes.WEIGHT_ADD, AppR.drawable.hero_f_weight)
        put(Routes.MEASUREMENTS, AppR.drawable.hero_f_measurements)
        put(Routes.PHOTOS, AppR.drawable.hero_f_progress_photos)
        put(Routes.COMPARE, AppR.drawable.hero_f_progress_photos)
        put(Routes.CHALLENGES, AppR.drawable.hero_f_challenges)
        put(Routes.REMINDERS, AppR.drawable.hero_f_reminders)
        put(Routes.SETTINGS, AppR.drawable.hero_f_settings)
        put(Routes.AI_SETTINGS, AppR.drawable.hero_f_settings)
        put(Routes.BACKUP, AppR.drawable.hero_f_settings)
        put(Routes.PRIVACY, AppR.drawable.hero_f_settings)
        put(Routes.ABOUT, AppR.drawable.hero_f_settings)
        put(Routes.ACCOUNT, AppR.drawable.hero_f_settings)
    }
}
