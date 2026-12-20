package com.fitdecoded.india.ui.screens.profile

import com.fitdecoded.india.ui.i18n.Text
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.backup.BackupException
import com.fitdecoded.india.backup.BackupManager
import com.fitdecoded.india.backup.DriveBackup
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.screens.account.restartApp
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.launch

/**
 * Google Drive access for one screen. [withDrive] runs its block with an access token, showing Google's
 * consent screen first when the user hasn't granted Drive access yet. Call [forget] after Drive says the
 * token has expired, so the next action asks Google again.
 */
class DriveAccess internal constructor(private val launch: ((String) -> Unit) -> Unit, private val clear: () -> Unit) {
    fun withDrive(then: (String) -> Unit) = launch(then)
    fun forget() = clear()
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
        DriveAccess({ then ->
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
        }, { token = null })
    }
}

/** "12.4 MB", "820 KB". */
internal fun sizeLabel(bytes: Long): String = when {
    bytes >= 1_000_000 -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000 -> "${bytes / 1_000} KB"
    else -> "$bytes bytes"
}

/** First lines of the restore confirmation: when the backup was made and how big it is on Google Drive. */
internal fun restoreSummary(madeAt: String, sizeBytes: Long?, appVersion: String, photos: Int): String =
    "Backup date: $madeAt\n" +
        (if (sizeBytes != null && sizeBytes > 0) "Backup size: ${sizeLabel(sizeBytes)}\n" else "") +
        "App version $appVersion, $photos photos. It belongs to this account and passed its checks."

private fun whenLabel(ms: Long): String = "${Dates.fmtDay(Dates.dayOf(ms))}, " +
    java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalTime().withNano(0).withSecond(0)

/**
 * Settings › Backup & restore › Google Drive. Not connected: what it is and "Connect Google Drive". Connected:
 * status, last successful backup and its size (read from Drive), Back up now, Restore, nightly backup and
 * Disconnect. Google Drive is optional: nothing else in the app needs it.
 */
@Composable
fun DriveBackupCard() {
    val ctx = LocalContext.current
    val actions = rememberActions()
    val drive = rememberDriveAccess()
    var connected by remember { mutableStateOf(DriveBackup.isConnected(ctx)) }
    var hasPassword by remember { mutableStateOf(DriveBackup.hasPassword(ctx)) }
    var auto by remember { mutableStateOf(DriveBackup.isAutoOn(ctx)) }
    var lastMs by remember { mutableLongStateOf(DriveBackup.lastBackupMs(ctx)) }
    var lastSize by remember { mutableLongStateOf(DriveBackup.lastSizeBytes(ctx)) }
    // null = still checking; true = access works; false = expired or removed, needs reconnecting.
    var accessOk by remember { mutableStateOf<Boolean?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var askPassword by remember { mutableStateOf<(() -> Unit)?>(null) }
    var confirmDisconnect by remember { mutableStateOf(false) }

    /** Reads the newest backup's time and size from Drive, so the card shows what is really there. */
    fun refresh(token: String) {
        actions.run(onFinally = { busy = null }) {
            val f = DriveBackup.find(ctx, token).newest
            accessOk = true
            if (f != null) { lastMs = f.modifiedMs; lastSize = f.sizeBytes }
        }
    }
    LaunchedEffect(connected) {
        if (!connected) return@LaunchedEffect
        accessOk = DriveBackup.silentToken(ctx) != null
        if (accessOk == true) drive.withDrive { refresh(it) }
    }
    fun handle(e: Throwable) {
        if (e is DriveBackup.DriveException && e.needsReconnect) { drive.forget(); accessOk = false }
    }
    fun connect() {
        drive.withDrive { t ->
            val finish = { DriveBackup.setConnected(ctx, true); connected = true; accessOk = true; hasPassword = true; refresh(t); actions.toast("Google Drive connected") }
            if (DriveBackup.hasPassword(ctx)) finish() else askPassword = finish
        }
    }
    fun backupNow() {
        drive.withDrive { t ->
            busy = "Backing up to Google Drive…"
            actions.run(onFinally = { busy = null }) {
                try {
                    val size = DriveBackup.backupNow(ctx, t)
                    lastMs = DriveBackup.lastBackupMs(ctx); lastSize = size; accessOk = true
                    actions.toast("Backed up to Google Drive (${sizeLabel(size)})")
                } catch (e: Exception) { handle(e); throw e }
            }
        }
    }

    SectionTitle("Google Drive")
    FDCard {
        if (!connected) {
            Text("Backup & Restore", style = MaterialTheme.typography.titleMedium)
            Text("Keep your FitDecoded data safe with Google Drive backup.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(10.dp))
            PrimaryButton("Connect Google Drive", { connect() }, Modifier.fillMaxWidth(), icon = Icons.Default.CloudUpload)
            Text("Your Google account is used only for backup and restore. It is separate from your FitDecoded login.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 8.dp))
            Text("Backups are encrypted on this phone with your backup password before upload, and saved in a hidden FitDecoded folder in your own Google Drive.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(8.dp))
            DriveRestoreButton(label = "Restore from Google Drive", enabled = busy == null)
            return@FDCard
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (accessOk == false) Icons.Default.CloudOff else Icons.Default.CloudDone, null, tint = if (accessOk == false) FD.Warning else FD.Success)
            Spacer(Modifier.width(8.dp))
            Text(when (accessOk) { null -> "Checking Google Drive…"; true -> "Connected to Google Drive"; false -> "Google Drive access expired" },
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        if (accessOk == false) {
            Text("Google no longer lets FitDecoded reach your Drive, for example because access was removed. Reconnect to keep backing up.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(8.dp))
            PrimaryButton("Reconnect Google Drive", { connect() }, Modifier.fillMaxWidth(), icon = Icons.Default.CloudUpload)
        }
        Spacer(Modifier.height(6.dp))
        Text(if (lastMs > 0) "Last successful backup: ${whenLabel(lastMs)}" else "No backup yet",
            style = MaterialTheme.typography.bodySmall, color = if (lastMs > 0) FD.Accent else FD.TextMuted)
        if (lastMs > 0 && lastSize > 0) Text("Backup size: ${sizeLabel(lastSize)}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        Spacer(Modifier.height(8.dp))
        PrimaryButton(busy ?: "Back up now", { if (hasPassword) backupNow() else askPassword = { hasPassword = true; backupNow() } },
            Modifier.fillMaxWidth(), enabled = busy == null && accessOk != false, icon = Icons.Default.CloudUpload)
        if (busy != null) InlineLoader(busy)
        Spacer(Modifier.height(8.dp))
        DriveRestoreButton(label = "Restore backup", enabled = busy == null)
        Spacer(Modifier.height(4.dp))
        FDSwitchRow("Back up every night", auto, { on ->
            if (!on) { auto = false; DriveBackup.setAuto(ctx, false) }
            else if (!hasPassword) askPassword = { hasPassword = true; auto = true; DriveBackup.setAuto(ctx, true) }
            else { auto = true; DriveBackup.setAuto(ctx, true); actions.toast("Nightly backup is on: on Wi-Fi while charging") }
        }, subtitle = "Optional. On Wi-Fi while charging, photos included")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ askPassword = { hasPassword = true; actions.toast("New backup password saved. Back up now so your Drive backup uses it.") } }) {
                Text("Change backup password", color = FD.Accent)
            }
            TextButton({ confirmDisconnect = true }) { Text("Disconnect", color = FD.Error) }
        }
    }

    askPassword?.let { onSaved ->
        BackupPasswordDialog(
            title = if (hasPassword) "New backup password" else "Set a backup password",
            onSave = { pw -> DriveBackup.setPassword(ctx, pw); askPassword = null; onSaved() },
            onDismiss = { askPassword = null },
        )
    }
    if (confirmDisconnect) {
        ConfirmDialog("Disconnect Google Drive?",
            "FitDecoded stops backing up to Google Drive and forgets your backup password on this phone. Your backup stays in your Google Drive, and you can reconnect any time.\n\nTo remove FitDecoded's access completely, open your Google account's third-party connections afterwards.",
            "Disconnect", {
                confirmDisconnect = false
                DriveBackup.disconnect(ctx); drive.forget()
                connected = false; hasPassword = false; auto = false; accessOk = null
                actions.toast("Google Drive disconnected")
            }, { confirmDisconnect = false }, destructive = true)
    }
}

/** Asks for a new backup password twice. It is saved Keystore-encrypted on this phone and can't be recovered. */
@Composable
private fun BackupPasswordDialog(title: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val tooShort = pw.isNotEmpty() && pw.length < DriveBackup.MIN_PASSWORD
    val mismatch = again.isNotEmpty() && again != pw
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FD.Panel,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Your backup is encrypted with this password before it leaves your phone. You'll need it to restore on a new phone. Nobody, not even FitDecoded, can recover it.",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                FDPasswordField(pw, { pw = it }, "Backup password (min ${DriveBackup.MIN_PASSWORD} characters)",
                    errorText = if (tooShort) "At least ${DriveBackup.MIN_PASSWORD} characters" else null)
                FDPasswordField(again, { again = it }, "Type it again", errorText = if (mismatch) "Passwords don't match" else null)
            }
        },
        confirmButton = { TextButton({ onSave(pw) }, enabled = pw.length >= DriveBackup.MIN_PASSWORD && pw == again) { Text("Save", color = FD.Accent) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/**
 * "Restore from Google Drive": finds this account's backup, decrypts it (with the saved password, or asks
 * for it), checks it belongs to the signed-in FitDecoded account and is complete, asks before replacing
 * anything, then restores (database, photos and settings such as tips already seen) and restarts the app.
 * Nothing on the phone changes until every check has passed and the user confirms.
 * [finishOnboarding] skips first-time setup after the restore (used on the Welcome page of a new phone).
 */
@Composable
fun DriveRestoreButton(label: String = "Restore from Google Drive", enabled: Boolean = true, finishOnboarding: Boolean = false, primary: Boolean = false) {
    val ctx = LocalContext.current
    val actions = rememberActions()
    val drive = rememberDriveAccess()
    var busy by remember { mutableStateOf(false) }
    var downloaded by remember { mutableStateOf<ByteArray?>(null) }
    var needPassword by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<BackupManager.Inspected?>(null) }
    var usedPassword by remember { mutableStateOf<String?>(null) }

    fun tryOpen(raw: ByteArray, password: String, fromUser: Boolean) {
        busy = true
        actions.run(onFinally = { busy = false }) {
            try {
                pending = DriveBackup.open(ctx, raw, password); usedPassword = password; needPassword = false
            } catch (e: BackupException) {
                if (e.message?.startsWith("Wrong password") == true) { needPassword = true; if (fromUser) throw BackupException("Wrong password, or the backup is damaged.") }
                else { downloaded = null; throw e }
            }
        }
    }
    val onClick = {
        drive.withDrive { t ->
            busy = true
            actions.run(onFinally = { busy = false }) {
                val f = try { DriveBackup.latest(ctx, t) } catch (e: DriveBackup.DriveException) { if (e.needsReconnect) drive.forget(); throw e }
                    ?: throw BackupException("There is no FitDecoded backup on this Google account yet.")
                val raw = DriveBackup.download(t, f.id)
                downloaded = raw
                val saved = DriveBackup.savedPassword(ctx)
                if (saved != null) tryOpen(raw, saved, fromUser = false) else needPassword = true
            }
        }
    }
    if (primary) PrimaryButton(label, onClick, Modifier.fillMaxWidth(), enabled = enabled && !busy, icon = Icons.Default.CloudDownload)
    else SecondaryButton(label, onClick, Modifier.fillMaxWidth(), enabled = enabled && !busy, icon = Icons.Default.CloudDownload)
    if (busy) InlineLoader("Checking your backup…")

    val raw = downloaded
    if (needPassword && raw != null && pending == null) {
        AlertDialog(
            onDismissRequest = { needPassword = false; downloaded = null; typed = "" },
            containerColor = FD.Panel,
            title = { Text("Enter your backup password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This backup is encrypted. Enter the backup password you set when you connected Google Drive.",
                        style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    FDPasswordField(typed, { typed = it }, "Backup password")
                }
            },
            confirmButton = { TextButton({ tryOpen(raw, typed, fromUser = true) }, enabled = typed.isNotEmpty() && !busy) { Text("Unlock", color = FD.Accent) } },
            dismissButton = { TextButton({ needPassword = false; downloaded = null; typed = "" }) { Text("Cancel") } },
        )
    }
    pending?.let { ins ->
        ConfirmDialog("Restore your Google Drive backup?",
            restoreSummary(whenLabel(ins.manifest.createdAt), downloaded?.size?.toLong(), ins.manifest.appVersion, ins.manifest.imageCount) + "\n\n" +
                "Restoring REPLACES all FitDecoded data on this phone with the backup; nothing is merged. A safety copy of your current data is kept on this phone first. The app will restart.",
            "Restore & restart", {
                busy = true
                actions.run(onFinally = { busy = false }) {
                    // Remember the password that opened it, so later backups from this phone use it too.
                    usedPassword?.let { if (DriveBackup.savedPassword(ctx) == null) DriveBackup.setPassword(appContext, it) }
                    DriveBackup.setConnected(appContext, true)
                    backup.restore(ins)
                    DriveBackup.applyPrefs(appContext, ins.zip)
                    if (finishOnboarding) settings.setOnboarded(true)
                    restartApp(ctx)
                }
            }, { pending = null; downloaded = null; typed = "" }, destructive = true)
    }
}

/**
 * Says why Google Drive didn't connect. Status 10 (DEVELOPER_ERROR) means this build's signing SHA-1 isn't
 * registered as an Android OAuth client in Google Cloud; the code is shown so the cause can be found.
 */
internal fun driveFailure(e: Throwable?, cancelled: Boolean): String {
    val api = e as? com.google.android.gms.common.api.ApiException
    val detail = listOfNotNull(e?.message, api?.status?.statusMessage).joinToString(" ")
    return driveFailureText(api?.statusCode, detail, failed = e != null, cancelled = cancelled)
}

/**
 * The wording behind [driveFailure], kept free of Play services so it can be unit-tested.
 * [code] is the Google status code, if any; [detail] is any text Google gave with the error.
 * UNREGISTERED_ON_API_CONSOLE (seen with status 8) means the same as status 10: Google Cloud has no OAuth
 * client for this build's package name and signing SHA-1, so retrying won't help until that is set up.
 */
internal fun driveFailureText(code: Int?, detail: String?, failed: Boolean, cancelled: Boolean): String {
    val unregistered = detail?.contains("UNREGISTERED_ON_API_CONSOLE", ignoreCase = true) == true
    return when {
        unregistered -> "Google Drive isn't set up for this version of the app yet (not registered with Google). Please try again later or update the app."
        code == 10 -> "Google Drive isn't set up for this version of the app yet (error 10). Please try again later."
        code == 8 -> "Google couldn't finish connecting Google Drive (error 8). Please try again in a few minutes. If it keeps happening, this version of the app may not be registered with Google yet."
        code == 7 -> "Couldn't reach Google. Check your connection and try again."
        code == 16 || (!failed && cancelled) -> "Google Drive wasn't connected"
        code != null -> "Google Drive wasn't connected (error $code)"
        failed -> "Couldn't reach Google. Check your connection and try again."
        else -> "Google Drive wasn't connected"
    }
}
