package com.fitdecoded.india.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context

/** Places the FitDecoded widget on the home screen in one tap (Android 8+, on launchers that allow it). */
object WidgetPin {
    fun supported(context: Context): Boolean =
        AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

    /** Shows the launcher's "Add to home screen" prompt. Returns false when the launcher doesn't allow it. */
    fun request(context: Context): Boolean {
        val mgr = AppWidgetManager.getInstance(context)
        if (!mgr.isRequestPinAppWidgetSupported) return false
        return mgr.requestPinAppWidget(ComponentName(context, FitDecodedWidgetProvider::class.java), null, null)
    }
}
