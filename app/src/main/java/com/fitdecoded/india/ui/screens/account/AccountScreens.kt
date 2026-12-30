package com.fitdecoded.india.ui.screens.account

import com.fitdecoded.india.ui.i18n.LanguagePicker
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.i18n.Translator
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.BuildConfig
import com.fitdecoded.india.MainActivity
import com.fitdecoded.india.auth.AuthException
import com.fitdecoded.india.auth.EmailNotConfirmedException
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

/**
 * Welcome / sign-in / create-account screen. Signing in or registering is required before using
 * the app. After signing in, if the account already has synced data, offers to restore it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthScreen(onDone: () -> Unit, onBack: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val c = ctx.container
    val actions = rememberActions()
    val scope = rememberCoroutineScope()
    var createMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var resetBusy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    var offerRestore by remember { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    // FIT-202: a welcome page first (Get started / Sign in), then the email page. Opened from Account (Back shown),
    // it goes straight to the email page.
    var welcome by rememberSaveable { mutableStateOf(onBack == null) }
    val callback by c.auth.callback.collectAsStateWithLifecycle()
    LaunchedEffect(callback) {
        when (val cb = callback) {
            is SupabaseAuth.Callback.Notice -> { pending = null; createMode = false; welcome = false; cb.email?.let { email = it }; password = ""; confirm = ""; info = cb.message }
            is SupabaseAuth.Callback.Failed -> { pending = null; createMode = false; info = null }
            else -> {}
        }
    }

    fun afterSignIn() {
        c.auth.consumeCallback()
        scope.launch {
            offerRestore = c.sync.hasCloudData()
            if (!offerRestore) onDone()
        }
    }

    val emailFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val autofill = androidx.compose.ui.platform.LocalAutofillManager.current
    var suggested by remember(createMode) { mutableStateOf(false) }
    var showRestoreInfo by remember { mutableStateOf(false) }
    val googleOn = BuildConfig.GOOGLE_SIGN_IN_ENABLED && BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()
    fun google() {
        busy = true
        scope.launch {
            try {
                val (token, nonce) = GoogleSignIn.idToken(ctx, BuildConfig.GOOGLE_WEB_CLIENT_ID) ?: return@launch
                c.auth.signInWithGoogle(token, nonce); afterSignIn()
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) { error = friendlyMessage(e); welcome = false } finally { busy = false }
        }
    }
    val cbNow = callback
    val showWelcome = welcome && !offerRestore && pending == null && cbNow !is SupabaseAuth.Callback.Recovery && cbNow !is SupabaseAuth.Callback.Failed
    androidx.activity.compose.BackHandler(enabled = !showWelcome && onBack == null) { welcome = true; error = null; info = null }

    if (showWelcome) {
        WelcomePage(
            onStart = { createMode = true; welcome = false; info = null; error = null },
            onSignIn = { createMode = false; welcome = false; info = null; error = null },
        )
        return
    }
    Column(Modifier.fillMaxSize().verticalScrollSafe(createMode).padding(start = 20.dp, end = 20.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(BentoGap + 2.dp)) {
        FDBrandHero(
            AppR.drawable.hero_auth_welcome,
            Modifier.bleed(20.dp),
            height = 150.dp,
            leading = {
                IconButton(onClick = onBack ?: { welcome = true; error = null; info = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = com.fitdecoded.india.ui.theme.FDBrand.White) }
                Spacer(Modifier.width(4.dp))
            },
        ) {
            Text(if (offerRestore) "Welcome back" else if (createMode) "Create your account" else "Sign in", style = MaterialTheme.typography.headlineMedium,
                color = com.fitdecoded.india.ui.theme.FDBrand.White, modifier = Modifier.semantics { heading() })
        }
        if (offerRestore) {
            RestoreCard(onSkip = onDone)
            return@Column
        }
        val cb = callback
        if (cb is SupabaseAuth.Callback.Recovery) {
            NewPasswordCard(cb)
            return@Column
        }
        pending?.let { addr ->
            CheckEmailCard(addr, onSignIn = { pending = null; createMode = false; email = addr; password = ""; confirm = "" },
                onChangeEmail = { pending = null; createMode = true })
            return@Column
        }
        if (cb is SupabaseAuth.Callback.Failed) FDCard(padding = 14.dp) {
            Text(cb.message, style = MaterialTheme.typography.bodyMedium, color = FD.Warning)
        }
        val pwMismatch = createMode && confirm.isNotEmpty() && password != confirm
        val emailBad = email.isNotEmpty() && !EMAIL_SHAPE.matches(email)
        FDCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(email, { email = it.trim(); error = null }, label = { Text("Email") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(emailFocus).semantics { contentType = ContentType.Username + ContentType.EmailAddress }, colors = fieldColors(), shape = androidx.compose.foundation.shape.RoundedCornerShape(com.fitdecoded.india.ui.theme.FDRadius.Field), isError = emailBad,
                    supportingText = if (emailBad) ({ Text("Enter a full email address, like name@example.com") }) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = androidx.compose.ui.text.input.ImeAction.Next))
                FDPasswordField(
                    value = password, onValueChange = { password = it; error = null }, label = "Password",
                    reveal = createMode && suggested, autofill = if (createMode) ContentType.NewPassword else ContentType.Password,
                    imeAction = if (createMode) androidx.compose.ui.text.input.ImeAction.Next else androidx.compose.ui.text.input.ImeAction.Done,
                )
                if (createMode) PasswordHelp(password, email, suggested) { password = it; confirm = it; suggested = true; error = null }
                if (!createMode) TextButton({
                    if (resetBusy) return@TextButton
                    if (email.isBlank() || emailBad) { error = "Enter your email above first, then tap Forgot password."; runCatching { emailFocus.requestFocus() }; return@TextButton }
                    resetBusy = true
                    actions.run("If an account exists, a reset link is on its way. Open it on this phone.", onFinally = { resetBusy = false }) {
                        auth.sendPasswordReset(email)
                    }
                }, Modifier.align(Alignment.End)) { Text(if (resetBusy) "Sending…" else "Forgot password?", color = FD.Accent) }
                if (createMode) FDPasswordField(
                    value = confirm, onValueChange = { confirm = it }, label = "Confirm password",
                    errorText = if (pwMismatch) "Passwords don't match" else null, reveal = suggested, autofill = ContentType.NewPassword,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                )
                if (createMode) Text("We'll send a link to confirm your email, then you set up your profile.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                info?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, null, tint = FD.Accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = FD.Accent)
                    }
                }
                error?.let {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Default.ErrorOutline, null, tint = FD.Error, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = FD.Error)
                    }
                }
                val canSubmit = !busy && email.isNotBlank() && !emailBad && password.isNotBlank() && (!createMode || (com.fitdecoded.india.domain.PasswordRules.problem(password, email) == null && password == confirm))
                PrimaryButton(if (busy) "Please wait…" else if (createMode) "Create account" else "Sign in", {
                    focus.clearFocus()
                    error = null; info = null
                    if (createMode && password != confirm) { error = "Passwords don't match."; return@PrimaryButton }
                    busy = true
                    scope.launch {
                        try {
                            if (createMode) {
                                when (c.auth.signUp(email, password)) {
                                    SupabaseAuth.SignUpResult.SignedIn -> { autofill?.commit(); afterSignIn() }
                                    SupabaseAuth.SignUpResult.ConfirmEmail -> { c.auth.consumeCallback(); autofill?.commit(); pending = email; password = ""; confirm = ""; suggested = false }
                                }
                            } else { c.auth.signIn(email, password); autofill?.commit(); afterSignIn() }
                        } catch (e: kotlinx.coroutines.CancellationException) { throw e
                        } catch (e: EmailNotConfirmedException) { pending = email
                        } catch (e: Exception) {
                            error = friendlyMessage(e)
                            if (createMode && e.message.orEmpty().contains("already exists")) createMode = false
                        } finally { busy = false }
                    }
                }, Modifier.fillMaxWidth(), enabled = canSubmit)
            }
        }
        if (googleOn) SecondaryButton("Continue with Google", { if (!busy) google() }, Modifier.fillMaxWidth(), enabled = !busy, icon = Icons.Default.AccountCircle)
        TextButton({ createMode = !createMode; info = null; error = null }, Modifier.fillMaxWidth()) {
            Text(if (createMode) "Have an account? Sign in" else "New here? Create account", style = MaterialTheme.typography.titleSmall, color = FD.Accent, textAlign = TextAlign.Center)
        }
        Text(if (createMode) "Each account keeps its own data on this phone, even after you sign out." else "Your data stays on this phone, and it's encrypted before it syncs.",
            style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, textAlign = TextAlign.Center)
        FlowRow(horizontalArrangement = Arrangement.Center) {
            if (!createMode) TextButton({ showRestoreInfo = true }) {
                Text("Got a new phone?", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            }
            TextButton({ ctx.startActivity(Intent(ctx, com.fitdecoded.india.PrivacyPolicyActivity::class.java)) }) {
                Text("Privacy policy", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            }
        }
    }
    if (showRestoreInfo) AlertDialog(
        onDismissRequest = { showRestoreInfo = false },
        icon = { Icon(Icons.Default.CloudDownload, null, tint = FD.Accent) },
        title = { Text("Got a new phone?") },
        text = {
            Text("Sign in with the same account. If you used cloud sync, the app offers to bring your data back straight away.\n\n" +
                "For a Google Drive backup, sign in first, then tap \"New phone? Restore from Google Drive\" on the next page. " +
                "A backup file can be restored any time from Settings › Privacy & data › Backup.")
        },
        confirmButton = { TextButton({ showRestoreInfo = false; runCatching { emailFocus.requestFocus() } }) { Text("Sign in", color = FD.Accent) } },
        dismissButton = { TextButton({ showRestoreInfo = false }) { Text("Close", color = FD.TextMuted) } },
    )
}

/** Loose check that an address has a name, an @ and a domain with a dot, so typos are caught before anything is sent. */
private val EMAIL_SHAPE = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$")

/** The welcome page: one screen with one main button (Get started), Sign in under it, and the language in a sheet. */
@Composable
private fun WelcomePage(onStart: () -> Unit, onSignIn: () -> Unit) {
    var pickLanguage by rememberSaveable { mutableStateOf(false) }
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val page = maxHeight
        // The photo takes what the buttons leave free, so nothing needs scrolling; large text or a sideways phone scrolls.
        Column(Modifier.fillMaxWidth().verticalScrollSafe().heightIn(min = page), verticalArrangement = Arrangement.SpaceBetween) {
            FDBrandHero(AppR.drawable.hero_auth_welcome, height = (page - WelcomeButtonsHeight * fontScale).coerceAtLeast(220.dp),
                photoAlignment = androidx.compose.ui.BiasAlignment(0.45f, 0f)) {
                BrandHeadline()
                BrandTagline()
            }
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PrimaryButton("Get started", onStart, Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Sign in", onSignIn, Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                TextButton({ pickLanguage = true }) {
                    Icon(Icons.Default.Translate, null, tint = FD.Accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    // Not translated: people look for their own script here.
                    androidx.compose.material3.Text("Language · भाषा: ${Translator.lang.label}", color = FD.Text, textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
                    Icon(Icons.Default.ArrowDropDown, null, tint = FD.TextMuted)
                }
                Text("No ads. Your data stays on this phone.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, textAlign = TextAlign.Center)
                DeveloperFooter()
            }
        }
    }
    if (pickLanguage) FDBottomSheet({ pickLanguage = false }) {
        LanguagePicker()
        PrimaryButton("Done", { pickLanguage = false }, Modifier.fillMaxWidth())
    }
}

/** Room the welcome page keeps for the buttons under the photo, at normal text size. */
private val WelcomeButtonsHeight = 270.dp

/** Step 2 of sign-up: the link is on its way. Offers to open the mail app and to resend (with a cooldown). */
@Composable
private fun CheckEmailCard(address: String, onSignIn: () -> Unit, onChangeEmail: () -> Unit) {
    val ctx = LocalContext.current
    val actions = rememberActions()
    var cooldown by remember { mutableIntStateOf(30) }
    LaunchedEffect(cooldown) { if (cooldown > 0) { kotlinx.coroutines.delay(1000); cooldown-- } }
    FDCard {
        Icon(Icons.Default.MarkEmailUnread, null, tint = FD.Accent, modifier = Modifier.size(36.dp))
        Spacer(Modifier.height(6.dp))
        Text("Confirm your email", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text("We sent a confirmation link to $address. Open it on this phone and FitDecoded will open so you can sign in.",
            style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
        Text("Can't see it? Check Spam and Promotions. The link works once.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint,
            modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(12.dp))
        PrimaryButton("Open email app", {
            val i = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { ctx.startActivity(i) }.onFailure { actions.toast("No email app found. Open your inbox in the browser.") }
        }, Modifier.fillMaxWidth(), icon = Icons.Default.Email)
        Spacer(Modifier.height(8.dp))
        SecondaryButton(if (cooldown > 0) "Resend link (${cooldown}s)" else "Resend link", {
            cooldown = 60
            actions.run("A new link is on its way to $address") { auth.resendConfirmation(address) }
        }, Modifier.fillMaxWidth(), enabled = cooldown == 0, icon = Icons.Default.Refresh)
        Spacer(Modifier.height(4.dp))
        TextButton(onSignIn, Modifier.fillMaxWidth()) { Text("I've confirmed: sign in", color = FD.Accent) }
        TextButton(onChangeEmail, Modifier.fillMaxWidth()) { Text("Use a different email", color = FD.TextMuted) }
    }
}

/** Opened from a password-reset link: choose a new password, then sign in with it. */
@Composable
internal fun NewPasswordCard(cb: SupabaseAuth.Callback.Recovery, inDialog: Boolean = false) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var suggested by remember { mutableStateOf(false) }
    val autofill = androidx.compose.ui.platform.LocalAutofillManager.current
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val inner: @Composable ColumnScope.() -> Unit = {
        Icon(Icons.Default.LockReset, null, tint = FD.Accent, modifier = Modifier.size(36.dp))
        Text("Set a new password", style = MaterialTheme.typography.titleLarge)
        cb.email?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FDPasswordField(pw, { pw = it; err = null }, "New password",
                imeAction = androidx.compose.ui.text.input.ImeAction.Next, reveal = suggested, autofill = ContentType.NewPassword)
            PasswordHelp(pw, cb.email.orEmpty(), suggested) { pw = it; pw2 = it; suggested = true; err = null }
            FDPasswordField(pw2, { pw2 = it; err = null }, "Confirm new password",
                errorText = if (pw2.isNotEmpty() && pw != pw2) "Passwords don't match" else null, reveal = suggested, autofill = ContentType.NewPassword)
            err?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.Error) }
            PrimaryButton(if (busy) "Please wait…" else "Save new password", {
                com.fitdecoded.india.domain.PasswordRules.problem(pw, cb.email.orEmpty())?.let { err = it; return@PrimaryButton }
                if (pw != pw2) { err = "Passwords don't match"; return@PrimaryButton }
                busy = true
                scope.launch {
                    try {
                        c.auth.updatePassword(cb.accessToken, pw)
                        autofill?.commit()
                        c.auth.notice(cb.email, "Password updated, and other phones are signed out. Sign in with your new password.")
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e
                    } catch (e: Exception) { err = friendlyMessage(e) } finally { busy = false }
                }
            }, Modifier.fillMaxWidth(), enabled = !busy && com.fitdecoded.india.domain.PasswordRules.problem(pw, cb.email.orEmpty()) == null && pw == pw2)
            TextButton({ c.auth.consumeCallback() }, Modifier.fillMaxWidth()) { Text("Cancel", color = FD.TextMuted) }
        }
    }
    if (inDialog) Column(content = inner) else FDCard(content = inner)
}

@Composable
private fun DeveloperFooter() {
    val ctx = LocalContext.current
    TextButton({ openUrl(ctx, Brand.DEVELOPER_URL) }) { Text("Developed by ${Brand.DEVELOPER}", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, textAlign = TextAlign.Center) }
}

/** Under a new-password field: what it still needs, how strong it is, and a button that makes a strong one. */
@Composable
private fun PasswordHelp(password: String, email: String, suggested: Boolean, onSuggest: (String) -> Unit) {
    val rules = com.fitdecoded.india.domain.PasswordRules
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        rules.check(password, email).forEach { r ->
            Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                Icon(if (r.ok) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, if (r.ok) "Done" else "Still needed",
                    tint = if (r.ok) FD.Accent else FD.TextFaint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(r.label, style = MaterialTheme.typography.bodySmall, color = if (r.ok) FD.Text else FD.TextMuted)
            }
        }
        if (password.isNotEmpty()) {
            val s = rules.strength(password, email)
            Text("Strength: ${s.label}", style = MaterialTheme.typography.labelLarge,
                color = when (s) { com.fitdecoded.india.domain.PasswordRules.Strength.WEAK -> FD.Error; com.fitdecoded.india.domain.PasswordRules.Strength.GOOD -> FD.Warning; else -> FD.Accent })
        }
        if (suggested) Text("Save this password in your password manager, or write it down somewhere safe.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        TextButton({ onSuggest(rules.suggest()) }, contentPadding = PaddingValues(horizontal = 0.dp)) {
            Icon(Icons.Default.Key, null, tint = FD.Accent, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            Text(if (suggested) "Suggest another" else "Suggest a strong password", color = FD.Accent)
        }
    }
}

/** Shown after sign-in when the account already holds synced data (e.g. on a new phone). */
@Composable
internal fun RestoreCard(onSkip: () -> Unit) {
    val ctx = LocalContext.current
    val actions = rememberActions()
    var pass by remember { mutableStateOf("") }
    var confirmReplace by remember { mutableStateOf(false) }
    FDCard {
        Icon(Icons.Default.CloudDownload, null, tint = FD.Accent, modifier = Modifier.size(32.dp))
        Text("Welcome back", style = MaterialTheme.typography.titleLarge)
        Text("Your account has synced data. Enter your sync passphrase to bring it to this phone.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        Spacer(Modifier.height(10.dp))
        FDPasswordField(
            pass, { pass = it }, "Sync passphrase",
            supportingText = if (pass.isNotEmpty() && pass.length < 8) "Minimum 8 characters required" else null,
        )
        Spacer(Modifier.height(10.dp))
        PrimaryButton("Restore my data", { confirmReplace = true }, Modifier.fillMaxWidth(), enabled = pass.length >= 8, icon = Icons.Default.CloudDownload)
        TextButton(onSkip) { Text("Not now", color = FD.TextMuted) }
    }
    if (confirmReplace) ConfirmDialog("Replace data on this phone?", "Data on this phone will be replaced by your synced data. A safety copy is kept. The app will restart.", "Restore", {
        actions.run { sync.applyCloud(pass); settings.setOnboarded(true); restartApp(ctx) }
    }, { confirmReplace = false })
}

/**
 * The account part of Backup & sync (see BackupSyncScreen): sign in/out, encrypted live sync, conflict handling and
 * account deletion. Shown only when accounts are set up in this build.
 */
@Composable
fun ColumnScope.AccountSyncSection(nav: (String) -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val actions = rememberActions()
    val session by c.auth.session.collectAsStateWithLifecycle()
    val status by c.sync.status.collectAsStateWithLifecycle()
    val isPro by c.billing.isPro.collectAsStateWithLifecycle()
    var pass by remember { mutableStateOf("") }
    var pass2 by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<String?>(null) }
    run {
        val s = session
        if (!c.auth.configured) return
        if (s == null) {
            FDCard {
                Icon(Icons.Default.CloudSync, null, tint = FD.Accent, modifier = Modifier.size(32.dp))
                Text("Sync across your devices", style = MaterialTheme.typography.titleLarge)
                Text("Create a free account to keep an encrypted copy of your data in the cloud, sync it automatically and restore it on a new phone.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Sign in or create account", { nav(com.fitdecoded.india.ui.nav.R.AUTH) }, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Filled.Login)
            }
            return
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
                CloudSync.State.OFF -> if (!isPro) {
                    Text("Cloud sync is a Pro feature", style = MaterialTheme.typography.titleMedium)
                    Text("Keep an end-to-end encrypted copy of your data in the cloud and in sync across phones. Local backups stay free.",
                        style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton("See Pro plans", { nav(com.fitdecoded.india.ui.nav.R.PAYWALL) }, Modifier.fillMaxWidth(), icon = Icons.Default.WorkspacePremium)
                } else {
                    Text("Turn on sync", style = MaterialTheme.typography.titleMedium)
                    Text("Choose a sync passphrase. Your data is encrypted on this phone with it before upload, so nobody else (not even the server) can read it. " +
                        "If you've used sync before, enter the same passphrase as last time. You'll need it to restore on another phone. It can't be recovered if forgotten.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    Spacer(Modifier.height(10.dp))
                    var passErr by remember { mutableStateOf<String?>(null) }
                    FDPasswordField(pass, { pass = it; passErr = null }, "Sync passphrase (8+ characters)",
                        errorText = if (pass.isNotEmpty() && pass.length < 8) "Minimum 8 characters" else null,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Next)
                    Spacer(Modifier.height(8.dp))
                    FDPasswordField(pass2, { pass2 = it; passErr = null }, "Repeat passphrase",
                        errorText = passErr ?: if (pass2.isNotEmpty() && pass != pass2) "Passphrases don't match" else null)
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton("Turn on sync", {
                        if (pass != pass2) { passErr = "Passphrases don't match"; return@PrimaryButton }
                        actions.run { sync.enable(pass); pass = ""; pass2 = "" }
                    }, Modifier.fillMaxWidth(), enabled = pass.length >= 8 && pass == pass2, icon = Icons.Default.CloudSync)
                }
                CloudSync.State.UPDATE_AVAILABLE, CloudSync.State.CONFLICT -> {
                    val conflict = status.state == CloudSync.State.CONFLICT
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (conflict) Icons.Default.Warning else Icons.Default.CloudDownload, null, tint = if (conflict) FD.Warning else FD.Accent)
                        Spacer(Modifier.width(8.dp))
                        Text(if (conflict) "Sync conflict" else "Update available", style = MaterialTheme.typography.titleMedium)
                    }
                    if (status.needsPassphrase) {
                        Text("Your cloud data is locked with a different sync passphrase than the one on this phone. Nothing is lost. " +
                            "Enter the passphrase you used before, and both copies are combined. This phone then uses that passphrase too.",
                            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        Spacer(Modifier.height(10.dp))
                        FDPasswordField(pass, { pass = it }, "Earlier sync passphrase",
                            errorText = if (pass.isNotEmpty() && pass.length < 8) "Minimum 8 characters" else null)
                        Spacer(Modifier.height(10.dp))
                        PrimaryButton("Unlock and combine both", { actions.run(guardKey = "sync_unlock") { sync.unlock(pass); pass = "" } },
                            Modifier.fillMaxWidth(), enabled = pass.length >= 8, icon = Icons.Default.LockOpen)
                        Spacer(Modifier.height(10.dp))
                        Text("Can't remember it? You can replace the cloud copy with this phone's data. The locked copy is saved on this phone first.",
                            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton("Keep this phone's data", { confirm = "phone" }, Modifier.fillMaxWidth(), icon = Icons.Default.PhoneAndroid)
                        return@FDCard
                    }
                    Text(status.message.orEmpty() + " Try combining again, or choose one copy to keep. The other copy is saved as a safety backup on this phone.",
                        style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton("Combine both (keep everything)", { actions.run { sync.syncNow() } }, Modifier.fillMaxWidth(), icon = Icons.Default.Sync)
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton("Use cloud data on this phone", { confirm = "cloud" }, Modifier.fillMaxWidth(), icon = Icons.Default.CloudDownload)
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
                    SyncStatusLine(modifier = Modifier.padding(top = 2.dp))
                    status.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (status.state == CloudSync.State.ERROR) FD.Error else FD.TextMuted) }
                    Text(if (status.state == CloudSync.State.ERROR) "It will retry automatically. You don't need to do anything once the problem is fixed."
                        else "Live: changes upload within seconds, and updates from your other devices show up within 30 seconds while the app is open. When the app is closed, Android lets it check every 15 minutes. If two devices change data at the same time, both sets of changes are combined.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton("Sync now", { actions.run { sync.syncNow() } }, Modifier.weight(1f), enabled = !syncing, icon = Icons.Default.Sync)
                        SecondaryButton("Turn off", { confirm = "off" }, Modifier.weight(1f))
                    }
                }
            }
        }
        SecondaryButton("Sign out", { confirm = "signout" }, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Filled.Logout)
        SecondaryButton("Delete account", { confirm = "delete" }, Modifier.fillMaxWidth(), icon = Icons.Default.DeleteForever, color = FD.Error)
        Disclaimer("Deleting your account removes it and your cloud copy from the server. Data on this phone stays until you clear it in Settings › Privacy & delete data.")
    }
    when (confirm) {
        "cloud" -> ConfirmDialog("Use cloud data?", "Data on this phone will be replaced by the cloud copy. A safety copy is kept on this phone. The app will restart.", "Replace & restart",
            { actions.run { sync.applyCloud(); restartApp(ctx) } }, { confirm = null })
        "phone" -> ConfirmDialog("Keep this phone's data?", "The cloud copy will be replaced by this phone's data. A copy of the old cloud data is saved on this phone first.", "Keep this phone",
            { actions.run("Cloud updated") { sync.keepThisPhone() } }, { confirm = null })
        "off" -> ConfirmDialog("Turn off sync?", "Changes will stop uploading. Your cloud copy stays until you delete your account.", "Turn off",
            { c.sync.disable() }, { confirm = null })
        "signout" -> ConfirmDialog("Sign out?", "Cloud sync will stop on this device until you sign in again. Your data stays on this phone.", "Sign out",
            { actions.run("Signed out") { sync.reset(); auth.signOut() } }, { confirm = null })
        "delete" -> ConfirmDialog("Delete account permanently?", "Your account and its cloud data will be deleted. This can't be undone.", "Delete account",
            { actions.run("Account deleted") { kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { auth.deleteAccount(); sync.reset() } } }, { confirm = null }, destructive = true)
    }
}


/** "just now", "3 min ago", "today 14:05", or a date. */
fun syncAgo(at: Long, now: Long = System.currentTimeMillis()): String {
    if (at <= 0) return "not yet"
    val s = (now - at) / 1000
    return when {
        s < 60 -> "just now"
        s < 3600 -> "${s / 60} min ago"
        Dates.dayOf(at) == Dates.dayOf(now) -> "today ${Dates.fmtTime(at)}"
        else -> "${Dates.fmtDay(Dates.dayOf(at))} ${Dates.fmtTime(at)}"
    }
}

/** Live sync state; the text refreshes by itself. [compact] is the small badge used on Home. */
@Composable
fun SyncStatusLine(compact: Boolean = false, modifier: Modifier = Modifier) {
    val c = LocalContext.current.container
    val status by c.sync.status.collectAsStateWithLifecycle()
    val pending by c.sync.pending.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(10_000); now = System.currentTimeMillis() } }
    val (icon, color, text) = when {
        status.state == CloudSync.State.OFF -> Triple(Icons.Default.CloudOff, FD.TextFaint, "Sync off")
        status.state == CloudSync.State.SYNCING -> Triple(Icons.Default.CloudSync, FD.Accent, "Syncing…")
        status.state == CloudSync.State.ERROR -> Triple(Icons.Default.CloudOff, FD.Error, if (compact) "Sync problem" else "Sync problem · retrying")
        status.state == CloudSync.State.CONFLICT -> Triple(Icons.Default.SyncProblem, FD.Warning, "Sync conflict")
        status.state == CloudSync.State.UPDATE_AVAILABLE -> Triple(Icons.Default.CloudDownload, FD.Warning, "Cloud update")
        pending -> Triple(Icons.Default.CloudUpload, FD.Accent, "Saving changes…")
        else -> Triple(Icons.Default.CloudDone, FD.Accent, if (compact) "Synced ${syncAgo(status.lastSyncAt, now)}" else "Live · synced ${syncAgo(status.lastSyncAt, now)}")
    }
    val highlight = status.state == CloudSync.State.ERROR || status.state == CloudSync.State.CONFLICT || status.state == CloudSync.State.UPDATE_AVAILABLE
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(if (compact) 14.dp else 16.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall, color = if (compact && !highlight) FD.TextMuted else color)
    }
}
