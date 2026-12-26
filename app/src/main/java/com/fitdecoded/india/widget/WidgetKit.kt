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
internal data class PlannedDay(val name: String, val exercises: Int, val minutes: Int)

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
) {
    fun water(ml: Int) = Units.fmtWater(ml, if (imperial) "imperial" else "metric")
    val waterStep get() = if (imperial) "+ 8 oz" else "+ 250 ml"
    val weekDays get() = week.count { it }
}

internal object WidgetKit {
    suspend fun load(context: Context): WidgetData {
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
                    PlannedDay(d.name, ex.size, ((secs / 60 + 4) / 5 * 5).coerceAtLeast(5))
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
                jobs.forEach { (cls, ids) -> ids.forEach { id -> render(appCtx, mgr, cls, id, data) } }
                WidgetPrefs.markUpdated(appCtx)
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

    fun render(context: Context, mgr: AppWidgetManager, cls: Class<*>, id: Int, d: WidgetData) {
        val rv = when (cls) {
            WaterWidgetProvider::class.java -> water(context, d)
            WorkoutWidgetProvider::class.java -> workout(context, d, mgr.getAppWidgetOptions(id))
            QuickLogWidgetProvider::class.java -> quickLog(context)
            else -> today(context, d, mgr.getAppWidgetOptions(id))
        }
        mgr.updateAppWidget(id, rv)
    }

    private const val LOCKED = "Locked · open the app"
    private fun n(v: Int) = "%,d".format(v)

    // ---- Colours for the drawn parts, following light and dark mode ----
    private class Pal(night: Boolean) {
        val on = if (night) 0xFFB9F36B.toInt() else 0xFF3F7F0B.toInt()
        val off = if (night) 0xFF2B393C.toInt() else 0xFFE3E8E5.toInt()
        val protein = if (night) 0xFF9BE15D.toInt() else 0xFF4E9A16.toInt()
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
    private fun today(context: Context, d: WidgetData, opts: Bundle?): RemoteViews {
        val p = pal(context)
        val wDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)?.takeIf { it > 0 } ?: 250
        val hDp = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)?.takeIf { it > 0 } ?: 220
        val left = d.calTarget?.let { it - d.kcal }
        val ringFrac = frac(d.kcal, d.calTarget)

        if (wDp < 200) return RemoteViews(context.packageName, R.layout.widget_today_small).apply {
            setImageViewBitmap(R.id.ws_ring, Draw.ring(context, 150, ringFrac, if (left != null && left < 0) p.fat else p.on, p.off))
            when {
                d.locked -> { setTextViewText(R.id.ws_kcal, "–"); setTextViewText(R.id.ws_sub, "Locked") }
                left == null -> { setTextViewText(R.id.ws_kcal, n(d.kcal)); setTextViewText(R.id.ws_sub, "kcal eaten") }
                left >= 0 -> { setTextViewText(R.id.ws_kcal, n(left)); setTextViewText(R.id.ws_sub, "kcal left") }
                else -> { setTextViewText(R.id.ws_kcal, n(-left)); setTextViewText(R.id.ws_sub, "kcal over") }
            }
            setContentDescription(R.id.ws_root, if (left != null && !d.locked) "${n(left)} calories left of ${n(d.calTarget)}" else "FitDecoded Today")
            setOnClickPendingIntent(R.id.ws_root, open(context, null, 0))
        }

        return RemoteViews(context.packageName, R.layout.widget_fitdecoded).apply {
            val medium = hDp < 200
            val barW = (wDp - 32).coerceAtLeast(120)
            fun show(id: Int, on: Boolean) = setViewVisibility(id, if (on) View.VISIBLE else View.GONE)
            setTextViewTextSize(R.id.t_big, TypedValue.COMPLEX_UNIT_SP, 52f)
            setTextViewText(R.id.t_snap, "Snap meal")

            val morning = d.kcal == 0 && d.calTarget != null && !d.locked
            when {
                d.locked -> {
                    setTextViewText(R.id.t_big, "Today"); setTextViewText(R.id.t_label, LOCKED)
                }
                d.calTarget == null -> {
                    setTextViewText(R.id.t_big, n(d.kcal)); setTextViewText(R.id.t_label, "kcal eaten · set targets in the app")
                }
                morning -> {
                    setTextViewTextSize(R.id.t_big, TypedValue.COMPLEX_UNIT_SP, 34f)
                    val meal = (d.nextMeal ?: MealType.BREAKFAST).short()
                    setTextViewText(R.id.t_big, "What was\n$meal?".let { if (d.nextMeal == null) "What did\nyou eat?" else it })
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
            show(R.id.t_bowl, !free || morning)
            show(R.id.t_next, showMain && !free && !medium && next != null)
            show(R.id.t_bar, showMain)
            show(R.id.t_macros, showMain && !free)
            show(R.id.t_buttons, !free && (!medium || morning))
            show(R.id.t_pro, free)
            if (showMain) setImageViewBitmap(R.id.t_bar, Draw.segments(context, barW, 22, if (left != null && left < 0) 1f else ringFrac, 44,
                if (left != null && left < 0) p.fat else p.on, p.off))
            if (showMain && !free) {
                val mw = ((barW - 24) / 3).coerceAtLeast(40)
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
            setTextViewText(R.id.t_water, d.waterStep)
            setContentDescription(R.id.t_water, "Add ${d.waterStep.removePrefix("+ ")} of water")
            setOnClickPendingIntent(R.id.t_water, addWater(context))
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
    private fun water(context: Context, d: WidgetData) = RemoteViews(context.packageName, R.layout.widget_water).apply {
        setTextViewText(R.id.ww_amount, if (d.locked) "Water" else d.water(d.waterMl))
        setTextViewText(R.id.ww_sub, when {
            d.locked -> LOCKED
            d.undoMl != null -> "Added ${d.water(d.undoMl)} · tap to undo"
            else -> d.waterTarget?.let { "of ${d.water(it)}" } ?: "today"
        })
        if (d.undoMl != null) {
            val undo = PendingIntent.getBroadcast(context, 12,
                Intent(context, WidgetWaterReceiver::class.java).setAction(FitDecodedWidgetProvider.ACTION_WATER_UNDO),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            setOnClickPendingIntent(R.id.ww_amount, undo); setOnClickPendingIntent(R.id.ww_sub, undo)
            setContentDescription(R.id.ww_amount, "Undo the last ${d.water(d.undoMl)}")
        } else {
            setOnClickPendingIntent(R.id.ww_amount, open(context, Routes.WATER, 5))
            setOnClickPendingIntent(R.id.ww_sub, open(context, Routes.WATER, 5))
        }
        setTextViewText(R.id.ww_add, d.waterStep)
        setContentDescription(R.id.ww_add, "Add ${d.waterStep.removePrefix("+ ")} of water")
        setOnClickPendingIntent(R.id.ww_root, open(context, Routes.WATER, 5))
        setOnClickPendingIntent(R.id.ww_add, addWater(context))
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
                d.locked -> LOCKED
                d.trainedToday -> "${d.weekDays} ${if (d.weekDays == 1) "day" else "days"} trained this week"
                p != null -> "${p.exercises} exercises, ${p.minutes} min"
                else -> "Make a plan in the app"
            })
            setImageViewBitmap(R.id.wk_strip, Draw.week(context, 300, 52, if (d.locked) List(7) { false } else d.week, d.todayIndex, lime, 0xFF2F3437.toInt()))
        }
        val (label, route) = when {
            !d.pro -> "Pro" to Routes.PAYWALL
            s != null -> "Resume" to Routes.SESSION
            d.trainedToday -> "Open" to Routes.TRAIN
            else -> "Start" to Routes.TRAIN
        }
        setTextViewText(R.id.wk_btn, label)
        setContentDescription(R.id.wk_btn, if (!d.pro) "Unlock the workout widget with Pro" else "$label workout")
        setOnClickPendingIntent(R.id.wk_btn, open(context, route, 6))
        setOnClickPendingIntent(R.id.wk_root, open(context, if (s != null) Routes.SESSION else Routes.TRAIN, 7))
    }

    /** Quick log (free): one tap to each logging screen. */
    private fun quickLog(context: Context) = RemoteViews(context.packageName, R.layout.widget_quick_log).apply {
        setOnClickPendingIntent(R.id.ql_snap, open(context, Routes.SNAP, 9))
        setOnClickPendingIntent(R.id.ql_food, open(context, Routes.FUEL, 8))
        setOnClickPendingIntent(R.id.ql_water, addWater(context))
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
        prefs(c).edit().putLong("undo_id", id).putInt("undo_ml", ml).putLong("undo_at", System.currentTimeMillis()).apply()
    /** The water entry the widget just added, while it can still be undone: (id, ml). */
    fun pendingUndo(c: Context): Pair<Long, Int>? {
        val p = prefs(c); val id = p.getLong("undo_id", 0)
        if (id == 0L || System.currentTimeMillis() - p.getLong("undo_at", 0) > UNDO_WINDOW_MS) return null
        return id to p.getInt("undo_ml", 0)
    }
    fun clearUndo(c: Context) = prefs(c).edit().remove("undo_id").apply()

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
