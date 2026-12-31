package com.fitdecoded.india

import com.fitdecoded.india.ui.nav.R

/**
 * Features that are built but held back for a later phase: HYROX, cycle tracker, transformation program, challenges,
 * yoga, breathing, fasting and the recovery score.
 *
 * They are hidden, not removed: their screens, database tables and saved data stay, so setting [LATER_PHASE] to true
 * brings every one of them back. Anything already running when they were hidden (a fast, a HYROX race, a program) can
 * still be opened and finished from Today; nothing new can be started.
 */
object LaunchFeatures {
    /** The one switch: true shows the later-phase features everywhere again. Update the Pro page and Play listing too. */
    const val LATER_PHASE = false

    /** Whether the later-phase features show. A function, so the code behind it isn't reported as unreachable. */
    fun later(): Boolean = LATER_PHASE

    /** Tool ids (see `buildTools`) left out of All tools, search, shortcuts and recents. */
    val laterTools: Set<String> = setOf("transformation", "yoga", "hyrox", "recovery", "fasting", "breathwork", "cycle", "challenges")

    private val laterRoutes: Set<String> =
        listOf(R.TRANSFORMATION, R.YOGA, R.HYROX, R.RECOVERY, R.FASTING, R.BREATHWORK, R.CYCLE, R.CHALLENGES, R.CHALLENGE_PLANS)
            .map { it.substringBefore('?') }.toSet()

    /** Whether [route] (a pattern or a filled-in link) is a page of a feature that is hidden for now. */
    fun hides(route: String?): Boolean = !later() && route?.substringBefore('?') in laterRoutes

    fun hidesTool(id: String): Boolean = !later() && id in laterTools
}
