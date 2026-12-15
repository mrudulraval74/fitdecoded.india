package com.fitdecoded.india.ui.screens.profile

import com.fitdecoded.india.ui.i18n.Text
import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.*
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
            title = "Preferences & security",
            subtitle = "Units, appearance, AI providers, alerts & encrypted data vaults",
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
                NavRow(Icons.Default.AutoAwesome, "AI configuration", s?.aiProvider?.label ?: "Offline") { nav(R.AI_SETTINGS) }
                NavRow(Icons.Default.Watch, "Watch & Health Connect", "2-way steps, sleep, HR, BP & glucose") { nav(R.HEALTH) }
            }
            else -> {
                FDCard(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Fingerprint, null, tint = FD.Accent); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { Text("App lock", style = MaterialTheme.typography.titleSmall); Text(if (canBio) "Require fingerprint/face or screen lock to open" else "Set up a screen lock on your phone to enable", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) }
                        Switch(s?.biometricLock == true, { v -> actions.run(if (v) "App lock on" else "App lock off") { settings.setBiometric(v) } }, enabled = canBio, colors = SwitchDefaults.colors(checkedTrackColor = FD.Accent))
                    }
                }
                NavRow(Icons.Default.Backup, "Backup & restore", "Encrypted local backups") { nav(R.BACKUP) }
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

@Composable
fun AiSettingsScreen(back: () -> Unit) {
    val c = LocalContext.current.container
    val actions = rememberActions()
    val s by c.settings.settings.collectAsStateWithLifecycle(null)
    val st = s ?: return
    var key by remember { mutableStateOf("") }
    var hasKey by remember { mutableStateOf(false) }
    var url by remember(st.ollamaUrl) { mutableStateOf(st.ollamaUrl) }
    var model by remember(st.ollamaModel) { mutableStateOf(st.ollamaModel) }
    var vision by remember(st.ollamaVisionModel) { mutableStateOf(st.ollamaVisionModel) }
    var gModel by remember(st.geminiModel) { mutableStateOf(st.geminiModel) }
    var testing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { hasKey = !c.secure.get(SecureStore.GEMINI_KEY).isNullOrBlank() }
    ScreenScaffold("AI configuration", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_coach_ai,
            title = "On-device & cloud AI",
            subtitle = if (com.fitdecoded.india.ai.AiService.hasBuiltInKey) "AI is included: no key needed" else "Offline works everywhere; optionally connect Gemini or local Ollama",
            badge = st.aiProvider.label,
            height = 100.dp,
        )
        Disclaimer("Core tracking works fully offline. AI adds food-photo recognition, open-ended coach answers and a fallback for hard-to-read scales. Workout recommendations and weight OCR always work offline.")
        Text("Provider", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        ChoiceChips(AiProvider.entries, st.aiProvider, { it.label }, { p -> actions.run { settings.setAiProvider(p) } })
        when (st.aiProvider) {
            AiProvider.NONE -> FDCard { Text("Offline only. Nothing is sent anywhere. The coach answers common questions from your data on-device.", color = FD.TextMuted) }
            AiProvider.GEMINI -> {
                FDCard {
                    val builtIn = com.fitdecoded.india.ai.AiService.hasBuiltInKey
                    var advanced by remember { mutableStateOf(false) }
                    Text(if (builtIn) "AI is ready" else "Google Gemini API key", style = MaterialTheme.typography.titleSmall)
                    if (builtIn && !hasKey && !advanced) {
                        Text("AI is included with FITDECODED. There's no key or setup needed: just allow it below.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        TextButton({ advanced = true }) { Text("Advanced: use your own Gemini key", color = FD.TextFaint) }
                    } else {
                    Text(when {
                        hasKey -> "Using your own key, stored encrypted with the Android Keystore." + if (builtIn) " Remove it to go back to the built-in key." else ""
                        builtIn -> "FITDECODED's built-in key is active. No setup needed. Optionally add your own key (from aistudio.google.com) to use your own quota."
                        else -> "No key stored. Get one at aistudio.google.com."
                    }, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    OutlinedTextField(key, { key = it.trim() }, Modifier.fillMaxWidth(), label = { Text(if (hasKey) "Replace your key" else if (builtIn) "Your own key (optional)" else "Paste key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), colors = fieldColors())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        PrimaryButton("Save key", { actions.run("Key saved securely", onDone = { key = ""; hasKey = true }) { secure.put(SecureStore.GEMINI_KEY, key) } }, Modifier.weight(1f), enabled = key.length > 10)
                        if (hasKey) SecondaryButton("Remove", { actions.run("Key removed", onDone = { hasKey = false }) { secure.put(SecureStore.GEMINI_KEY, null) } }, Modifier.weight(1f), color = FD.Error)
                    }
                    TextInput(gModel, { gModel = it }, "Model")
                    TextButton({ actions.run("Model saved") { settings.setGeminiModel(gModel) } }) { Text("Save model", color = FD.Accent) }
                    }
                }
                FDCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Allow sending data to Google", style = MaterialTheme.typography.titleSmall)
                            Text("When you tap Analyse or Ask: meal/scale/report photos (location stripped) and a summary of your fitness and health data (diet, allergies, conditions, medicines, vitals, lab results) are sent to Google's Gemini API and processed under Google's terms. Nothing is sent in the background.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        }
                        Switch(st.cloudAiConsent, { v -> actions.run(if (v) "Consent given" else "Consent withdrawn") { settings.setCloudConsent(v) } }, colors = SwitchDefaults.colors(checkedTrackColor = FD.Accent))
                    }
                }
            }
            AiProvider.OLLAMA -> FDCard {
                Text("Ollama server", style = MaterialTheme.typography.titleSmall)
                Text("Runs AI on your own computer. Start Ollama with OLLAMA_HOST=0.0.0.0 and use your computer's LAN address. Plain http:// works only for private network addresses (192.168.x.x, 10.x.x.x); use https:// for anything else.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                TextInput(url, { url = it }, "Server URL, e.g. http://192.168.1.20:11434")
                if (url.isNotBlank() && !com.fitdecoded.india.ai.OllamaClient.isAllowedUrl(url)) Text("Use a local network address or https://", style = MaterialTheme.typography.bodySmall, color = FD.Error)
                TextInput(model, { model = it }, "Text model, e.g. llama3.2")
                TextInput(vision, { vision = it }, "Vision model, e.g. llava")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    PrimaryButton("Save", { actions.run("Saved") { settings.setOllama(url, model, vision) } }, Modifier.weight(1f))
                    SecondaryButton(if (testing) "Testing…" else "Test", {
                        testing = true
                        actions.run(onDone = { testing = false }) {
                            try { settings.setOllama(url, model, vision); val a = ai.ask("Reply with OK."); actions.toast(if (a.source == "ollama") "Connected to Ollama ✔" else "Couldn't reach Ollama. Check URL and that the model is pulled.") } finally { testing = false }
                        }
                    }, Modifier.weight(1f))
                }
            }
        }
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
            title = "Smart daily reminders",
            subtitle = "Habit alerts that skip automatically once today's goal is logged",
            badge = "Alerts",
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

@Composable
fun BackupScreen(back: () -> Unit) {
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
        if (uri != null) { busy = true; actions.run(onDone = { busy = false }) { try { val m = backup.createBackup(uri, if (encrypt) password else null); actions.toast("Backup saved: ${m.imageCount} photos included") } finally { busy = false } } }
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) { restoreUri = uri; restorePassword = "" ; busy = true
        actions.run(onDone = { busy = false }) { try { pendingRestore = backup.inspect(uri, null) } catch (e: com.fitdecoded.india.backup.BackupException) { if (e.message?.contains("encrypted") == true) pendingRestore = null.also { actions.toast("Encrypted backup: enter its password below") } else throw e } finally { busy = false } } } }
    ScreenScaffold("Backup & restore", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_onboarding_setup,
            title = "Encrypted local archive",
            subtitle = "Export a password-protected ZIP of all records & private photos",
            badge = "FDENC Vault",
            height = 100.dp,
        )
        Disclaimer("Backups contain your full database and private photos. Store them somewhere safe (e.g. a USB drive or your own cloud folder). With encryption on, nobody can read the file without your password, and it can't be recovered if you forget it.")
        SectionTitle("Create backup")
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
        SectionTitle("Restore")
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
    var step by remember { mutableIntStateOf(0) }
    ScreenScaffold("Privacy", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_profile_identity,
            title = "Zero ads · Local-first privacy",
            subtitle = "Read our policy, inspect what leaves the phone or erase local data",
            badge = "Privacy First",
            height = 100.dp,
        )
        SecondaryButton("Read the full privacy policy", { ctx.startActivity(android.content.Intent(ctx, com.fitdecoded.india.PrivacyPolicyActivity::class.java)) }, Modifier.fillMaxWidth(), icon = Icons.Default.Policy)
        FDCard {
            Text("Your data stays on this device", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            listOf(
                "No ads, no analytics, no data selling or third-party tracking SDKs.",
                "All records live in a private database on this phone. Android cloud backup is disabled for app data.",
                "Account & cloud sync is optional and encrypted on this device before upload.",
                "Progress, meal and scale photos are stored in private app storage, never in your gallery. Location data is stripped on import.",
                "Weight-scale and barcode reading run on-device.",
                "Data leaves the device only when YOU trigger it: AI requests to Gemini (after consent) or your own Ollama server; barcode lookups (only the number) on Open Food Facts after consent; files you export or share.",
                "Health safety checks on workouts and meal plans run on this phone. Your conditions, medicines and vitals are never sent to our server.",
                "Our server keeps only a record of the consents you give or withdraw (privacy policy, health data, AI, barcode lookups): yes/no, policy version and time.",
                "API keys are encrypted with the Android Keystore.",
            ).forEach { Row(Modifier.padding(vertical = 3.dp)) { Text("•  ", color = FD.Accent); Text(it, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) } }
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
