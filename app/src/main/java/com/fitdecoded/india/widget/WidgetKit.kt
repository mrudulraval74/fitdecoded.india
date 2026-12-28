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
import kotlin.math.cos
import kotlin.math.sin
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
) {
    fun water(ml: Int) = Units.fmtWater(ml, if (imperial) "imperial" else "metric")
    val lockText get() = if (signedOut) "Sign in to see your day" else "Locked · open the app"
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
                setTextViewText(R.id.t_next, "Last updated $time"); setViewVisibility(R.id.t_next, View.VISIBLE)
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
        val rv = when (cls) {
            WaterWidgetProvider::class.java -> water(context, d, mgr.getAppWidgetOptions(id), id)
            WorkoutWidgetProvider::class.java -> workout(context, d, mgr.getAppWidgetOptions(id))
            QuickLogWidgetProvider::class.java -> quickLog(context, d)
            else -> today(context, d, mgr.getAppWidgetOptions(id), id)
        }
        mgr.updateAppWidget(id, rv)
        return animating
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
    }
    private fun pal(context: Context) =
        Pal((context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES)

    /** Big number, then "of 110 g" smaller and muted, as in the design. */
    private fun ofText(value: Int, target: Int?, p: Pal): CharSequence = SpannableStringBuilder().apply {
        append("$value", RelativeSizeSpan(1.6f), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(StyleSpan(android.graphics.Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(ForegroundColorSpan(p.text), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        append(target?.let { " of $it g" } ?: " g")
    }

    /** Today. Narrow: the ring (free). Wide: the full card with macros and buttons (Pro); free users get calories and one Pro link. */
    private fun today(context: Context, d: WidgetData, opts: Bundle?, id: Int): RemoteViews {
        val p = pal(context)
        val wDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)?.takeIf { it > 0 } ?: 250
        val hDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)?.takeIf { it > 0 } ?: 220
        val left = d.calTarget?.let { it - d.kcal }
        val ringFrac = frac(d.kcal, d.calTarget)

        if (wDp < 200) return RemoteViews(context.packageName, R.layout.widget_today_small).apply {
            // Three rings inside each other: calories (outside), protein (middle), water (inside).
            val now = if (d.locked) listOf(0f, 0f, 0f) else listOf(ringFrac, frac(d.protein, d.proteinTarget), frac(d.waterMl, d.waterTarget))
            val colors = listOf(if (left != null && left < 0) p.fat else p.on, p.protein, 0xFF4FC3F7.toInt())
            val before = WidgetPrefs.lastValues(context, "rings_$id", 3)
            WidgetPrefs.saveValues(context, "rings_$id", now)
            setImageViewBitmap(R.id.ws_ring, Draw.rings(context, 150, now.zip(colors), p.off))
            setViewVisibility(R.id.ws_anim, View.GONE); setViewVisibility(R.id.ws_ring, View.VISIBLE)
            // The rings sweep from where they were to where they are now.
            if (before.zip(now).any { (a, b) -> kotlin.math.abs(a - b) > 0.01f })
                playFrames(context, R.id.ws_anim, R.id.ws_ring, List(FRAMES) { i ->
                    Draw.rings(context, 150, before.zip(now).map { (a, b) -> ease(a, b, i) }.zip(colors), p.off)
                })
            when {
                d.locked -> { setTextViewText(R.id.ws_kcal, "–"); setTextViewText(R.id.ws_sub, if (d.signedOut) "Sign in" else "Locked") }
                left == null -> { setTextViewText(R.id.ws_kcal, n(d.kcal)); setTextViewText(R.id.ws_sub, "kcal eaten") }
                left >= 0 -> { setTextViewText(R.id.ws_kcal, n(left)); setTextViewText(R.id.ws_sub, "kcal left") }
                else -> { setTextViewText(R.id.ws_kcal, n(-left)); setTextViewText(R.id.ws_sub, "kcal over") }
            }
            setContentDescription(R.id.ws_root, if (left != null && !d.locked) "${n(left)} calories left of ${n(d.calTarget)}. Protein ${d.protein} of ${d.proteinTarget ?: 0} grams. Water ${d.water(d.waterMl)}${d.waterTarget?.let { " of " + d.water(it) } ?: ""}." else "FitDecoded Today")
            setOnClickPendingIntent(R.id.ws_root, open(context, null, 0))
        }

        // Wide, Pro, with targets and something logged: just the rings with one line each.
        if (d.pro && !d.locked && d.calTarget != null && d.kcal > 0) return RemoteViews(context.packageName, R.layout.widget_today_rings).apply {
            val now = listOf(ringFrac, frac(d.protein, d.proteinTarget), frac(d.waterMl, d.waterTarget))
            val colors = listOf(if (left != null && left < 0) p.fat else p.on, p.protein, 0xFF4FC3F7.toInt())
            val before = WidgetPrefs.lastValues(context, "wrings_$id", 3)
            WidgetPrefs.saveValues(context, "wrings_$id", now)
            setImageViewBitmap(R.id.tr_ring, Draw.rings(context, 120, now.zip(colors), p.off, strokeDp = 10f, gapDp = 4f))
            setViewVisibility(R.id.tr_anim, View.GONE); setViewVisibility(R.id.tr_ring, View.VISIBLE)
            if (before.zip(now).any { (a, b) -> kotlin.math.abs(a - b) > 0.01f })
                playFrames(context, R.id.tr_anim, R.id.tr_ring, List(FRAMES) { i ->
                    Draw.rings(context, 120, before.zip(now).map { (a, b) -> ease(a, b, i) }.zip(colors), p.off, strokeDp = 10f, gapDp = 4f)
                })
            setTextViewText(R.id.tr_kcal, "${n(kotlin.math.abs(left!!))} kcal ${if (left >= 0) "left" else "over"}")
            fun line(color: Int, name: String, value: String) = SpannableStringBuilder().apply {
                append("● ", ForegroundColorSpan(color), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                append(name, StyleSpan(android.graphics.Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                append("\n")
                append(value, ForegroundColorSpan(p.muted), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            setTextViewText(R.id.tr_cal, line(colors[0], "Calories", "${n(d.kcal)} / ${n(d.calTarget)} kcal"))
            setTextViewText(R.id.tr_pro, line(colors[1], "Protein", "${d.protein} / ${d.proteinTarget ?: 0} g"))
            setTextViewText(R.id.tr_wat, line(colors[2], "Water", "${d.water(d.waterMl)} / ${d.waterTarget?.let { d.water(it) } ?: "–"}"))
            setContentDescription(R.id.tr_root, "${n(kotlin.math.abs(left))} calories ${if (left >= 0) "left" else "over"} of ${n(d.calTarget)}. Protein ${d.protein} of ${d.proteinTarget ?: 0} grams. Water ${d.water(d.waterMl)}.")
            setOnClickPendingIntent(R.id.tr_root, open(context, null, 0))
        }

        return RemoteViews(context.packageName, R.layout.widget_fitdecoded).apply {
            val medium = hDp < 200
            val barW = (wDp - 32).coerceAtLeast(120)
            fun show(id: Int, on: Boolean) = setViewVisibility(id, if (on) View.VISIBLE else View.GONE)
            setTextViewTextSize(R.id.t_big, TypedValue.COMPLEX_UNIT_SP, 36f)
            setTextViewText(R.id.t_snap, "Snap meal")

            val morning = d.kcal == 0 && d.calTarget != null && !d.locked
            when {
                d.locked -> {
                    setTextViewText(R.id.t_big, "Today"); setTextViewText(R.id.t_label, d.lockText)
                }
                d.calTarget == null -> {
                    setTextViewText(R.id.t_big, n(d.kcal)); setTextViewText(R.id.t_label, "kcal eaten · set targets in the app")
                }
                morning -> {
                    val meal = (d.nextMeal ?: MealType.BREAKFAST).short()
                    // Medium height: the question on one smaller line, or the Snap / Search / water buttons were cut off
                    // at the bottom (found in FIT-54 testing: two 28sp lines + label + 48dp buttons is ~190dp).
                    if (medium) {
                        setTextViewTextSize(R.id.t_big, TypedValue.COMPLEX_UNIT_SP, 22f)
                        setTextViewText(R.id.t_big, if (d.nextMeal == null) "What did you eat?" else "What was $meal?")
                    } else {
                        setTextViewTextSize(R.id.t_big, TypedValue.COMPLEX_UNIT_SP, 28f)
                        setTextViewText(R.id.t_big, "What was\n$meal?".let { if (d.nextMeal == null) "What did\nyou eat?" else it })
                    }
                    setTextViewText(R.id.t_label, "${n(d.calTarget)} kcal to enjoy today")
                    setTextViewText(R.id.t_snap, "Snap")
                }
                left!! >= 0 -> { setTextViewText(R.id.t_big, n(left)); setTextViewText(R.id.t_label, "kcal left today") }
                else -> { setTextViewText(R.id.t_big, n(-left)); setTextViewText(R.id.t_label, "kcal over today") }
            }
            setContentDescription(R.id.t_big, if (left != null && !d.locked) "${n(left)} calories left of ${n(d.calTarget)}" else null)

            val pLeft = d.proteinTarget?.let { it - d.protein }
            val next = when {
                pLeft == null -> null
                pLeft <= 0 -> "Protein ${d.protein} g, goal reached"
                d.nextMeal != null -> "Next: ${d.nextMeal.short()} with ${pLeft.coerceAtMost(40)} g protein"
                else -> "$pLeft g protein to go"
            }
            setTextViewText(R.id.t_next, next ?: "")

            val free = !d.pro
            val showMain = !d.locked && !morning && d.calTarget != null
            show(R.id.t_bowl, (!free && !medium) || morning)
            // Medium size: the three rings (calories, protein, water) top right, where the bowl would be.
            val rings = medium && !morning && !d.locked && !free && d.calTarget != null
            show(R.id.t_rings, rings); show(R.id.t_rings_anim, false)
            val dnT = context.resources.displayMetrics.density
            // Keep protein, carbs and fat clear of the rings.
            setViewPadding(R.id.t_macros, 0, 0, if (rings) (84 * dnT).toInt() else 0, 0)
            if (rings) {
                val now = listOf(ringFrac, frac(d.protein, d.proteinTarget), frac(d.waterMl, d.waterTarget))
                val colors = listOf(if (left != null && left < 0) p.fat else p.on, p.protein, 0xFF4FC3F7.toInt())
                val before = WidgetPrefs.lastValues(context, "trings_$id", 3)
                WidgetPrefs.saveValues(context, "trings_$id", now)
                setImageViewBitmap(R.id.t_rings, Draw.rings(context, 72, now.zip(colors), p.off, strokeDp = 6f, gapDp = 3f))
                if (before.zip(now).any { (a, b) -> kotlin.math.abs(a - b) > 0.01f })
                    playFrames(context, R.id.t_rings_anim, R.id.t_rings, List(FRAMES) { i ->
                        Draw.rings(context, 72, before.zip(now).map { (a, b) -> ease(a, b, i) }.zip(colors), p.off, strokeDp = 6f, gapDp = 3f)
                    })
            }
            show(R.id.t_next, showMain && !free && !medium && next != null)
            show(R.id.t_bar, showMain && (!medium || free))
            // Medium height: number and "kcal left" on one line, so protein, carbs and fat fit below.
            if (medium && !morning && showMain && !free) {
                setTextViewTextSize(R.id.t_big, TypedValue.COMPLEX_UNIT_SP, 30f)
                setTextViewText(R.id.t_big, if (left!! >= 0) "${n(left)} kcal left" else "${n(-left)} kcal over")
                show(R.id.t_label, false)
            } else show(R.id.t_label, true)
            show(R.id.t_macros, showMain && !free)
            show(R.id.t_buttons, !free && (!medium || morning))
            show(R.id.t_pro, free)
            if (showMain) setImageViewBitmap(R.id.t_bar, Draw.segments(context, barW, 22, if (left != null && left < 0) 1f else ringFrac, 44,
                if (left != null && left < 0) p.fat else p.on, p.off))
            if (showMain && !free) {
                val mw = ((barW - 24) / 3).coerceAtLeast(40)
                val valSp = if (medium) 11f else 13f
                listOf(R.id.t_p_val, R.id.t_c_val, R.id.t_f_val).forEach { setTextViewTextSize(it, TypedValue.COMPLEX_UNIT_SP, valSp) }
                setTextViewText(R.id.t_p_val, ofText(d.protein, d.proteinTarget, p))
                setTextViewText(R.id.t_c_val, ofText(d.carbs, d.carbTarget, p))
                setTextViewText(R.id.t_f_val, ofText(d.fat, d.fatTarget, p))
                setImageViewBitmap(R.id.t_p_bar, Draw.line(context, mw, 5, frac(d.protein, d.proteinTarget), p.protein, p.off))
                setImageViewBitmap(R.id.t_c_bar, Draw.line(context, mw, 5, frac(d.carbs, d.carbTarget), p.carbs, p.off))
                setImageViewBitmap(R.id.t_f_bar, Draw.line(context, mw, 5, frac(d.fat, d.fatTarget), p.fat, p.off))
            }
            val streakText = when {
                d.trainedToday && d.streak >= 2 -> "${d.streak}-day streak · trained today ✓"
                d.trainedToday -> "Trained today ✓"
                d.streak >= 2 -> "${d.streak}-day streak"
                else -> null
            }
            setTextViewText(R.id.t_streak, streakText ?: "")
            show(R.id.t_streak, showMain && !free && !medium && streakText != null)
            setTextViewText(R.id.t_water, d.waterButton)
            setContentDescription(R.id.t_water, d.waterButtonDescription)
            setOnClickPendingIntent(R.id.t_water, if (d.signedOut) open(context, null, 0) else addWater(context))
            setOnClickPendingIntent(R.id.t_root, open(context, if (d.calTarget == null && !d.locked) Routes.TARGETS else null, 0))
            setOnClickPendingIntent(R.id.t_snap, open(context, Routes.SNAP, 2))
            setOnClickPendingIntent(R.id.t_search, open(context, Routes.FUEL, 3))
            setOnClickPendingIntent(R.id.t_pro, open(context, Routes.PAYWALL, 4))
        }
    }

    private fun MealType.short() = when (this) {
        MealType.MORNING_SNACK, MealType.EVENING_SNACK -> "snack"
        else -> label.lowercase()
    }

    /** Water (free): today's amount and a one-tap glass. */
    private fun water(context: Context, d: WidgetData, opts: Bundle?, id: Int) = RemoteViews(context.packageName, R.layout.widget_water).apply {
        val wDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)?.takeIf { it > 0 } ?: 150
        val hDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)?.takeIf { it > 0 } ?: 150
        val short = hDp < 140
        val wide = wDp >= 180
        val f = if (d.locked) 0f else frac(d.waterMl, d.waterTarget)
        // Narrow (2 cells): no glass, so the amount and button get the whole width. 3+ cells: a big glass on the right.
        // 3+ cells: a big glass on the right. 2 cells: a smaller glass top right, beside the amount.
        val glass = !short && wDp >= 180
        val smallGlass = !short && !glass
        setViewVisibility(R.id.ww_glass, if (glass) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.ww_glass_small, if (smallGlass) View.VISIBLE else View.GONE)
        if (glass) setImageViewBitmap(R.id.ww_glass, Draw.glass(context, 68, 128, f))
        if (smallGlass) setImageViewBitmap(R.id.ww_glass_small, Draw.glass(context, 44, 84, f))
        setViewVisibility(R.id.ww_anim, View.GONE); setViewVisibility(R.id.ww_anim_small, View.GONE)
        // The water rises from the old level to the new one, with a moving wave.
        val was = WidgetPrefs.lastValues(context, "water_$id", 1)[0]
        WidgetPrefs.saveValues(context, "water_$id", listOf(f))
        if ((glass || smallGlass) && kotlin.math.abs(was - f) > 0.005f) {
            val (gw, gh) = if (glass) 68 to 128 else 44 to 84
            playFrames(context, if (glass) R.id.ww_anim else R.id.ww_anim_small, if (glass) R.id.ww_glass else R.id.ww_glass_small,
                List(FRAMES) { i -> Draw.glass(context, gw, gh, ease(was, f, i), phase = i / FRAMES.toFloat()) })
        }
        val dn = context.resources.displayMetrics.density
        setViewPadding(R.id.ww_col, (14 * dn).toInt(), (14 * dn).toInt(), ((if (glass) 92 else if (smallGlass) 60 else 14) * dn).toInt(), (14 * dn).toInt())
        setViewVisibility(R.id.ww_sub, if (short) View.GONE else View.VISIBLE)
        val toGo = d.waterTarget?.let { it - d.waterMl }
        setTextViewText(R.id.ww_left, when {
            toGo == null -> ""
            toGo > 0 -> "${d.water(toGo)} to go"
            else -> "Goal reached ✓"
        })
        setViewVisibility(R.id.ww_left, if (wide && !short && !d.locked && toGo != null) View.VISIBLE else View.GONE)
        setTextViewText(R.id.ww_amount, if (d.locked) "Water" else d.water(d.waterMl))
        setTextViewText(R.id.ww_sub, when {
            d.locked -> d.lockText
            d.undoMl != null -> SpannableStringBuilder().append("↶ Undo", StyleSpan(android.graphics.Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            else -> d.waterTarget?.let { "of ${d.water(it)}" } ?: "today"
        })
        // While the last glass can be undone, the line under the amount becomes a clear Undo button.
        if (d.undoMl != null && !d.locked) {
            setTextViewTextSize(R.id.ww_sub, TypedValue.COMPLEX_UNIT_SP, 17f)
            setTextColor(R.id.ww_sub, 0xFF6AC5F2.toInt())
        } else {
            setTextViewTextSize(R.id.ww_sub, TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(R.id.ww_sub, 0xFFC9D1D6.toInt())
        }
        if (d.undoMl != null) {
            val undo = PendingIntent.getBroadcast(context, 12,
                Intent(context, WidgetWaterReceiver::class.java).setAction(FitDecodedWidgetProvider.ACTION_WATER_UNDO),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            setOnClickPendingIntent(R.id.ww_amount, undo); setOnClickPendingIntent(R.id.ww_sub, undo)
            setContentDescription(R.id.ww_amount, "Undo the last ${d.water(d.undoMl)}"); setContentDescription(R.id.ww_sub, "Undo the last ${d.water(d.undoMl)}")
        } else {
            setOnClickPendingIntent(R.id.ww_amount, open(context, Routes.WATER, 5))
            setOnClickPendingIntent(R.id.ww_sub, open(context, Routes.WATER, 5))
        }
        setTextViewText(R.id.ww_add, d.waterButton)
        setContentDescription(R.id.ww_add, d.waterButtonDescription)
        setOnClickPendingIntent(R.id.ww_root, open(context, Routes.WATER, 5))
        setOnClickPendingIntent(R.id.ww_add, if (d.signedOut) open(context, null, 0) else addWater(context))
    }

    /** Workout (Pro): today's planned day with Start, or the running workout with its timer and sets. */
    private fun workout(context: Context, d: WidgetData, opts: Bundle?) = RemoteViews(context.packageName, R.layout.widget_workout).apply {
        val short = (opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)?.takeIf { it > 0 } ?: 160) < 130
        val lime = 0xFFB9F36B.toInt(); val off = 0xFF2F3A3E.toInt()
        val s = d.session
        val live = s != null && !d.locked
        setViewVisibility(R.id.wk_timer, if (live) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.wk_title, if (live) View.GONE else View.VISIBLE)
        setViewVisibility(R.id.wk_foot, if (live && !short) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.wk_strip, if (short) View.GONE else View.VISIBLE)
        if (live) {
            setChronometer(R.id.wk_timer, SystemClock.elapsedRealtime() - s!!.activeMs, null, s.running)
            setTextViewText(R.id.wk_sub, "${s.name} is ${if (s.running) "running" else "paused"}")
            setImageViewBitmap(R.id.wk_strip, Draw.segments(context, 300, 30, if (s.setsTotal == 0) 0f else s.setsDone.toFloat() / s.setsTotal,
                s.setsTotal.coerceIn(1, 30), lime, off, gapDp = 6f, radiusDp = 6f))
            setTextViewText(R.id.wk_done, "${s.setsDone} of ${s.setsTotal} sets done")
            setTextViewText(R.id.wk_next, s.nextExercise?.let { "Next: $it" } ?: "")
        } else {
            val p = d.planned
            setTextViewText(R.id.wk_title, when {
                d.locked -> "Workout"
                d.trainedToday -> "Done for today"
                p != null -> p.name
                else -> "Ready to train"
            })
            setTextViewText(R.id.wk_sub, when {
                d.locked -> d.lockText
                d.trainedToday -> "${d.weekDays} ${if (d.weekDays == 1) "day" else "days"} trained this week"
                p != null -> "${p.exercises} exercises, ${p.minutes} min"
                else -> "Make a plan in the app"
            })
            setImageViewBitmap(R.id.wk_strip, Draw.week(context, 300, 52, if (d.locked) List(7) { false } else d.week, d.todayIndex, lime, 0xFF2F3437.toInt()))
        }
        val (label, route) = when {
            d.signedOut -> "Sign in" to null
            !d.pro -> "Pro" to Routes.PAYWALL
            s != null -> "Resume" to Routes.SESSION
            d.trainedToday -> "Open" to Routes.TRAIN
            else -> "Start" to Routes.TRAIN
        }
        setTextViewText(R.id.wk_btn, label)
        val p = d.planned
        val startNow = d.pro && s == null && !d.trainedToday && p != null
        if (startNow) setOnClickPendingIntent(R.id.wk_btn, PendingIntent.getActivity(context, 14,
            Intent(context, MainActivity::class.java).putExtra(EXTRA_START_DAY, p!!.id).putExtra(EXTRA_START_NAME, p.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        else setOnClickPendingIntent(R.id.wk_btn, open(context, route, 6))
        setContentDescription(R.id.wk_btn, if (d.signedOut) "Open the app to sign in" else if (!d.pro) "Unlock the workout widget with Pro" else "$label workout")
        setOnClickPendingIntent(R.id.wk_root, open(context, if (s != null) Routes.SESSION else Routes.TRAIN, 7))
    }

    /** Quick log (free): one tap to each logging screen. */
    private fun quickLog(context: Context, d: WidgetData) = RemoteViews(context.packageName, R.layout.widget_quick_log).apply {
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

    /** A gauge of short dashes on a 270° arc. */
    fun ring(context: Context, sizeDp: Int, frac: Float, on: Int, off: Int): Bitmap {
        val (b, dn) = bmp(context, sizeDp, sizeDp); val c = Canvas(b)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 5f * dn; strokeCap = Paint.Cap.ROUND }
        val cx = b.width / 2f; val cy = b.height / 2f
        val rOut = b.width / 2f - 4 * dn; val rIn = rOut - 16 * dn
        val n = 36; val filled = Math.round(frac * n)
        repeat(n) { i ->
            val a = Math.toRadians(135.0 + 270.0 * i / (n - 1))
            paint.color = if (i < filled) on else off
            c.drawLine(cx + (rIn * cos(a)).toFloat(), cy + (rIn * sin(a)).toFloat(), cx + (rOut * cos(a)).toFloat(), cy + (rOut * sin(a)).toFloat(), paint)
        }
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
    fun glass(context: Context, wDp: Int, hDp: Int, frac: Float, phase: Float = 0f): Bitmap {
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
        fill.color = 0x22FFFFFF; c.drawRect(0f, 0f, w, h, fill)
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
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f * dn; color = 0xCCFFFFFF.toInt() }
        c.drawPath(shape, stroke)
        stroke.strokeWidth = 3f * dn; stroke.color = 0x55FFFFFF
        c.drawLine(inset + 9 * dn, top + 10 * dn, inset + 13 * dn, bottom - 20 * dn, stroke)
        return b
    }

    /** Monday to Sunday: ticked squares for trained days, an outline for today, letters below. */
    fun week(context: Context, wDp: Int, hDp: Int, trained: List<Boolean>, today: Int, lime: Int, off: Int): Bitmap {
        val (b, dn) = bmp(context, wDp, hDp); val c = Canvas(b)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val gap = 8 * dn; val boxH = 32 * dn
        val w = (b.width - gap * 6) / 7
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 13 * dn; textAlign = Paint.Align.CENTER }
        val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF10151A.toInt(); style = Paint.Style.STROKE; strokeWidth = 2.2f * dn; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        "MTWTFSS".forEachIndexed { i, ch ->
            val x = i * (w + gap); val r = RectF(x, 0f, x + w, boxH)
            if (trained[i]) {
                paint.style = Paint.Style.FILL; paint.color = lime; c.drawRoundRect(r, 8 * dn, 8 * dn, paint)
                val cx = r.centerX(); val cy = r.centerY()
                c.drawPath(Path().apply { moveTo(cx - 6 * dn, cy); lineTo(cx - 1.5f * dn, cy + 4.5f * dn); lineTo(cx + 6.5f * dn, cy - 4.5f * dn) }, tick)
            } else if (i == today) {
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 2 * dn; paint.color = lime
                c.drawRoundRect(RectF(r.left + dn, r.top + dn, r.right - dn, r.bottom - dn), 8 * dn, 8 * dn, paint)
            } else {
                paint.style = Paint.Style.FILL; paint.color = off; c.drawRoundRect(r, 8 * dn, 8 * dn, paint)
            }
            c.drawText(ch.toString(), r.centerX(), b.height - 3 * dn, text)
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
