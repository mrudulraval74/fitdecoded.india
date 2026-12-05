package com.fitdecoded.india.ui.screens.account

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.BuildConfig
import com.fitdecoded.india.MainActivity
import com.fitdecoded.india.auth.AuthException
import com.fitdecoded.india.auth.CloudSync
import com.fitdecoded.india.auth.GoogleSignIn
import com.fitdecoded.india.auth.SupabaseAuth
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.launch
import kotlin.system.exitProcess

/** Restarts the process after data was replaced (Room must reopen). */
fun restartApp(ctx: android.content.Context) {
    ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    exitProcess(0)
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String) {
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors(),
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = { IconButton({ show = !show }) { Icon(if (show) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (show) "Hide password" else "Show password", tint = FD.TextMuted) } })
}

/**
 * Welcome / sign-in / create-account screen. Accounts are optional: [onSkip] (when given) continues
 * without one. After signing in, if the account already has synced data, offers to restore it.
 */
@Composable
fun AuthScreen(onDone: () -> Unit, onSkip: (() -> Unit)?) {
    val ctx = LocalContext.current
    val c = ctx.container
    val actions = rememberActions()
    val scope = rememberCoroutineScope()
    var createMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }
    var offerRestore by remember { mutableStateOf(false) }

    fun afterSignIn() {
        scope.launch {
            offerRestore = c.sync.hasCloudData()
            if (!offerRestore) onDone()
        }
    }

    Column(Modifier.fillMaxSize().verticalScrollSafe().padding(horizontal = 24.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(12.dp))
        BrandLogo(96.dp)
        Wordmark(fontSize = 28)
        Text(Brand.TAGLINE, style = MaterialTheme.typography.labelMedium, color = FD.TextMuted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        if (offerRestore) {
            RestoreCard(onSkip = onDone)
            return@Column
        }
        FDCard {
            ChoiceChips(listOf(false, true), createMode, { if (it) "Create account" else "Sign in" }, { createMode = it; info = null })
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(email, { email = it.trim() }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                PasswordField(password, { password = it }, "Password (8+ characters)")
                if (createMode) PasswordField(confirm, { confirm = it }, "Confirm password")
                info?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.Accent) }
                PrimaryButton(if (busy) "Please wait…" else if (createMode) "Create account" else "Sign in", {
                    if (createMode && password != confirm) { actions.toast("Passwords don't match"); return@PrimaryButton }
                    busy = true
                    actions.run(onDone = { busy = false }) {
                        if (createMode) {
                            when (auth.signUp(email, password)) {
                                SupabaseAuth.SignUpResult.SignedIn -> afterSignIn()
                                SupabaseAuth.SignUpResult.ConfirmEmail -> { info = "Almost done: we sent a confirmation link to $email. Open it, then sign in here."; createMode = false }
                            }
                        } else { auth.signIn(email, password); afterSignIn() }
                    }
                }, Modifier.fillMaxWidth(), enabled = !busy && email.isNotBlank() && password.isNotBlank())
                if (!createMode) TextButton({ actions.run("If an account exists, a reset link is on its way") { auth.sendPasswordReset(email) } }, enabled = email.isNotBlank()) {
                    Text("Forgot password?", color = FD.Accent)
                }
            }
        }
        if (BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()) {
            SecondaryButton("Continue with Google", {
                busy = true
                actions.run(onDone = { busy = false }) {
                    val (token, nonce) = GoogleSignIn.idToken(ctx, BuildConfig.GOOGLE_WEB_CLIENT_ID) ?: return@run
                    auth.signInWithGoogle(token, nonce); afterSignIn()
                }
            }, Modifier.fillMaxWidth(), enabled = !busy, icon = Icons.Default.AccountCircle)
        }
        if (onSkip != null) TextButton(onSkip) { Text("Continue without account", color = FD.TextMuted) }
        Text("An account is optional. Your fitness data stays on this phone unless you turn on encrypted sync.",
            style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, textAlign = TextAlign.Center)
        DeveloperFooter()
    }
}

@Composable
private fun DeveloperFooter() {
    val ctx = LocalContext.current
    TextButton({ openUrl(ctx, Brand.DEVELOPER_URL) }) { Text("Developed by ${Brand.DEVELOPER}", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint) }
}

/** Shown after sign-in when the account already holds synced data (e.g. on a new phone). */
@Composable
private fun RestoreCard(onSkip: () -> Unit) {
    val ctx = LocalContext.current
    val actions = rememberActions()
    var pass by remember { mutableStateOf("") }
    var confirmReplace by remember { mutableStateOf(false) }
    FDCard {
        Icon(Icons.Default.CloudDownload, null, tint = FD.Accent, modifier = Modifier.size(32.dp))
        Text("Welcome back", style = MaterialTheme.typography.titleLarge)
        Text("Your account has synced data. Enter your sync passphrase to bring it to this phone.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        Spacer(Modifier.height(10.dp))
        PasswordField(pass, { pass = it }, "Sync passphrase")
        Spacer(Modifier.height(10.dp))
        PrimaryButton("Restore my data", { confirmReplace = true }, Modifier.fillMaxWidth(), enabled = pass.length >= 8, icon = Icons.Default.CloudDownload)
        TextButton(onSkip) { Text("Not now", color = FD.TextMuted) }
    }
    if (confirmReplace) ConfirmDialog("Replace data on this phone?", "Data on this phone will be replaced by your synced data. A safety copy is kept. The app will restart.", "Restore", {
        actions.run { sync.applyCloud(pass); restartApp(ctx) }
    }, { confirmReplace = false })
}

/** Account & sync settings: sign in/out, encrypted live sync, conflict handling, account deletion. */
@Composable
fun AccountScreen(nav: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val actions = rememberActions()
    val session by c.auth.session.collectAsStateWithLifecycle()
    val status by c.sync.status.collectAsStateWithLifecycle()
    var pass by remember { mutableStateOf("") }
    var pass2 by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<String?>(null) }
    ScreenScaffold("Account & sync", back) {
        val s = session
        if (!c.auth.configured) { Disclaimer("Accounts aren't configured in this build."); return@ScreenScaffold }
        if (s == null) {
            FDCard {
                Icon(Icons.Default.CloudSync, null, tint = FD.Accent, modifier = Modifier.size(32.dp))
                Text("Sync across your devices", style = MaterialTheme.typography.titleLarge)
                Text("Create a free account to keep an encrypted copy of your data in the cloud, sync it automatically and restore it on a new phone.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Sign in or create account", { nav(com.fitdecoded.india.ui.nav.R.AUTH) }, Modifier.fillMaxWidth(), icon = Icons.Default.Login)
            }
            return@ScreenScaffold
        }
        FDCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatar(s.email, 48.dp); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Signed in", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                    Text(s.email ?: "Account", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        SectionTitle("Encrypted live sync")
        FDCard {
            when (status.state) {
                CloudSync.State.OFF -> {
                    Text("Turn on sync", style = MaterialTheme.typography.titleMedium)
                    Text("Choose a sync passphrase. Your data is encrypted on this phone with it before upload, so nobody else (not even the server) can read it. " +
                        "You'll need it to restore on another phone. It can't be recovered if forgotten.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    Spacer(Modifier.height(10.dp))
                    PasswordField(pass, { pass = it }, "Sync passphrase (8+ characters)")
                    Spacer(Modifier.height(8.dp))
                    PasswordField(pass2, { pass2 = it }, "Repeat passphrase")
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton("Turn on sync", {
                        if (pass != pass2) { actions.toast("Passphrases don't match"); return@PrimaryButton }
                        actions.run { sync.enable(pass); pass = ""; pass2 = "" }
                    }, Modifier.fillMaxWidth(), enabled = pass.length >= 8, icon = Icons.Default.CloudSync)
                }
                CloudSync.State.UPDATE_AVAILABLE, CloudSync.State.CONFLICT -> {
                    val conflict = status.state == CloudSync.State.CONFLICT
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (conflict) Icons.Default.Warning else Icons.Default.CloudDownload, null, tint = if (conflict) FD.Warning else FD.Accent)
                        Spacer(Modifier.width(8.dp))
                        Text(if (conflict) "Sync conflict" else "Update available", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(status.message.orEmpty() + if (conflict) " Choose which data to keep. The other copy is saved as a safety backup on this phone." else "",
                        style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton("Use cloud data on this phone", { confirm = "cloud" }, Modifier.fillMaxWidth(), icon = Icons.Default.CloudDownload)
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton("Keep this phone's data", { confirm = "phone" }, Modifier.fillMaxWidth(), icon = Icons.Default.PhoneAndroid)
                }
                else -> {
                    val syncing = status.state == CloudSync.State.SYNCING
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (status.state == CloudSync.State.ERROR) Icons.Default.CloudOff else Icons.Default.CloudDone, null, tint = if (status.state == CloudSync.State.ERROR) FD.Error else FD.Accent)
                        Spacer(Modifier.width(8.dp))
                        Text(when { syncing -> "Syncing…"; status.state == CloudSync.State.ERROR -> "Sync problem"; else -> "Sync is on" }, style = MaterialTheme.typography.titleMedium)
                    }
                    Text(if (status.lastSyncAt > 0) "Last synced ${Dates.fmtDay(Dates.dayOf(status.lastSyncAt))} at ${Dates.fmtTime(status.lastSyncAt)}" else "Not synced yet",
                        style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    status.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.Error) }
                    Text("Changes upload automatically about 30 seconds after you log something (when online).", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton("Sync now", { actions.run { sync.syncNow() } }, Modifier.weight(1f), enabled = !syncing, icon = Icons.Default.Sync)
                        SecondaryButton("Turn off", { confirm = "off" }, Modifier.weight(1f))
                    }
                }
            }
        }
        SectionTitle("Account")
        SecondaryButton("Sign out", { confirm = "signout" }, Modifier.fillMaxWidth(), icon = Icons.Default.Logout)
        SecondaryButton("Delete account", { confirm = "delete" }, Modifier.fillMaxWidth(), icon = Icons.Default.DeleteForever, color = FD.Error)
        Disclaimer("Deleting your account removes it and your cloud copy from the server. Data on this phone stays until you clear it in Settings › Privacy.")
    }
    when (confirm) {
        "cloud" -> ConfirmDialog("Use cloud data?", "Data on this phone will be replaced by the cloud copy. A safety copy is kept on this phone. The app will restart.", "Replace & restart",
            { actions.run { sync.applyCloud(); restartApp(ctx) } }, { confirm = null })
        "phone" -> ConfirmDialog("Keep this phone's data?", "The cloud copy will be replaced by this phone's data.", "Keep this phone",
            { actions.run("Cloud updated") { sync.keepThisPhone() } }, { confirm = null })
        "off" -> ConfirmDialog("Turn off sync?", "Changes will stop uploading. Your cloud copy stays until you delete your account.", "Turn off",
            { c.sync.disable() }, { confirm = null })
        "signout" -> ConfirmDialog("Sign out?", "Sync stops. Your data stays on this phone.", "Sign out",
            { actions.run("Signed out") { sync.reset(); auth.signOut() } }, { confirm = null })
        "delete" -> ConfirmDialog("Delete account permanently?", "Your account and its cloud data will be deleted. This can't be undone.", "Delete account",
            { actions.run("Account deleted") { auth.deleteAccount(); sync.reset() } }, { confirm = null }, destructive = true)
    }
}
