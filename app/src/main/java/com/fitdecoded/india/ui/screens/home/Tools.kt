package com.fitdecoded.india.ui.screens.home

import com.fitdecoded.india.ui.components.rememberToday
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.util.Dates

/**
 * The six groups every tool belongs to. They match the bottom tabs (Food = Fuel, Training = Train,
 * Body and Health = You) so a tool is always found where people expect it.
 */
enum class ToolGroup(val label: String, val icon: ImageVector) {
    FOOD("Food", Icons.Default.Restaurant),
    TRAINING("Training", Icons.Default.FitnessCenter),
    BODY("Body & progress", Icons.Default.MonitorWeight),
    HEALTH("Health", Icons.Default.Favorite),
    COACH("Coach & habits", Icons.Default.AutoAwesome),
    APP("Account & app", Icons.Default.Settings);

    companion object {
        fun of(name: String?): ToolGroup? = entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}

/** One screen people can open. [id] is stable and stored in settings for shortcuts and recents. */
data class Tool(
    val id: String,
    val group: ToolGroup,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val route: String,
    val keywords: String = "",
    /** Found by search only, see [searchOnlyTargets]: not listed in All tools, can't be pinned. */
    val searchOnly: Boolean = false,
)

/** What new users see on Today until they pick their own shortcuts. */
val DEFAULT_PINNED_TOOLS = listOf("weight", "supplements", "water", "reports")

/**
 * Today's shortcuts before the user pins their own: the tools that matter most for their goal come
 * first (a fat-loss user sees steps and reports, a muscle-gain user sees records and supplements).
 * Every other tool stays in All tools; this only changes the order on Today.
 */
fun defaultPinnedFor(goal: String?): List<String> = when (com.fitdecoded.india.domain.Goal.of(goal)) {
    com.fitdecoded.india.domain.Goal.FAT_LOSS -> listOf("weight", "activity", if (com.fitdecoded.india.LaunchFeatures.later()) "fasting" else "water", "reports")
    com.fitdecoded.india.domain.Goal.MUSCLE_GAIN, com.fitdecoded.india.domain.Goal.WEIGHT_GAIN -> listOf("records", "supplements", "weight", "measurements")
    com.fitdecoded.india.domain.Goal.STRENGTH -> listOf("records", "plans", if (com.fitdecoded.india.LaunchFeatures.later()) "recovery" else "weight", "supplements")
    com.fitdecoded.india.domain.Goal.RECOMPOSITION -> listOf("measurements", "weight", "records", "supplements")
    com.fitdecoded.india.domain.Goal.GENERAL_FITNESS, com.fitdecoded.india.domain.Goal.MAINTENANCE -> listOf("water", "sleep", "activity", "weight")
}

/** Most shortcuts shown on Today: two rows of five. */
const val MAX_PINNED_TOOLS = 10

/**
 * The tool whose page a navigation route pattern (as declared in the nav graph, e.g.
 * "food/add?meal={meal}&day={day}") shows, or null for tab roots and detail pages.
 */
fun toolIdForRoute(route: String?): String? = route?.let { routeToTool[it.substringBefore('?')] }

private val routeToTool: Map<String, String> by lazy {
    buildTools(0L, "breakfast", accounts = true).associate { it.route.substringBefore('?') to it.id } +
        (R.ACCOUNT to "backup")  // the account link opens Backup & sync
}

/**
 * Tool ids that were merged into another tool (UX tracker A12). Shortcuts and recents saved under an old id open the
 * tool it became, so nothing a user pinned disappears.
 */
val MERGED_TOOL_IDS: Map<String, String> = mapOf("account" to "backup")

/** [ids] with merged tools replaced by the tool they became, keeping the first position of each. */
fun canonicalToolIds(ids: List<String>): List<String> = ids.map { MERGED_TOOL_IDS[it] ?: it }.distinct()

/** Every tool in the app, in the order shown inside each group (most used first). */
@Composable
fun rememberTools(): List<Tool> {
    val c = LocalContext.current.container
    val today = rememberToday()
    val slot = remember { defaultMeal().name }
    return remember(today, slot, c.auth.configured) { buildTools(today, slot, c.auth.configured) }
}

/** The tools shown in the app: every tool except the features held back for a later phase. */
internal fun buildTools(today: Long, slot: String, accounts: Boolean): List<Tool> =
    allBuiltTools(today, slot, accounts).filterNot { com.fitdecoded.india.LaunchFeatures.hidesTool(it.id) }

private fun allBuiltTools(today: Long, slot: String, accounts: Boolean): List<Tool> = buildList {
    val F = ToolGroup.FOOD
    add(Tool("food_search", F, "Search & log food", "1 lakh+ foods, including Indian dishes", Icons.Default.Search, R.foodAdd(slot, today), "add meal diary supplements creatine whey"))
    add(Tool("snap", F, "Snap a meal", "Photo estimate or packet label", Icons.Default.PhotoCamera, R.foodPhoto(slot, today, camera = true), "camera picture ocr label scan food ai calories from photo"))
    add(Tool("barcode", F, "Barcode scanner", "Scan packaged food", Icons.Default.QrCodeScanner, R.barcode(slot, today), "scan"))
    add(Tool("combos", F, "Saved combos", "One tap for repeat meals", Icons.Default.Bookmark, R.SAVED_MEALS, "saved meals"))
    add(Tool("meal_plan", F, "7-day meal plan", "Made with AI for your diet", Icons.Default.RestaurantMenu, R.MEAL_PLAN, "diet chart planner allergy weekly menu"))
    add(Tool("recipes", F, "Recipe library", "100+ Indian fitness recipes", Icons.AutoMirrored.Filled.MenuBook, R.RECIPE_LIBRARY, "cook cooking dishes indian food healthy"))
    add(Tool("my_recipes", F, "My recipes", "Your own home recipes", Icons.Default.Restaurant, R.RECIPES, "custom"))
    add(Tool("ai_recipe", F, "AI recipe creator", "Recipes made for your goals", Icons.Default.AutoAwesome, R.RECIPE_AI, "ai"))
    add(Tool("insights", F, "Nutrition insights", "Vitamins, minerals & weekly check-in", Icons.Default.Insights, R.NUTRITION_INSIGHTS, "micros micronutrients iron calcium fibre tdee adaptive"))
    add(Tool("targets", F, "Calorie & macro targets", "Protein, carbs, fat & cycling", Icons.Default.Tune, R.TARGETS, "goal calories cycling kcal tdee maintenance deficit surplus"))

    val T = ToolGroup.TRAINING
    add(Tool("coach_workout", T, "Coach pick", "A ready workout for today", Icons.Default.AutoAwesome, R.COACH_WORKOUT, "next workout suggestion"))
    add(Tool("exercises", T, "Exercise library", "Find by muscle, gear & level", Icons.AutoMirrored.Filled.List, R.exercises(), "exercises gym chest back legs shoulders biceps triceps abs dumbbell barbell video"))
    add(Tool("plans", T, "Workout plans", "Templates & your own splits", Icons.Default.CalendarMonth, R.PLANS, "routine split program push pull legs schedule"))
    add(Tool("transformation", T, "Transformation program", "30–100 days: workouts, meals & reminders", Icons.Default.RocketLaunch, R.TRANSFORMATION, "100 day 90 day challenge program body transformation"))
    add(Tool("plan_builder", T, "AI plan builder", "4, 6 or 8-week programs", Icons.Default.Psychology, R.PLAN_BUILDER, "mesocycle deload"))
    add(Tool("history", T, "Workout history", "Past workouts, edit & import", Icons.Default.History, R.HISTORY, "strong hevy csv import"))
    add(Tool("records", T, "Personal records", "Best lifts & estimated 1RM", Icons.Default.EmojiEvents, R.RECORDS, "pr prs 1rm max strength best"))
    add(Tool("yoga", T, "Yoga & mobility", "Guided flows and stretches", Icons.Default.SelfImprovement, R.yoga(), "stretch flexibility"))
    add(Tool("hyrox", T, "HYROX race sim", "Runs + 8 stations with splits", Icons.Default.Timer, R.HYROX, "race"))
    add(Tool("activity", T, "Steps & cardio", "Daily steps and cardio log", Icons.AutoMirrored.Filled.DirectionsWalk, R.ACTIVITY, "treadmill walk walking run running jog cycle cycling activity pedometer kadam"))

    val B = ToolGroup.BODY
    add(Tool("weight", B, "Weight", "Trend, goal date & scale photo", Icons.Default.MonitorWeight, R.WEIGHT, "scale bmi weigh kg vajan wajan goal weight"))
    add(Tool("measurements", B, "Body measurements", "Waist, body fat estimate", Icons.Default.Straighten, R.MEASUREMENTS, "waist chest hip arm thigh neck bodyfat inches size"))
    add(Tool("photos", B, "Progress photos", "Private timeline and before & after", Icons.Default.PhotoLibrary, R.PHOTOS, "picture compare before after transformation"))
    add(Tool("reports", B, "Reports", "Day-by-day PDF & CSV", Icons.Default.Assessment, R.REPORTS, "pdf export summary weekly monthly share doctor"))
    add(Tool("goals", B, "Fitness goals", "What you're working towards", Icons.Default.Flag, R.GOALS, "goal"))

    val H = ToolGroup.HEALTH
    add(Tool("water", H, "Water", "Daily water & quick add", Icons.Default.WaterDrop, R.WATER, "hydration drink glass ml litre pani paani"))
    add(Tool("sleep", H, "Sleep", "Hours, quality & trend", Icons.Default.Bedtime, R.SLEEP, "rest bedtime nap neend"))
    add(Tool("supplements", H, "Supplement tracker", "Daily doses, stock & reminders", Icons.Default.Medication, R.SUPPLEMENTS, "supplements protein creatine whey mass gainer"))
    add(Tool("medications", H, "Medicines", "Doses, refills & reminders", Icons.Default.Vaccines, R.MEDICATIONS, "medication pills tablet drug refill prescription dawai dawa"))
    add(Tool("recovery", H, "Recovery & readiness", "Soreness, energy & today's score", Icons.Default.Spa, R.RECOVERY, "readiness strain sore soreness tired hrv rest day"))
    add(Tool("fasting", H, "Fasting", "12–20 h timer & streaks", Icons.Default.Timer, R.FASTING, "intermittent fast 16:8 upvas vrat"))
    add(Tool("biomarkers", H, "Vitals & blood tests", "BP, sugar, HbA1c, vitamin D, B12", Icons.Default.MonitorHeart, R.BIOMARKERS, "labs lab report glucose diabetes blood pressure cholesterol thyroid tsh haemoglobin hemoglobin triglycerides iron ferritin ldl hdl"))
    add(Tool("medical_id", H, "Medical ID", "Blood group, allergies, emergency contacts", Icons.Default.MedicalInformation, R.MEDICAL_PROFILE, "ice emergency allergy doctor insurance"))
    add(Tool("breathwork", H, "Breathing & stretching", "Guided timers", Icons.Default.SelfImprovement, R.BREATHWORK, "mobility meditation breathwork calm relax stress pranayama"))
    add(Tool("cycle", H, "Cycle tracker", "Optional period & symptom log", Icons.Default.CalendarMonth, R.CYCLE, "period menstrual"))
    add(Tool("watch", H, "Watch & Health Connect", "Sync steps, heart rate, sleep", Icons.Default.Watch, R.HEALTH, "wear smartwatch band fitbit samsung garmin google fit wearable heart rate"))

    val C = ToolGroup.COACH
    add(Tool("coach_chat", C, "AI coach", "Ask about food, training or recovery", Icons.AutoMirrored.Filled.Chat, R.coachChat(), "chat ask ai"))
    add(Tool("challenges", C, "Challenges & habits", "30, 60 and 100-day streaks", Icons.Default.CheckCircle, R.CHALLENGES, "streak habit 75 hard"))
    add(Tool("care", C, "Health & first aid", "Symptom guides & emergency numbers", Icons.Default.LocalHospital, R.CARE, "doctor triage emergency ambulance helpline injury symptom sick"))
    add(Tool("activity_log", C, "Activity log", "Everything you logged, newest first", Icons.Default.History, R.ACTIVITY_LOG, "history timeline diary undo delete"))
    add(Tool("guide", C, "How to use the app", "Guide, tour & tips", Icons.AutoMirrored.Filled.MenuBook, R.GUIDE, "help tutorial faq"))

    val A = ToolGroup.APP
    add(Tool("profile", A, "Profile", "Your photo, name, gender & email", Icons.Default.Person, R.PROFILE, "edit photo picture dp avatar age height gender name birthday date of birth activity level vegetarian veg diet"))
    add(Tool("arrange_today", A, "Arrange Today", "Choose and order the cards on Today", Icons.Default.Dashboard, R.ARRANGE_TODAY, "layout order cards home customise customize hide"))
    add(Tool("settings", A, "Settings", "Language, theme, units & app lock", Icons.Default.Settings, R.settings(com.fitdecoded.india.ui.nav.SettingsSection.PREFERENCES), "preferences options configuration setup"))
    add(Tool("reminders", A, "Reminders", "Workout, water, meal & dose alerts", Icons.Default.Notifications, R.REMINDERS, "notification notifications alarm alert remind"))
    add(Tool("pro", A, "FitDecoded Pro", "Plans & subscription", Icons.Default.WorkspacePremium, R.PAYWALL, "subscription premium buy upgrade price plan trial"))
    add(Tool("ai_settings", A, "AI features", "Allow or stop AI", Icons.Default.SmartToy, R.AI_SETTINGS, "ai gemini consent"))
    // One page for Google Drive backup, the backup file and (when accounts exist) cloud sync; was two tools (A12).
    add(Tool("backup", A, "Backup & sync", if (accounts) "Google Drive, backup file & cloud sync" else "Google Drive & backup file", Icons.Default.Backup, R.BACKUP,
        "restore zip drive google new phone" + if (accounts) " account cloud sync" else ""))
    add(Tool("privacy", A, "Privacy & delete data", "Policy & erase data", Icons.Default.Shield, R.PRIVACY, "delete"))
    add(Tool("about", A, "About", "Developer & app version", Icons.Default.Info, R.ABOUT, "version update developer contact instagram facebook social website"))
}
