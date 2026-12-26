package com.fitdecoded.india.backup

import com.fitdecoded.india.R
import com.fitdecoded.india.util.Dates

/**
 * What one social card says. It holds only finished text and numbers: [ShareCardRenderer] decides how it looks,
 * and the share page (ui/components/Share.kt) lets the user pick a look, a size, a photo and what is shown.
 */
data class ShareCard(
    val kind: Kind,
    /** Name on the chip when several cards can be shared from one page ("My day", "My week"). */
    val tab: String,
    /** The headline: the big word behind the athlete, the name of the dish, or a line under the number. */
    val title: String,
    /** The one number people should see first, and its unit. */
    val big: String,
    val unit: String = "",
    /** One short line that explains [big]. */
    val label: String,
    val date: String = Dates.fmtShort(Dates.today()),
    val stats: List<Stat> = emptyList(),
    /** A small highlight, for example "+20 kg since July". */
    val pill: String? = null,
    /** Picture for [Kind.STATS] cards. */
    val picture: Int = R.drawable.hero_home_today,
    /** The user's own photo of the dish, for [Kind.MEAL]. */
    val dishPhotoPath: String? = null,
    /** Seven bars for [Kind.WEEK]: a day letter and a height from 0 to 1. */
    val week: List<Pair<String, Float>> = emptyList(),
    /** Before and after, for [Kind.COMPARE]: a photo path and its date. */
    val before: Pair<String, String>? = null,
    val after: Pair<String, String>? = null,
    val quotes: ShareQuotes.Theme = ShareQuotes.Theme.TRAIN,
    /** First line of the text that travels with the picture. */
    val caption: String,
    val filePrefix: String = "fitdecoded",
    /** Weight, measurements and body photos stay off the card until the user turns this version on. */
    val private: PrivateVersion? = null,
) {
    enum class Kind { WORKOUT, RECORD, MEAL, STREAK, WEEK, STATS, COMPARE }

    data class Stat(val value: String, val label: String)

    /** [switchLabel] is the switch on the share page ("Show my weight"); [card] replaces the card while it is on. */
    data class PrivateVersion(val switchLabel: String, val card: ShareCard)

    /** The number with its unit, as people say it: "5,420 kg", "112 g", "7h 40m". */
    val bigWithUnit: String get() = if (unit.isEmpty()) big else "$big $unit"

    /** What TalkBack reads for the preview. */
    fun spoken(hidden: Set<String>, quote: String?): String = buildList {
        if (title != label) add(title)
        add("$bigWithUnit $label")
        pill?.let(::add)
        stats.filter { it.label !in hidden }.forEach { add("${it.label}: ${it.value}") }
        quote?.let(::add)
    }.joinToString(". ")
}

/** The three looks of every card. */
enum class ShareLook(val label: String) { DARK("Dark"), GREEN("Green"), LIGHT("Light") }

/**
 * Where the card is posted. [top] and [bottom] are the parts Instagram and WhatsApp cover with their own buttons
 * (14% and 20% of a story); nothing important is drawn there.
 */
enum class ShareSize(val label: String, val w: Int, val h: Int, val top: Int, val bottom: Int) {
    STORY("Story", 1080, 1920, 270, 384),
    POST("Post", 1080, 1350, 76, 76),
    SQUARE("Square", 1080, 1080, 64, 64),
    STICKER("Sticker", 1080, 760, 0, 0),
}

/** FitDecoded's public accounts, as shown on the cards and in the text that goes with them. */
object ShareLinks {
    const val HANDLE = "@fitdecoded.india"
    const val PLAY_LINE = "FitDecoded India on Google Play"
    const val INSTAGRAM = "https://www.instagram.com/fitdecoded.india"
    const val FACEBOOK = "https://www.facebook.com/share/1EDjhZAdyp/"
    const val PLAY_STORE = "https://play.google.com/store/apps/details?id=com.fitdecoded.india"

    /** The text that travels with the image: the line itself, where to get the app and follow us, and hashtags. */
    fun caption(line: String): String =
        "$line\n\nTracked with FitDecoded India: Indian food, workouts and health.\n" +
            "Get the app: $PLAY_STORE\nInstagram: $INSTAGRAM\nFacebook: $FACEBOOK\n\n" +
            "#FitDecoded #FitIndia #IndianFitness #FitnessJourney"
}

/** Short lines from the app's own quote list ([com.fitdecoded.india.ui.components.GymQuotes]) that suit each kind of card. */
object ShareQuotes {
    enum class Theme { TRAIN, RECORD, FOOD, HABIT, REST }

    /** Longer quotes would have to be printed too small to read on a phone. */
    const val MAX_LENGTH = 70

    val ALL: Map<Theme, List<String>> = mapOf(
        Theme.TRAIN to listOf(
            "Sore today, stronger tomorrow.",
            "One more rep is where the change lives.",
            "You don't find time to train. You make it.",
            "Small plates add up to big lifts.",
            "Strong is built one boring session at a time.",
            "Tired is a feeling. Done is a decision.",
            "It never gets easier. You get stronger.",
            "Today's effort is tomorrow's strength.",
        ),
        Theme.RECORD to listOf(
            "Every PR started as a maybe.",
            "Today's warm-up is last year's max.",
            "Grind in silence, let the PRs make the noise.",
            "Plates don't lie and neither do logbooks.",
            "Strong people aren't born. They're built, set by set.",
            "Be stronger than your strongest excuse.",
        ),
        Theme.FOOD to listOf(
            "Protein in, excuses out.",
            "Health is wealth. Invest daily.",
            "Your body is a reflection of your habits.",
            "Fuel the machine. Train the machine. Rest the machine.",
            "Sets, reps, sleep, food. Simple, not easy.",
        ),
        Theme.HABIT to listOf(
            "Motivation starts it. Habit finishes it.",
            "Don't count the days. Make the days count.",
            "Keep the promise you made to yourself.",
            "The habit is the reward.",
            "Keep showing up. That's the secret.",
            "Progress, not perfection.",
            "A little progress each day adds up to big results.",
        ),
        Theme.REST to listOf(
            "Rest is part of the program, not a break from it.",
            "Recovery is where muscles are made.",
            "Lift heavy, sleep well, repeat.",
            "Train your body, calm your mind.",
        ),
    )

    /** The quote for [theme] at [index], going round when the list ends. */
    fun at(theme: Theme, index: Int): String = ALL.getValue(theme).let { it[Math.floorMod(index, it.size)] }
}
