package com.fitdecoded.india.ui.nav

/** The parts of the one Settings page (FIT-369), in page order. [key] is used in links, so don't rename it. */
enum class SettingsSection(val key: String, val title: String) {
    PROFILE("profile", "Profile"), PREFERENCES("preferences", "Preferences"), REMINDERS("reminders", "Reminders"),
    PRIVACY("privacy", "Privacy & data"), ACCOUNT("account", "Account & Pro"), HELP("help", "Help & about");

    companion object { fun of(key: String?): SettingsSection? = entries.firstOrNull { it.key == key } }
}

/** A setting of the Settings page that opens by itself when a link names it. [key] is used in links, so don't rename it. */
enum class SettingsItem(val key: String) {
    LANGUAGE("language"), WIDGETS("widgets");

    companion object { fun of(key: String?): SettingsItem? = entries.firstOrNull { it.key == key } }
}

object R {
    fun encodeArg(raw: String): String = java.net.URLEncoder.encode(raw, "UTF-8").replace("+", "%20")
    fun decodeArg(raw: String): String = runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)

    const val HOME = "home"; const val TRAIN = "train"; const val FUEL = "fuel"; const val HEALTH_HUB = "health_hub"; const val PROGRESS = "progress"; const val PROFILE = "profile"
    // Weight
    const val WEIGHT = "weight"; const val WEIGHT_ADD = "weight/add?ocr={ocr}"
    fun weightAdd(ocr: Boolean = false) = "weight/add?ocr=$ocr"
    // Fuel
    const val FOOD_ADD = "food/add?meal={meal}&day={day}"
    fun foodAdd(meal: String, day: Long) = "food/add?meal=${encodeArg(meal)}&day=$day"
    const val FOOD_PHOTO = "food/photo?meal={meal}&day={day}&cam={cam}"
    /** [camera] = true opens the camera straight away (Snap button, widget, app shortcut). */
    fun foodPhoto(meal: String, day: Long, camera: Boolean = false) = "food/photo?meal=${encodeArg(meal)}&day=$day&cam=$camera"
    /** One-tap "snap a meal": camera first, meal slot picked from the time of day, logged to today. */
    val SNAP: String get() = foodPhoto("auto", 0L, camera = true)
    const val FOOD_EDIT = "food/edit?id={id}&barcode={barcode}&category={category}"
    fun foodEdit(id: Long = 0, barcode: String = "", category: String = "") = "food/edit?id=$id&barcode=${encodeArg(barcode)}&category=${encodeArg(category)}"
    const val BARCODE = "food/barcode?meal={meal}&day={day}"
    fun barcode(meal: String, day: Long) = "food/barcode?meal=${encodeArg(meal)}&day=$day"
    const val RECIPES = "recipes"; const val RECIPE_LIBRARY = "recipe-library"; const val RECIPE_AI = "recipe-ai"; const val LIBRARY_RECIPE = "recipe-library/{i}"; fun libraryRecipe(i: Int) = "recipe-library/$i"; const val RECIPE_EDIT = "recipe/edit?id={id}"
    fun recipeEdit(id: Long = 0) = "recipe/edit?id=$id"
    const val NUTRITION_INSIGHTS = "nutrition/insights"
    // Train
    const val SESSION = "session"; const val EXERCISES = "exercises?pick={pick}"
    fun exercises(pick: Boolean = false) = "exercises?pick=$pick"
    const val EXERCISE = "exercise/{id}"; fun exercise(id: Long) = "exercise/$id"
    const val YOGA = "yoga?sessionId={sessionId}&prs={prs}"
    fun yoga(sessionId: Long = 0L, prs: Int = 0) = "yoga?sessionId=$sessionId&prs=$prs"
    /** Where a finished workout goes: the stretching cooldown, or straight to its summary while yoga is hidden. */
    fun afterWorkout(id: Long, prs: Int) = if (com.fitdecoded.india.LaunchFeatures.hides(YOGA)) sessionDetail(id, prs) else yoga(id, prs)
    const val EXERCISE_EDIT = "exercise/edit?id={id}"; fun exerciseEdit(id: Long = 0) = "exercise/edit?id=$id"
    const val PLAN_BUILDER = "plan-builder"; const val TRANSFORMATION = "transformation"; const val PLANS = "plans"; const val PLAN = "plan/{id}"; fun plan(id: Long) = "plan/$id"
    const val HISTORY = "history"; const val SESSION_DETAIL = "history/{id}?prs={prs}"; fun sessionDetail(id: Long, prs: Int = 0) = "history/$id?prs=$prs"
    const val COACH_WORKOUT = "coach/workout"; const val RECORDS = "records"; const val HYROX = "hyrox"
    // Progress
    const val MEASUREMENTS = "measurements"; const val PHOTOS = "photos"; const val COMPARE = "photos/compare"; const val REPORTS = "reports"
    // Profile & lifestyle
    const val EDIT_PROFILE = "profile/edit"; const val TARGETS = "profile/targets"; const val GOALS = "profile/goals"
    const val WATER = "water"; const val SLEEP = "sleep"; const val RECOVERY = "recovery"; const val ACTIVITY = "activity"
    const val SUPPLEMENTS = "supplements"; const val SUPPLEMENT = "supplement/{id}"; fun supplement(id: Long) = "supplement/$id"
    const val MEDICAL_PROFILE = "medical/profile"; const val MEDICATIONS = "medical/medications"
    const val MEDICATION = "medical/medication/{id}"; fun medication(id: Long) = "medical/medication/$id"
    /** Setup of a challenge with an AI workout and meal plan: a new one ([days], [name], [habits]) or a running one ([challenge]). */
    const val CHALLENGE_PLANS = "challenge-plans?days={days}&challenge={challenge}&name={name}&habits={habits}"
    fun newChallengePlans(days: Int, name: String, habits: String) =
        "challenge-plans?days=$days&name=${android.net.Uri.encode(name)}&habits=${android.net.Uri.encode(habits)}"
    fun challengePlans(challengeId: Long) = "challenge-plans?challenge=$challengeId"
    const val CHALLENGES = "challenges"; const val COACH_CHAT = "coach/chat?q={q}"
    fun coachChat(q: String = "") = "coach/chat?q=" + android.net.Uri.encode(q)
    const val CARE = "care"; const val CARE_TOPIC = "care/{id}"; fun careTopic(id: String) = "care/$id"
    const val SETTINGS = "settings?section={section}&item={item}"
    /** The Settings page with [section] open, and [item] opened on top of it. */
    fun settings(section: SettingsSection? = null, item: SettingsItem? = null) =
        "settings?section=${section?.key.orEmpty()}" + item?.let { "&item=${it.key}" }.orEmpty()
    const val AI_SETTINGS = "settings/ai"; const val REMINDERS = "settings/reminders"
    const val FEATURES = "features?group={group}"
    /** All tools; [group] is a ToolGroup name (e.g. "FOOD") to open on that group. */
    fun features(group: String = "") = "features?group=$group"
    const val PAYWALL = "pro"
    /** Shown once when the free trial has ended: what the user did in it, then the plans. */
    const val TRIAL_END = "pro/trial-end"
    const val PHOTO = "photo/{id}"; fun photo(id: Long) = "photo/$id"
    const val HEALTH = "health"
    const val FASTING = "fasting"
    const val MEAL_PLAN = "meal-plan"
    const val SAVED_MEALS = "food/saved"
    const val BREATHWORK = "breathwork"
    const val BIOMARKERS = "biomarkers"
    const val CYCLE = "cycle"
    const val AUTH = "auth"; const val ACCOUNT = "account"
    const val ACTIVITY_LOG = "activity-log"
    const val ARRANGE_TODAY = "today/arrange"
    const val BACKUP = "settings/backup"; const val PRIVACY = "settings/privacy"; const val ABOUT = "about"; const val GUIDE = "guide"

    /**
     * Screens that may be opened by a route sent with a launch intent. The app's activity can be started by any
     * other app, so only the places our own notifications, widget and shortcuts open are accepted, never a
     * screen with arguments that could act on the user's data or AI allowance.
     */
    fun isExternalEntry(route: String, anyScreen: Boolean = com.fitdecoded.india.BuildConfig.DEBUG): Boolean =
        // Debug builds only: any screen can be opened from adb, for layout checks on every screen size.
        anyScreen ||
        (route == FASTING || !com.fitdecoded.india.LaunchFeatures.hides(route)) && route in setOf(HOME, TRAIN, FUEL, SESSION, FASTING, PAYWALL, WATER, SLEEP, WEIGHT, MEASUREMENTS, CHALLENGES, SUPPLEMENTS, MEDICATIONS, SNAP, TARGETS) ||
            Regex("supplement/\\d+").matches(route)
}
