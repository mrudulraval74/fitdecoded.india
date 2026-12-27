package com.fitdecoded.india.ui.screens.profile

import com.fitdecoded.india.ui.i18n.Text
import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.bringIntoViewRequester
import com.fitdecoded.india.ui.screens.account.AccountSyncSection
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.MainActivity
import com.fitdecoded.india.backup.BackupManager
import com.fitdecoded.india.backup.DriveBackup
import com.fitdecoded.india.backup.Exporter
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.ReminderSetting
import com.fitdecoded.india.data.prefs.AiProvider
import com.fitdecoded.india.data.prefs.SecureStore
import com.fitdecoded.india.notify.Reminders
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import kotlin.system.exitProcess

@Composable
fun SettingsScreen(nav: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val actions = rememberActions()
    val s by c.settings.settings.collectAsStateWithLifecycle(null)
    val canBio = remember { BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS }
    var tab by rememberSaveable { mutableStateOf("Preferences") }
    ScreenScaffold("Settings", back, contentModifier = Modifier.swipeTabs(listOf("Preferences", "AI & Alerts", "Privacy & Data"), tab) { tab = it }) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_profile_identity,
            title = "Make the app yours",
            subtitle = "Units, theme, AI, reminders and backups",
            badge = "Settings",
            height = 100.dp,
        )
        SegmentBar(listOf("Preferences", "AI & Alerts", "Privacy & Data"), tab, { it }, { tab = it })
        when (tab) {
            "Preferences" -> {
                com.fitdecoded.india.ui.i18n.LanguagePicker()
                FDCard(padding = 14.dp) {
                    Text("Appearance", style = MaterialTheme.typography.titleSmall)
                    Text("Dark keeps the classic FitDecoded look; System follows your phone.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    Spacer(Modifier.height(8.dp))
                    ChoiceChips(com.fitdecoded.india.ui.theme.ThemeMode.entries, s?.themeMode, { it.label }, { m -> actions.run { c.settings.setThemeMode(m) } })
                    Spacer(Modifier.height(10.dp))
                    Text("Units", style = MaterialTheme.typography.titleSmall)
                    ChoiceChips(listOf("metric", "imperial"), s?.unitSystem ?: "metric", { if (it == "imperial") "Imperial (lb, in, fl oz)" else "Metric (kg, cm, ml)" }, { u ->
                        actions.run {
                            c.settings.setUnitSystem(u)
                            repo.profileDao.get()?.let { p -> if (p.units != u) repo.profileDao.upsert(p.copy(units = u)) }
                        }
                    })
                }
                NavRow(Icons.Default.Person, "Personal profile", "Name, height, units, diet") { nav(R.EDIT_PROFILE) }
                NavRow(Icons.Default.Flag, "Fitness goals", "Multi-goal mix & history") { nav(R.GOALS) }
                NavRow(Icons.Default.Restaurant, "Nutrition targets", "Calories, macros & cycling") { nav(R.TARGETS) }
                com.fitdecoded.india.owner.GymReferralCard()
            }
            "AI & Alerts" -> {
                NavRow(Icons.Default.Notifications, "Habit reminders", "Workout, water, meals, sleep, weight") { nav(R.REMINDERS) }
                NavRow(Icons.Default.Vaccines, "Medication & supplement alerts", "Per-dose timed reminders & schedule") { nav(R.MEDICATIONS) }
                NavRow(Icons.Default.AutoAwesome, "AI features", if (s?.cloudAiConsent == true) "Allowed" else "Not allowed") { nav(R.AI_SETTINGS) }
                NavRow(Icons.Default.Watch, "Watch & Health Connect", "2-way steps, sleep, HR, BP & glucose") { nav(R.HEALTH) }
            }
            else -> {
                FDCard(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Fingerprint, null, tint = FD.Accent); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { Text("App lock", style = MaterialTheme.typography.titleSmall); Text(if (canBio) "Require fingerprint/face or screen lock to open" else "Set up a screen lock on your phone to enable", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) }
                        Switch(s?.biometricLock == true, { v -> actions.run(if (v) "App lock on" else "App lock off") { if (v) com.fitdecoded.india.AppLockEvents.enabledHere.tryEmit(Unit); settings.setBiometric(v) } }, enabled = canBio, colors = SwitchDefaults.colors(checkedTrackColor = FD.Accent))
                    }
                }
                NavRow(Icons.Default.Backup, "Backup & sync", "Google Drive, backup file and cloud sync") { nav(R.BACKUP) }
                NavRow(Icons.Default.TableChart, "Export data (CSV)", "All records as spreadsheet files") {
                    actions.run { shareFile(appContext, Exporter(appContext, repo).exportCsv(), "application/zip", "Export FitDecoded data") }
                }
                NavRow(Icons.Default.Shield, "Privacy & delete data", "What leaves your device; erase everything") { nav(R.PRIVACY) }
                NavRow(Icons.Default.Info, "About FitDecoded", "Developer information & version") { nav(R.ABOUT) }
                SocialLinks()
            }
        }
    }
}

/**
 * AI features: the user's consent switch and the current status. AI itself (model, limits, which features are on) is
 * set up by the owner in the owner console, so there is nothing to configure here.
 */
@Composable
fun AiSettingsScreen(back: () -> Unit) {
    val c = LocalContext.current.container
    val actions = rememberActions()
    val s by c.settings.settings.collectAsStateWithLifecycle(null)
    val remote by c.owner.state.collectAsStateWithLifecycle()
    val st = s ?: return
    val ownerOn = remember(remote) { c.ai.ownerAllowsAi() }
    ScreenScaffold("AI features", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_coach_ai,
            title = when { !ownerOn -> "AI is paused"; st.cloudAiConsent -> "AI is on"; else -> "AI is off" },
            subtitle = "Included. No key or setup needed",
            badge = "AI",
            height = 100.dp,
        )
        FDCard {
            Text(when {
                !ownerOn -> "AI is paused by FitDecoded right now. Offline tools keep working."
                st.cloudAiConsent -> "AI is on: meal and scale photos, the AI coach, AI plans and recipes are ready."
                else -> "AI is off. Allow it below, or the first time you use an AI feature."
            }, style = MaterialTheme.typography.bodyMedium)
        }
        FDCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Allow AI features", style = MaterialTheme.typography.titleSmall)
                    Text("When you tap Analyse or Ask: meal/scale/report photos (location stripped) and a summary of your fitness and health data (diet, allergies, conditions, medicines, vitals, lab results) are sent through FitDecoded's server to Google's Gemini AI and processed under Google's terms. Your photos and health data aren't stored on our server (only if you report an AI answer is its text kept for review), and nothing is sent in the background.",
                        style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
                Switch(st.cloudAiConsent, { v -> actions.run(if (v) "AI allowed" else "AI turned off") { settings.setCloudConsent(v) } }, colors = SwitchDefaults.colors(checkedTrackColor = FD.Accent))
            }
        }
        if (ownerOn) com.fitdecoded.india.ui.screens.pro.AiAllowanceCard()
        Disclaimer("Core tracking works fully offline. Workout suggestions, health safety checks, weight-scale reading and the offline coach always run on this phone, with or without AI.")
    }
}

@Composable
fun RemindersScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val repo = ctx.container.repo
    val actions = rememberActions()
    val reminders by repo.habitDao.observeReminders().collectAsStateWithLifecycle(emptyList())
    var canNotify by remember { mutableStateOf(Reminders.canNotify(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = it }
    var editing by remember { mutableStateOf<ReminderSetting?>(null) }
    fun save(r: ReminderSetting) = actions.run { repo.habitDao.upsertReminder(r); Reminders.schedule(ctx, r) }
    ScreenScaffold("Reminders", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_fasting_habits,
            title = "Gentle daily nudges",
            subtitle = "Each one skips itself once you've logged",
            badge = "Reminders",
            height = 100.dp,
        )
        if (!canNotify && Build.VERSION.SDK_INT >= 33) FDCard {
            Text("Notifications are off for FitDecoded.", style = MaterialTheme.typography.titleSmall)
            PrimaryButton("Allow notifications", { permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        Disclaimer("All reminders are off by default. They skip themselves when not needed (e.g. no water reminder once you've hit your target). Android may delay them slightly to save battery.")
        reminders.sortedBy { Reminders.labels.keys.indexOf(it.type) }.forEach { r ->
            FDCard(padding = 14.dp, onClick = { editing = r }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Reminders.labels[r.type] ?: r.type, style = MaterialTheme.typography.titleSmall)
                        Text(when (r.type) { "water" -> "Every ${r.intervalHours} h from %02d:%02d".format(r.hour, r.minute); "measurements" -> "Weekly at %02d:%02d".format(r.hour, r.minute); else -> "Daily at %02d:%02d".format(r.hour, r.minute) },
                            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                    Switch(r.enabled, { v ->
                        if (v && !canNotify && Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        save(r.copy(enabled = v))
                    }, colors = SwitchDefaults.colors(checkedTrackColor = FD.Accent))
                }
            }
        }
    }
    editing?.let { r -> ReminderTimeDialog(r, { editing = null }) { save(it); editing = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimeDialog(r: ReminderSetting, onDismiss: () -> Unit, onSave: (ReminderSetting) -> Unit) {
    val st = rememberTimePickerState(r.hour, r.minute, true)
    var interval by remember { mutableIntStateOf(r.intervalHours.coerceAtLeast(1)) }
    AlertDialog(onDismiss, containerColor = FD.Panel, title = { Text(Reminders.labels[r.type] ?: "") }, text = {
        Column {
            TimePicker(st)
            if (r.type == "water") { Text("Repeat every $interval h"); Slider(interval.toFloat(), { interval = it.toInt() }, valueRange = 1f..6f, steps = 4, colors = SliderDefaults.colors(thumbColor = FD.Accent, activeTrackColor = FD.Accent)) }
        }
    }, confirmButton = { TextButton({ onSave(r.copy(hour = st.hour, minute = st.minute, intervalHours = interval)) }) { Text("Save", color = FD.Accent) } }, dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}

/**
 * Backup & sync: one page for every way to keep a copy of your data (UX tracker A12 merged "Account & sync" and
 * "Backup & restore"). Google Drive backup, a backup file, then the cloud account and live sync. Links to the old
 * account page open it with the account section in view ([showAccount]).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun BackupSyncScreen(nav: (String) -> Unit, back: () -> Unit, showAccount: Boolean = false) {
    val c = LocalContext.current.container
    val accountView = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    if (showAccount && c.auth.configured) LaunchedEffect(Unit) { kotlinx.coroutines.delay(350)
        // A rect taller than the screen makes the list scroll the heading to the top, not just to the bottom edge.
        accountView.bringIntoView(androidx.compose.ui.geometry.Rect(0f, 0f, 1f, 100_000f))
    }
    ScreenScaffold("Backup & sync", back) {
        Text("Keep a copy of your data so you can restore it on a new phone. Use one or more of these.", style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
        // Google Drive (optional): connect, back up, restore, disconnect. Has its own "Google Drive" heading.
        if (com.fitdecoded.india.BuildConfig.DRIVE_BACKUP_ENABLED) DriveBackupCard()
        BackupFileSection()
        if (c.auth.configured) {
            SectionTitle("Account & cloud sync", modifier = Modifier.bringIntoViewRequester(accountView))
            AccountSyncSection(nav)
        }
    }
}

/** The backup-file part of Backup & sync: save an encrypted file of everything, or restore one. */
@Composable
private fun ColumnScope.BackupFileSection() {
    val ctx = LocalContext.current
    val c = ctx.container
    val actions = rememberActions()
    var password by remember { mutableStateOf("") }
    var encrypt by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<BackupManager.Inspected?>(null) }
    var restorePassword by remember { mutableStateOf("") }
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val createLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) { busy = true; actions.run(onDone = { busy = false }) { try { val m = backup.createBackup(uri, if (encrypt) password else null); com.fitdecoded.india.ui.screens.home.FirstWeekPrefs.markBackupMade(ctx); actions.toast("Backup saved: ${m.imageCount} photos included") } finally { busy = false } } }
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) { restoreUri = uri; restorePassword = "" ; busy = true
        actions.run(onDone = { busy = false }) { try { pendingRestore = backup.inspect(uri, null) } catch (e: com.fitdecoded.india.backup.BackupException) { if (e.message?.contains("encrypted") == true) pendingRestore = null.also { actions.toast("Encrypted backup: enter its password below") } else throw e } finally { busy = false } } } }
    run {
        SectionTitle("Save a backup file")
        Disclaimer("Backups contain your full database and private photos. Store them somewhere safe (e.g. a USB drive or your own cloud folder). With encryption on, nobody can read the file without your password, and it can't be recovered if you forget it.")
        FDCard {
            FDSwitchRow("Encrypt with password", encrypt, { encrypt = it })
            if (encrypt) {
                FDPasswordField(
                    password, { password = it }, "Password (min 8 characters)",
                    errorText = if (password.isNotEmpty() && password.length < 8) "Minimum 8 characters" else null,
                )
            }
            Spacer(Modifier.height(8.dp))
            PrimaryButton("Save backup file", { createLauncher.launch("FitDecoded_backup_${Dates.date(Dates.today())}.fdbackup") }, Modifier.fillMaxWidth(), enabled = !busy && (!encrypt || password.length >= 8), icon = Icons.Default.Save)
        }
        SectionTitle("Restore a backup file")
        FDCard {
            Text("Restoring replaces ALL current data with the backup. A safety copy of your current data is saved first.", style = MaterialTheme.typography.bodySmall, color = FD.Warning)
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Choose backup file", { openLauncher.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = !busy, icon = Icons.Default.FolderOpen)
            if (restoreUri != null && pendingRestore == null) {
                Spacer(Modifier.height(8.dp))
                FDPasswordField(restorePassword, { restorePassword = it }, "Backup password (if encrypted)")
                TextButton({ busy = true; actions.run(onDone = { busy = false }) { try { pendingRestore = backup.inspect(restoreUri!!, restorePassword) } finally { busy = false } } }) { Text("Unlock & check backup", color = FD.Accent) }
            }
        }
        if (busy) InlineLoader()
    }
    pendingRestore?.let { ins ->
        ConfirmDialog("Restore this backup?",
            "Backup from ${Dates.fmtDay(Dates.dayOf(ins.manifest.createdAt))} (app ${ins.manifest.appVersion}, ${ins.manifest.imageCount} photos) passed validation.\n\nThis will REPLACE all current data. A safety copy is kept on this device. The app will restart.",
            "Restore & restart", {
                busy = true
                actions.run {
                    backup.restore(ins)
                    DriveBackup.applyPrefs(appContext, ins.zip)
                    val intent = Intent(appContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    appContext.startActivity(intent); exitProcess(0)
                }
            }, { pendingRestore = null }, destructive = true)
    }
}

@Composable
fun PrivacyScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val actions = rememberActions()
    val prefs by ctx.container.settings.settings.collectAsStateWithLifecycle(null)
    var step by remember { mutableIntStateOf(0) }
    var askAnalytics by remember { mutableStateOf(false) }
    ScreenScaffold("Privacy", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_profile_identity,
            title = "No ads. Your data stays here",
            subtitle = "See what leaves the phone, or erase everything",
            badge = "Privacy",
            height = 100.dp,
        )
        SecondaryButton("Read the full privacy policy", { ctx.startActivity(android.content.Intent(ctx, com.fitdecoded.india.PrivacyPolicyActivity::class.java)) }, Modifier.fillMaxWidth(), icon = Icons.Default.Policy)
        FDCard {
            Text("Where your data goes", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            listOf(
                "No ads, no data selling and no advertising or tracking SDKs.",
                "Your meals, workouts, body and health records live in a private database on this phone. Android cloud backup is off for app data.",
                "Progress, meal and scale photos stay in private app storage, never in your gallery. Location is removed from photos.",
                "Weight-scale reading, barcode reading and health safety checks run on this phone.",
                "Sent automatically when online, with no health data: a random install ID, app version, phone model, Android version and language, so we can show updates, your Pro status and your AI allowance.",
                "Sent only when you choose: AI requests (through our server to Google Gemini, after consent; not stored); barcode numbers to Open Food Facts (after consent); Google Drive backups (encrypted); issue reports you send; usage counts if you turn on analytics; files you export or share.",
                "Account & cloud sync is optional, and your data is encrypted on this phone before upload.",
                "Our server keeps: your sign-in email (if you sign in), install records, subscription status, AI usage amounts, the consents you give, reports you send and, if sync is on, your encrypted data. Full details are in the privacy policy.",
            ).forEach { Row(Modifier.padding(vertical = 3.dp)) { Text("•  ", color = FD.Accent); Text(it, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) } }
        }
        SectionTitle("Help improve FitDecoded")
        FDCard {
            FDSwitchRow(
                title = "Share usage analytics",
                checked = prefs?.usageAnalytics == true,
                onCheckedChange = { on ->
                    // Turning it on needs an explicit "I agree" in a dialog; turning it off is immediate.
                    if (on) askAnalytics = true
                    else actions.run("Usage sharing is off") {
                        settings.setUsageAnalytics(false)
                        com.fitdecoded.india.owner.UsageReport.clear(ctx)
                    }
                },
                subtitle = "Off by default. Sends which features you open and how often you log with one tap, e.g. \"water: 3 opens, 2 logs\", with your anonymous install ID. Never amounts, foods, weights, doses or any other health data. Turning it off deletes anything not yet sent.",
                icon = Icons.Default.Insights,
            )
        }
        SectionTitle("Danger zone")
        FDCard {
            Text("Reset app", style = MaterialTheme.typography.titleSmall, color = FD.Error)
            Text("Full clean-up: erases your profile, every log, photos, settings, keys and reminders, like reinstalling the app. Export or back up first if you want to keep anything.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Reset app", { step = 1 }, Modifier.fillMaxWidth(), color = FD.Error, icon = Icons.Default.RestartAlt)
        }
    }
    if (step == 1) ResetAppDialog { step = 0 }
    if (askAnalytics) androidx.compose.material3.AlertDialog(
        onDismissRequest = { askAnalytics = false },
        title = { Text("Share usage analytics?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("If you agree, FitDecoded sends us once a day:", style = MaterialTheme.typography.bodyMedium)
                listOf(
                    "which features you open and how often you use one-tap logging, e.g. \"water: 3 opens, 2 logs\"",
                    "your anonymous install ID and app version",
                ).forEach { Row { Text("•  ", color = FD.Accent); Text(it, style = MaterialTheme.typography.bodySmall) } }
                Text("Never your name, email, foods, amounts, weights, doses or any other health data. We use it only to improve the app and keep it for 12 months.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Text("You can turn it off any time here; anything not yet sent is deleted.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton({
                askAnalytics = false
                actions.run("Thanks! Usage sharing is on") { settings.setUsageAnalytics(true) }
            }) { Text("I agree") }
        },
        dismissButton = { androidx.compose.material3.TextButton({ askAnalytics = false }) { Text("Not now") } },
    )
}

/**
 * Full factory reset of FitDecoded: clears ALL app data (database, photos, DataStore, prefs, encrypted keys,
 * caches, scheduled work and alarms) through Android's own "Clear storage". The app closes; reopening starts fresh.
 * Data FitDecoded already wrote into Health Connect stays there (it belongs to Health Connect; manage it there).
 */
@Composable
fun ResetAppDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var typed by remember { mutableStateOf("") }
    AlertDialog(onDismiss, containerColor = FD.Panel, icon = { Icon(Icons.Default.RestartAlt, null, tint = FD.Error) },
        title = { Text("Reset FitDecoded?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Everything on this phone is deleted: profile, workouts, meals, weight, photos, fasting, settings and keys. This can't be undone. The app will close; open it again to start fresh.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Text("Type RESET to confirm", style = MaterialTheme.typography.labelMedium)
                TextInput(typed, { typed = it.uppercase() }, "RESET")
            }
        },
        confirmButton = { TextButton({
            Reminders.cancelAll(ctx)
            com.fitdecoded.india.notify.Alerts.cancelRest(ctx)
            com.fitdecoded.india.notify.Alerts.cancel(ctx, com.fitdecoded.india.notify.Alerts.FAST)
            androidx.core.app.NotificationManagerCompat.from(ctx).cancelAll()
            val am = ctx.getSystemService(android.app.ActivityManager::class.java)
            // Wipes all app data and kills the process (same as Settings › Apps › Clear storage).
            if (am?.clearApplicationUserData() != true) {
                ctx.deleteDatabase(com.fitdecoded.india.data.db.AppDatabase.NAME)
                ctx.filesDir.deleteRecursively(); ctx.cacheDir.deleteRecursively()
                java.io.File(ctx.applicationInfo.dataDir, "shared_prefs").deleteRecursively()
                exitProcess(0)
            }
        }, enabled = typed.trim() == "RESET") { Text("Reset everything", color = FD.Error, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}
