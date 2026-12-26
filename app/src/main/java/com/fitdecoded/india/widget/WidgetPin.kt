package com.fitdecoded.india.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context

/** Places a FitDecoded widget on the home screen in one tap (Android 8+, on launchers that allow it). */
object WidgetPin {
    /** The widgets offered in the app, with what each shows and whether it needs Pro. */
    data class Option(val name: String, val about: String, val pro: Boolean, val cls: Class<*>)

    val options = listOf(
        Option("Today", "Calories left and water. Bigger sizes add protein, streak and actions with Pro.", false, FitDecodedWidgetProvider::class.java),
        Option("Water", "Today's water and a one-tap +250 ml button.", false, WaterWidgetProvider::class.java),
        Option("Quick log", "One tap to food, meal photo, water, weight or a workout.", false, QuickLogWidgetProvider::class.java),
        Option("Workout", "Start or resume today's workout; days trained this week.", true, WorkoutWidgetProvider::class.java),
    )

    fun supported(context: Context): Boolean =
        AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

    /** Shows the launcher's "Add to home screen" prompt. Returns false when the launcher doesn't allow it. */
    fun request(context: Context, cls: Class<*> = FitDecodedWidgetProvider::class.java): Boolean {
        val mgr = AppWidgetManager.getInstance(context)
        if (!mgr.isRequestPinAppWidgetSupported) return false
        return mgr.requestPinAppWidget(ComponentName(context, cls), null, null)
    }
}
