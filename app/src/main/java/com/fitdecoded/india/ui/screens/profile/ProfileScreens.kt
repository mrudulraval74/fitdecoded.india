package com.fitdecoded.india.ui.screens.profile

import com.fitdecoded.india.ui.i18n.Text
import androidx.biometric.BiometricManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.BuildConfig
import com.fitdecoded.india.container
import kotlinx.coroutines.launch
import com.fitdecoded.india.data.db.NutritionTargets
import com.fitdecoded.india.domain.BodyCalculator
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.GoalMix
import com.fitdecoded.india.data.repo.goals
import com.fitdecoded.india.ui.screens.onboarding.GoalPicker
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.screens.onboarding.FitnessStep
import com.fitdecoded.india.ui.screens.onboarding.NutritionStep
import com.fitdecoded.india.ui.screens.onboarding.PersonalStep
import com.fitdecoded.india.ui.screens.onboarding.ProfileForm
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.fmt1

@Composable
fun ProfileScreen(nav: (String) -> Unit, initialTab: String = "Account", onBack: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val repo = ctx.container.repo
    val p by repo.profile.collectAsStateWithLifecycle(null)
    val goal by repo.goal.collectAsStateWithLifecycle(null)
    val latest by repo.weightDao.observeLatest().collectAsStateWithLifecycle(null)
    val settings by ctx.container.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val actions = rememberActions()
    val images = ctx.container.images
    val avatarVersion by images.avatarVersion.collectAsStateWithLifecycle()
    val hasAvatar = remember(avatarVersion) { images.avatarFile.exists() }
    var photoMenu by remember { mutableStateOf(false) }
    var profileTab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    val canBio = remember {
        BiometricManager.from(ctx).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }
    val picker = rememberImagePicker { uri ->
        photoMenu = false
        actions.run("Profile photo updated") {
            if (!images.saveAvatar(uri)) throw com.fitdecoded.india.data.repo.ValidationException("Couldn't read that image. Try another photo.")
            images.clearCaptures()
        }
    }
    val session by ctx.container.auth.session.collectAsStateWithLifecycle()
    var confirmSignOut by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().swipeTabs(listOf("Account", "Settings", "Data"), profileTab) { profileTab = it }.verticalScrollSafe().padding(bottom = if (onBack != null) 32.dp else 16.dp)) {
        FDHeroHeader(
            imageRes = AppR.drawable.hero_profile_identity,
            title = p?.name?.takeIf { it.isNotBlank() } ?: "Profile",
            subtitle = when (profileTab) {
                "Settings" -> "Language, theme, units, app lock and AI"
                "Data" -> if (com.fitdecoded.india.BuildConfig.DRIVE_BACKUP_ENABLED) "Google Drive backup, encrypted files and CSV export" else "Encrypted backup files and CSV export"
                else -> p?.let { pr -> "${Dates.age(pr.dateOfBirthEpochDay)} yrs · ${com.fitdecoded.india.domain.Units.fmtHeight(pr.heightCm, unitSys)} · ${DietType.of(pr.dietType).label}" } ?: "Profile, settings and your data"
            },
            leading = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) { HeroIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack); Spacer(Modifier.width(10.dp)) }
                    Box(Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button) { photoMenu = true }) {
                        ProfileAvatar(p?.name, 46.dp)
                        Box(Modifier.align(Alignment.BottomEnd).size(20.dp).clip(androidx.compose.foundation.shape.CircleShape).background(FD.Panel), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.PhotoCamera, if (hasAvatar) "Change profile photo" else "Add profile photo", tint = FD.Accent, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            },
            actions = {
                com.fitdecoded.india.ui.screens.log.JumpButton(nav, onPhoto = true)
                com.fitdecoded.india.ui.components.MoreMenu(listOf(
                    com.fitdecoded.india.ui.components.MenuEntry("All tools", Icons.Default.Apps) { nav(R.features()) },
                ), onHero = true)
            },
        )
    Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(BentoGap)) {
        SegmentBar(listOf("Account", "Settings", "Data"), profileTab, { it }, { profileTab = it })

        when (profileTab) {
            "Account" -> {
                val billing = ctx.container.billing
                val isPro by billing.isPro.collectAsStateWithLifecycle()
                val activePlan by billing.activePlan.collectAsStateWithLifecycle()
                val accounts = ctx.container.auth.configured
                val sess = session
                BentoTop(
                    big = { m ->
                        BigTile(Icons.Default.WorkspacePremium, if (isPro || !billing.trialAvailable) "FitDecoded Pro" else "Try Pro free", when {
                            isPro && billing.trialUntil != null && activePlan == null -> "Free trial · manage your plan"
                            isPro -> "Active · manage your plan"
                            billing.trialAvailable -> "${com.fitdecoded.india.billing.ProPlans.TRIAL_DAYS} days, no payment details"
                            else -> "From ${com.fitdecoded.india.billing.ProPlans.suggestedPrice(com.fitdecoded.india.billing.ProPlans.Plan.MONTHLY)} a month"
                        }, m) { nav(R.PAYWALL) }
                    },
                    top = { m -> SmallTile(Icons.Default.Person, "Edit profile", "Height, diet, activity", m) { nav(R.EDIT_PROFILE) } },
                    bottom = { m ->
                        when {
                            !accounts -> SmallTile(Icons.Default.Backup, "Backup", "Encrypted, on your phone", m, strong = true) { nav(R.BACKUP) }
                            sess != null -> SmallTile(Icons.Default.CloudDone, "Backup & sync", sess.email ?: "Signed in", m, pill = TilePill("Signed in"), strong = true) { nav(R.ACCOUNT) }
                            else -> SmallTile(Icons.Default.CloudOff, "Sign in", "Back up and sync, encrypted", m, strong = true) { nav(R.AUTH) }
                        }
                    },
                )
                BentoRow(
                    left = { m -> SmallTile(Icons.Default.Notifications, "Reminders", "Workout, water, doses", m) { nav(R.REMINDERS) } },
                    right = { m -> SmallTile(Icons.Default.Settings, "Settings", "Language and theme", m) { profileTab = "Settings" } },
                )
                p?.let { pr ->
                    val bmi = latest?.let { w -> BodyCalculator.bmi(w.weightKg, pr.heightCm) }
                    ListCard(listOf {
                        ListRow(Icons.Default.Flag, GoalMix.label(goal?.goals ?: emptySet()),
                            bmi?.let { b -> "BMI ${b.fmt1()} (${BodyCalculator.bmiCategory(b)}, estimate)" } ?: "Your goals and history") { nav(R.GOALS) }
                    })
                }
                SectionTitle("More settings")
                var showWidgets by remember { mutableStateOf(false) }
                if (showWidgets) androidx.compose.material3.AlertDialog(
                    onDismissRequest = { showWidgets = false },
                    title = { androidx.compose.material3.Text("Home screen widgets") },
                    text = {
                        androidx.compose.foundation.layout.Column {
                            var hide by remember { mutableStateOf(com.fitdecoded.india.widget.WidgetPrefs.hideNumbers(ctx)) }
                            androidx.compose.foundation.layout.Row(
                                androidx.compose.ui.Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            ) {
                                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.weight(1f)) {
                                    androidx.compose.material3.Text("Hide numbers", style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
                                    androidx.compose.material3.Text("Widgets show no calories or water. Always on with app lock.", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                                }
                                androidx.compose.material3.Switch(hide, { hide = it; com.fitdecoded.india.widget.WidgetPrefs.setHideNumbers(ctx, it) })
                            }
                            com.fitdecoded.india.widget.WidgetPin.options.forEach { o ->
                                androidx.compose.foundation.layout.Row(
                                    androidx.compose.ui.Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                ) {
                                    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.weight(1f)) {
                                        androidx.compose.material3.Text(if (o.pro && !isPro) "${o.name} · PRO" else o.name,
                                            style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
                                        androidx.compose.material3.Text(o.about, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                                    }
                                    androidx.compose.material3.TextButton({
                                        if (!com.fitdecoded.india.widget.WidgetPin.request(ctx, o.cls))
                                            actions.toast("Long-press your home screen, tap Widgets, then find FitDecoded")
                                        showWidgets = false
                                    }) { androidx.compose.material3.Text("Add") }
                                }
                            }
                        }
                    },
                    confirmButton = { androidx.compose.material3.TextButton({ showWidgets = false }) { androidx.compose.material3.Text("Close") } },
                )
                fun pro(route: String) = !isPro && com.fitdecoded.india.billing.ProPlans.featureForPath(route) != null
                IconGrid(listOf(
                    GridItem(Icons.Default.Tune, "Targets", description = "Targets and calorie cycling") { nav(R.TARGETS) },
                    GridItem(Icons.Default.SmartToy, "AI features") { nav(R.AI_SETTINGS) },
                    GridItem(Icons.Default.Watch, "Watch sync", pro = pro(R.HEALTH)) { nav(R.HEALTH) },
                    GridItem(Icons.Default.Widgets, "Widgets", description = "Add home screen widgets") { showWidgets = true },
                    GridItem(Icons.Default.Fingerprint, "App lock") { profileTab = "Settings" },
                    GridItem(Icons.Default.Translate, "Language") { profileTab = "Settings" },
                    GridItem(Icons.Default.Backup, "Backup") { nav(R.BACKUP) },
                    GridItem(Icons.Default.Shield, "Privacy") { nav(R.PRIVACY) },
                    GridItem(Icons.Default.TableChart, "Your data") { profileTab = "Data" },
                    GridItem(Icons.AutoMirrored.Filled.MenuBook, "How to use") { nav(R.GUIDE) },
                    GridItem(Icons.Default.Info, "About") { nav(R.ABOUT) },
                    GridItem(Icons.Default.Apps, "All tools") { nav(R.features()) },
                ))
                val report = LocalIssueReporter.current
                ListCard(buildList {
                    if (report != null) add { ListRow(Icons.Default.Feedback, "Report a problem", "Tell us what went wrong") { report() } }
                    if (accounts && sess != null) add { ListRow(Icons.AutoMirrored.Filled.Logout, "Sign out", "Your data stays on this phone", tint = FD.Error) { confirmSignOut = true } }
                })
                if (confirmSignOut) ConfirmDialog("Sign out?", "Cloud sync will stop on this device until you sign in again. Your data stays on this phone.", "Sign out",
                    { actions.run("Signed out", onDone = { confirmSignOut = false }) { ctx.container.sync.reset(); ctx.container.auth.signOut() } }, { confirmSignOut = false })
            }

            "Settings" -> {
                com.fitdecoded.india.ui.i18n.LanguagePicker()
                FDCard(padding = 14.dp) {
                    Text("Appearance", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    ChoiceChips(com.fitdecoded.india.ui.theme.ThemeMode.entries, settings?.themeMode, { it.label }, { m -> actions.run { ctx.container.settings.setThemeMode(m) } })
                    Spacer(Modifier.height(10.dp))
                    Text("Units", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    ChoiceChips(listOf("metric", "imperial"), unitSys ?: "metric", { if (it == "imperial") "Imperial (lb, in, fl oz)" else "Metric (kg, cm, ml)" }, { u ->
                        actions.run {
                            ctx.container.settings.setUnitSystem(u)
                            repo.profileDao.get()?.let { pr -> if (pr.units != u) repo.profileDao.upsert(pr.copy(units = u)) }
                        }
                    })
                }
                FDCard(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Fingerprint, null, tint = FD.Accent); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("App lock", style = MaterialTheme.typography.titleSmall)
                            Text(if (canBio) "Require fingerprint/face or screen lock" else "Enable screen lock in phone settings", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        }
                        Switch(settings?.biometricLock == true, { v -> actions.run(if (v) "App lock on" else "App lock off") { if (v) com.fitdecoded.india.AppLockEvents.enabledHere.tryEmit(Unit); ctx.container.settings.setBiometric(v) } }, enabled = canBio, colors = SwitchDefaults.colors(checkedTrackColor = FD.Accent))
                    }
                }
                FDSettingRow(Icons.Default.Notifications, "Reminders & schedules", "Workout, water, meals, meds & supplements") { nav(R.REMINDERS) }
                FDSettingRow(Icons.Default.SmartToy, "AI features", if (settings?.cloudAiConsent == true) "Allowed" else "Not allowed") { nav(R.AI_SETTINGS) }
                FDSettingRow(Icons.Default.Person, "Edit personal profile", "Height, age, activity & diet") { nav(R.EDIT_PROFILE) }
            }

            else -> {
                FDSettingRow(Icons.Default.Backup, "Backup & sync", "Google Drive, backup file and cloud sync") { nav(R.BACKUP) }
                FDSettingRow(Icons.Default.TableChart, "Export data (CSV)", "Export workouts, food, vitals, fasting & meds") {
                    actions.run { shareFile(appContext, com.fitdecoded.india.backup.Exporter(appContext, repo).exportCsv(), "application/zip", "Export FitDecoded data") }
                }
                FDSettingRow(Icons.Default.Shield, "Privacy & delete data", "Policy & erase local data") { nav(R.PRIVACY) }
                FDSettingRow(Icons.Default.Info, "About FitDecoded", "Developer details & version") { nav(R.ABOUT) }
                var resetting by remember { mutableStateOf(false) }
                FDSettingRow(Icons.Default.RestartAlt, "Reset app", "Erase all local data and start fresh", iconTint = FD.Error) { resetting = true }
                if (resetting) ResetAppDialog { resetting = false }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center) {
                    com.fitdecoded.india.ui.screens.onboarding.DeveloperCredit { openUrl(ctx, Brand.DEVELOPER_URL) }
                }
            }
        }
    }
    }
    if (photoMenu) {
        FDBottomSheet({ photoMenu = false }, title = if (hasAvatar) "Change profile photo" else "Add profile photo") {
            ImageSourceButtons(picker)
            Text("Saved privately on this phone as a small, high-quality copy (max 1024 px). Location data is removed.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
            if (hasAvatar) {
                SecondaryButton("Remove photo", { images.removeAvatar(); photoMenu = false }, Modifier.fillMaxWidth(), color = FD.Error)
            }
        }
    }
}

@Composable
fun NavRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    FDCard(onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = FD.Accent); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall); Text(sub, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) }
            Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
        }
    }
}

@Composable
fun EditProfileScreen(back: () -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val actions = rememberActions()
    val p by repo.profile.collectAsStateWithLifecycle(null)
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val existing = p ?: return
    val initialUnits = settings?.unitSystem ?: existing.units
    val form = remember(existing.id, initialUnits) { ProfileForm(existing, initialUnits) }
    ScreenScaffold("Edit profile", back) {
        PersonalStep(form, showWeight = false)
        Text("Your starting weight (${com.fitdecoded.india.domain.Units.fmtWeight(existing.startWeightKg, form.units)}) is kept for progress tracking. Record new weights in the Weight log.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        FitnessStep(form, showGoal = false)
        NutritionStep(form)
        PrimaryButton("Save profile", { actions.run("Profile saved", onDone = back) { repo.updateProfile(form.toProfile(existing)); c.settings.setUnitSystem(form.units) } }, Modifier.fillMaxWidth())
    }
}

@Composable
fun GoalsScreen(back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val current by repo.goal.collectAsStateWithLifecycle(null)
    var history by remember { mutableStateOf(emptyList<com.fitdecoded.india.data.db.FitnessGoal>()) }
    val saved = current?.goals ?: emptySet()
    var goals by remember(current?.id) { mutableStateOf(saved.ifEmpty { setOf(Goal.GENERAL_FITNESS) }) }
    LaunchedEffect(current?.id) { history = repo.profileDao.goalHistory() }
    ScreenScaffold("Fitness goals", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_progress_transform,
            title = saved.joinToString(" + ") { it.label }.ifEmpty { "Pick your goal" },
            subtitle = "Changing it updates your calories and macros",
            badge = "Goal",
            height = 100.dp,
        )
        Text("Your goals (pick one or more)", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        GoalPicker(goals) { goals = it }
        Disclaimer("Changing goal recalculates your calorie and macro targets (unless you've set custom targets). Previous goals are kept in history.")
        PrimaryButton("Save goal", { actions.run("Goal updated") { repo.changeGoal(goals) } }, Modifier.fillMaxWidth(), enabled = goals != saved)
        SectionTitle("Goal history")
        history.forEach { g -> KeyValue(Dates.fmtDay(g.startEpochDay), GoalMix.label(g.goals) + if (g.active) " (current)" else "") }
    }
}

@Composable
fun TargetsScreen(back: () -> Unit) {
    val container = LocalContext.current.container
    val repo = container.repo
    val actions = rememberActions()
    val t by repo.targets.collectAsStateWithLifecycle(null)
    val settings by container.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val waterUnit = com.fitdecoded.india.domain.Units.waterUnit(unitSys)
    val cur = t ?: return
    var kcal by remember(cur.updatedAt) { mutableStateOf("${cur.calories}") }; var p by remember(cur.updatedAt) { mutableStateOf("${cur.proteinG}") }
    var c by remember(cur.updatedAt) { mutableStateOf("${cur.carbsG}") }; var f by remember(cur.updatedAt) { mutableStateOf("${cur.fatG}") }
    var fi by remember(cur.updatedAt) { mutableStateOf("${cur.fibreG}") }
    var w by remember(cur.updatedAt, unitSys) { mutableStateOf(com.fitdecoded.india.domain.Units.fmtWater(cur.waterMl, unitSys, withUnit = false).replace(",", "")) }
    var explanation by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(cur.updatedAt) { repo.profileDao.get()?.let { explanation = repo.computeTargets(it).explanation } }
    ScreenScaffold("Nutrition targets", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_fuel_nutrition,
            title = "%,d kcal a day".format(cur.calories),
            subtitle = "${cur.proteinG} g protein · " + (if (cur.isCustom) "your own numbers" else "set from your goal"),
            badge = "Targets",
            height = 100.dp,
        )
        FDCard {
            KeyValue("Estimated maintenance", "%,d kcal".format(cur.maintenanceCalories))
            KeyValue("Target type", if (cur.isCustom) "Custom (set by you)" else "Calculated")
            explanation?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 6.dp)) }
        }
        NumberField(kcal, { kcal = it }, "Daily calories", Modifier.fillMaxWidth(), "kcal", decimal = false)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(p, { p = it }, "Protein", Modifier.weight(1f), "g", decimal = false); NumberField(c, { c = it }, "Carbs", Modifier.weight(1f), "g", decimal = false) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(f, { f = it }, "Fat", Modifier.weight(1f), "g", decimal = false); NumberField(fi, { fi = it }, "Fibre", Modifier.weight(1f), "g", decimal = false) }
        NumberField(w, { w = it }, "Water", Modifier.fillMaxWidth(), waterUnit, decimal = com.fitdecoded.india.domain.Units.isImperial(unitSys))
        val macroKcal = (p.toIntOrNull() ?: 0) * 4 + (c.toIntOrNull() ?: 0) * 4 + (f.toIntOrNull() ?: 0) * 9
        Text("Macros add up to %,d kcal".format(macroKcal) + (kcal.toIntOrNull()?.let { if (kotlin.math.abs(it - macroKcal) > 100) " (differs from your calorie target by ${kotlin.math.abs(it - macroKcal)} kcal)" else "" } ?: ""),
            style = MaterialTheme.typography.bodySmall, color = if (kcal.toIntOrNull()?.let { kotlin.math.abs(it - macroKcal) > 100 } == true) FD.Warning else FD.TextMuted)
        PrimaryButton("Save custom targets", {
            val k = kcal.toIntOrNull() ?: 0
            val waterMl = w.toDoubleOrNull()?.let { kotlin.math.round(com.fitdecoded.india.domain.Units.displayToMl(it, unitSys)).toInt() } ?: 0
            actions.run("Targets saved") { repo.saveCustomTargets(cur.copy(calories = k, caloriesMin = (k * 0.95).toInt(), caloriesMax = (k * 1.05).toInt(), proteinG = p.toIntOrNull() ?: 0, carbsG = c.toIntOrNull() ?: 0, fatG = f.toIntOrNull() ?: 0, fibreG = fi.toIntOrNull() ?: 0, waterMl = waterMl)) }
        }, Modifier.fillMaxWidth())
        SecondaryButton("Reset to calculated targets", { actions.run("Targets recalculated") { repo.recalculateTargets(force = true) } }, Modifier.fillMaxWidth())
        SectionTitle("Calorie cycling & activity credit")
        FDCard {
            val cyclingOn = settings?.calorieCyclingEnabled == true
            val bonusKcal = settings?.calorieCyclingBonusKcal ?: 250
            val creditPct = settings?.activeCalorieCreditPct ?: 0
            FDSwitchRow(
                title = "Training-day calorie boost",
                checked = cyclingOn,
                onCheckedChange = { on -> actions.run { container.settings.setCalorieCycling(on, bonusKcal) } },
                subtitle = "Adds extra workout carbs/fuel on days you log a strength or cardio session.",
            )
            if (cyclingOn) {
                Spacer(Modifier.height(8.dp))
                Text("Boost on training days", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                ChoiceChips(listOf(150, 250, 350, 500), bonusKcal, { "+$it kcal" }, { v -> actions.run { container.settings.setCalorieCycling(true, v) } })
            }
            HorizontalDivider(color = FD.Border, modifier = Modifier.padding(vertical = 10.dp))
            Text("Eat back Health Connect active calories", style = MaterialTheme.typography.titleSmall)
            Text("Keep 0% for steadier deficits, or add 50–100% of active burn on high-activity days.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            Spacer(Modifier.height(6.dp))
            ChoiceChips(listOf(0, 50, 100), creditPct, { if (it == 0) "Off (0%)" else "$it%" }, { v -> actions.run { container.settings.setActiveCalorieCreditPct(v) } })
        }
        Disclaimer("Targets are estimates. Avoid very low calories or rapid weight change; aim for gradual, sustainable progress. Consult a professional if you have a medical condition.")
    }
}

@Composable
fun AboutScreen(back: () -> Unit, nav: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    ScreenScaffold("About FitDecoded", back) {
        Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BrandLogo(150.dp)
            Wordmark(fontSize = 30)
            Text(Brand.TAGLINE, style = MaterialTheme.typography.labelLarge, color = FD.TextMuted, textAlign = TextAlign.Center)
            Text("Personal Fitness & Body Transformation OS", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        }
        SectionTitle("Help")
        FDCard(onClick = { nav(R.GUIDE) }, padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = FD.Accent); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("How to use FitDecoded", fontWeight = FontWeight.SemiBold)
                    Text("Step-by-step guide to every tab and tool", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
                Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
            }
        }
        FDCard(onClick = { scope.launch { ctx.container.settings.setTourSeen(false) } }, padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PlayCircle, null, tint = FD.Accent); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Replay app tour", fontWeight = FontWeight.SemiBold)
                    Text("The quick walkthrough of all five tabs", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
                Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
            }
        }
        SectionTitle("Developer")
        FDCard(onClick = { openUrl(ctx, Brand.DEVELOPER_URL) }) {
            Text("Developed by", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Brand.DEVELOPER, style = MaterialTheme.typography.titleLarge, color = FD.Accent, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open developer website", tint = FD.TextMuted)
            }
            Text(Brand.DEVELOPER_URL, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        }
        SectionTitle("Connect with FitDecoded")
        SocialLinks(includeDeveloper = false)
        SectionTitle("App information")
        FDCard {
            KeyValue("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            KeyValue("Package", BuildConfig.APPLICATION_ID)
            KeyValue("Data storage", "On-device DB (optional sync)")
        }
        Disclaimer("FitDecoded provides general fitness information, AI-generated suggestions and estimates that may be wrong or incomplete. It does not replace a doctor, registered dietitian/nutritionist or qualified gym/fitness trainer, and does not provide medical diagnosis or treatment. For health conditions, pregnancy, concerning symptoms or abnormal test results, follow advice from your clinician.")
    }
}

@Composable
fun SocialLinks(includeDeveloper: Boolean = true) {
    val ctx = LocalContext.current
    FDCard(onClick = { openUrl(ctx, Brand.INSTAGRAM) }, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.PhotoCamera, null, tint = FD.Accent); Spacer(Modifier.width(12.dp)); Text("Follow us on Instagram", Modifier.weight(1f)); Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = FD.TextFaint) }
    }
    FDCard(onClick = { openUrl(ctx, Brand.FACEBOOK) }, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.ThumbUp, null, tint = FD.Accent); Spacer(Modifier.width(12.dp)); Text("Follow us on Facebook", Modifier.weight(1f)); Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = FD.TextFaint) }
    }
    if (includeDeveloper) {
        FDCard(onClick = { openUrl(ctx, Brand.DEVELOPER_URL) }, padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Language, null, tint = FD.Accent); Spacer(Modifier.width(12.dp)); Text("Developed by ${Brand.DEVELOPER}", Modifier.weight(1f)); Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = FD.TextFaint) }
        }
    }
}
