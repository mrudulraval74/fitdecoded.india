package com.fitdecoded.india.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.fitdecoded.india.MainActivity
import com.fitdecoded.india.R
import com.fitdecoded.india.container
import com.fitdecoded.india.domain.AdaptiveCoach
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * Android home-screen widget showing today's calories, protein, and water with a one-tap +250 ml quick action.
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

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WATER_250) {
            val pending = goAsync()
            val appCtx = context.applicationContext
            appCtx.container.appScope.launch(Dispatchers.IO) {
                try {
                    runCatching { appCtx.container.repo.addWater(250, Dates.today()) }
                    val mgr = AppWidgetManager.getInstance(appCtx)
                    val ids = mgr.getAppWidgetIds(ComponentName(appCtx, FitDecodedWidgetProvider::class.java))
                    if (ids.isNotEmpty()) updateWidgets(appCtx, mgr, ids)
                } finally {
                    pending.finish()
                }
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
            val activeKcal = c.repo.healthDao.observeRange(today, today).firstOrNull()
                ?.firstOrNull { it.type == "active_kcal" }?.value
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
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val waterIntent = PendingIntent.getBroadcast(
                context, 1,
                Intent(context, FitDecodedWidgetProvider::class.java).setAction(ACTION_WATER_250),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

            ids.forEach { id ->
                val rv = RemoteViews(context.packageName, R.layout.widget_fitdecoded).apply {
                    setTextViewText(R.id.widget_kcal, "$kcal kcal")
                    setTextViewText(R.id.widget_kcal_sub, calTarget?.let { "of $it kcal" } ?: "Calories")
                    setTextViewText(R.id.widget_protein, pTarget?.let { "$protein / ${it}g" } ?: "${protein}g")
                    setTextViewText(R.id.widget_water, "$waterMl ml")
                    setTextViewText(R.id.widget_water_sub, wTarget?.let { "of $it ml" } ?: "Water")
                    setOnClickPendingIntent(R.id.widget_root, openIntent)
                    setOnClickPendingIntent(R.id.widget_water_btn, waterIntent)
                }
                mgr.updateAppWidget(id, rv)
            }
        }
    }
}
