package com.fitdecoded.india.billing

import com.fitdecoded.india.ui.nav.R

/** Plans, prices and the Free vs Pro split. Pure Kotlin so it can be unit-tested. */
object ProPlans {
    /** Subscription product ID to create in Play Console › Monetize › Subscriptions. */
    const val PRODUCT_ID = "fitdecoded_pro"

    /** Base plan IDs must match Play Console exactly. [suggestedInr] is the price to set there. */
    enum class Plan(val basePlanId: String, val months: Int, val label: String, val suggestedInr: Int) {
        MONTHLY("monthly", 1, "Monthly", 79),
        QUARTERLY("quarterly", 3, "3 months", 199),
        HALF_YEARLY("half-yearly", 6, "6 months", 349),
        YEARLY("yearly", 12, "Yearly", 599),
    }

    fun fromBasePlanId(id: String): Plan? = Plan.entries.firstOrNull { it.basePlanId == id }

    /** Fallback price text before Play answers (e.g. "₹79"). */
    fun suggestedPrice(plan: Plan): String = "₹${plan.suggestedInr}"

    /** Per-month price in micros, for "₹50/month" and savings. */
    fun perMonthMicros(priceMicros: Long, plan: Plan): Long = priceMicros / plan.months

    /** Whole-percent saving versus paying monthly for the same time, or 0. */
    fun savingPercent(priceMicros: Long, plan: Plan, monthlyMicros: Long): Int {
        if (plan == Plan.MONTHLY || monthlyMicros <= 0) return 0
        val full = monthlyMicros * plan.months
        val pct = ((full - priceMicros) * 100.0 / full).toInt()
        return pct.coerceAtLeast(0)
    }

    /** Formats micros of [currency] as a short price, e.g. 50_000_000 INR -> "₹50". */
    fun formatMicros(micros: Long, currency: String): String {
        val symbol = if (currency == "INR") "₹" else "$currency "
        val units = micros / 1_000_000.0
        return if (units == Math.floor(units)) "$symbol${units.toLong()}" else symbol + String.format(java.util.Locale.US, "%.2f", units)
    }

    /** ISO-8601 period from Play ("P7D", "P1W", "P1M") to "7-day free trial". */
    fun trialLabel(period: String): String? {
        val m = Regex("^P(\\d+)([DWMY])$").find(period) ?: return null
        val n = m.groupValues[1].toInt()
        val days = when (m.groupValues[2]) { "D" -> n; "W" -> n * 7; else -> 0 }
        return when {
            days > 0 -> "$days-day free trial"
            m.groupValues[2] == "M" -> if (n == 1) "1-month free trial" else "$n-month free trial"
            else -> if (n == 1) "1-year free trial" else "$n-year free trial"
        }
    }

    /** Reads the base plan from a purchase's original JSON (Play includes it for subscriptions when available). */
    fun planFromPurchaseJson(json: String): Plan? =
        Regex("\"basePlanId\"\\s*:\\s*\"([^\"]+)\"").find(json)?.groupValues?.get(1)?.let(::fromBasePlanId)

    /** Link to the user's subscriptions in Play, where they cancel or change plan. */
    fun manageUrl(packageName: String) = "https://play.google.com/store/account/subscriptions?sku=$PRODUCT_ID&package=$packageName"

    // ---------------- Free vs Pro ----------------

    /** A Pro feature, shown on the paywall and used to explain why a screen is locked. */
    enum class Feature(val title: String, val blurb: String) {
        AI_COACH("AI coach chat", "Ask anything about your training and food, grounded in your own logs"),
        SNAP_MEAL("Snap a meal & barcode scan", "Log food from a photo, barcode or nutrition label"),
        PLANS("AI plan builder & coach", "Custom splits, 4/6/8-week blocks with deloads and next-workout coaching"),
        MEAL_PLAN("Meal plans & grocery list", "7-day Indian meal plans with allergy filters and a grocery checklist"),
        RECIPES("Recipe library & AI recipes", "Full recipe library, AI recipe creator and saved meal combos"),
        INSIGHTS("Nutrition insights & reports", "Weekly insights, PDF/CSV reports and export"),
        PHOTOS("Progress photos & compare", "Private before/after photos and side-by-side comparison"),
        WATCH("Watch & Health Connect sync", "Two-way sync with your watch: steps, HR, HRV, sleep, BP, glucose"),
        WELLNESS("Labs, breathwork & cycle", "Blood labs, guided breathwork, supplements and cycle tracking"),
        SYNC("Encrypted cloud sync", "Keep your data safe and in sync across phones"),
        HISTORY("Full history, PRs & muscle charts", "All your workouts (free shows the last $FREE_HISTORY_DAYS days), PR records, muscle charts, CSV import and share cards"),
        CUSTOM("Custom exercises & foods", "Create your own exercises and unlimited custom foods (free: $FREE_CUSTOM_FOODS foods)"),
        BODY("Weight trend, measurements & micros", "Smoothed weight trend with goal date, body measurements, and vitamins & minerals"),
        HABITS("Readiness, fasting & habits", "Daily readiness score, fasting timer, challenges & habits and the home-screen widget"),
    }

    /** Free users see workouts from the last this many days. */
    const val FREE_HISTORY_DAYS = 30

    /** Free users can save up to this many custom foods. */
    const val FREE_CUSTOM_FOODS = 10

    /**
     * Screens that need Pro. Everything else stays free: logging workouts (last 30 days of history), food (search
     * and manual, up to 10 custom foods), weight, water, sleep, soreness and activity. Some free screens lock a part
     * of themselves instead (weight trend, readiness score, micronutrients, share and import). Safety features
     * (first aid, medical ID, medication reminders), local backups, account deletion and privacy settings are always free.
     */
    val proRoutes: Map<String, Feature> = mapOf(
        R.COACH_CHAT to Feature.AI_COACH,
        R.FOOD_PHOTO to Feature.SNAP_MEAL,
        R.BARCODE to Feature.SNAP_MEAL,
        R.PLAN_BUILDER to Feature.PLANS,
        R.COACH_WORKOUT to Feature.PLANS,
        R.MEAL_PLAN to Feature.MEAL_PLAN,
        R.GROCERY to Feature.MEAL_PLAN,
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
        R.RECORDS to Feature.HISTORY,
        R.EXERCISE_EDIT to Feature.CUSTOM,
        R.MEASUREMENTS to Feature.BODY,
        R.FASTING to Feature.HABITS,
        R.CHALLENGES to Feature.HABITS,
    )

    fun featureFor(route: String?): Feature? = route?.let { proRoutes[it] }
}
