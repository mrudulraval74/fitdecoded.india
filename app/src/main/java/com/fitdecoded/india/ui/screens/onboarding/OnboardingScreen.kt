package com.fitdecoded.india.ui.screens.onboarding

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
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
    var goals by mutableStateOf(setOf(Goal.MUSCLE_GAIN))
    val planGoal get() = GoalMix.planGoal(goals)
    var experience by mutableStateOf(p?.experience ?: "beginner")
    var fitnessLevel by mutableStateOf(p?.fitnessLevel ?: "average")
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
        startWeightKg = existing?.startWeightKg ?: (weightKg ?: 0.0), targetWeightKg = targetKg ?: 0.0, units = units,
        activityLevel = activity.name, experience = experience, fitnessLevel = fitnessLevel, trainingLocation = location,
        workoutDaysPerWeek = days, preferredWorkoutMinutes = minutes, equipment = equipment.joinToString(","), trainingPreferences = preferences,
        dietType = diet.name, customDiet = customDiet, allergies = allergies, intolerances = intolerances, foodsToAvoid = avoid,
        mealPreferences = mealPrefs, createdAt = existing?.createdAt ?: System.currentTimeMillis(),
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
                    goals = (l[7] as String).split(",").mapNotNull { runCatching { Goal.valueOf(it) }.getOrNull() }.toSet().ifEmpty { setOf(Goal.MUSCLE_GAIN) }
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

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    val form = rememberSaveable(saver = ProfileForm.Saver) { ProfileForm() }
    val actions = rememberActions()
    var createStarterPlan by rememberSaveable { mutableStateOf(true) }
    var createStarterChallenge by rememberSaveable { mutableStateOf(true) }
    var enableEveningReminder by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = step > 0) { step-- }
    val step1Issue = remember(form.name, form.height, form.weight, form.target, form.dob, form.units) {
        val imp = Units.isImperial(form.units)
        when {
            form.name.isBlank() -> "Enter your name to continue."
            Dates.age(form.dob) !in 13..100 -> "Date of birth must put age between 13 and 100."
            (form.heightCm ?: 0.0) !in 100.0..250.0 -> if (imp) "Enter height in total inches (39–98 in, e.g. 5'9\" = 69)." else "Enter height between 100 and 250 cm."
            (form.weightKg ?: 0.0) !in 25.0..300.0 -> if (imp) "Enter current weight between 55 and 660 lb." else "Enter current weight between 25 and 300 kg."
            (form.targetKg ?: 0.0) !in 25.0..300.0 -> if (imp) "Enter target weight between 55 and 660 lb." else "Enter target weight between 25 and 300 kg."
            else -> null
        }
    }
    val stepValid = when (step) {
        1 -> step1Issue == null
        else -> true
    }
    Scaffold(containerColor = FD.Clear, bottomBar = {
        if (step > 0) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).navigationBarsPadding()) {
            if (step == 1 && step1Issue != null) {
                Text(step1Issue, style = MaterialTheme.typography.bodySmall, color = FD.Warning, modifier = Modifier.padding(bottom = 6.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton("Back", { step-- }, Modifier.weight(1f))
                if (step < 4) PrimaryButton("Continue", { step++ }, Modifier.weight(2f), enabled = stepValid)
                else PrimaryButton("Start my journey", {
                    val reminderWanted = enableEveningReminder
                    actions.run(onDone = onDone, guardKey = "complete_onboarding") {
                        repo.completeOnboarding(
                            form.toProfile(),
                            form.goals,
                            createStarterPlan = createStarterPlan,
                            createStarterChallenge = createStarterChallenge,
                        )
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
                        settings.setOnboarded(true)
                    }
                }, Modifier.weight(2f))
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScrollSafe().padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (step > 0) {
                val (heroImg, heroBadge, heroTitle) = when (step) {
                    1 -> Triple(AppR.drawable.hero_onboarding_setup, "Step 1 · Baseline", "Personal stats & units")
                    2 -> Triple(AppR.drawable.hero_train_workout, "Step 2 · Training", "Your workout blueprint")
                    3 -> Triple(AppR.drawable.hero_fuel_nutrition, "Step 3 · Fuel", "Diet, allergies & staples")
                    else -> Triple(AppR.drawable.hero_coach_ai, "Step 4 · Launch", "Daily targets & starter plan")
                }
                FDHeroHeader(imageRes = heroImg, title = "", modifier = Modifier.bleed(20.dp), height = 210.dp) {
                    HeroEyebrow(heroBadge)
                    Text(heroTitle, style = MaterialTheme.typography.headlineMedium)
                }
                FDStepProgress(step, 4)
            }
            when (step) {
                0 -> Welcome { step = 1 }
                1 -> PersonalStep(form)
                2 -> FitnessStep(form)
                3 -> NutritionStep(form)
                4 -> TargetsStep(
                    form = form,
                    createStarterPlan = createStarterPlan,
                    onStarterPlanChange = { createStarterPlan = it },
                    createStarterChallenge = createStarterChallenge,
                    onStarterChallengeChange = { createStarterChallenge = it },
                    enableEveningReminder = enableEveningReminder,
                    onEveningReminderChange = { enableEveningReminder = it },
                )
            }
        }
    }
}

@Composable
private fun Welcome(onStart: () -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FDBrandHero(AppR.drawable.hero_auth_welcome, Modifier.bleed(20.dp), height = 500.dp) {
            HeroPill("Built for India")
            BrandHeadline()
            Text("Workouts, Indian food tracking, fasting, sleep and health records in one calm app.",
                style = MaterialTheme.typography.bodyLarge, color = FD.TextMuted)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeroStat("Desi", "Food library", Modifier.weight(1f))
            HeroStat("AI", "Photo logging", Modifier.weight(1f))
            HeroStat("Coach", "Daily plan", Modifier.weight(1f))
        }
        PrimaryButton("Get started", onStart, Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Lock, null, tint = FD.Accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(if (com.fitdecoded.india.BuildConfig.ACCOUNTS_ENABLED) "Private by design. Your data stays on this phone, and optional cloud sync is end-to-end encrypted. No ads, no tracking, and AI features ask before anything leaves your device." else "Private by design. Your data stays on this phone: no account needed, no ads, no tracking. AI features are optional and ask before anything leaves your device.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton({ ctx.startActivity(Intent(ctx, com.fitdecoded.india.PrivacyPolicyActivity::class.java)) }) {
                Text("Privacy policy", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
            }
            DeveloperCredit { openUrl(ctx, Brand.DEVELOPER_URL) }
        }
    }
}

@Composable
fun DeveloperCredit(onClick: () -> Unit) {
    TextButton(onClick) {
        Text("Developed by ", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        Text(Brand.DEVELOPER, style = MaterialTheme.typography.bodySmall, color = FD.Accent, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun PersonalStep(form: ProfileForm, showWeight: Boolean = true) {
    var showDate by remember { mutableStateOf(false) }
    val imp = Units.isImperial(form.units)
    Text("About you", style = MaterialTheme.typography.headlineMedium)
    Text("Units", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
    ChoiceChips(listOf("metric", "imperial"), form.units, { if (it == "imperial") "Imperial (lb, in)" else "Metric (kg, cm)" }, { form.switchUnits(it) })
    TextInput(
        value = form.name,
        onValueChange = { form.name = it },
        label = "Name",
        isError = form.name.isEmpty() && false,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Next),
    )
    val age = Dates.age(form.dob)
    val ageBad = age !in 13..100
    OutlinedButton({ showDate = true }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Icon(Icons.Default.CalendarMonth, null); Spacer(Modifier.width(8.dp))
        Text("Date of birth: ${Dates.fmtDay(form.dob)} (age $age)", color = if (ageBad) FD.Error else FD.Text)
    }
    if (ageBad) Text("Age must be between 13 and 100 years.", style = MaterialTheme.typography.bodySmall, color = FD.Error)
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
        form.target, { form.target = it }, "Target weight", Modifier.fillMaxWidth(), wUnit,
        isError = tBad,
        supportingText = if (imp) "55–660 lb" else "25–300 kg",
        errorText = if (imp) "Enter 55–660 lb" else "Enter 25–300 kg",
    )
}

@Composable
fun FitnessStep(form: ProfileForm, showGoal: Boolean = true) {
    var showOptional by rememberSaveable { mutableStateOf(form.preferences.isNotBlank()) }
    Text("Your training", style = MaterialTheme.typography.headlineMedium)
    if (showGoal) {
        Label("Your goals (pick one or more)")
        GoalPicker(form.goals) { form.goals = it }
    }
    Label("Training experience"); ChoiceChips(listOf("beginner", "intermediate", "advanced"), form.experience, { it.replaceFirstChar { c -> c.uppercase() } }, { form.experience = it })
    Label("Current fitness level"); ChoiceChips(listOf("low", "average", "good", "excellent"), form.fitnessLevel, { it.replaceFirstChar { c -> c.uppercase() } }, { form.fitnessLevel = it })
    Label("Where do you train?"); ChoiceChips(listOf("gym", "home"), form.location, { if (it == "gym") "Gym" else "Home" }, { loc ->
        form.location = loc
        if (loc == "home" && "Full gym" in form.equipment) form.equipment = form.equipment - "Full gym"
    })
    Label("Workout days per week: ${form.days}")
    Slider(form.days.toFloat(), { form.days = it.toInt() }, valueRange = 1f..7f, steps = 5, colors = SliderDefaults.colors(thumbColor = FD.Accent, activeTrackColor = FD.Accent))
    Label("Preferred workout duration: ${form.minutes} min")
    Slider(form.minutes.toFloat(), { form.minutes = (it / 15).toInt() * 15 }, valueRange = 15f..150f, colors = SliderDefaults.colors(thumbColor = FD.Accent, activeTrackColor = FD.Accent))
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
    createStarterPlan: Boolean,
    onStarterPlanChange: (Boolean) -> Unit,
    createStarterChallenge: Boolean,
    onStarterChallengeChange: (Boolean) -> Unit,
    enableEveningReminder: Boolean,
    onEveningReminderChange: (Boolean) -> Unit,
) {
    val ctx = LocalContext.current
    val w = form.weightKg ?: return; val h = form.heightCm ?: return
    val bmi = BodyCalculator.bmi(w, h)!!
    val t = BodyCalculator.targets(w, h, Dates.age(form.dob), form.gender, form.activity, form.planGoal)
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
        FDSwitchRow(
            title = "Create ${form.days}-day starter workout plan",
            subtitle = "Matched to your equipment & training days",
            checked = createStarterPlan,
            onCheckedChange = onStarterPlanChange,
        )
        FDSwitchRow(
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
    Text(t.explanation, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
    Disclaimer("BMI and calorie figures are estimates based on population formulas. They are not a medical diagnosis. BMI doesn't distinguish muscle from fat. You can edit every target later in Profile › Nutrition targets. If you have a medical condition, are pregnant, or are under 18, consult a qualified professional.")
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)

/** Multi-select goal chips. At least one goal stays selected; shows how combined goals are planned. */
@Composable
fun GoalPicker(selected: Set<Goal>, onChange: (Set<Goal>) -> Unit) {
    MultiChips(Goal.entries, selected, { it.label }, { g ->
        val next = if (g in selected) selected - g else selected + g
        if (next.isNotEmpty()) onChange(next)
    })
    GoalMix.note(selected)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) }
}
