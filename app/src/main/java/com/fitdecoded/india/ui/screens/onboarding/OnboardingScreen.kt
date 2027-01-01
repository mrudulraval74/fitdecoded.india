package com.fitdecoded.india.ui.screens.onboarding

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.fitdecoded.india.ui.screens.profile.ProfileDetails
import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.withStyle
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.data.db.UserProfile
import com.fitdecoded.india.domain.ActivityLevel
import com.fitdecoded.india.domain.BodyCalculator
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.GoalMix
import com.fitdecoded.india.domain.HealthScreening
import com.fitdecoded.india.domain.Biomarkers
import com.fitdecoded.india.container
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt1
import java.time.LocalDate

/** Shared form state for onboarding and profile editing. Strings keep partially typed numbers. */
class ProfileForm(p: UserProfile? = null, initialUnits: String = p?.units ?: "metric") {
    var name by mutableStateOf(p?.name ?: "")
    var dob by mutableStateOf(p?.dateOfBirthEpochDay ?: LocalDate.now().minusYears(25).toEpochDay())
    var gender by mutableStateOf(p?.gender)
    var units by mutableStateOf(if (initialUnits == "imperial") "imperial" else "metric")
    var height by mutableStateOf(p?.heightCm?.let { Units.cmToDisplay(it, initialUnits).fmt1().removeSuffix(".0") } ?: "")
    var weight by mutableStateOf(p?.startWeightKg?.let { Units.kgToDisplay(it, initialUnits).fmt1().removeSuffix(".0") } ?: "")
    var target by mutableStateOf(p?.targetWeightKg?.let { Units.kgToDisplay(it, initialUnits).fmt1().removeSuffix(".0") } ?: "")
    // New users start with no goal picked, so a single tap means exactly that goal (not muscle gain plus it).
    var goals by mutableStateOf(if (p == null) emptySet() else setOf(Goal.MUSCLE_GAIN))
    val planGoal get() = GoalMix.planGoal(goals)
    // Not asked in setup: "" until the user answers in Generate with AI (or Edit profile).
    var experience by mutableStateOf(p?.experience ?: "")
    var fitnessLevel by mutableStateOf(p?.fitnessLevel ?: "")
    var location by mutableStateOf(p?.trainingLocation ?: "gym")
    var days by mutableIntStateOf(p?.workoutDaysPerWeek ?: 4)
    var minutes by mutableIntStateOf(p?.preferredWorkoutMinutes ?: 60)
    var equipment by mutableStateOf(p?.equipment?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: setOf("Full gym"))
    var activity by mutableStateOf(ActivityLevel.of(p?.activityLevel))
    var preferences by mutableStateOf(p?.trainingPreferences ?: "")
    var diet by mutableStateOf(DietType.of(p?.dietType))
    var customDiet by mutableStateOf(p?.customDiet ?: "")
    var allergies by mutableStateOf(p?.allergies ?: "")
    var intolerances by mutableStateOf(p?.intolerances ?: "")
    var avoid by mutableStateOf(p?.foodsToAvoid ?: "")
    var mealPrefs by mutableStateOf(p?.mealPreferences ?: "")

    val heightCm get() = height.toDoubleOrNull()?.let { Units.displayToCm(it, units) }
    val weightKg get() = weight.toDoubleOrNull()?.let { Units.displayToKg(it, units) }
    val targetKg get() = target.toDoubleOrNull()?.let { Units.displayToKg(it, units) }

    fun switchUnits(next: String) {
        if (next == units) return
        val hCm = heightCm
        val wKg = weightKg
        val tKg = targetKg
        units = next
        hCm?.let { height = Units.cmToDisplay(it, next).fmt1().removeSuffix(".0") }
        wKg?.let { weight = Units.kgToDisplay(it, next).fmt1().removeSuffix(".0") }
        tKg?.let { target = Units.kgToDisplay(it, next).fmt1().removeSuffix(".0") }
    }

    fun toProfile(existing: UserProfile? = null) = UserProfile(
        name = name.trim(), dateOfBirthEpochDay = dob, gender = gender, heightCm = heightCm ?: 0.0,
        startWeightKg = existing?.startWeightKg ?: (weightKg ?: 0.0), targetWeightKg = targetKg ?: weightKg ?: 0.0, units = units,
        activityLevel = activity.name, experience = experience, fitnessLevel = fitnessLevel, trainingLocation = location,
        workoutDaysPerWeek = days, preferredWorkoutMinutes = minutes, equipment = equipment.joinToString(","), trainingPreferences = preferences,
        dietType = diet.name, customDiet = customDiet, allergies = allergies, intolerances = intolerances, foodsToAvoid = avoid,
        mealPreferences = mealPrefs, createdAt = existing?.createdAt ?: System.currentTimeMillis(),
        // Kept on a profile edit, or editing the profile would reset the user's Today layout.
        todayLayout = existing?.todayLayout ?: "",
    )

    companion object {
        val Saver = listSaver<ProfileForm, Any?>(
            save = { f ->
                listOf(
                    f.name, f.dob, f.gender, f.units, f.height, f.weight, f.target,
                    f.goals.joinToString(",") { it.name }, f.experience, f.fitnessLevel, f.location,
                    f.days, f.minutes, f.equipment.joinToString("|"), f.activity.name,
                    f.preferences, f.diet.name, f.customDiet, f.allergies, f.intolerances, f.avoid, f.mealPrefs,
                )
            },
            restore = { l ->
                ProfileForm().apply {
                    name = l[0] as String
                    dob = (l[1] as Number).toLong()
                    gender = l[2] as String?
                    units = l[3] as String
                    height = l[4] as String
                    weight = l[5] as String
                    target = l[6] as String
                    goals = (l[7] as String).split(",").mapNotNull { runCatching { Goal.valueOf(it) }.getOrNull() }.toSet()
                    experience = l[8] as String
                    fitnessLevel = l[9] as String
                    location = l[10] as String
                    days = (l[11] as Number).toInt()
                    minutes = (l[12] as Number).toInt()
                    equipment = (l[13] as String).split("|").filter { it.isNotEmpty() }.toSet()
                    activity = ActivityLevel.of(l[14] as String)
                    preferences = l[15] as String
                    diet = DietType.of(l[16] as String)
                    customDiet = l[17] as String
                    allergies = l[18] as String
                    intolerances = l[19] as String
                    avoid = l[20] as String
                    mealPrefs = l[21] as String
                }
            },
        )
    }
}

val EQUIPMENT = listOf("Full gym", "Barbell", "Dumbbell", "Machine", "Cable", "Kettlebell", "Resistance bands", "Pull-up bar", "Treadmill", "Bike", "Bodyweight only")
val EXPERIENCE_LEVELS = listOf("beginner", "intermediate", "advanced")
val FITNESS_LEVELS = listOf("low", "average", "good", "excellent")

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    val form = rememberSaveable(saver = ProfileForm.Saver) { ProfileForm() }
    val health = rememberSaveable(saver = HealthForm.Saver) { HealthForm() }
    val actions = rememberActions()
    var createStarterChallenge by rememberSaveable { mutableStateOf(com.fitdecoded.india.LaunchFeatures.later()) }
    var enableEveningReminder by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = step > 0) { step-- }
    // The free trial is offered as the last step, only if this phone and account can still start one. Decided once,
    // so the step doesn't vanish halfway through when a sync arrives.
    val offerTrial = rememberSaveable {
        val c = ctx.container
        c.owner.configured && !c.billing.isPro.value && c.billing.trialAvailable
    }
    val lastStep = if (offerTrial) TRIAL_STEP else LAST_STEP
    var startingTrial by remember { mutableStateOf(false) }
    // Saves everything from setup; with [withTrial] it also starts the free trial first. A trial that can't start
    // (offline, already used) never blocks setup: the app opens and the trial stays on the Pro screen.
    fun finish(withTrial: Boolean) {
        val reminderWanted = enableEveningReminder
        if (withTrial) startingTrial = true
        actions.run(onDone = onDone, onFinally = { startingTrial = false }, guardKey = "complete_onboarding") {
            if (withTrial) runCatching { owner.startTrial() }
                .onSuccess { billing.applyTrial(it); actions.toast("Pro is on for ${com.fitdecoded.india.billing.ProPlans.TRIAL_DAYS} days. Enjoy!") }
                .onFailure { billing.recompute(); actions.toast((it.message ?: "Couldn't start the free trial.") + " You can start it later from Go Pro.") }
            repo.completeOnboarding(
                form.toProfile(),
                form.goals,
                createStarterChallenge = createStarterChallenge,
            )
            health.save(repo)
            repo.recalculateTargets(force = true) // the health answers can rule out a deficit or cap protein
            settings.setUnitSystem(form.units)
            if (reminderWanted) {
                val rs = com.fitdecoded.india.data.db.ReminderSetting(
                    type = "meals",
                    enabled = true,
                    hour = 20,
                    minute = 0,
                )
                repo.habitDao.upsertReminder(rs)
                com.fitdecoded.india.notify.Reminders.schedule(ctx, rs)
            }
            // Only people who finish setup from now on get the First week card; existing users never do.
            com.fitdecoded.india.ui.screens.home.FirstWeekPrefs.start(ctx, Dates.today())
            settings.setOnboarded(true)
        }
    }
    val step1Issue = remember(form.name, form.height, form.weight, form.target, form.dob, form.units) {
        val imp = Units.isImperial(form.units)
        when {
            form.name.isBlank() -> "Enter your name to continue."
            Dates.age(form.dob) !in 18..100 -> if (Dates.age(form.dob) < 18) "FitDecoded is for adults (18+). Check your date of birth." else "Age must be 100 or under. Check your date of birth."
            (form.heightCm ?: 0.0) !in 100.0..250.0 -> if (imp) "Enter height in total inches (39–98 in, e.g. 5'9\" = 69)." else "Enter height between 100 and 250 cm."
            (form.weightKg ?: 0.0) !in 25.0..300.0 -> if (imp) "Enter current weight between 55 and 660 lb." else "Enter current weight between 25 and 300 kg."
            form.target.isNotBlank() && (form.targetKg ?: 0.0) !in 25.0..300.0 -> if (imp) "Enter target weight between 55 and 660 lb." else "Enter target weight between 25 and 300 kg."
            else -> null
        }
    }
    val healthIssue = health.issue()
    val stepValid = when (step) {
        1 -> step1Issue == null
        2 -> form.goals.isNotEmpty()
        3 -> healthIssue == null
        else -> true
    }
    Scaffold(containerColor = FD.Clear, bottomBar = {
        if (step > 0) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).navigationBarsPadding()) {
            val issue = when (step) { 1 -> step1Issue; 2 -> if (form.goals.isEmpty()) "Pick at least one goal to continue." else null; 3 -> healthIssue; else -> null }
            if (issue != null) {
                Text(issue, style = MaterialTheme.typography.bodySmall, color = FD.Warning, modifier = Modifier.padding(bottom = 6.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton("Back", { step-- }, Modifier.weight(1f), enabled = !startingTrial)
                if (step < lastStep) PrimaryButton("Continue", { step++ }, Modifier.weight(2f), enabled = stepValid)
                else if (step == TRIAL_STEP) SecondaryButton("Maybe later", { finish(withTrial = false) }, Modifier.weight(2f), enabled = !startingTrial)
                else PrimaryButton("Start my journey", { finish(withTrial = false) }, Modifier.weight(2f))
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScrollSafe(part = step).padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (step > 0) {
                val (heroImg, heroBadge, heroTitle) = when (step) {
                    1 -> Triple(AppR.drawable.hero_onboarding_setup, "Step 1 · Baseline", "Personal stats & units")
                    2 -> Triple(AppR.drawable.hero_train_workout, "Step 2 · Training", "Your workout blueprint")
                    3 -> Triple(AppR.drawable.hero_health_wellness, "Step 3 · Health check", "Conditions, medicines & vitals")
                    4 -> Triple(AppR.drawable.hero_fuel_nutrition, "Step 4 · Food", "Diet, allergies & staples")
                    5 -> Triple(AppR.drawable.hero_coach_ai, "Step 5 · Launch", "Daily targets & habits")
                    else -> Triple(AppR.drawable.hero_coach_ai, "Step 6 · Try Pro", "${com.fitdecoded.india.billing.ProPlans.TRIAL_DAYS} days of Pro, free")
                }
                FDHeroHeader(imageRes = heroImg, title = heroTitle, subtitle = heroBadge, modifier = Modifier.bleed(20.dp), height = 118.dp)
                FDStepProgress(step, lastStep)
            }
            when (step) {
                0 -> Welcome {
                    actions.run(onDone = { step = 1 }, guardKey = "accept_policy") { settings.acceptPolicy(healthData = true) }
                }
                1 -> PersonalStep(form)
                2 -> FitnessStep(form, showLevel = false)
                3 -> HealthStep(health, form)
                4 -> NutritionStep(form)
                5 -> TargetsStep(
                    form = form,
                    createStarterChallenge = createStarterChallenge,
                    onStarterChallengeChange = { createStarterChallenge = it },
                    enableEveningReminder = enableEveningReminder,
                    onEveningReminderChange = { enableEveningReminder = it },
                    health = health,
                )
                TRIAL_STEP -> TrialStep(starting = startingTrial) { finish(withTrial = true) }
            }
        }
    }
}

@Composable
private fun Welcome(onStart: () -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FDBrandHero(AppR.drawable.hero_auth_welcome, Modifier.bleed(20.dp), height = 230.dp) {
            HeroPill("Built for India")
            BrandHeadline()
            Text("Workouts, Indian food tracking, sleep and health records in one calm app.",
                style = MaterialTheme.typography.bodySmall)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeroStat("1 lakh+", "Food database", Modifier.weight(1f))
            HeroStat("AI", "Photo logging", Modifier.weight(1f))
            HeroStat("Coach", "Daily plan", Modifier.weight(1f))
        }
        val checks = remember { PolicyChecks() }
        PolicyConsentChecks(checks)
        PrimaryButton("Get started", onStart, Modifier.fillMaxWidth(), enabled = checks.ready)
        // New phone: bring back everything from the Google Drive backup instead of setting up again.
        if (com.fitdecoded.india.BuildConfig.DRIVE_BACKUP_ENABLED) com.fitdecoded.india.ui.screens.profile.DriveRestoreButton("New phone? Restore from Google Drive", enabled = checks.ready, finishOnboarding = true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Lock, null, tint = FD.Accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(if (com.fitdecoded.india.BuildConfig.ACCOUNTS_ENABLED) "Private by design. Your data stays on this phone, and optional cloud sync is end-to-end encrypted. No ads, no tracking, and AI features ask before anything leaves your device." else "Private by design. Your data stays on this phone: no account needed, no ads, no tracking. AI features are optional and ask before anything leaves your device.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        }
        // Wraps onto two lines on narrow phones or large font sizes instead of squeezing the developer name.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.Center) {
            TextButton({ ctx.startActivity(Intent(ctx, com.fitdecoded.india.PrivacyPolicyActivity::class.java)) }) {
                Text("Privacy policy", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
            }
            DeveloperCredit { openUrl(ctx, Brand.DEVELOPER_URL) }
        }
    }
}

@Composable
fun DeveloperCredit(onClick: () -> Unit) {
    // One piece of text, so it wraps as a sentence rather than squeezing the name into a narrow column.
    val prefix = com.fitdecoded.india.ui.i18n.tr("Developed by ")
    TextButton(onClick) {
        androidx.compose.material3.Text(androidx.compose.ui.text.buildAnnotatedString {
            withStyle(androidx.compose.ui.text.SpanStyle(color = FD.TextFaint)) { append(prefix) }
            withStyle(androidx.compose.ui.text.SpanStyle(color = FD.Accent, fontWeight = FontWeight.Bold)) { append(Brand.DEVELOPER) }
        }, style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** [email] is the signed-in account's; it is only shown, because it belongs to the account and not the profile. */
@Composable
fun PersonalStep(form: ProfileForm, showWeight: Boolean = true, showUnits: Boolean = true, email: String? = null) {
    var showDate by remember { mutableStateOf(false) }
    val imp = Units.isImperial(form.units)
    Text("About you", style = MaterialTheme.typography.headlineMedium)
    if (showUnits) {
        Text("Units", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        ChoiceChips(listOf("metric", "imperial"), form.units, { if (it == "imperial") "Imperial (lb, in)" else "Metric (kg, cm)" }, { form.switchUnits(it) })
    }
    TextInput(
        value = form.name,
        onValueChange = { form.name = it },
        label = "Name",
        isError = form.name.isEmpty() && false,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Next),
    )
    ProfileDetails.typed(email)?.let { KeyValue("Sign-in email", it) }
    val age = Dates.age(form.dob)
    val ageBad = age !in 18..100
    OutlinedButton({ showDate = true }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Icon(Icons.Default.CalendarMonth, null); Spacer(Modifier.width(8.dp))
        Text("Date of birth: ${Dates.fmtDay(form.dob)} (age $age)", color = if (ageBad) FD.Error else FD.Text)
    }
    if (ageBad) Text("FitDecoded is for adults: age must be 18–100.", style = MaterialTheme.typography.bodySmall, color = FD.Error)
    if (showDate) {
        FDDatePickerDialog(initialDay = form.dob, allowFuture = false, onSelect = { form.dob = it }) { showDate = false }
    }
    Text("Gender (optional, improves calorie estimate)", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
    ChoiceChips(listOf("male", "female", "other", null), form.gender, { it?.replaceFirstChar { c -> c.uppercase() } ?: "Prefer not to say" }, { form.gender = it })
    val lUnit = Units.lengthUnit(form.units)
    val wUnit = Units.weightUnit(form.units)
    val hBad = form.height.isNotEmpty() && (form.heightCm ?: 0.0) !in 100.0..250.0
    val wBad = form.weight.isNotEmpty() && (form.weightKg ?: 0.0) !in 25.0..300.0
    val tBad = form.target.isNotEmpty() && (form.targetKg ?: 0.0) !in 25.0..300.0
    NumberField(
        form.height, { form.height = it }, "Height", Modifier.fillMaxWidth(), lUnit,
        isError = hBad,
        supportingText = if (imp) "Total inches (e.g. 5 ft 9 in = 69 in)" else "100–250 cm · reused across BMI, RFM & targets",
        errorText = if (imp) "Enter 39–98 inches" else "Enter 100–250 cm",
        imeAction = ImeAction.Next,
    )
    if (showWeight) NumberField(
        form.weight, { form.weight = it }, "Current weight", Modifier.fillMaxWidth(), wUnit,
        isError = wBad,
        supportingText = if (imp) "55–660 lb" else "25–300 kg",
        errorText = if (imp) "Enter 55–660 lb" else "Enter 25–300 kg",
        imeAction = ImeAction.Next,
    )
    NumberField(
        form.target, { form.target = it }, "Target weight (optional)", Modifier.fillMaxWidth(), wUnit,
        isError = tBad,
        supportingText = if (imp) "55–660 lb · leave empty to just stay fit" else "25–300 kg · leave empty to just stay fit",
        errorText = if (imp) "Enter 55–660 lb" else "Enter 25–300 kg",
    )
}

@Composable
fun FitnessStep(form: ProfileForm, showGoal: Boolean = true, showLevel: Boolean = true) {
    var showOptional by rememberSaveable { mutableStateOf(form.preferences.isNotBlank()) }
    Text("Your training", style = MaterialTheme.typography.headlineMedium)
    if (showGoal) {
        Label("Your goals (pick one or more)")
        GoalPicker(form.goals) { form.goals = it }
    }
    if (showLevel) {
        Label("Training experience"); ChoiceChips(EXPERIENCE_LEVELS, form.experience, { it.replaceFirstChar { c -> c.uppercase() } }, { form.experience = it })
        Label("Current fitness level"); ChoiceChips(FITNESS_LEVELS, form.fitnessLevel, { it.replaceFirstChar { c -> c.uppercase() } }, { form.fitnessLevel = it })
    }
    Label("Where do you train?"); ChoiceChips(listOf("gym", "home"), form.location, { if (it == "gym") "Gym" else "Home" }, { loc ->
        form.location = loc
        if (loc == "home" && "Full gym" in form.equipment) form.equipment = (form.equipment - "Full gym").ifEmpty { setOf("Bodyweight only") }
    })
    Label("Workout days per week: ${form.days}")
    Slider(form.days.toFloat(), { form.days = it.toInt() }, valueRange = 1f..7f, steps = 5, colors = SliderDefaults.colors(thumbColor = FD.Accent, activeTrackColor = FD.Accent, inactiveTrackColor = FD.Border))
    Label("Preferred workout duration: ${form.minutes} min")
    Slider(form.minutes.toFloat(), { form.minutes = (it / 15).toInt() * 15 }, valueRange = 15f..150f, colors = SliderDefaults.colors(thumbColor = FD.Accent, activeTrackColor = FD.Accent, inactiveTrackColor = FD.Border))
    Label("Available equipment")
    MultiChips(EQUIPMENT, form.equipment, { it }, { e ->
        form.equipment = when {
            e in form.equipment -> form.equipment - e
            e == "Bodyweight only" -> setOf("Bodyweight only")
            else -> (form.equipment - "Bodyweight only") + e
        }
    })
    Label("Daily activity level (outside workouts)")
    ChoiceChips(ActivityLevel.entries, form.activity, { it.label }, { form.activity = it })
    Text(form.activity.hint, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
    Row(Modifier.fillMaxWidth().clickable { showOptional = !showOptional }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Optional training notes", style = MaterialTheme.typography.labelMedium, color = FD.Accent, modifier = Modifier.weight(1f))
        Icon(if (showOptional) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = FD.Accent)
    }
    if (showOptional) TextInput(form.preferences, { form.preferences = it }, "Training preferences (optional), e.g. no running, likes supersets", singleLine = false, minLines = 2)
}

@Composable
fun NutritionStep(form: ProfileForm) {
    var showOptional by rememberSaveable { mutableStateOf(listOf(form.allergies, form.intolerances, form.avoid, form.mealPrefs).any { it.isNotBlank() }) }
    Text("Your nutrition", style = MaterialTheme.typography.headlineMedium)
    Label("Dietary preference"); ChoiceChips(DietType.entries, form.diet, { it.label }, { form.diet = it })
    if (form.diet == DietType.VEGETARIAN || form.diet == DietType.VEGAN)
        Text("Food suggestions will never include meat, fish${if (form.diet == DietType.VEGAN) ", eggs or dairy" else " or eggs"}.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
    if (form.diet == DietType.CUSTOM) TextInput(form.customDiet, { form.customDiet = it }, "Describe your diet")
    Row(Modifier.fillMaxWidth().clickable { showOptional = !showOptional }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Allergies, intolerances & food preferences (optional)", style = MaterialTheme.typography.labelMedium, color = FD.Accent, modifier = Modifier.weight(1f))
        Icon(if (showOptional) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = FD.Accent)
    }
    if (showOptional) {
        TextInput(form.allergies, { form.allergies = it }, "Food allergies (comma separated)")
        TextInput(form.intolerances, { form.intolerances = it }, "Food intolerances, e.g. lactose")
        TextInput(form.avoid, { form.avoid = it }, "Foods to avoid")
        TextInput(form.mealPrefs, { form.mealPrefs = it }, "Meal preferences, e.g. 4 meals/day, light dinner")
    }
}

@Composable
private fun TargetsStep(
    form: ProfileForm,
    createStarterChallenge: Boolean,
    onStarterChallengeChange: (Boolean) -> Unit,
    enableEveningReminder: Boolean,
    onEveningReminderChange: (Boolean) -> Unit,
    health: HealthForm,
) {
    val ctx = LocalContext.current
    val w = form.weightKg ?: return; val h = form.heightCm ?: return
    val bmi = BodyCalculator.bmi(w, h) ?: return
    val t = BodyCalculator.targets(w, h, Dates.age(form.dob), form.gender, form.activity, form.planGoal, health.screen(form).intake)
    val notifyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        onEveningReminderChange(granted)
    }
    Text("Your starting targets", style = MaterialTheme.typography.headlineMedium)
    FDCard {
        KpiRow(2) { StatTile("BMI", bmi.fmt1(), Modifier, sub = BodyCalculator.bmiCategory(bmi)); StatTile("Maintenance", "${t.maintenance}", Modifier, "kcal", "estimated") }
        Spacer(Modifier.height(12.dp))
        KpiRow(2) { StatTile("Daily target", "${t.calories}", Modifier, "kcal", "range ${t.caloriesMin}–${t.caloriesMax}", accent = FD.Accent); StatTile("Water", Units.fmtWater(t.waterMl, form.units, withUnit = false), Modifier, Units.waterUnit(form.units)) }
        Spacer(Modifier.height(12.dp))
        KpiRow(4) { StatTile("Protein", "${t.proteinG}", Modifier, "g"); StatTile("Carbs", "${t.carbsG}", Modifier, "g"); StatTile("Fat", "${t.fatG}", Modifier, "g"); StatTile("Fibre", "${t.fibreG}", Modifier, "g") }
    }
    FDCard {
        Text("Ready on day one", style = MaterialTheme.typography.titleSmall, color = FD.Accent)
        Spacer(Modifier.height(6.dp))
        if (com.fitdecoded.india.LaunchFeatures.later()) FDSwitchRow(
            title = "Start 30-day consistency challenge",
            subtitle = "Track workouts, nutrition & water streaks",
            checked = createStarterChallenge,
            onCheckedChange = onStarterChallengeChange,
        )
        FDSwitchRow(
            title = "Evening reminder at 8:00 PM",
            subtitle = "Gentle nudge only if you haven't logged meals",
            checked = enableEveningReminder,
            onCheckedChange = { want ->
                if (want && Build.VERSION.SDK_INT >= 33 && !com.fitdecoded.india.notify.Reminders.canNotify(ctx)) {
                    notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    onEveningReminderChange(want)
                }
            },
        )
    }
    GymCodeOnboarding()
    val screen = health.screen(form)
    if (!screen.isClear) FDCard {
        Text("Tailored to your health", style = MaterialTheme.typography.titleSmall, color = FD.Accent)
        Text("Your workout suggestions and meal plans will follow ${screen.cautions.size + screen.mealNotes.size + screen.stopToday.size} safety rules from your health check. You can review them on the plan screens.",
            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 4.dp))
    }
    Text(t.explanation, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
    Disclaimer("BMI and calorie figures are estimates based on population formulas. They are not a medical diagnosis. BMI doesn't distinguish muscle from fat. You can edit every target later in Profile › Nutrition targets. If you have a medical condition or are pregnant, consult a qualified professional.")
}

private const val LAST_STEP = 5
/** Shown after [LAST_STEP] only when the free trial can still be started. */
private const val TRIAL_STEP = 6

/** The last setup step: the free trial. No card or UPI, nothing renews, and skipping it is one tap. */
@Composable
private fun TrialStep(starting: Boolean, onStart: () -> Unit) {
    val days = com.fitdecoded.india.billing.ProPlans.TRIAL_DAYS
    FDCard {
        Text("Try every Pro feature free for $days days", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("The AI coach, snap-a-meal, AI plans, meal plans, watch sync and more. No card or UPI needed, and nothing renews when it ends.",
            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 4.dp))
    }
    listOf(
        "Snap a meal and get calories and protein in seconds",
        "Ask the AI coach anything, grounded in your own logs",
        "Get an AI workout plan built for your goal and equipment",
        "We'll remind you a day before the trial ends",
    ).forEach { line ->
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Default.CheckCircle, null, tint = FD.Success, modifier = Modifier.size(18.dp).padding(top = 2.dp))
            Spacer(Modifier.width(10.dp))
            Text(line, style = MaterialTheme.typography.bodyMedium)
        }
    }
    PrimaryButton(if (starting) "Starting your free trial…" else "Start my $days-day free trial", onStart, Modifier.fillMaxWidth(), enabled = !starting)
    Text("One free trial per phone and account. You can also start it later from Go Pro.",
        style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}

/** Optional gym code at the end of setup, so members linked by their gym don't have to find it in Settings later. */
@Composable
private fun GymCodeOnboarding() {
    val c = LocalContext.current.container
    if (!c.owner.configured) return
    val state by c.owner.state.collectAsStateWithLifecycle()
    if (!state.referralsEnabled && state.gym == null) return
    FDCard {
        Text("Did a gym suggest FitDecoded?", style = MaterialTheme.typography.titleSmall, color = FD.Accent)
        Text("Enter the code they gave you (optional). You can also add it later in Settings.",
            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
        com.fitdecoded.india.owner.GymCodeEntry()
    }
}

/**
 * Health check answers from onboarding (PAR-Q style screening, medicines and optional vitals). Saved to the
 * Medical ID, medicines and vitals on this phone; never sent to the server.
 */
class HealthForm {
    var conditions by mutableStateOf(setOf<HealthScreening.Condition>())
    var none by mutableStateOf(false)
    var other by mutableStateOf("")
    var injuries by mutableStateOf("")
    var medicines by mutableStateOf("")
    var bpSys by mutableStateOf("")
    var bpDia by mutableStateOf("")
    var glucose by mutableStateOf("")
    var restingHr by mutableStateOf("")

    private fun num(s: String) = s.trim().toDoubleOrNull()

    fun issue(): String? = when {
        conditions.isEmpty() && !none && other.isBlank() -> "Pick any that apply, or \"None of these\"."
        bpSys.isNotBlank() != bpDia.isNotBlank() -> "Enter both blood pressure numbers (e.g. 120 / 80), or leave both empty."
        bpSys.isNotBlank() && num(bpSys)?.let { it in 70.0..260.0 } != true -> "Systolic (top) blood pressure should be 70–260."
        bpDia.isNotBlank() && num(bpDia)?.let { it in 40.0..160.0 } != true -> "Diastolic (bottom) blood pressure should be 40–160."
        glucose.isNotBlank() && num(glucose)?.let { it in 30.0..600.0 } != true -> "Fasting sugar should be 30–600 mg/dL."
        restingHr.isNotBlank() && num(restingHr)?.let { it in 30.0..220.0 } != true -> "Resting heart rate should be 30–220 bpm."
        else -> null
    }

    fun conditionsText(): String = (conditions.map { it.label } + listOfNotNull(other.trim().takeIf { it.isNotEmpty() }) +
        listOfNotNull(injuries.trim().takeIf { it.isNotEmpty() }?.let { "Injuries: $it" })).joinToString(", ")

    fun screen(form: ProfileForm): HealthScreening.Result {
        val w = form.weightKg; val h = form.heightCm
        val vitals = buildMap {
            num(bpSys)?.let { put("blood_pressure", it to num(bpDia)) }
            num(glucose)?.let { put("fasting_glucose", it to null) }
        }
        return HealthScreening.screen(HealthScreening.Input(
            age = Dates.age(form.dob), bmi = if (w != null && h != null && h > 0) w / ((h / 100) * (h / 100)) else null,
            conditions = conditionsText() + ", " + form.preferences,
            medicines = medicines.split(',').map { it.trim() }.filter { it.isNotEmpty() },
            vitals = vitals, restingHr = num(restingHr),
        ))
    }

    /** Writes the answers into the Medical ID, medicines, vitals and resting heart rate on this phone. */
    suspend fun save(repo: com.fitdecoded.india.data.repo.FitRepository) {
        val day = Dates.today()
        val text = conditionsText()
        if (text.isNotBlank()) {
            val mp = repo.medicalDao.profile() ?: com.fitdecoded.india.data.db.MedicalProfile()
            val merged = listOf(mp.conditions, text).filter { it.isNotBlank() }.joinToString(", ")
            repo.medicalDao.upsertProfile(mp.copy(conditions = merged, updatedAt = System.currentTimeMillis()))
        }
        val have = repo.medicalDao.activeMedications().map { it.name.lowercase() }.toSet()
        medicines.split(',').map { it.trim() }.filter { it.isNotEmpty() && it.lowercase() !in have }.forEach {
            repo.medicalDao.insertMedication(com.fitdecoded.india.data.db.Medication(name = it.take(80)))
        }
        fun bio(key: String, v: Double, second: Double? = null) = com.fitdecoded.india.data.db.BiomarkerEntry(
            epochDay = day, type = key, value = v, secondaryValue = second, unit = Biomarkers.byKey(key)?.unit.orEmpty(), notes = "From setup")
        num(bpSys)?.let { s -> num(bpDia)?.let { d -> repo.habitDao.upsertBiomarker(bio("blood_pressure", s, d)) } }
        num(glucose)?.let { repo.habitDao.upsertBiomarker(bio("fasting_glucose", it)) }
        num(restingHr)?.let { repo.healthDao.upsert(com.fitdecoded.india.data.db.HealthMetric(epochDay = day, type = "resting_hr", value = it, source = "manual")) }
    }

    companion object {
        val Saver = listSaver<HealthForm, Any?>(
            save = { f -> listOf(f.conditions.joinToString(",") { it.name }, f.none, f.other, f.injuries, f.medicines, f.bpSys, f.bpDia, f.glucose, f.restingHr) },
            restore = { l ->
                HealthForm().apply {
                    conditions = (l[0] as String).split(",").mapNotNull { runCatching { HealthScreening.Condition.valueOf(it) }.getOrNull() }.toSet()
                    none = l[1] as Boolean; other = l[2] as String; injuries = l[3] as String; medicines = l[4] as String
                    bpSys = l[5] as String; bpDia = l[6] as String; glucose = l[7] as String; restingHr = l[8] as String
                }
            },
        )
    }
}

@Composable
private fun HealthStep(h: HealthForm, form: ProfileForm) {
    var showVitals by rememberSaveable { mutableStateOf(listOf(h.bpSys, h.glucose, h.restingHr).any { it.isNotBlank() }) }
    Text("Your health check", style = MaterialTheme.typography.headlineMedium)
    Text("So we never suggest a workout or meal that isn't safe for you. Your answers stay on this phone.",
        style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
    Label("Do any of these apply to you?")
    MultiChips(HealthScreening.Condition.entries, h.conditions, { it.label }, { c ->
        h.conditions = if (c in h.conditions) h.conditions - c else h.conditions + c
        if (h.conditions.isNotEmpty()) h.none = false
    })
    FDChip("None of these", h.none) { h.none = !h.none; if (h.none) h.conditions = emptySet() }
    // FIT-51: say the answers aren't final, so nobody stalls over a condition they aren't sure of.
    Text("Not sure? Pick what you know now. You can change these later in Health.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HealthScreening.Condition.entries.mapNotNull { it.explanation }.forEach {
            Text(it, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        }
    }
    TextInput(h.other, { h.other = it }, "Other conditions (optional), e.g. migraine, epilepsy")
    TextInput(h.injuries, { h.injuries = it }, "Injuries or pain (optional), e.g. bad left knee, lower back pain")
    TextInput(h.medicines, { h.medicines = it }, "Regular medicines (optional, comma separated)")
    Row(Modifier.fillMaxWidth().clickable { showVitals = !showVitals }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Add recent vitals (optional)", style = MaterialTheme.typography.labelMedium, color = FD.Accent, modifier = Modifier.weight(1f))
        Icon(if (showVitals) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = FD.Accent)
    }
    if (showVitals) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(h.bpSys, { h.bpSys = it }, "BP top", Modifier.weight(1f), "mmHg")
            NumberField(h.bpDia, { h.bpDia = it }, "BP bottom", Modifier.weight(1f), "mmHg")
        }
        NumberField(h.glucose, { h.glucose = it }, "Fasting blood sugar", Modifier.fillMaxWidth(), "mg/dL")
        NumberField(h.restingHr, { h.restingHr = it }, "Resting heart rate", Modifier.fillMaxWidth(), "bpm")
        Text("Add lab reports (HbA1c, cholesterol, hemoglobin, thyroid…) later in You › Health › Vitals & labs; plans adjust automatically.",
            style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
    }
    if (h.issue() == null) {
        val r = h.screen(form)
        if (r.stopToday.isNotEmpty() || r.needsDoctorClearance) FDCard {
            Text("Check with a doctor first", style = MaterialTheme.typography.titleSmall, color = FD.Warning)
            (r.stopToday + r.cautions.take(1)).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
            Text("You can still set up the app. Workouts stay gentle until your readings and your doctor say otherwise.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 6.dp))
        } else if (!r.isClear) FDCard {
            Text("We'll adjust for you", style = MaterialTheme.typography.titleSmall, color = FD.Accent)
            (r.cautions + r.mealNotes).take(4).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
        }
    }
    Disclaimer("This is a safety filter, not a diagnosis. If you have a medical condition or are pregnant, ask your doctor before starting a new exercise programme.")
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)

/** Multi-select goal chips. At least one goal stays selected; shows how combined goals are planned. */
@Composable
fun GoalPicker(selected: Set<Goal>, onChange: (Set<Goal>) -> Unit) {
    // Large cards two to a row (FIT-202 mockup): icon, goal and one line on what it means; a tick shows what's picked.
    // Own column so the gap between rows matches the gap between cards, whatever the parent's spacing is.
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BentoGap)) {
        Goal.entries.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(BentoGap)) {
                row.forEach { g ->
                    val (icon, sub) = goalLook(g)
                    SelectTile(icon, g.label, sub, g in selected, Modifier.weight(1f).fillMaxHeight(),
                        pill = if (g == Goal.GENERAL_FITNESS) "Popular" else null) {
                        val next = if (g in selected) selected - g else selected + g
                        if (next.isNotEmpty()) onChange(next)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    GoalMix.note(selected)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) }
}

private fun goalLook(g: Goal): Pair<androidx.compose.ui.graphics.vector.ImageVector, String> = when (g) {
    Goal.FAT_LOSS -> Icons.Default.LocalFireDepartment to "Lose fat, keep your muscle"
    Goal.MUSCLE_GAIN -> Icons.Default.FitnessCenter to "Build muscle, get stronger"
    Goal.WEIGHT_GAIN -> Icons.Default.TrendingUp to "Gain weight the healthy way"
    Goal.RECOMPOSITION -> Icons.Default.SwapVert to "Lose fat and build muscle"
    Goal.STRENGTH -> Icons.Default.EmojiEvents to "Lift heavier, step by step"
    Goal.GENERAL_FITNESS -> Icons.Default.FavoriteBorder to "Move more, sleep better"
    Goal.MAINTENANCE -> Icons.Default.Balance to "Hold your weight"
}
