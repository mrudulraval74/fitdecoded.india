package com.fitdecoded.india.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.fitdecoded.india.R
import com.fitdecoded.india.ui.theme.FD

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
    /**
     * Feature photo for a navigation route, or null to keep the screen's own photo.
     * Always null: every screen shows its original photo (the per-feature photos were removed at the owner's request).
     */
    @Suppress("UNUSED_PARAMETER")
    @DrawableRes
    fun forRoute(route: String): Int? = null

    /** The version of a hero photo for the theme on screen: each dark photo has a light twin. Share cards always use the dark one. */
    @DrawableRes
    fun themed(@DrawableRes photo: Int): Int = if (FD.isDark) photo else when (photo) {
        R.drawable.hero_auth_welcome -> R.drawable.hero_light_auth_welcome
        R.drawable.hero_coach_ai -> R.drawable.hero_light_coach_ai
        R.drawable.hero_fasting_habits -> R.drawable.hero_light_fasting_habits
        R.drawable.hero_fuel_nutrition -> R.drawable.hero_light_fuel_nutrition
        R.drawable.hero_health_wellness -> R.drawable.hero_light_health_wellness
        R.drawable.hero_home_today -> R.drawable.hero_light_home_today
        R.drawable.hero_onboarding_setup -> R.drawable.hero_light_onboarding_setup
        R.drawable.hero_profile_identity -> R.drawable.hero_light_profile_identity
        R.drawable.hero_progress_transform -> R.drawable.hero_light_progress_transform
        R.drawable.hero_train_workout -> R.drawable.hero_light_train_workout
        else -> photo
    }
}
