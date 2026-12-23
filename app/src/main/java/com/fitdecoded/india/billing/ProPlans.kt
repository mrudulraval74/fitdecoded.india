package com.fitdecoded.india.billing

import com.fitdecoded.india.ui.nav.R

/** Plans, prices and the Free vs Pro split. Pure Kotlin so it can be unit-tested. */
object ProPlans {
    /** Subscription product ID to create in Play Console › Monetize › Subscriptions. */
    const val PRODUCT_ID = "fitdecoded_pro"

    /** Length of the in-app free trial (one per install). */
    const val TRIAL_DAYS = 3

    /**
     * A subscription plan (a base plan of [PRODUCT_ID]). Plans come from Google Play, or from the owner console in test
     * mode, so the owner can add, reprice and remove them without an app update. [period] is ISO-8601 (P1W, P1M, P1Y).
     * The five [defaults] are only shown while neither has answered yet.
     */
    data class Plan(val basePlanId: String, val period: String, val label: String, val suggestedInr: Int = 0) {
        /** Length in months (a week is 12/52), for per-month prices and savings. */
        val months: Double get() = periodMonths(period)
        /** The owner console's key for this plan: the base plan ID with "-" as "_". */
        val key: String get() = basePlanId.replace('-', '_')
        fun sameAs(other: Plan?) = other != null && other.basePlanId == basePlanId

        companion object {
            val WEEKLY = Plan("weekly", "P1W", "Weekly", 30)
            val MONTHLY = Plan("monthly", "P1M", "Monthly", 100)
            val QUARTERLY = Plan("quarterly", "P3M", "3 months", 250)
            val HALF_YEARLY = Plan("half-yearly", "P6M", "6 months", 450)
            val YEARLY = Plan("yearly", "P1Y", "Yearly", 800)
        }
    }

    val defaults: List<Plan> = listOf(Plan.WEEKLY, Plan.MONTHLY, Plan.QUARTERLY, Plan.HALF_YEARLY, Plan.YEARLY)
    private val PERIOD = Regex("^P(\\d+)([DWMY])$")

    /** ISO-8601 period to months: P1W -> 0.23, P3M -> 3, P1Y -> 12. Unknown -> 1. */
    fun periodMonths(period: String): Double {
        val m = PERIOD.find(period) ?: return 1.0
        val n = m.groupValues[1].toDouble()
        return when (m.groupValues[2]) { "D" -> n / 30.4375; "W" -> n * 12.0 / 52.0; "M" -> n; else -> n * 12.0 }
    }

    /** A readable name for a period: Weekly, Monthly, 2 months, Yearly, 2 years. */
    fun periodLabel(period: String): String {
        val m = PERIOD.find(period) ?: return "Plan"
        val n = m.groupValues[1].toInt()
        return when (m.groupValues[2]) {
            "W" -> if (n == 1) "Weekly" else "$n weeks"
            "M" -> when (n) { 1 -> "Monthly"; 12 -> "Yearly"; else -> "$n months" }
            "Y" -> if (n == 1) "Yearly" else "$n years"
            else -> "$n days"
        }
    }

    /** Adds [period] to [fromMillis] (calendar months and years, so 31 Jan + P1M is end of February). */
    fun addPeriod(fromMillis: Long, period: String): Long {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = fromMillis }
        val m = PERIOD.find(period)
        if (m == null) { cal.add(java.util.Calendar.MONTH, 1); return cal.timeInMillis }
        val n = m.groupValues[1].toInt()
        when (m.groupValues[2]) {
            "D" -> cal.add(java.util.Calendar.DAY_OF_YEAR, n)
            "W" -> cal.add(java.util.Calendar.WEEK_OF_YEAR, n)
            "M" -> cal.add(java.util.Calendar.MONTH, n)
            else -> cal.add(java.util.Calendar.YEAR, n)
        }
        return cal.timeInMillis
    }

    /** A plan from its base plan ID: a known default, or a new plan named after its [period]. */
    fun fromBasePlanId(id: String, period: String? = null, label: String? = null): Plan {
        val known = defaults.firstOrNull { it.basePlanId == id }
        val p = period ?: known?.period ?: "P1M"
        return Plan(id, p, label?.takeIf { it.isNotBlank() } ?: known?.label ?: periodLabel(p), known?.suggestedInr ?: 0)
    }

    /** Fallback price text before Play answers (e.g. "₹100"). */
    fun suggestedPrice(plan: Plan): String = "₹${plan.suggestedInr}"

    /** Per-month price in micros, for "₹50/month" and savings. */
    fun perMonthMicros(priceMicros: Long, plan: Plan): Long = (priceMicros / plan.months).toLong()

    /** Whole-percent saving versus paying [monthlyMicros] a month for the same time, or 0. */
    fun savingPercent(priceMicros: Long, plan: Plan, monthlyMicros: Long): Int {
        if (plan.months <= 1.0 || monthlyMicros <= 0) return 0
        val full = monthlyMicros * plan.months
        val pct = kotlin.math.round((full - priceMicros) * 100.0 / full).toInt() // 16.7% shows as 17%, not 16%
        return pct.coerceAtLeast(0)
    }

    /** Formats micros of [currency] as a short price, e.g. 50_000_000 INR -> "₹50". */
    fun formatMicros(micros: Long, currency: String): String {
        val symbol = if (currency == "INR") "₹" else "$currency "
        val units = micros / 1_000_000.0
        return if (units == Math.floor(units)) "$symbol${units.toLong()}" else symbol + String.format(java.util.Locale.US, "%.2f", units)
    }

    /** Reads the base plan from a purchase's original JSON (Play includes it for subscriptions when available). */
    fun planFromPurchaseJson(json: String): Plan? =
        Regex("\"basePlanId\"\\s*:\\s*\"([^\"]+)\"").find(json)?.groupValues?.get(1)?.let { fromBasePlanId(it) }

    /** Link to the user's subscriptions in Play, where they cancel or change plan. */
    fun manageUrl(packageName: String) = "https://play.google.com/store/account/subscriptions?sku=$PRODUCT_ID&package=$packageName"

    // ---------------- Free vs Pro ----------------

    /** A Pro feature, shown on the paywall and used to explain why a screen is locked. */
    enum class Feature(val title: String, val blurb: String) {
        AI_COACH("AI coach chat", "Ask anything about your training and food, grounded in your own logs"),
        SNAP_MEAL("Snap a meal & barcode scan", "Log food from a photo, barcode or nutrition label"),
        PLANS("AI plan builder & more plans", "Save as many workout plans as you like (free: $FREE_PLANS), custom splits, 4/6/8-week blocks with deloads, 30–100 day transformation programs and next-workout coaching"),
        AI_FOOD("Unlimited AI food estimates", "Type any dish that isn't in the list and AI works out its calories (free: $FREE_AI_FOOD_PER_DAY a day)"),
        GUIDED("Yoga & HYROX sessions", "Guided yoga and mobility flows and the HYROX race simulator with splits. The cool-down after a workout stays free"),
        FASTING("Fasting tracker", "Fasting timer with stages, end-of-fast reminder, history and streaks"),
        MEAL_PLAN("Meal plans", "7-day Indian meal plans with allergy filters"),
        RECIPES("Recipe library & AI recipes", "Full recipe library, AI recipe creator and saved meal combos"),
        INSIGHTS("Nutrition insights & reports", "Weekly insights, PDF/CSV reports and export"),
        PHOTOS("Progress photos & compare", "Private before/after photos and side-by-side comparison"),
        WATCH("Watch & Health Connect sync", "Two-way sync with your watch: steps, HR, HRV, sleep, BP, glucose"),
        WELLNESS("Labs, supplements, breathwork & cycle", "Blood labs, supplement tracker with stock and reminders, guided breathwork and cycle tracking"),
        SYNC("Encrypted cloud sync", "Keep your data safe and in sync across phones"),
        HISTORY("Full history & muscle charts", "All your workouts (free shows the last $FREE_HISTORY_DAYS days), muscle charts, CSV import and share cards"),
        CUSTOM("Custom exercises & foods", "Create your own exercises and unlimited custom foods (free: $FREE_CUSTOM_FOODS foods)"),
        BODY("Measurements & micros", "Body measurements with body-fat estimates, and vitamins & minerals"),
        HABITS("Readiness score & widget", "Daily readiness score from sleep, HRV and training load, and the home-screen widget"),
    }

    /** Free users see workouts from the last this many days. */
    const val FREE_HISTORY_DAYS = 30

    /** Free users can save up to this many custom foods. */
    const val FREE_CUSTOM_FOODS = 10

    /** Free users can keep this many workout plans (the starter plan from setup counts). */
    const val FREE_PLANS = 1

    /** Free users can ask AI to estimate this many typed foods a day. */
    const val FREE_AI_FOOD_PER_DAY = 3

    /** True when a free user with [planCount] saved plans may not add another. */
    fun planLimitReached(planCount: Int, isPro: Boolean) = !isPro && planCount >= FREE_PLANS

    /** AI food estimates a free user has left today, or null for Pro (no limit). */
    fun aiFoodLeft(usedToday: Int, isPro: Boolean): Int? = if (isPro) null else (FREE_AI_FOOD_PER_DAY - usedToday).coerceAtLeast(0)

    /**
     * Screens that need Pro. Everything else stays free: logging workouts (last 30 days of history, one saved plan),
     * food (search and manual, up to 10 custom foods, 3 AI estimates a day), weight, water, sleep, soreness and
     * activity. Standalone yoga is Pro too (gated in AppNav, because the same screen is the free post-workout cool-down). Some free screens lock a part
     * of themselves instead (weight trend, readiness score, micronutrients, share and import). Safety features
     * (first aid, medical ID, medication reminders), local backups, account deletion and privacy settings are always free.
     */
    val proRoutes: Map<String, Feature> = mapOf(
        R.COACH_CHAT to Feature.AI_COACH,
        R.FOOD_PHOTO to Feature.SNAP_MEAL,
        R.BARCODE to Feature.SNAP_MEAL,
        R.PLAN_BUILDER to Feature.PLANS,
        R.TRANSFORMATION to Feature.PLANS,
        R.COACH_WORKOUT to Feature.PLANS,
        R.MEAL_PLAN to Feature.MEAL_PLAN,
        R.RECIPE_LIBRARY to Feature.RECIPES,
        R.LIBRARY_RECIPE to Feature.RECIPES,
        R.RECIPE_AI to Feature.RECIPES,
        R.SAVED_MEALS to Feature.RECIPES,
        R.NUTRITION_INSIGHTS to Feature.INSIGHTS,
        R.REPORTS to Feature.INSIGHTS,
        R.PHOTOS to Feature.PHOTOS,
        R.COMPARE to Feature.PHOTOS,
        R.PHOTO to Feature.PHOTOS,
        R.HEALTH to Feature.WATCH,
        R.BIOMARKERS to Feature.WELLNESS,
        R.BREATHWORK to Feature.WELLNESS,
        R.CYCLE to Feature.WELLNESS,
        R.SUPPLEMENTS to Feature.WELLNESS,
        R.SUPPLEMENT to Feature.WELLNESS,
        R.EXERCISE_EDIT to Feature.CUSTOM,
        R.MEASUREMENTS to Feature.BODY,
        R.HYROX to Feature.GUIDED,
        R.FASTING to Feature.FASTING,
    )

    fun featureFor(route: String?): Feature? = route?.let { proRoutes[it] }

    /** The locked screen's own name for "… is a Pro feature", so the message names what the user tapped. */
    private val screenNames: Map<String, String> = mapOf(
        R.COACH_CHAT to "AI coach", R.FOOD_PHOTO to "Snap a meal", R.BARCODE to "Barcode scanning",
        R.PLAN_BUILDER to "AI plan builder", R.TRANSFORMATION to "Transformation program", R.COACH_WORKOUT to "Coach pick",
        R.MEAL_PLAN to "7-day meal plan", R.RECIPE_LIBRARY to "Recipe library", R.LIBRARY_RECIPE to "Recipe library",
        R.RECIPE_AI to "AI recipe creator", R.SAVED_MEALS to "Saved combos", R.NUTRITION_INSIGHTS to "Nutrition insights",
        R.REPORTS to "Reports", R.PHOTOS to "Progress photos", R.COMPARE to "Before & after", R.PHOTO to "Progress photos",
        R.HEALTH to "Watch & Health Connect", R.BIOMARKERS to "Vitals & blood tests", R.BREATHWORK to "Breathing & stretching",
        R.CYCLE to "Cycle tracker", R.SUPPLEMENTS to "Supplement tracker", R.SUPPLEMENT to "Supplement tracker",
        R.EXERCISE_EDIT to "Custom exercises", R.MEASUREMENTS to "Body measurements",
        R.HYROX to "HYROX race sim", R.FASTING to "Fasting tracker",
    )

    fun screenName(route: String?): String? = route?.let { screenNames[it] }

    /** The Pro feature behind a link like "food/barcode?meal=LUNCH&day=20000" or "supplement/4", or null if it's free. */
    fun featureForPath(path: String?): Feature? {
        val segs = path?.substringBefore('?')?.split('/') ?: return null
        return proRoutes.entries.firstOrNull { (route, _) ->
            val r = route.substringBefore('?').split('/')
            r.size == segs.size && r.indices.all { r[it].startsWith("{") || r[it] == segs[it] }
        }?.value
    }
}
