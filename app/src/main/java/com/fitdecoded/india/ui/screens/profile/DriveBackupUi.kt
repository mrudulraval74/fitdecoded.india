package com.fitdecoded.india.ui.screens.profile

import com.fitdecoded.india.ui.i18n.Text
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.fitdecoded.india.backup.BackupException
import com.fitdecoded.india.backup.BackupManager
import com.fitdecoded.india.backup.DriveBackup
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.screens.account.restartApp
import com.fitdecoded.india.util.Dates
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.launch

/**
 * Google Drive access for one screen. [withDrive] runs its block with an access token, showing
 * Google's consent screen first when the user hasn't granted Drive access yet.
 */
class DriveAccess internal constructor(private val launch: ((String) -> Unit) -> Unit) {
    fun withDrive(then: (String) -> Unit) = launch(then)
}

@Composable
fun rememberDriveAccess(): DriveAccess {
    val ctx = LocalContext.current
    val actions = rememberActions()
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf<String?>(null) }
    var afterAuth by remember { mutableStateOf<((String) -> Unit)?>(null) }
    val authLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val r = runCatching { Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(res.data).accessToken }
        val t = r.getOrNull()
        if (t != null) { token = t; afterAuth?.invoke(t) } else actions.toast(driveFailure(r.exceptionOrNull(), cancelled = res.resultCode != android.app.Activity.RESULT_OK))
        afterAuth = null
    }
    return remember {
        DriveAccess { then ->
            val known = token
            if (known != null) then(known)
            else scope.launch {
                runCatching { DriveBackup.authorize(ctx) }.onSuccess { r ->
                    val pi = r.pendingIntent
                    val t = r.accessToken
                    when {
                        r.hasResolution() && pi != null -> { afterAuth = then; authLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build()) }
                        t != null -> { token = t; then(t) }
                        else -> actions.toast("Google Drive wasn't connected")
                    }
                }.onFailure { e -> actions.toast(driveFailure(e, cancelled = false)) }
            }
        }
    }
}

/**
 * "Restore from Google Drive": finds this Google account's backup, checks it, asks before replacing
 * anything, restores (database, photos and settings such as tips already seen) and restarts the app.
 * [finishOnboarding] skips first-time setup after the restore (used on the Welcome page of a new phone).
 */
@Composable
fun DriveRestoreButton(label: String = "Restore from Google Drive", enabled: Boolean = true, finishOnboarding: Boolean = false, primary: Boolean = false) {
    val ctx = LocalContext.current
    val actions = rememberActions()
    val drive = rememberDriveAccess()
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<BackupManager.Inspected?>(null) }
    val onClick = {
        drive.withDrive { t ->
            busy = true
            actions.run(onDone = { busy = false }, onFinally = { busy = false }) {
                val f = DriveBackup.latest(ctx, t) ?: throw BackupException("There is no backup on this Google account yet.")
                pending = backup.inspectBytes(DriveBackup.download(t, f.id), null)
            }
        }
    }
    if (primary) PrimaryButton(label, onClick, Modifier.fillMaxWidth(), enabled = enabled && !busy, icon = Icons.Default.CloudDownload)
    else SecondaryButton(label, onClick, Modifier.fillMaxWidth(), enabled = enabled && !busy, icon = Icons.Default.CloudDownload)
    if (busy) InlineLoader()
    pending?.let { ins ->
        ConfirmDialog("Restore your Google Drive backup?",
            "Backup from ${Dates.fmtDay(Dates.dayOf(ins.manifest.createdAt))} (app ${ins.manifest.appVersion}, ${ins.manifest.imageCount} photos) passed its checks.\n\nIt will REPLACE the data on this phone. A safety copy is kept. The app will restart.",
            "Restore & restart", {
                busy = true
                actions.run(onFinally = { busy = false }) {
                    backup.restore(ins)
                    DriveBackup.applyPrefs(appContext, ins.zip)
                    if (finishOnboarding) settings.setOnboarded(true)
                    restartApp(ctx)
                }
            }, { pending = null }, destructive = true)
    }
}

/**
 * Says why Google Drive didn't connect. Status 10 (DEVELOPER_ERROR) means this build's signing SHA-1 isn't
 * registered as an Android OAuth client in Google Cloud; the code is shown so the cause can be found.
 */
internal fun driveFailure(e: Throwable?, cancelled: Boolean): String {
    val code = (e as? com.google.android.gms.common.api.ApiException)?.statusCode
    return when {
        code == 10 -> "Google Drive isn't set up for this version of the app yet (error 10). Please try again later."
        code == 7 -> "Couldn't reach Google. Check your connection and try again."
        code == 16 || (e == null && cancelled) -> "Google Drive wasn't connected"
        code != null -> "Google Drive wasn't connected (error $code)"
        e != null -> "Couldn't reach Google. Check your connection and try again."
        else -> "Google Drive wasn't connected"
    }
}
