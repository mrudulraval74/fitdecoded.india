package com.fitdecoded.india.domain

/**
 * Daily streak, workout levels and challenge rewards. The streak earns no rewards itself (no badges, bonus XP or
 * free Pro days): it just counts the days in a row you logged something.
 *
 * Everything is worked out from what the user has already logged, so nothing extra is stored or
 * synced and the result is the same on every device:
 *  - **Daily streak**: days in a row with a meal or a workout logged. Every 7 active days earn a
 *    streak shield (hold up to 2); a shield covers one missed day so the streak survives it.
 *  - **XP and levels**: each finished workout gives XP (more for more working sets), each daily
 *    challenge gives its points, each fully completed 30/60/100-day challenge gives a big bonus.
 *    Levels need steadily more XP; every 5th level unlocks a new title.
 *
 * Pure Kotlin (unit tested).
 */
object Rewards {
    /** One finished workout: the day, and how many completed non-warm-up sets it had. */
    data class Workout(val epochDay: Long, val workingSets: Int)

    /** A 30/60/100-day (or custom) challenge: its name, length and how many days were fully done. */
    data class ChallengeResult(val id: Long, val name: String, val durationDays: Int, val completedDays: Int)

    data class StreakState(
        val current: Int,
        val best: Int,
        /** Shields ready to cover a missed day (0–[MAX_SHIELDS]). */
        val shields: Int,
        /** Days a shield covered, so the UI can mark them. */
        val shieldedDays: Set<Long>,
        /** Active days still needed for the next shield (0 when already holding the max). */
        val daysToNextShield: Int,
    )

    data class LevelTitle(val fromLevel: Int, val title: String)

    enum class Kind { LEVEL, CHALLENGE }

    /** A title reward (every 5th level) rather than a plain level-up. */
    fun isTitle(r: Reward) = r.kind == Kind.LEVEL && TITLES.any { "level_${it.fromLevel}" == r.id }

    /** One reward the user has earned. [id] is stable, so the app can tell which ones are new. */
    data class Reward(val id: String, val kind: Kind, val title: String, val detail: String)

    data class Summary(
        val streak: StreakState,
        val xp: Int,
        val level: Int,
        val title: String,
        /** XP gained inside the current level, and the XP that level needs in total. */
        val xpIntoLevel: Int,
        val xpForNextLevel: Int,
        val nextTitle: LevelTitle?,
        val workouts: Int,
        val rewards: List<Reward>,
    ) {
        val levelProgress: Float get() = if (xpForNextLevel <= 0) 1f else (xpIntoLevel.toFloat() / xpForNextLevel).coerceIn(0f, 1f)
    }

    const val MAX_SHIELDS = 2
    const val DAYS_PER_SHIELD = 7

    const val XP_PER_WORKOUT = 50
    const val XP_PER_SET = 2
    const val MAX_SETS_COUNTED = 30
    const val XP_PER_CHALLENGE_DAY = 10

    val TITLES = listOf(
        LevelTitle(1, "Rookie"),
        LevelTitle(5, "Regular"),
        LevelTitle(10, "Committed"),
        LevelTitle(15, "Athlete"),
        LevelTitle(20, "Elite"),
        LevelTitle(25, "Beast"),
        LevelTitle(30, "Legend"),
        LevelTitle(40, "Icon"),
    )

    /** Total XP needed to reach [level]: 0, 150, 450, 900, 1500 … (each level needs 150 more than the last). */
    fun xpToReach(level: Int): Int = if (level <= 1) 0 else 75 * level * (level - 1)

    fun levelFor(xp: Int): Int {
        var l = 1
        while (xpToReach(l + 1) <= xp) l++
        return l
    }

    fun titleFor(level: Int): String = TITLES.last { level >= it.fromLevel }.title

    fun workoutXp(w: Workout): Int = XP_PER_WORKOUT + XP_PER_SET * w.workingSets.coerceIn(0, MAX_SETS_COUNTED)

    fun challengeXp(c: ChallengeResult): Int = c.durationDays * XP_PER_CHALLENGE_DAY

    fun challengeFinished(c: ChallengeResult): Boolean = c.durationDays > 0 && c.completedDays >= c.durationDays

    /**
     * The daily streak with shields. Walks every day from the first active one to [today]: an active
     * day adds to the streak (and every [DAYS_PER_SHIELD] of them earn a shield), a missed day uses a
     * shield if there is one and otherwise ends the streak. Today not logged yet never breaks it.
     */
    fun streak(activeDays: Set<Long>, today: Long): StreakState {
        val days = activeDays.filter { it <= today }
        if (days.isEmpty()) return StreakState(0, 0, 0, emptySet(), DAYS_PER_SHIELD)
        var cur = 0; var best = 0; var shields = 0; var toShield = DAYS_PER_SHIELD
        var runShielded = mutableSetOf<Long>()
        for (d in days.min()..today) {
            when {
                d in activeDays -> {
                    cur++; best = maxOf(best, cur)
                    if (shields < MAX_SHIELDS && --toShield == 0) { shields++; toShield = DAYS_PER_SHIELD }
                }
                d == today -> Unit
                cur > 0 && shields > 0 -> { shields--; runShielded.add(d) }
                else -> {
                    cur = 0; toShield = DAYS_PER_SHIELD
                    runShielded = mutableSetOf()
                }
            }
        }
        // Shields used by a streak that later broke don't matter any more; only show the live run's.
        return StreakState(cur, best, shields, if (cur > 0) runShielded else emptySet(), if (shields >= MAX_SHIELDS) 0 else toShield)
    }

    /**
     * Everything earned so far. [dailyChallengeXp] is the sum of the daily challenge points
     * (see [DailyChallenge.points]).
     */
    fun summarize(
        activeDays: Set<Long>,
        workouts: List<Workout>,
        dailyChallengeXp: Int,
        challenges: List<ChallengeResult>,
        today: Long,
    ): Summary {
        val s = streak(activeDays, today)
        val rewards = mutableListOf<Reward>()
        val finished = challenges.filter { challengeFinished(it) }
        finished.forEach {
            rewards += Reward("challenge_${it.id}", Kind.CHALLENGE, "Challenge complete · ${it.name}", "${it.durationDays} of ${it.durationDays} days · +${challengeXp(it)} XP")
        }
        val xp = workouts.sumOf { workoutXp(it) } + dailyChallengeXp.coerceAtLeast(0) + finished.sumOf { challengeXp(it) }
        val level = levelFor(xp)
        for (l in 2..level) {
            val t = TITLES.firstOrNull { it.fromLevel == l }
            rewards += if (t != null) Reward("level_$l", Kind.LEVEL, "Level $l · ${t.title}", "New title unlocked: ${t.title}")
            else Reward("level_$l", Kind.LEVEL, "Level $l", "Level up from your workouts and challenges")
        }
        val start = xpToReach(level)
        return Summary(
            streak = s,
            xp = xp,
            level = level,
            title = titleFor(level),
            xpIntoLevel = xp - start,
            xpForNextLevel = xpToReach(level + 1) - start,
            nextTitle = TITLES.firstOrNull { it.fromLevel > level },
            workouts = workouts.size,
            rewards = rewards,
        )
    }
}
