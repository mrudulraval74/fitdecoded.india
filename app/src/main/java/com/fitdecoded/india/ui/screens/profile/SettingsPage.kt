package com.fitdecoded.india.ui.screens.profile

import androidx.biometric.BiometricManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.AppLockEvents
import com.fitdecoded.india.BuildConfig
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.backup.Exporter
import com.fitdecoded.india.billing.ProPlans
import com.fitdecoded.india.container
import com.fitdecoded.india.data.repo.ValidationException
import com.fitdecoded.india.data.repo.goals
import com.fitdecoded.india.domain.BodyCalculator
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.domain.GoalMix
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.owner.GymReferralCard
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.i18n.LanguagePicker
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.i18n.Translator
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.nav.SettingsItem
import com.fitdecoded.india.ui.nav.SettingsSection
import com.fitdecoded.india.ui.screens.log.JumpButton
import com.fitdecoded.india.ui.screens.pro.ProBadge
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.ui.theme.ThemeMode
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt1
import com.fitdecoded.india.widget.WidgetPin
import com.fitdecoded.india.widget.WidgetPrefs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Settings: every setting of the app on one page, in six sections that open with a tap, so the closed page needs no
 * scrolling (FIT-369). The account menu under your picture on Today and You, the gear and All tools all open this
 * page; [section] is the part that is already open, and [item] a setting to open on top of it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingsPage(nav: (String) -> Unit, back: () -> Unit, section: SettingsSection? = null, item: SettingsItem? = null) {
    val ctx = LocalContext.current
    val c = ctx.container
    val repo = c.repo
    val actions = rememberActions()
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    val goal by repo.goal.collectAsStateWithLifecycle(null)
    val latest by repo.weightDao.observeLatest().collectAsStateWithLifecycle(null)
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val isPro by c.billing.isPro.collectAsStateWithLifecycle()
    val activePlan by c.billing.activePlan.collectAsStateWithLifecycle()
    val session by c.auth.session.collectAsStateWithLifecycle()
    val report = LocalIssueReporter.current
    var showWidgets by remember { mutableStateOf(false) }
    var showLanguages by rememberSaveable { mutableStateOf(false) }
    // Names of the open sections. Others stay open when one is opened, so nothing moves under the finger.
    var open by rememberSaveable { mutableStateOf(listOfNotNull(section?.name)) }

    // Scroll to the asked section once; coming back from a page opened here keeps the place the user left.
    val anchors = remember { SettingsSection.entries.associateWith { BringIntoViewRequester() } }
    var arrived by rememberSaveable { mutableStateOf(false) }
    suspend fun arriveAt(s: SettingsSection?, i: SettingsItem?) {
        when (i) {
            SettingsItem.LANGUAGE -> showLanguages = true
            SettingsItem.WIDGETS -> showWidgets = true
            null -> Unit
        }
        if (s != null) {
            delay(350) // let the cards above get their final height first
            // A rect taller than the screen puts the heading at the top, not just inside the bottom edge.
            anchors.getValue(s).bringIntoView(Rect(0f, 0f, 1f, 100_000f))
        }
    }
    LaunchedEffect(Unit) {
        if (!arrived) { arrived = true; arriveAt(section.takeIf { it != SettingsSection.PROFILE }, item) }
    }
    // A Jump to result that is on this same page: open it here, a link to the page already showing would do nothing.
    val scope = rememberCoroutineScope()
    fun jump(route: String) {
        if (route.substringBefore('?') != R.SETTINGS.substringBefore('?')) return nav(route)
        fun arg(name: String) = route.substringAfter("$name=", "").substringBefore('&')
        val s = SettingsSection.of(arg("section"))
        if (s != null && s.name !in open) open = open + s.name
        scope.launch { arriveAt(s, SettingsItem.of(arg("item"))) }
    }

    @Composable fun Section(s: SettingsSection, icon: ImageVector, summary: String, content: @Composable ColumnScope.() -> Unit) =
        FoldCard(icon, s.title, summary, s.name in open, { open = if (s.name in open) open - s.name else open + s.name },
            Modifier.bringIntoViewRequester(anchors.getValue(s)), content)

    Column(Modifier.fillMaxSize().verticalScrollSafe().padding(bottom = 32.dp)) {
        FDHeroHeader(
            imageRes = AppR.drawable.hero_profile_identity,
            title = "Settings",
            subtitle = profile?.let { p ->
                listOf(p.name.let { if (it.isBlank()) "" else com.fitdecoded.india.ui.i18n.Phrases.keep(it) }, "${Dates.age(p.dateOfBirthEpochDay)} yrs", Units.fmtHeight(p.heightCm, settings?.unitSystem), DietType.of(p.dietType).label)
                    .filter { it.isNotBlank() }.joinToString(" · ")
            },
            leading = {
                HeroIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", back)
                Spacer(Modifier.width(10.dp))
                ProfilePhotoButton(profile?.name)
            },
            actions = {
                JumpButton(::jump, onPhoto = true)
                MoreMenu(listOf(MenuEntry("All tools", Icons.Default.Apps) { nav(R.features()) }), onHero = true)
            },
        )
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(BentoGap)) {
            Section(SettingsSection.PROFILE, Icons.Default.Person, "Your details, goals and targets") {
                val bmi = profile?.let { p -> latest?.let { BodyCalculator.bmi(it.weightKg, p.heightCm) } }
                FoldRows(listOf(
                    { ListRow(Icons.Default.Person, "Edit profile", "Name, height, activity and diet") { nav(R.EDIT_PROFILE) } },
                    {
                        ListRow(Icons.Default.Flag, "Fitness goals", GoalMix.label(goal?.goals ?: emptySet()) +
                            (bmi?.let { " · BMI ${it.fmt1()} (${BodyCalculator.bmiCategory(it)}, estimate)" } ?: "")) { nav(R.GOALS) }
                    },
                    { ListRow(Icons.Default.Tune, "Calorie and macro targets", "Calories, protein, water and calorie cycling") { nav(R.TARGETS) } },
                ))
            }
            Section(SettingsSection.PREFERENCES, Icons.Default.Tune, "Language, appearance, units and widgets") {
                FoldRows(listOf(
                    { ListRow(Icons.Default.Translate, "Language", Translator.lang.label) { showLanguages = true } },
                    {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text("Appearance", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(4.dp))
                            ChoiceChips(ThemeMode.entries, settings?.themeMode, { it.label }, { m -> actions.run { c.settings.setThemeMode(m) } })
                            Spacer(Modifier.height(8.dp))
                            Text("Units", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(4.dp))
                            ChoiceChips(listOf("metric", "imperial"), settings?.unitSystem ?: "metric", { if (it == "imperial") "lb, in, fl oz" else "kg, cm, ml" }, { u ->
                                actions.run {
                                    c.settings.setUnitSystem(u)
                                    repo.profileDao.get()?.let { p -> if (p.units != u) repo.profileDao.upsert(p.copy(units = u)) }
                                }
                            })
                        }
                    },
                    { ListRow(Icons.Default.Widgets, "Home screen widgets", "Add a widget, or hide its numbers") { showWidgets = true } },
                ))
            }
            Section(SettingsSection.REMINDERS, Icons.Default.Notifications, "Daily reminders and medicine doses") {
                FoldRows(listOf(
                    { ListRow(Icons.Default.Notifications, "Daily reminders", "Workout, water, meals, sleep and weight") { nav(R.REMINDERS) } },
                    { ListRow(Icons.Default.Vaccines, "Medicine and supplement doses", "A time for every dose, and refill alerts") { nav(R.MEDICATIONS) } },
                ))
            }
            Section(SettingsSection.PRIVACY, Icons.Default.Shield, "App lock, AI, watch, backup and export") {
                FoldRows(listOf(
                    { AppLockRow(settings?.biometricLock == true) },
                    { ListRow(Icons.Default.SmartToy, "AI features", if (settings?.cloudAiConsent == true) "Allowed" else "Not allowed") { nav(R.AI_SETTINGS) } },
                    {
                        val locked = !isPro && ProPlans.featureForPath(R.HEALTH) != null
                        ListRow(Icons.Default.Watch, "Watch and Health Connect", "Steps, sleep and heart rate from your watch",
                            trailing = { if (locked) ProBadge() else Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint) }) { nav(R.HEALTH) }
                    },
                    {
                        ListRow(Icons.Default.Backup, "Backup", if (BuildConfig.DRIVE_BACKUP_ENABLED) "Google Drive or an encrypted file" else "An encrypted file with all your data") { nav(R.BACKUP) }
                    },
                    {
                        ListRow(Icons.Default.TableChart, "Export data (CSV)", "Workouts, food, vitals, fasting and medicines") {
                            actions.run { shareFile(appContext, Exporter(appContext, repo).exportCsv(), "application/zip", "Export FitDecoded data") }
                        }
                    },
                    { ListRow(Icons.Default.Shield, "Privacy and delete data", "Policy, usage analytics and reset app") { nav(R.PRIVACY) } },
                ))
            }
            Section(SettingsSection.ACCOUNT, Icons.Default.WorkspacePremium, if (c.auth.configured) "Your plan, sign-in and gym code" else "Your plan") {
                FoldRows(buildList {
                    add {
                        val trial = c.billing.trialAvailable
                        ListRow(Icons.Default.WorkspacePremium, if (isPro || !trial) "FitDecoded Pro" else "Try Pro free", when {
                            isPro && c.billing.trialUntil != null && activePlan == null -> "Free trial · manage your plan"
                            isPro -> "Active · manage your plan"
                            trial -> "${ProPlans.TRIAL_DAYS} days, no payment details"
                            else -> "From ${ProPlans.suggestedPrice(ProPlans.Plan.MONTHLY)} a month"
                        }) { nav(R.PAYWALL) }
                    }
                    if (c.auth.configured) add {
                        val s = session
                        if (s == null) ListRow(Icons.Default.CloudOff, "Sign in or create account", "Encrypted cloud sync between your phones") { nav(R.AUTH) }
                        else ListRow(Icons.Default.CloudDone, "Account and cloud sync", listOfNotNull(s.email, "sync, sign out, delete account").joinToString(" · ")) { nav(R.ACCOUNT) }
                    }
                })
                GymReferralCard()
            }
            Section(SettingsSection.HELP, Icons.AutoMirrored.Filled.MenuBook, "Guide, feedback and app version") {
                FoldRows(buildList {
                    add { ListRow(Icons.AutoMirrored.Filled.MenuBook, "How to use the app", "Guide to every tab, app tour and page tips") { nav(R.GUIDE) } }
                    if (report != null) add { ListRow(Icons.Default.Feedback, "Report a problem or send feedback", "Tell us what went wrong") { report() } }
                    add { ListRow(Icons.Default.Info, "About FitDecoded", "Version ${BuildConfig.VERSION_NAME}, developer and social links") { nav(R.ABOUT) } }
                })
            }
        }
    }
    if (showLanguages) FDBottomSheet({ showLanguages = false }, title = "Language") { LanguagePicker() }
    if (showWidgets) WidgetsDialog(isPro) { showWidgets = false }
}

/** App lock switch. The whole row is the switch, so TalkBack reads one control with its name and state. */
@Composable
private fun AppLockRow(on: Boolean) {
    val ctx = LocalContext.current
    val actions = rememberActions()
    val canLock = remember {
        BiometricManager.from(ctx).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }
    fun set(v: Boolean) = actions.run(if (v) "App lock on" else "App lock off") {
        if (v) AppLockEvents.enabledHere.tryEmit(Unit)
        settings.setBiometric(v)
    }
    Box(Modifier.toggleable(on, enabled = canLock, role = Role.Switch, onValueChange = ::set)) {
        ListRow(Icons.Default.Fingerprint, "App lock", if (canLock) "Fingerprint, face or screen lock to open the app" else "Set up a screen lock on your phone first",
            trailing = { Switch(on, null, enabled = canLock, colors = SwitchDefaults.colors(checkedTrackColor = FD.AccentFill, checkedThumbColor = FD.OnAccentFill)) })
    }
}

/** Your picture with a small camera; tap it to add, change or remove the photo. */
@Composable
private fun ProfilePhotoButton(name: String?) {
    val images = LocalContext.current.container.images
    val actions = rememberActions()
    val version by images.avatarVersion.collectAsStateWithLifecycle()
    val hasPhoto = remember(version) { images.avatarFile.exists() }
    var menu by remember { mutableStateOf(false) }
    val picker = rememberImagePicker { uri ->
        menu = false
        actions.run("Profile photo updated") {
            if (!images.saveAvatar(uri)) throw ValidationException("Couldn't read that image. Try another photo.")
            images.clearCaptures()
        }
    }
    val title = if (hasPhoto) "Change profile photo" else "Add profile photo"
    Box(Modifier.semantics { contentDescription = title }.clickable(role = Role.Button) { menu = true }) {
        ProfileAvatar(name, 46.dp)
        Box(Modifier.align(Alignment.BottomEnd).size(20.dp).clip(CircleShape).background(FD.Panel), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.PhotoCamera, null, tint = FD.Accent, modifier = Modifier.size(12.dp))
        }
    }
    if (menu) FDBottomSheet({ menu = false }, title = title) {
        ImageSourceButtons(picker)
        Text("Saved privately on this phone as a small, high-quality copy (max 1024 px). Location data is removed.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        if (hasPhoto) SecondaryButton("Remove photo", { images.removeAvatar(); menu = false }, Modifier.fillMaxWidth(), color = FD.Error)
    }
}

/** Add a home screen widget, or hide the numbers on them. */
@Composable
private fun WidgetsDialog(isPro: Boolean, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val actions = rememberActions()
    var hide by remember { mutableStateOf(WidgetPrefs.hideNumbers(ctx)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FD.Panel,
        title = { Text("Home screen widgets") },
        text = {
            Column {
                FDSwitchRow("Hide numbers", hide, { hide = it; WidgetPrefs.setHideNumbers(ctx, it) },
                    subtitle = "Widgets show no calories or water. Always on with app lock.")
                WidgetPin.options.forEach { o ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (o.pro && !isPro) "${o.name} · PRO" else o.name, style = MaterialTheme.typography.titleSmall)
                            Text(o.about, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        }
                        TextButton({
                            if (!WidgetPin.request(ctx, o.cls)) actions.toast("Long-press your home screen, tap Widgets, then find FitDecoded")
                            onDismiss()
                        }) { Text("Add", color = FD.Accent) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Close", color = FD.Accent) } },
    )
}
