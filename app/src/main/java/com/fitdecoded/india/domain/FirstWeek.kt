package com.fitdecoded.india.domain

/**
 * The "First week" card on Today (FIT-184): seven small steps for someone who has just finished setup.
 *
 * Steps tick themselves from the user's own data ([Facts]), never by asking. One new step is highlighted each day
 * (the first one not done yet); once it is done the card says so until tomorrow, but every step can be done at any
 * time from the open list. The card ends after the last step or 14 days after setup, with a short "well done".
 * Pure Kotlin so the rules are unit tested.
 */
object FirstWeek {
    /** How long the card lives: days 1..[DAYS] after setup. */
    const val DAYS = 14

    enum class Step(val key: String, val title: String, val sub: String) {
        MEAL("meal", "Log your first meal", "Search a food you ate today"),
        WATER("water", "Log a glass of water", "One tap on the water page"),
        WORKOUT("workout", "Finish your first workout", "Any workout, even 10 minutes"),
        WEIGHT("weight", "Add today's weight", "Weigh in the morning for the truest trend"),
        REMINDER("reminder", "Turn on a reminder", "Water, meals or workout, at your time"),
        PROGRESS("progress", "See your progress page", "Your weight trend and records live here"),
        BACKUP("backup", "Back up your data", "So nothing is lost with a new phone"),
        ;

        companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } }
    }

    /** What the app already knows about the user, read from the database and settings. */
    data class Facts(
        val mealLogged: Boolean = false,
        val waterLogged: Boolean = false,
        val workoutDone: Boolean = false,
        val weightAdded: Boolean = false,
        val reminderOn: Boolean = false,
        val progressSeen: Boolean = false,
        val backedUp: Boolean = false,
        /** The health check says to see a doctor first (or no training today): the workout step is left out. */
        val healthLimit: Boolean = false,
    ) {
        fun isDone(s: Step) = when (s) {
            Step.MEAL -> mealLogged
            Step.WATER -> waterLogged
            Step.WORKOUT -> workoutDone
            Step.WEIGHT -> weightAdded
            Step.REMINDER -> reminderOn
            Step.PROGRESS -> progressSeen
            Step.BACKUP -> backedUp
        }
    }

    /** The steps that apply to this person, in order. */
    fun steps(f: Facts): List<Step> = Step.entries.filter { !(it == Step.WORKOUT && f.healthLimit) }

    /** Day number since setup, 1 on the day setup was finished. */
    fun dayNumber(startDay: Long, today: Long): Int = (today - startDay + 1).toInt()

    fun expired(startDay: Long, today: Long): Boolean = dayNumber(startDay, today) > DAYS

    /**
     * Today's highlighted step. [savedDay]/[savedKey] are what was highlighted last time; on a new day (or when the saved
     * step no longer applies) the first step not done yet is chosen. Returns the step (null when all are done) and whether
     * it should be saved as today's pick.
     */
    fun highlight(f: Facts, today: Long, savedDay: Long, savedKey: String?): Pair<Step?, Boolean> {
        val list = steps(f)
        val saved = Step.of(savedKey)?.takeIf { it in list }
        if (savedDay == today && saved != null) return saved to false
        val next = list.firstOrNull { !f.isDone(it) } ?: return null to false
        return next to true
    }

    data class View(
        val steps: List<Step>,
        val done: Set<Step>,
        /** Step highlighted today; null when everything is done. */
        val today: Step?,
        /** Today's step is already done: "Today's step done, see you tomorrow". */
        val todayDone: Boolean,
        val allDone: Boolean,
        val dayNumber: Int,
    ) {
        val doneCount get() = done.size
        val total get() = steps.size
        /** For TalkBack and the header: "3 of 7 done". */
        val countLabel get() = "$doneCount of $total done"
    }

    fun view(f: Facts, startDay: Long, today: Long, highlighted: Step?): View {
        val list = steps(f)
        val done = list.filter { f.isDone(it) }.toSet()
        return View(
            steps = list, done = done, today = highlighted,
            todayDone = highlighted != null && highlighted in done,
            allDone = done.size == list.size,
            dayNumber = dayNumber(startDay, today).coerceIn(1, DAYS),
        )
    }

    enum class Show { NONE, CARD, END }

    /**
     * Whether the card shows at all.
     * - [startDay] 0: this person finished setup before the feature (an existing user) or restored a backup: never.
     * - [finished]: the end was already shown and closed: never again.
     * - all done or past day 14: the end state shows on [endDay] (the day it was first shown) and goes after that.
     * - [hidden]: hidden by the user (can be brought back from Help); the tour has to be over first.
     */
    fun show(startDay: Long, today: Long, allDone: Boolean, hidden: Boolean, finished: Boolean, endDay: Long, tourSeen: Boolean): Show = when {
        startDay <= 0L || finished || !tourSeen || hidden -> Show.NONE
        allDone || expired(startDay, today) -> if (endDay == 0L || endDay == today) Show.END else Show.NONE
        else -> Show.CARD
    }
}
