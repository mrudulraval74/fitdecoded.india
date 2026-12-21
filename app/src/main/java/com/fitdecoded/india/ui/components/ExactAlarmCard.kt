package com.fitdecoded.india.ui.components

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.theme.FD

/** True when reminders can ring at the exact minute (always before Android 12). */
fun canRingOnTime(context: Context): Boolean =
    Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() != false

/**
 * On Android 14 and later "Alarms & reminders" access is off by default, so dose reminders can come several
 * minutes late. Shown only when [needed] and the access is missing; disappears once the user allows it.
 */
@Composable
fun ExactAlarmCard(needed: Boolean) {
    if (!needed || Build.VERSION.SDK_INT < 31) return
    val ctx = LocalContext.current
    var allowed by remember { mutableStateOf(canRingOnTime(ctx)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Checked again each time the user comes back from the settings page.
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { allowed = canRingOnTime(ctx) } }
    if (allowed) return
    FDCard(padding = 12.dp) {
        Text("Allow \"Alarms & reminders\" so dose reminders ring at the exact time instead of a few minutes late.",
            style = MaterialTheme.typography.bodySmall, color = FD.Warning)
        Spacer(Modifier.height(6.dp))
        PrimaryButton("Allow exact reminders", {
            runCatching {
                ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName)))
            }.onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))) } }
        }, Modifier.fillMaxWidth())
    }
}
