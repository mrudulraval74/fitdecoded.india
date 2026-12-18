package com.fitdecoded.india.ui.screens.home

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.backup.DriveBackup
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.components.FDCard
import com.fitdecoded.india.ui.components.PrimaryButton
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates

/**
 * "Your data is only on this phone" card on Today. Android gives an app no chance to act when it is
 * uninstalled, so this is the moment to protect people: it shows when there's something worth losing
 * and nothing protects it (no cloud sync, no Drive backup in the last week). "Not now" hides it for a week.
 */
@Composable
fun BackupReminder(nav: (String) -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val syncStatus by c.sync.status.collectAsStateWithLifecycle()
    var loggedDays by remember { mutableIntStateOf(0) }
    var snoozedUntil by remember { mutableLongStateOf(BackupReminderPrefs.snoozedUntil(ctx)) }
    LaunchedEffect(Unit) { loggedDays = c.repo.activeDays(Dates.today()).size }

    val now = System.currentTimeMillis()
    // Reading the sync status here recomposes the card when sync turns on, so it disappears at once.
    val syncOn = syncStatus.state != com.fitdecoded.india.auth.CloudSync.State.OFF && c.sync.enabled
    if (!shouldShowBackupReminder(
            syncOn = syncOn,
            driveAuto = DriveBackup.isAutoOn(ctx),
            lastDriveBackupMs = DriveBackup.lastBackupMs(ctx),
            loggedDays = loggedDays,
            snoozedUntilMs = snoozedUntil,
            nowMs = now,
        )
    ) return

    FDCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Default.CloudOff, null, tint = FD.Warning, modifier = Modifier.padding(top = 2.dp).size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Your data is only on this phone", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text("If you uninstall the app or lose your phone, your meals, workouts and health records are gone. Back up now so you can get them back.",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton("Back up now", { nav(R.BACKUP) }, Modifier.weight(1f))
            if (c.auth.configured) TextButton({ nav(R.ACCOUNT) }) { Text("Cloud sync") }
            TextButton({
                snoozedUntil = now + BackupReminderPrefs.SNOOZE_MS
                BackupReminderPrefs.snooze(ctx, snoozedUntil)
            }) { Text("Not now", color = FD.TextMuted) }
        }
    }
}

/** The reminder shows when at least [MIN_LOGGED_DAYS] days are logged and nothing has backed them up lately. */
internal fun shouldShowBackupReminder(
    syncOn: Boolean,
    driveAuto: Boolean,
    lastDriveBackupMs: Long,
    loggedDays: Int,
    snoozedUntilMs: Long,
    nowMs: Long,
): Boolean {
    if (syncOn || driveAuto) return false
    if (lastDriveBackupMs > 0 && nowMs - lastDriveBackupMs < BackupReminderPrefs.STALE_MS) return false
    if (loggedDays < BackupReminderPrefs.MIN_LOGGED_DAYS) return false
    return nowMs >= snoozedUntilMs
}

internal object BackupReminderPrefs {
    private const val SP = "fd_backup_reminder"
    private const val KEY = "snoozed_until"
    const val MIN_LOGGED_DAYS = 3
    const val SNOOZE_MS = 7L * 24 * 60 * 60 * 1000
    const val STALE_MS = 7L * 24 * 60 * 60 * 1000

    private fun prefs(ctx: Context): android.content.SharedPreferences {
        val namespace = ctx.applicationContext.container.localStorageNamespace
        return ctx.getSharedPreferences(if (namespace == "legacy") SP else "${SP}_$namespace", Context.MODE_PRIVATE)
    }
    fun snoozedUntil(ctx: Context) = prefs(ctx).getLong(KEY, 0L)
    fun snooze(ctx: Context, until: Long) = prefs(ctx).edit().putLong(KEY, until).apply()
}
