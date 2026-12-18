package com.fitdecoded.india.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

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
}
