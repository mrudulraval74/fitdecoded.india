package com.fitdecoded.india.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Bundle
import android.os.SystemClock
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.fitdecoded.india.MainActivity
import com.fitdecoded.india.R
import com.fitdecoded.india.container
import com.fitdecoded.india.domain.AdaptiveCoach
import com.fitdecoded.india.domain.MealType
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.ui.screens.home.activeDays
import com.fitdecoded.india.ui.screens.home.computeActiveStreak
import com.fitdecoded.india.ui.screens.home.defaultMeal
import com.fitdecoded.india.ui.screens.home.nextMealToLog
import com.fitdecoded.india.ui.screens.train.isScheduledToday
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import com.fitdecoded.india.ui.nav.R as Routes

/** The workout running now, for the Workout widget. */
internal data class LiveSession(
    val name: String, val activeMs: Long, val running: Boolean,
    val setsDone: Int, val setsTotal: Int, val nextExercise: String?,
)

/** Today's planned day from the active plan. */
internal data class PlannedDay(val id: Long, val name: String, val exercises: Int, val minutes: Int)

/** Everything the widgets show, read once per refresh. */
internal data class WidgetData(
    val pro: Boolean,
    val locked: Boolean,
    val imperial: Boolean,
    val kcal: Int, val calTarget: Int?,
    val protein: Int, val proteinTarget: Int?,
    val carbs: Int, val carbTarget: Int?,
    val fat: Int, val fatTarget: Int?,
    val waterMl: Int, val waterTarget: Int?,
    val nextMeal: MealType?,
    val trainedToday: Boolean,
    val session: LiveSession?,
    val planned: PlannedDay?,
    val week: List<Boolean>,
    val todayIndex: Int,
    val streak: Int = 0,
    val undoMl: Int? = null,
    /** Nobody is signed in: no numbers are read or shown, and every button only opens the app. */
    val signedOut: Boolean = false,
    /** The numbers are hidden because app lock is on, not by the Hide numbers switch. */
    val appLock: Boolean = false,
) {
    fun water(ml: Int) = Units.fmtWater(ml, if (imperial) "imperial" else "metric")
    val lockText get() = if (signedOut) "Sign in to see your day" else if (appLock) "Hidden by app lock" else "Numbers hidden"
    val waterButton get() = if (signedOut) "Sign in" else waterStep
    val waterButtonDescription get() = if (signedOut) "Open the app to sign in" else "Add ${waterStep.removePrefix("+ ")} of water"
    val waterStep get() = if (imperial) "+ 8 oz" else "+ 250 ml"
    val weekDays get() = week.count { it }

    companion object {
        fun signedOut(pro: Boolean, todayIndex: Int) = WidgetData(
            pro = pro, locked = true, imperial = false, kcal = 0, calTarget = null, protein = 0, proteinTarget = null,
            carbs = 0, carbTarget = null, fat = 0, fatTarget = null, waterMl = 0, waterTarget = null, nextMeal = null,
            trainedToday = false, session = null, planned = null, week = List(7) { false }, todayIndex = todayIndex, signedOut = true,
        )
    }
}

/** Accounts are on in this build but nobody is signed in, so there is no one whose data the widgets may show or change. */
internal fun widgetsSignedOut(accountsOn: Boolean, userId: String?) = accountsOn && userId == null

internal fun widgetsSignedOut(context: Context): Boolean =
    context.container.auth.let { widgetsSignedOut(it.configured, it.session.value?.userId) }

/** A glass can be undone for a few minutes, and only by the account it was added to: entry ids repeat between accounts. */
internal fun canUndoGlass(id: Long, addedAt: Long, addedBy: String?, account: String, now: Long, windowMs: Long) =
    id != 0L && now - addedAt <= windowMs && addedBy == account

internal object WidgetKit {
    const val EXTRA_START_DAY = "widget_start_plan_day"
    const val EXTRA_START_NAME = "widget_start_plan_name"

    /** Reads everything for the account signed in now; read again if the account changed halfway, so two never mix. */
    suspend fun load(context: Context): WidgetData {
        val auth = context.container.auth
        while (true) {
            val user = auth.session.value?.userId
            val data = if (widgetsSignedOut(context))
                WidgetData.signedOut(context.container.billing.isPro.value, LocalDate.ofEpochDay(Dates.today()).dayOfWeek.value - 1)
            else read(context)
            if (auth.session.value?.userId == user) return data
        }
    }

    private suspend fun read(context: Context): WidgetData {
        val c = context.container
        val today = Dates.today()
        val totals = c.repo.mealDao.observeDayTotals(today).firstOrNull()
        val targets = c.repo.targets.firstOrNull()
        val settings = c.settings.current()
        val trainedToday = c.repo.sessionDao.observeCompletedOn(today).firstOrNull()?.isNotEmpty() == true
        val activeKcal = c.repo.healthDao.observeRange(today, today).firstOrNull()
            ?.firstOrNull { it.type == "active_kcal" }?.value
        val date = LocalDate.ofEpochDay(today)
        val monday = date.with(DayOfWeek.MONDAY).toEpochDay()
        val trainedDays = c.repo.sessionDao.completedInRange(monday, today).map { it.epochDay }.toSet()
        val logged = c.repo.mealDao.observeDay(today).firstOrNull().orEmpty().map { MealType.of(it.mealType) }.toSet()

        val open = c.repo.sessionDao.open()
        val session = open?.let { s ->
            val sets = c.repo.sessionDao.observeSets(s.id).firstOrNull().orEmpty()
            val running = s.status == "in_progress"
            val active = s.accumulatedActiveMs + if (running) System.currentTimeMillis() - (s.lastResumedAt ?: s.startedAt) else 0
            val nextEx = c.repo.sessionDao.exercises(s.id).firstOrNull { we ->
                sets.any { it.workoutExerciseId == we.id && !it.completed }
            }?.let { c.repo.exerciseDao.get(it.exerciseId)?.name }
            LiveSession(s.name, active.coerceAtLeast(0), running, sets.count { it.completed }, sets.size, nextEx)
        }
        val planned = runCatching {
            c.repo.planDao.active()?.let { pl ->
                val dow = date.dayOfWeek.value
                val training = c.repo.planDao.days(pl.id).filter { !it.isRestDay && c.repo.planDao.dayExercises(it.id).isNotEmpty() }
                val day = training.firstOrNull { isScheduledToday(it.weekdays, dow) } ?: training.firstOrNull { it.weekdays.isBlank() }
                day?.let { d ->
                    val ex = c.repo.planDao.dayExercises(d.id)
                    val secs = ex.sumOf { it.sets * (45 + it.restSeconds) }
                    PlannedDay(d.id, d.name, ex.size, ((secs / 60 + 4) / 5 * 5).coerceAtLeast(5))
                }
            }
        }.getOrNull()

        return WidgetData(
            pro = c.billing.isPro.value,
            locked = settings.biometricLock || WidgetPrefs.hideNumbers(context),
            appLock = settings.biometricLock,
            imperial = Units.isImperial(settings.unitSystem),
            kcal = totals?.kcal?.toInt() ?: 0,
            calTarget = targets?.let { t ->
                AdaptiveCoach.effectiveDailyCalories(
                    baseKcal = t.calories, trainedToday = trainedToday,
                    cyclingEnabled = settings.calorieCyclingEnabled, cyclingBonusKcal = settings.calorieCyclingBonusKcal,
                    activeKcal = activeKcal, activeCreditPct = settings.activeCalorieCreditPct,
                )
            },
            protein = totals?.protein?.toInt() ?: 0, proteinTarget = targets?.proteinG,
            carbs = totals?.carbs?.toInt() ?: 0, carbTarget = targets?.carbsG,
            fat = totals?.fat?.toInt() ?: 0, fatTarget = targets?.fatG,
            waterMl = c.repo.lifestyleDao.observeWaterTotal(today).firstOrNull() ?: 0,
            waterTarget = targets?.waterMl,
            nextMeal = nextMealToLog(defaultMeal(), logged),
            trainedToday = trainedToday,
            session = session,
            planned = planned,
            week = (0..6).map { (monday + it) in trainedDays },
            todayIndex = date.dayOfWeek.value - 1,
            streak = runCatching { computeActiveStreak(today, c.repo.activeDays(today)) }.getOrDefault(0),
            undoMl = WidgetPrefs.pendingUndo(context)?.second,
        )
    }

    fun open(context: Context, route: String?, code: Int): PendingIntent = PendingIntent.getActivity(
        context, code,
        Intent(context, MainActivity::class.java).apply { route?.let { putExtra("route", it) } }
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun addWater(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 1,
        Intent(context, WidgetWaterReceiver::class.java).setAction(FitDecodedWidgetProvider.ACTION_WATER_250),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun frac(value: Int, target: Int?) = if (target == null || target <= 0) 0f else (value.toFloat() / target).coerceIn(0f, 1f)

    val providers = listOf(
        FitDecodedWidgetProvider::class.java, WaterWidgetProvider::class.java,
        WorkoutWidgetProvider::class.java, QuickLogWidgetProvider::class.java,
    )

    fun refreshAll(context: Context) {
        val appCtx = context.applicationContext
        val mgr = AppWidgetManager.getInstance(appCtx)
        val jobs = providers.map { it to mgr.getAppWidgetIds(ComponentName(appCtx, it)) }.filter { it.second.isNotEmpty() }
        if (jobs.isEmpty()) return
        appCtx.container.appScope.launch(Dispatchers.IO) {
            runCatching {
                val data = load(appCtx)
                var anim = false
                jobs.forEach { (cls, ids) -> ids.forEach { id -> if (render(appCtx, mgr, cls, id, data)) anim = true } }
                WidgetPrefs.markUpdated(appCtx)
                if (anim) settleLater(appCtx)
            }.onFailure { showStale(appCtx, mgr) }
        }
        WidgetPrefs.scheduleMidnight(appCtx)
    }

    /** Data couldn't be read: keep the last numbers and say when they're from. */
    fun showStale(context: Context, mgr: AppWidgetManager) {
        val at = WidgetPrefs.lastUpdated(context) ?: return
        val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(at))
        mgr.getAppWidgetIds(ComponentName(context, FitDecodedWidgetProvider::class.java)).forEach { id ->
            mgr.partiallyUpdateAppWidget(id, RemoteViews(context.packageName, R.layout.widget_fitdecoded).apply {
                setTextViewText(R.id.t_sub, "Last updated $time"); setViewVisibility(R.id.t_sub, View.VISIBLE)
            })
        }
        mgr.getAppWidgetIds(ComponentName(context, WaterWidgetProvider::class.java)).forEach { id ->
            mgr.partiallyUpdateAppWidget(id, RemoteViews(context.packageName, R.layout.widget_water).apply {
                setTextViewText(R.id.ww_sub, "Last updated $time")
            })
        }
    }

    /** Draws one widget. Returns true when it started a short animation, so the caller redraws it still afterwards. */
    fun render(context: Context, mgr: AppWidgetManager, cls: Class<*>, id: Int, d: WidgetData): Boolean {
        animating = false
        val opts = mgr.getAppWidgetOptions(id)
        // Upright phone: the narrowest width goes with the tallest height.
        val w = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)?.takeIf { it > 0 } ?: 250
        val h = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)?.takeIf { it > 0 } ?: 150
        val rv = views(context, cls, d, w, h, "$id")
        mgr.updateAppWidget(id, rv)
        return animating
    }

    /** One widget at [w] x [h] dp. [key] remembers its last values for the animation; null draws it still. */
    fun views(context: Context, cls: Class<*>, d: WidgetData, w: Int, h: Int, key: String?): RemoteViews {
        // Large system text needs more room, so it gets the layout of a shorter widget.
        val fit = (h / context.resources.configuration.fontScale.coerceAtLeast(1f)).toInt()
        return when (cls) {
            WaterWidgetProvider::class.java -> water(context, d, w, fit, key)
            WorkoutWidgetProvider::class.java -> workout(context, d, w, fit)
            QuickLogWidgetProvider::class.java -> quickLog(context, d, w, fit)
            else -> if (w < 200) todaySmall(context, d, minOf(w, h), key) else today(context, d, w, fit, key)
        }
    }

    @Volatile private var animating = false
    private const val FRAMES = 8

    /** After an animation has played (about a second), draw the widgets again as still pictures. */
    fun settleLater(context: Context) {
        val appCtx = context.applicationContext
        appCtx.container.appScope.launch(Dispatchers.IO) { kotlinx.coroutines.delay(1100); refreshAll(appCtx) }
    }

    /** Ease-out from [from] to [to] over the frames. */
    private fun ease(from: Float, to: Float, i: Int): Float {
        val t = (i + 1f) / FRAMES; val e = 1 - (1 - t) * (1 - t) * (1 - t)
        return from + (to - from) * e
    }

    /** Puts [frames] into a ViewFlipper that shows them in turn, holding the last one, and hides the still picture. */
    private fun RemoteViews.playFrames(context: Context, flipper: Int, still: Int, frames: List<Bitmap>) {
        removeAllViews(flipper)
        val all = frames + List(14) { frames.last() }
        all.forEach { bmp -> addView(flipper, RemoteViews(context.packageName, R.layout.widget_frame).apply { setImageViewBitmap(R.id.wf_img, bmp) }) }
        setViewVisibility(flipper, View.VISIBLE); setViewVisibility(still, View.GONE)
        animating = true
    }

    private fun n(v: Int) = "%,d".format(v)

    // ---- Colours for the drawn parts, following light and dark mode ----
    private class Pal(night: Boolean) {
        val on = if (night) 0xFFB9F36B.toInt() else 0xFF3F7F0B.toInt()
        val off = if (night) 0xFF2B393C.toInt() else 0xFFE3E8E5.toInt()
        val protein = if (night) 0xFFFF8A65.toInt() else 0xFFE0603A.toInt()
        val carbs = 0xFF2D8DC7.toInt()
        val fat = 0xFFD8931A.toInt()
        val muted = if (night) 0xFFA3AEB6.toInt() else 0xFF55606A.toInt()
        val text = if (night) 0xFFF4F7FA.toInt() else 0xFF10151A.toInt()
        val onAccent = if (night) 0xFF10151A.toInt() else 0xFFFFFFFF.toInt()
        val water = if (night) 0xFF4FC3F7.toInt() else 0xFF2F9BD6.toInt()
        val glass = if (night) 0xFFC9D1D6.toInt() else 0xFF8A979E.toInt()
    }
    private fun pal(context: Context) =
        Pal((context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES)

    private fun RemoteViews.show(id: Int, on: Boolean) = setViewVisibility(id, if (on) View.VISIBLE else View.GONE)

    /** Shows [still], after playing the change from the values this widget showed last. */
    private fun RemoteViews.sweep(context: Context, key: String?, now: List<Float>, still: Int, flipper: Int, draw: (List<Float>, Float) -> Bitmap) {
        setImageViewBitmap(still, draw(now, 0f)); show(still, true); show(flipper, false)
        if (key == null) return
        val before = WidgetPrefs.lastValues(context, key, now.size)
        WidgetPrefs.saveValues(context, key, now)
        if (before.zip(now).any { (a, b) -> kotlin.math.abs(a - b) > 0.01f })
            playFrames(context, flipper, still, List(FRAMES) { i -> draw(before.zip(now).map { (a, b) -> ease(a, b, i) }, i / FRAMES.toFloat()) })
    }

    /** Calories (outside), protein and water; without Pro only calories. */
    private fun ringValues(d: WidgetData) = if (d.locked) listOf(0f, 0f, 0f) else listOf(frac(d.kcal, d.calTarget), frac(d.protein, d.proteinTarget), frac(d.waterMl, d.waterTarget))
    private fun ringColors(d: WidgetData, p: Pal) = listOf(if (d.calTarget != null && d.kcal > d.calTarget) p.fat else p.on, p.protein, p.water)

    private fun ringsText(d: WidgetData): String {
        val left = d.calTarget?.let { it - d.kcal }
        return if (d.locked) "FitDecoded Today. ${d.lockText}" else if (left == null) "${n(d.kcal)} calories eaten"
        else "${n(kotlin.math.abs(left))} calories ${if (left >= 0) "left" else "over"} of ${n(d.calTarget)}. Protein ${d.protein} of ${d.proteinTarget ?: 0} grams. " +
            "Water ${d.water(d.waterMl)}${d.waterTarget?.let { " of " + d.water(it) } ?: ""}."
    }

    /** Today, two cells wide (free): three rings with the calories in the middle. */
    private fun todaySmall(context: Context, d: WidgetData, side: Int, key: String?) = RemoteViews(context.packageName, R.layout.widget_today_small).apply {
        val p = pal(context); val size = (side - 20).coerceIn(80, 220)
        val stroke = size * 0.062f
        sweep(context, key?.let { "rings_$it" }, ringValues(d), R.id.ws_ring, R.id.ws_anim) { v, _ -> Draw.rings(context, size, v.zip(ringColors(d, p)), p.off, stroke, stroke * 0.4f) }
        val left = d.calTarget?.let { it - d.kcal }
        setTextViewTextSize(R.id.ws_kcal, TypedValue.COMPLEX_UNIT_DIP, size * 0.135f)
        setTextViewTextSize(R.id.ws_sub, TypedValue.COMPLEX_UNIT_DIP, (size * 0.085f).coerceAtLeast(9f))
        setTextViewText(R.id.ws_kcal, if (d.locked) "–" else n(kotlin.math.abs(left ?: d.kcal)))
        setTextViewText(R.id.ws_sub, when {
            d.signedOut -> "Sign in"
            d.locked -> "Hidden"
            left == null -> "kcal"
            left >= 0 -> if (size < 105) "left" else "kcal left"
            else -> if (size < 105) "over" else "kcal over"
        })
        setContentDescription(R.id.ws_root, ringsText(d))
        setOnClickPendingIntent(R.id.ws_root, open(context, null, 0))
    }

    /** Today, wide: calories and rings; Pro adds protein, carbs and fat and the three buttons, as far as the height allows. */
    private fun today(context: Context, d: WidgetData, w: Int, h: Int, key: String?) = RemoteViews(context.packageName, R.layout.widget_fitdecoded).apply {
        val p = pal(context)
        val left = d.calTarget?.let { it - d.kcal }
        val morning = !d.locked && d.kcal == 0 && d.calTarget != null
        when {
            d.locked -> { setTextViewText(R.id.t_label, "FitDecoded"); setTextViewText(R.id.t_big, "Today"); setTextViewText(R.id.t_sub, d.lockText) }
            left == null -> { setTextViewText(R.id.t_label, "Calories eaten"); setTextViewText(R.id.t_big, n(d.kcal)); setTextViewText(R.id.t_sub, "Tap to set a target") }
            morning -> {
                setTextViewText(R.id.t_label, "Today"); setTextViewText(R.id.t_big, d.nextMeal?.let { "Log ${it.short()}" } ?: "Log a meal")
                setTextViewText(R.id.t_sub, "${n(d.calTarget!!)} kcal to eat")
            }
            else -> {
                setTextViewText(R.id.t_label, if (left >= 0) "Calories left" else "Calories over"); setTextViewText(R.id.t_big, n(kotlin.math.abs(left)))
                setTextViewText(R.id.t_sub, "of ${n(d.calTarget!!)}" + if (d.streak >= 2 && w >= 280) " · ${d.streak}-day streak" else "")
            }
        }
        show(R.id.t_bowl, morning || d.locked)
        if (morning || d.locked) { show(R.id.t_rings, false); show(R.id.t_rings_anim, false) }
        else {
            val count = if (d.pro) 3 else 1
            sweep(context, key?.let { "trings${count}_$it" }, ringValues(d).take(count), R.id.t_rings, R.id.t_rings_anim) { v, _ ->
                Draw.rings(context, 92, v.zip(ringColors(d, p)), p.off, strokeDp = if (count == 1) 11f else 8f, gapDp = 3f)
            }
        }
        // Top 60, macros 40 and buttons 60 dp, inside 32 dp of padding.
        val full = d.pro && !d.locked && d.calTarget != null
        val buttons = d.pro && !d.signedOut && h >= 150
        val macros = full && h >= (if (buttons) 190 else 130)
        show(R.id.t_buttons, buttons); show(R.id.t_macros, macros)
        // Two lines instead of three when little height is left beside the rings.
        val tight = h - 32 - (if (buttons) 60 else 0) - (if (macros) 40 else 0) < 76
        show(R.id.t_label, !tight)
        if (tight && !d.locked && !morning && left != null) setTextViewText(R.id.t_sub, "kcal ${if (left >= 0) "left" else "over"}" +
            if (w / context.resources.configuration.fontScale >= 230) " of ${n(d.calTarget!!)}" else "")
        if (macros) {
            val barW = ((w - 56) / 3).coerceAtLeast(40)
            // Targets only when all three fit.
            val targets = w >= 340 && listOf("Protein" to (d.protein to d.proteinTarget), "Carbs" to (d.carbs to d.carbTarget), "Fat" to (d.fat to d.fatTarget))
                .all { (name, v) -> "$name ${v.first}/${v.second} g".length <= 16 }
            fun macro(text: Int, bar: Int, name: String, value: Int, target: Int?, color: Int) {
                setTextViewText(text, SpannableStringBuilder(if (w >= 300) "$name " else "${name.first()} ")
                    .append("$value", ForegroundColorSpan(p.text), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE).append(if (targets && target != null) "/$target g" else " g"))
                setContentDescription(text, "$name $value${target?.let { " of $it" } ?: ""} grams")
                setImageViewBitmap(bar, Draw.line(context, barW, 5, frac(value, target), color, p.off))
            }
            macro(R.id.t_p_val, R.id.t_p_bar, "Protein", d.protein, d.proteinTarget, p.protein)
            macro(R.id.t_c_val, R.id.t_c_bar, "Carbs", d.carbs, d.carbTarget, p.carbs)
            macro(R.id.t_f_val, R.id.t_f_bar, "Fat", d.fat, d.fatTarget, p.fat)
        }
        val pLeft = d.proteinTarget?.let { it - d.protein }
        val next = when {
            pLeft == null -> null
            pLeft <= 0 -> "Protein goal reached ✓"
            d.nextMeal != null -> "Next: ${d.nextMeal.short()} with ${pLeft.coerceAtMost(40)} g protein"
            else -> "$pLeft g protein to go"
        }
        show(R.id.t_next, full && next != null && h >= 240); setTextViewText(R.id.t_next, next ?: "")
        // One line for everyone without the buttons: sign in, or what Pro adds.
        show(R.id.t_pro, (d.signedOut || (!d.pro && !d.locked)) && h >= 150)
        setTextViewText(R.id.t_pro_tx, if (d.signedOut) "Sign in" else "See macros with Pro")
        // Icon and word, then only the word, then only the icon, so nothing is cut.
        val words = w / context.resources.configuration.fontScale >= 280
        listOf(R.id.t_snap_ic, R.id.t_search_ic).forEach { show(it, w >= 300 || !words) }
        val gap = if (w >= 300) (6 * context.resources.displayMetrics.density).toInt() else 0
        listOf(R.id.t_snap_tx, R.id.t_search_tx).forEach { show(it, words); setViewPadding(it, gap, 0, 0, 0) }
        setTextViewText(R.id.t_water_tx, if (words) d.waterButton else d.waterButton.removeSuffix(" ml"))
        setContentDescription(R.id.t_water, d.waterButtonDescription); setContentDescription(R.id.t_snap, "Snap a meal"); setContentDescription(R.id.t_search, "Search food")
        setContentDescription(R.id.t_art, null)
        setContentDescription(R.id.t_big, if (morning || d.locked || left == null) null else ringsText(d))
        setOnClickPendingIntent(R.id.t_water, addWater(context))
        setOnClickPendingIntent(R.id.t_root, open(context, if (d.calTarget == null && !d.locked) Routes.TARGETS else null, 0))
        setOnClickPendingIntent(R.id.t_snap, open(context, Routes.SNAP, 2))
        setOnClickPendingIntent(R.id.t_search, open(context, Routes.FUEL, 3))
        setOnClickPendingIntent(R.id.t_pro, if (d.signedOut) open(context, null, 0) else open(context, Routes.PAYWALL, 4))
    }

    private fun MealType.short() = when (this) {
        MealType.MORNING_SNACK, MealType.EVENING_SNACK -> "snack"
        else -> label.lowercase()
    }

    /** Water (free): today's amount, a glass that fills up, and a one-tap glass with Undo beside it. */
    private fun water(context: Context, d: WidgetData, w: Int, h: Int, key: String?) = RemoteViews(context.packageName, R.layout.widget_water).apply {
        val p = pal(context)
        val f = if (d.locked) 0f else frac(d.waterMl, d.waterTarget)
        val short = h < 160
        val glass = h >= 165 && w >= 155
        val dn = context.resources.displayMetrics.density
        val pad = ((if (short) 12 else 16) * dn).toInt()
        setViewPadding(R.id.ww_root, pad, pad, pad, pad)
        setViewPadding(R.id.ww_buttons, 0, 0, 0, 0)
        show(R.id.ww_art, glass)
        if (glass) sweep(context, key?.let { "water_$it" }, listOf(f), R.id.ww_glass, R.id.ww_anim) { v, phase -> Draw.glass(context, 60, 112, v[0], p.glass, phase) }
        show(R.id.ww_bar, !glass && h >= 136 && !d.locked)
        if (!glass) setImageViewBitmap(R.id.ww_bar, Draw.line(context, (w - 32).coerceAtLeast(60), 6, f, p.water, p.off))
        show(R.id.ww_label, h >= 165 && !d.locked)
        setTextViewText(R.id.ww_amount, if (d.locked) "Water" else SpannableStringBuilder(d.water(d.waterMl)).apply {
            if (short && w >= 250 && d.waterTarget != null) append("  of ${d.water(d.waterTarget)}", RelativeSizeSpan(0.5f), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        })

        val undo = if (d.undoMl == null || d.locked) null else PendingIntent.getBroadcast(context, 12,
            Intent(context, WidgetWaterReceiver::class.java).setAction(FitDecodedWidgetProvider.ACTION_WATER_UNDO),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val undoText = undo?.let { "Undo the last ${d.water(d.undoMl!!)}" }
        val undoButton = undo != null && w >= 130
        show(R.id.ww_undo, undoButton)
        if (undoButton) { setOnClickPendingIntent(R.id.ww_undo, undo); setContentDescription(R.id.ww_undo, undoText) }
        // Too narrow for the button: the line under the amount becomes Undo.
        val undoLine = undo != null && !undoButton
        show(R.id.ww_sub, !short)
        setTextViewText(R.id.ww_sub, when {
            d.locked -> if (w >= 250) d.lockText else if (d.signedOut) "Not signed in" else "Hidden"
            undoLine -> SpannableStringBuilder().append("↶ Undo", StyleSpan(android.graphics.Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            else -> d.waterTarget?.let { "of ${d.water(it)}" } ?: "today"
        })
        setTextColor(R.id.ww_sub, if (undoLine) p.water else p.muted)
        setContentDescription(R.id.ww_sub, if (undoLine) undoText else null)
        val toGo = d.waterTarget?.let { it - d.waterMl }
        show(R.id.ww_left, h >= 190 && !d.locked && toGo != null)
        setTextViewText(R.id.ww_left, if (toGo != null && toGo > 0) "${d.water(toGo)} to go" else "Goal reached ✓")

        setTextViewText(R.id.ww_add_tx, if (undoButton && w < 180) d.waterButton.removeSuffix(" ml") else d.waterButton)
        setContentDescription(R.id.ww_add, d.waterButtonDescription)
        setOnClickPendingIntent(R.id.ww_add, if (d.signedOut) open(context, null, 0) else addWater(context))
        val page = open(context, Routes.WATER, 5)
        setOnClickPendingIntent(R.id.ww_root, page); setOnClickPendingIntent(R.id.ww_amount, page)
        setOnClickPendingIntent(R.id.ww_sub, if (undoLine) undo else page)
    }

    /** Workout (Pro): today's planned day with Start, or the running workout with its timer and sets. */
    private fun workout(context: Context, d: WidgetData, w: Int, h: Int) = RemoteViews(context.packageName, R.layout.widget_workout).apply {
        val p = pal(context); val inner = (w - 32).coerceAtLeast(150)
        val s = d.session
        val live = s != null && !d.locked
        show(R.id.wk_timer, live); show(R.id.wk_title, !live)
        show(R.id.wk_strip, h >= 134); show(R.id.wk_foot, live && h >= 150)
        // Tall enough: the button gets the full width at the bottom instead of a corner.
        val wide = h >= 190
        show(R.id.wk_wide, wide); show(R.id.wk_btn, !wide)
        if (live) {
            setChronometer(R.id.wk_timer, SystemClock.elapsedRealtime() - s!!.activeMs, null, s.running)
            setTextViewText(R.id.wk_sub, s.name + if (s.running) "" else " · paused")
            val count = s.setsTotal.coerceIn(1, 30)
            setImageViewBitmap(R.id.wk_strip, Draw.segments(context, inner, 14, if (s.setsTotal == 0) 0f else s.setsDone.toFloat() / s.setsTotal,
                count, p.on, p.off, gapDp = if (count > 18) 3f else 5f, radiusDp = 4f))
            setTextViewText(R.id.wk_done, "${s.setsDone} of ${s.setsTotal} sets")
            setTextViewText(R.id.wk_next, s.nextExercise?.let { "Next: $it" } ?: "")
        } else {
            val plan = d.planned
            setTextViewText(R.id.wk_title, when {
                d.locked -> "Workout"
                d.trainedToday -> "Done for today"
                plan != null -> plan.name
                else -> "Ready to train"
            })
            setTextViewText(R.id.wk_sub, when {
                d.locked -> d.lockText
                d.trainedToday -> "${d.weekDays} ${if (d.weekDays == 1) "day" else "days"} trained this week"
                plan != null -> "${plan.exercises} ${if (plan.exercises == 1) "exercise" else "exercises"} · ${plan.minutes} min"
                else -> "Make a plan in the app"
            })
            setImageViewBitmap(R.id.wk_strip, Draw.week(context, inner, if (d.locked) List(7) { false } else d.week, d.todayIndex, p.on, p.onAccent, p.off, p.muted, maxDp = if (wide) 34f else h - 116f))
            setContentDescription(R.id.wk_strip, if (d.locked) null else "${d.weekDays} of 7 days trained this week")
        }
        val (label, route) = when {
            d.signedOut -> "Sign in" to null
            !d.pro -> "Get Pro" to Routes.PAYWALL
            s != null -> "Resume" to Routes.SESSION
            d.trainedToday -> "Open" to Routes.TRAIN
            else -> "Start" to Routes.TRAIN
        }
        val plan = d.planned
        val startNow = d.pro && !d.signedOut && s == null && !d.trainedToday && plan != null
        val tap = if (startNow) PendingIntent.getActivity(context, 14,
            Intent(context, MainActivity::class.java).putExtra(EXTRA_START_DAY, plan!!.id).putExtra(EXTRA_START_NAME, plan.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) else open(context, route, 6)
        val about = if (d.signedOut) "Open the app to sign in" else if (!d.pro) "Unlock the workout widget with Pro" else "$label workout"
        listOf(R.id.wk_btn to R.id.wk_btn_tx, R.id.wk_wide to R.id.wk_wide_tx).forEach { (button, text) ->
            setTextViewText(text, if (wide && !d.signedOut && d.pro) "$label workout".replace("Open workout", "Open training") else label)
            setContentDescription(button, about); setOnClickPendingIntent(button, tap)
        }
        setOnClickPendingIntent(R.id.wk_root, open(context, if (s != null) Routes.SESSION else Routes.TRAIN, 7))
    }

    /** Quick log (free): one tap to each logging screen. */
    private fun quickLog(context: Context, d: WidgetData, w: Int, h: Int) = RemoteViews(context.packageName, R.layout.widget_quick_log).apply {
        val pad = ((if (h < 90) 8 else 12) * context.resources.displayMetrics.density).toInt()
        setViewPadding(R.id.ql_root, pad, pad, pad, pad)
        listOf(R.id.ql_snap_label, R.id.ql_food_label, R.id.ql_water_label, R.id.ql_weight_label, R.id.ql_train_label).forEach {
            show(it, h >= 76); setTextViewTextSize(it, TypedValue.COMPLEX_UNIT_DIP, (if (w < 280) 11f else 12f) * context.resources.configuration.fontScale.coerceAtMost(1.1f))
        }
        setOnClickPendingIntent(R.id.ql_snap, open(context, Routes.SNAP, 9))
        setOnClickPendingIntent(R.id.ql_food, open(context, Routes.FUEL, 8))
        setOnClickPendingIntent(R.id.ql_water, if (d.signedOut) open(context, null, 0) else addWater(context))
        setOnClickPendingIntent(R.id.ql_weight, open(context, Routes.WEIGHT, 10))
        setOnClickPendingIntent(R.id.ql_train, open(context, Routes.TRAIN, 11))
    }
}

/** Draws the bars, ring and week row as small pictures, since widgets can't draw them as views. */
internal object Draw {
    private fun bmp(context: Context, wDp: Int, hDp: Int): Pair<Bitmap, Float> {
        val dn = context.resources.displayMetrics.density
        return Bitmap.createBitmap((wDp * dn).toInt().coerceAtLeast(1), (hDp * dn).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888) to dn
    }

    /** A row of rounded bars, the first [frac] of them filled. */
    fun segments(context: Context, wDp: Int, hDp: Int, frac: Float, count: Int, on: Int, off: Int, gapDp: Float = 3f, radiusDp: Float = 2f): Bitmap {
        val (b, dn) = bmp(context, wDp, hDp); val c = Canvas(b)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val gap = gapDp * dn
        val w = (b.width - gap * (count - 1)) / count
        val filled = Math.round(frac * count)
        repeat(count) { i ->
            paint.color = if (i < filled) on else off
            val x = i * (w + gap)
            c.drawRoundRect(RectF(x, 0f, x + w, b.height.toFloat()), radiusDp * dn, radiusDp * dn, paint)
        }
        return b
    }

    /** A thin rounded bar. */
    fun line(context: Context, wDp: Int, hDp: Int, frac: Float, on: Int, off: Int): Bitmap {
        val (b, _) = bmp(context, wDp, hDp); val c = Canvas(b)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG); val r = b.height / 2f
        paint.color = off; c.drawRoundRect(RectF(0f, 0f, b.width.toFloat(), b.height.toFloat()), r, r, paint)
        if (frac > 0f) { paint.color = on; c.drawRoundRect(RectF(0f, 0f, maxOf(b.height.toFloat(), b.width * frac), b.height.toFloat()), r, r, paint) }
        return b
    }

    /** Rings inside each other, outermost first, each filled clockwise from the top by its fraction. */
    fun rings(context: Context, sizeDp: Int, parts: List<Pair<Float, Int>>, off: Int, strokeDp: Float = 10f, gapDp: Float = 4f): Bitmap {
        val (b, dn) = bmp(context, sizeDp, sizeDp); val c = Canvas(b)
        val stroke = strokeDp * dn; val gap = gapDp * dn
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND }
        parts.forEachIndexed { i, (frac, color) ->
            val inset = stroke / 2 + 4 * dn + i * (stroke + gap)
            val r = RectF(inset, inset, b.width - inset, b.height - inset)
            paint.color = off; c.drawArc(r, 0f, 360f, false, paint)
            if (frac > 0f) { paint.color = color; c.drawArc(r, -90f, 360f * frac.coerceIn(0.02f, 1f), false, paint) }
        }
        return b
    }

    /** A glass that fills with water from the bottom: [frac] of the target. */
    fun glass(context: Context, wDp: Int, hDp: Int, frac: Float, outline: Int, phase: Float = 0f): Bitmap {
        val (b, dn) = bmp(context, wDp, hDp); val c = Canvas(b)
        val w = b.width.toFloat(); val h = b.height.toFloat(); val inset = 6 * dn
        val top = 8 * dn; val bottom = h - 4 * dn
        val shape = Path().apply {
            moveTo(inset, top); lineTo(w - inset, top)
            lineTo(w - inset - 7 * dn, bottom - 10 * dn)
            quadTo(w - inset - 8 * dn, bottom, w - inset - 18 * dn, bottom)
            lineTo(inset + 18 * dn, bottom)
            quadTo(inset + 8 * dn, bottom, inset + 7 * dn, bottom - 10 * dn)
            close()
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        c.save(); c.clipPath(shape)
        fill.color = (outline and 0xFFFFFF) or 0x22000000; c.drawRect(0f, 0f, w, h, fill)
        if (frac > 0f) {
            val level = bottom - (bottom - top - 6 * dn) * frac
            fill.color = Color.WHITE
            fill.shader = android.graphics.LinearGradient(0f, level, 0f, bottom, 0xFF8FD8FA.toInt(), 0xFF2F9BD6.toInt(), android.graphics.Shader.TileMode.CLAMP)
            val wave = Path().apply {
                val step = w / 4; val x0 = -2 * step * phase
                moveTo(x0, level)
                var x = x0
                while (x < w) { quadTo(x + step / 2, level - 4 * dn, x + step, level); quadTo(x + step * 1.5f, level + 4 * dn, x + step * 2, level); x += step * 2 }
                lineTo(x, h); lineTo(x0, h); close()
            }
            c.drawPath(wave, fill); fill.shader = null
            fill.color = 0x66FFFFFF
            val rise = phase * 18 * dn
            c.drawCircle(w * 0.38f, maxOf(level + 6 * dn, bottom - 14 * dn - rise), 2.5f * dn, fill)
            c.drawCircle(w * 0.58f, maxOf(level + 6 * dn, bottom - 26 * dn - rise * 0.7f), 2f * dn, fill)
        }
        c.restore()
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f * dn; color = outline }
        c.drawPath(shape, stroke)
        stroke.strokeWidth = 3f * dn; stroke.strokeCap = Paint.Cap.ROUND; stroke.color = (outline and 0xFFFFFF) or 0x55000000
        c.drawLine(inset + 9 * dn, top + 10 * dn, inset + 13 * dn, bottom - 20 * dn, stroke)
        return b
    }

    /** Monday to Sunday: ticked circles for trained days, an outline for today, letters below. */
    fun week(context: Context, wDp: Int, trained: List<Boolean>, today: Int, on: Int, onTick: Int, off: Int, letters: Int, maxDp: Float = 34f): Bitmap {
        val size = minOf(wDp / 7f - 6, maxDp).coerceIn(18f, 34f)
        val (b, dn) = bmp(context, wDp, (size + 22).toInt()); val c = Canvas(b)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG); val r = size * dn / 2
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12 * dn; textAlign = Paint.Align.CENTER }
        val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = onTick; style = Paint.Style.STROKE; strokeWidth = 2.2f * dn; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        "MTWTFSS".forEachIndexed { i, ch ->
            val cx = r + i * (b.width - 2 * r) / 6; val u = r / 15
            paint.style = Paint.Style.FILL; paint.color = if (trained[i]) on else off
            c.drawCircle(cx, r, r, paint)
            if (trained[i]) c.drawPath(Path().apply { moveTo(cx - 6 * u, r); lineTo(cx - 1.5f * u, r + 4.5f * u); lineTo(cx + 6.5f * u, r - 4.5f * u) }, tick)
            else if (i == today) { paint.style = Paint.Style.STROKE; paint.strokeWidth = 2 * dn; paint.color = on; c.drawCircle(cx, r, r - dn, paint) }
            text.color = if (i == today) on else letters; text.isFakeBoldText = i == today
            c.drawText(ch.toString(), cx, b.height - 4 * dn, text)
        }
        return b
    }
}

/** Widget-only settings and small state: hide numbers, the last glass for undo, when data was last read. */
internal object WidgetPrefs {
    private fun prefs(c: Context) = c.getSharedPreferences("widget_prefs", Context.MODE_PRIVATE)
    private const val UNDO_WINDOW_MS = 5 * 60_000L

    fun hideNumbers(c: Context) = prefs(c).getBoolean("hide_numbers", false)
    fun setHideNumbers(c: Context, hide: Boolean) { prefs(c).edit().putBoolean("hide_numbers", hide).apply(); WidgetKit.refreshAll(c) }

    fun rememberGlass(c: Context, id: Long, ml: Int) =
        prefs(c).edit().putLong("undo_id", id).putInt("undo_ml", ml).putLong("undo_at", System.currentTimeMillis())
            .putString("undo_account", c.container.localStorageNamespace).apply()
    /** The water entry the widget just added, while it can still be undone: (id, ml). */
    fun pendingUndo(c: Context): Pair<Long, Int>? {
        val p = prefs(c); val id = p.getLong("undo_id", 0)
        if (!canUndoGlass(id, p.getLong("undo_at", 0), p.getString("undo_account", null), c.container.localStorageNamespace,
                System.currentTimeMillis(), UNDO_WINDOW_MS)) return null
        return id to p.getInt("undo_ml", 0)
    }
    fun clearUndo(c: Context) = prefs(c).edit().remove("undo_id").apply()

    fun lastValues(c: Context, key: String, n: Int): List<Float> =
        prefs(c).getString("anim_$key", null)?.split(",")?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == n } ?: List(n) { 0f }
    fun saveValues(c: Context, key: String, v: List<Float>) = prefs(c).edit().putString("anim_$key", v.joinToString(",")).apply()

    fun markUpdated(c: Context) = prefs(c).edit().putLong("last_ok", System.currentTimeMillis()).apply()
    fun lastUpdated(c: Context) = prefs(c).getLong("last_ok", 0).takeIf { it > 0 }

    /** Wakes the widgets just after midnight so the new day starts at zero without opening the app. */
    fun scheduleMidnight(c: Context) {
        val am = c.getSystemService(android.app.AlarmManager::class.java) ?: return
        val at = LocalDate.now().plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() + 60_000
        val pi = PendingIntent.getBroadcast(c, 13,
            Intent(c, WidgetWaterReceiver::class.java).setAction(FitDecodedWidgetProvider.ACTION_MIDNIGHT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        runCatching { am.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, pi) }
    }
}
