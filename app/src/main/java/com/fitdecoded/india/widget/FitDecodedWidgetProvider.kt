package com.fitdecoded.india.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.fitdecoded.india.container
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.ui.components.friendlyMessage
import com.fitdecoded.india.ui.i18n.Translator
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
