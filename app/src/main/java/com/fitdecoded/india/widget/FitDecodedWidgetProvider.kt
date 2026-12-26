package com.fitdecoded.india.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import com.fitdecoded.india.MainActivity
import com.fitdecoded.india.R
import com.fitdecoded.india.container
import com.fitdecoded.india.domain.AdaptiveCoach
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.ui.components.friendlyMessage
import com.fitdecoded.india.ui.i18n.Translator
import com.fitdecoded.india.ui.screens.home.activeDays
import com.fitdecoded.india.ui.screens.home.computeActiveStreak
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import com.fitdecoded.india.ui.nav.R as Routes

/** Everything the widgets show, read once per refresh. */
internal data class WidgetData(
    val pro: Boolean,
    val locked: Boolean,
    val imperial: Boolean,
    val kcal: Int,
    val calTarget: Int?,
    val protein: Int,
    val proteinTarget: Int?,
    val waterMl: Int,
    val waterTarget: Int?,
    val trainedToday: Boolean,
    val openSession: String?,
    val weekDays: Int,
    val streak: Int,
) {
    fun water(ml: Int) = Units.fmtWater(ml, if (imperial) "imperial" else "metric")
    val waterStep get() = if (imperial) "+8 oz" else "+250 ml"
    val calLine: String
        get() = calTarget?.let { t -> val rem = t - kcal; if (rem >= 0) "$rem kcal left" else "${-rem} kcal over" }
            ?: if (kcal == 0) "Nothing logged yet" else "$kcal kcal eaten"
    val calSub: String get() = calTarget?.let { "$kcal of $it kcal" } ?: "Set targets in the app"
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
        val monday = LocalDate.ofEpochDay(today).with(DayOfWeek.MONDAY).toEpochDay()
        val week = c.repo.sessionDao.completedInRange(monday, today).map { it.epochDay }.distinct().size
        return WidgetData(
            pro = c.billing.isPro.value,
            locked = settings.biometricLock,
            imperial = Units.isImperial(settings.unitSystem),
            kcal = totals?.kcal?.toInt() ?: 0,
            calTarget = targets?.let { t ->
                AdaptiveCoach.effectiveDailyCalories(
                    baseKcal = t.calories, trainedToday = trainedToday,
                    cyclingEnabled = settings.calorieCyclingEnabled, cyclingBonusKcal = settings.calorieCyclingBonusKcal,
                    activeKcal = activeKcal, activeCreditPct = settings.activeCalorieCreditPct,
                )
            },
            protein = totals?.protein?.toInt() ?: 0,
            proteinTarget = targets?.proteinG,
            waterMl = c.repo.lifestyleDao.observeWaterTotal(today).firstOrNull() ?: 0,
            waterTarget = targets?.waterMl,
            trainedToday = trainedToday,
            openSession = c.repo.sessionDao.open()?.name,
            weekDays = week,
            streak = computeActiveStreak(today, c.repo.activeDays(today)),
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

    fun pct(value: Int, target: Int?) = if (target == null || target <= 0) 0 else (value * 100 / target).coerceIn(0, 100)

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
            }
        }
    }

    fun render(context: Context, mgr: AppWidgetManager, cls: Class<*>, id: Int, d: WidgetData) {
        val rv = when (cls) {
            WaterWidgetProvider::class.java -> water(context, d)
            WorkoutWidgetProvider::class.java -> workout(context, d)
            QuickLogWidgetProvider::class.java -> quickLog(context)
            else -> today(context, d, mgr.getAppWidgetOptions(id))
        }
        mgr.updateAppWidget(id, rv)
    }

    private const val LOCKED = "Locked · open the app"

    /** Small Today (free): calories left and water. Wider sizes (Pro) add protein, streak and actions. */
    private fun today(context: Context, d: WidgetData, opts: Bundle?): RemoteViews {
        val wide = (opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 250) >= 200
        if (!wide || !d.pro) return RemoteViews(context.packageName, R.layout.widget_today_small).apply {
            setTextViewText(R.id.ws_kcal, if (d.locked) "Today" else d.calLine)
            setTextViewText(R.id.ws_sub, if (d.locked) LOCKED else d.calSub)
            setProgressBar(R.id.ws_bar, 100, if (d.locked) 0 else pct(d.kcal, d.calTarget), false)
            setTextViewText(R.id.ws_water, if (d.locked) "" else "Water ${d.water(d.waterMl)}")
            setOnClickPendingIntent(R.id.ws_root, open(context, null, 0))
            if (wide && !d.pro) {
                setViewVisibility(R.id.ws_pro, View.VISIBLE)
                setOnClickPendingIntent(R.id.ws_pro, open(context, Routes.PAYWALL, 4))
            } else setViewVisibility(R.id.ws_pro, View.GONE)
        }
        val badge = when {
            d.trainedToday && d.streak >= 2 -> "Trained ✓ · ${d.streak}d"
            d.trainedToday -> "Trained ✓"
            d.streak >= 2 -> "${d.streak}d streak"
            else -> null
        }
        return RemoteViews(context.packageName, R.layout.widget_fitdecoded).apply {
            setTextViewText(R.id.widget_kcal, if (d.locked) "Today" else d.calLine)
            setTextViewText(R.id.widget_kcal_sub, if (d.locked) LOCKED else d.calSub)
            setTextViewText(R.id.widget_protein, if (d.locked) "–" else d.proteinTarget?.let { "${d.protein} / ${it}g" } ?: "${d.protein}g")
            setTextViewText(R.id.widget_water, if (d.locked) "–" else d.water(d.waterMl))
            setTextViewText(R.id.widget_water_sub, d.waterTarget?.let { "of ${d.water(it)}" } ?: "Water")
            setTextViewText(R.id.widget_water_btn, d.waterStep)
            setTextViewText(R.id.widget_train_btn, if (d.openSession != null) "Resume" else "Train")
            if (badge != null && !d.locked) {
                setViewVisibility(R.id.widget_streak, View.VISIBLE); setTextViewText(R.id.widget_streak, badge)
            } else setViewVisibility(R.id.widget_streak, View.GONE)
            setOnClickPendingIntent(R.id.widget_root, open(context, null, 0))
            setOnClickPendingIntent(R.id.widget_water_btn, addWater(context))
            setOnClickPendingIntent(R.id.widget_snap_btn, open(context, Routes.SNAP, 2))
            setOnClickPendingIntent(R.id.widget_train_btn, open(context, if (d.openSession != null) Routes.SESSION else Routes.TRAIN, 3))
        }
    }

    /** Water (free): today's water against the target, and one tap to add a glass. */
    private fun water(context: Context, d: WidgetData) = RemoteViews(context.packageName, R.layout.widget_water).apply {
        setTextViewText(R.id.ww_amount, if (d.locked) "Water" else d.water(d.waterMl))
        setTextViewText(R.id.ww_sub, if (d.locked) LOCKED else d.waterTarget?.let { "of ${d.water(it)}" } ?: "today")
        setProgressBar(R.id.ww_bar, 100, if (d.locked) 0 else pct(d.waterMl, d.waterTarget), false)
        setTextViewText(R.id.ww_add, d.waterStep)
        setOnClickPendingIntent(R.id.ww_root, open(context, Routes.WATER, 5))
        setOnClickPendingIntent(R.id.ww_add, addWater(context))
    }

    /** Workout (Pro): start or resume today's workout, and days trained this week. Free users get the count and a Pro link. */
    private fun workout(context: Context, d: WidgetData) = RemoteViews(context.packageName, R.layout.widget_workout).apply {
        setTextViewText(R.id.wk_status, when {
            d.locked -> "Workout"
            d.openSession != null -> d.openSession
            d.trainedToday -> "Done for today ✓"
            else -> "Ready to train"
        })
        setTextViewText(R.id.wk_sub, if (d.locked) LOCKED else "${d.weekDays} ${if (d.weekDays == 1) "day" else "days"} trained this week")
        val (label, route) = when {
            !d.pro -> "Unlock with Pro" to Routes.PAYWALL
            d.openSession != null -> "Resume" to Routes.SESSION
            else -> "Start workout" to Routes.TRAIN
        }
        setTextViewText(R.id.wk_btn, label)
        setOnClickPendingIntent(R.id.wk_btn, open(context, route, 6))
        setOnClickPendingIntent(R.id.wk_root, open(context, Routes.TRAIN, 7))
    }

    /** Quick log (free): one tap to each logging screen. */
    private fun quickLog(context: Context) = RemoteViews(context.packageName, R.layout.widget_quick_log).apply {
        setOnClickPendingIntent(R.id.ql_food, open(context, Routes.FUEL, 8))
        setOnClickPendingIntent(R.id.ql_snap, open(context, Routes.SNAP, 9))
        setOnClickPendingIntent(R.id.ql_water, addWater(context))
        setOnClickPendingIntent(R.id.ql_weight, open(context, Routes.WEIGHT, 10))
        setOnClickPendingIntent(R.id.ql_train, open(context, Routes.TRAIN, 11))
    }
}

/** Shared update logic: every FitDecoded widget reads the same data and draws its own layout. */
abstract class BaseFitWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        val appCtx = context.applicationContext
        appCtx.container.appScope.launch(Dispatchers.IO) {
            try {
                val data = WidgetKit.load(appCtx)
                appWidgetIds.forEach { WidgetKit.render(appCtx, appWidgetManager, this@BaseFitWidget.javaClass, it, data) }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle?) =
        onUpdate(context, mgr, intArrayOf(id))
}

/** Today widget: small size is free (calories left, water); wider sizes are Pro. */
class FitDecodedWidgetProvider : BaseFitWidget() {
    companion object {
        const val ACTION_WATER_250 = "com.fitdecoded.india.widget.ACTION_WATER_250"
        fun refreshAll(context: Context) = WidgetKit.refreshAll(context)
    }
}

class WaterWidgetProvider : BaseFitWidget()
class WorkoutWidgetProvider : BaseFitWidget()
class QuickLogWidgetProvider : BaseFitWidget()

/**
 * The widget's +250 ml button. Kept apart from the widget provider, which the launcher needs exported, so this
 * receiver can stay private to the app: no other app can send it a broadcast and add water to the user's log.
 */
class WidgetWaterReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != FitDecodedWidgetProvider.ACTION_WATER_250) return
        val pending = goAsync()
        val appCtx = context.applicationContext
        appCtx.container.appScope.launch(Dispatchers.IO) {
            try {
                val unitSys = runCatching { appCtx.container.settings.current().unitSystem }.getOrNull()
                val ml = if (Units.isImperial(unitSys)) 237 else 250
                runCatching { appCtx.container.repo.addWater(ml, Dates.today(), unitSys) }
                    .onSuccess { withContext(Dispatchers.Main) { Toast.makeText(appCtx, "Added ${Units.fmtWater(ml, unitSys)} water", Toast.LENGTH_SHORT).show() } }
                    .onFailure { t -> withContext(Dispatchers.Main) { Toast.makeText(appCtx, Translator.translate(friendlyMessage(t)), Toast.LENGTH_SHORT).show() } }
                FitDecodedWidgetProvider.refreshAll(appCtx)
            } finally {
                pending.finish()
            }
        }
    }
}
