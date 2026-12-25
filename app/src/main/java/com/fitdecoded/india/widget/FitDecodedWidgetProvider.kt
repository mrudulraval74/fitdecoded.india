package com.fitdecoded.india.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
import com.fitdecoded.india.ui.screens.home.defaultMeal
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Adaptive Light/Dark Android home-screen widget showing today's calories remaining, protein,
 * water, active streak, and one-tap +Water, Snap Meal, and Train quick actions.
 */
class FitDecodedWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        context.applicationContext.container.appScope.launch(Dispatchers.IO) {
            try {
                updateWidgets(context.applicationContext, appWidgetManager, appWidgetIds)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_WATER_250 = "com.fitdecoded.india.widget.ACTION_WATER_250"

        fun refreshAll(context: Context) {
            val appCtx = context.applicationContext
            val mgr = AppWidgetManager.getInstance(appCtx)
            val ids = mgr.getAppWidgetIds(ComponentName(appCtx, FitDecodedWidgetProvider::class.java))
            if (ids.isEmpty()) return
            appCtx.container.appScope.launch(Dispatchers.IO) {
                runCatching { updateWidgets(appCtx, mgr, ids) }
            }
        }

        private suspend fun updateWidgets(context: Context, mgr: AppWidgetManager, ids: IntArray) {
            val c = context.container
            val today = Dates.today()
            val totals = c.repo.mealDao.observeDayTotals(today).firstOrNull()
            val targets = c.repo.targets.firstOrNull()
            val settings = c.settings.current()
            val waterMl = c.repo.lifestyleDao.observeWaterTotal(today).firstOrNull() ?: 0
            val trainedToday = c.repo.sessionDao.observeCompletedOn(today).firstOrNull()?.isNotEmpty() == true
            val openSession = c.repo.sessionDao.open()
            val activeKcal = c.repo.healthDao.observeRange(today, today).firstOrNull()
                ?.firstOrNull { it.type == "active_kcal" }?.value
            val activeDays = c.repo.activeDays(today)
            val streak = computeActiveStreak(today, activeDays)

            val calTarget = targets?.let { t ->
                AdaptiveCoach.effectiveDailyCalories(
                    baseKcal = t.calories,
                    trainedToday = trainedToday,
                    cyclingEnabled = settings.calorieCyclingEnabled,
                    cyclingBonusKcal = settings.calorieCyclingBonusKcal,
                    activeKcal = activeKcal,
                    activeCreditPct = settings.activeCalorieCreditPct,
                )
            }

            val kcal = totals?.kcal?.toInt() ?: 0
            val protein = totals?.protein?.toInt() ?: 0
            val pTarget = targets?.proteinG
            val wTarget = targets?.waterMl

            val openIntent = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val waterIntent = PendingIntent.getBroadcast(
                context, 1,
                Intent(context, WidgetWaterReceiver::class.java).setAction(ACTION_WATER_250),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val snapIntent = PendingIntent.getActivity(
                context, 2,
                Intent(context, MainActivity::class.java)
                    .putExtra("route", com.fitdecoded.india.ui.nav.R.SNAP)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val trainRoute = if (openSession != null) com.fitdecoded.india.ui.nav.R.SESSION else com.fitdecoded.india.ui.nav.R.TRAIN
            val trainIntent = PendingIntent.getActivity(
                context, 3,
                Intent(context, MainActivity::class.java)
                    .putExtra("route", trainRoute)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

            val calSubText = calTarget?.let {
                val rem = it - kcal
                if (rem >= 0) "$rem left · of $it" else "${-rem} over · of $it"
            } ?: "Calories"
            val badgeText = when {
                trainedToday && streak >= 2 -> "Trained ✓ · ${streak}d"
                trainedToday -> "Trained ✓"
                streak >= 2 -> "${streak}d streak"
                else -> null
            }

            // The widget is a Pro feature: free users see what it does and a tap opens the plans.
            if (!c.billing.isPro.value) {
                val proIntent = PendingIntent.getActivity(
                    context, 4,
                    Intent(context, MainActivity::class.java)
                        .putExtra("route", com.fitdecoded.india.ui.nav.R.PAYWALL)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                ids.forEach { id ->
                    val rv = RemoteViews(context.packageName, R.layout.widget_fitdecoded).apply {
                        setTextViewText(R.id.widget_kcal, "Pro widget")
                        setTextViewText(R.id.widget_kcal_sub, "Tap to unlock with FITDECODED Pro")
                        setTextViewText(R.id.widget_protein, "")
                        setTextViewText(R.id.widget_water, "–")
                        setTextViewText(R.id.widget_water_sub, "Water")
                        setTextViewText(R.id.widget_water_btn, "PRO")
                        setTextViewText(R.id.widget_train_btn, "PRO")
                        setViewVisibility(R.id.widget_streak, View.GONE)
                        listOf(R.id.widget_root, R.id.widget_water_btn, R.id.widget_snap_btn, R.id.widget_train_btn)
                            .forEach { setOnClickPendingIntent(it, proIntent) }
                    }
                    mgr.updateAppWidget(id, rv)
                }
                return
            }

            ids.forEach { id ->
                val rv = RemoteViews(context.packageName, R.layout.widget_fitdecoded).apply {
                    setTextViewText(R.id.widget_kcal, "$kcal kcal")
                    setTextViewText(R.id.widget_kcal_sub, calSubText)
                    setTextViewText(R.id.widget_protein, pTarget?.let { "$protein / ${it}g" } ?: "${protein}g")
                    setTextViewText(R.id.widget_water, Units.fmtWater(waterMl, settings.unitSystem))
                    setTextViewText(R.id.widget_water_sub, wTarget?.let { "of ${Units.fmtWater(it, settings.unitSystem)}" } ?: "Water")
                    setTextViewText(R.id.widget_water_btn, if (Units.isImperial(settings.unitSystem)) "+8 oz" else "+250 ml")
                    setTextViewText(R.id.widget_train_btn, if (openSession != null) "Resume" else "Train")
                    if (badgeText != null) {
                        setViewVisibility(R.id.widget_streak, View.VISIBLE)
                        setTextViewText(R.id.widget_streak, badgeText)
                    } else {
                        setViewVisibility(R.id.widget_streak, View.GONE)
                    }
                    setOnClickPendingIntent(R.id.widget_root, openIntent)
                    setOnClickPendingIntent(R.id.widget_water_btn, waterIntent)
                    setOnClickPendingIntent(R.id.widget_snap_btn, snapIntent)
                    setOnClickPendingIntent(R.id.widget_train_btn, trainIntent)
                }
                mgr.updateAppWidget(id, rv)
            }
        }
    }
}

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
                    .onFailure { t -> withContext(Dispatchers.Main) { Toast.makeText(appCtx, Translator.translate(friendlyMessage(t)), Toast.LENGTH_SHORT).show() } }
                FitDecodedWidgetProvider.refreshAll(appCtx)
            } finally {
                pending.finish()
            }
        }
    }
}
