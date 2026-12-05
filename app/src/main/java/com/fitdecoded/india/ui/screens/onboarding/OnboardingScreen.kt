package com.fitdecoded.india.ui.screens.onboarding

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.data.db.UserProfile
import com.fitdecoded.india.domain.ActivityLevel
import com.fitdecoded.india.domain.BodyCalculator
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.GoalMix
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt1
import java.time.LocalDate

/** Shared form state for onboarding and profile editing. Strings keep partially typed numbers. */
class ProfileForm(p: UserProfile? = null) {
    var name by mutableStateOf(p?.name ?: "")
    var dob by mutableStateOf(p?.dateOfBirthEpochDay ?: LocalDate.now().minusYears(25).toEpochDay())
    var gender by mutableStateOf(p?.gender)
    var height by mutableStateOf(p?.heightCm?.let { it.fmt1().removeSuffix(".0") } ?: "")
    var weight by mutableStateOf(p?.startWeightKg?.let { it.fmt1().removeSuffix(".0") } ?: "")
    var target by mutableStateOf(p?.targetWeightKg?.let { it.fmt1().removeSuffix(".0") } ?: "")
    var units by mutableStateOf(p?.units ?: "metric")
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

    val heightCm get() = height.toDoubleOrNull()
    val weightKg get() = weight.toDoubleOrNull()
    val targetKg get() = target.toDoubleOrNull()

    fun toProfile(existing: UserProfile? = null) = UserProfile(
        name = name.trim(), dateOfBirthEpochDay = dob, gender = gender, heightCm = heightCm ?: 0.0,
        startWeightKg = existing?.startWeightKg ?: (weightKg ?: 0.0), targetWeightKg = targetKg ?: 0.0, units = units,
        activityLevel = activity.name, experience = experience, fitnessLevel = fitnessLevel, trainingLocation = location,
        workoutDaysPerWeek = days, preferredWorkoutMinutes = minutes, equipment = equipment.joinToString(","), trainingPreferences = preferences,
        dietType = diet.name, customDiet = customDiet, allergies = allergies, intolerances = intolerances, foodsToAvoid = avoid,
        mealPreferences = mealPrefs, createdAt = existing?.createdAt ?: System.currentTimeMillis(),
    )
}

val EQUIPMENT = listOf("Full gym", "Barbell", "Dumbbell", "Machine", "Cable", "Kettlebell", "Resistance bands", "Pull-up bar", "Treadmill", "Bike", "Bodyweight only")

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val form = remember { ProfileForm() }
    val actions = rememberActions()
    val stepValid = when (step) {
        1 -> form.name.isNotBlank() && (form.heightCm ?: 0.0) in 100.0..250.0 && (form.weightKg ?: 0.0) in 25.0..300.0 && (form.targetKg ?: 0.0) in 25.0..300.0 && Dates.age(form.dob) in 13..100
        else -> true
    }
    Scaffold(containerColor = FD.Clear, bottomBar = {
        if (step > 0) Row(Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton("Back", { step-- }, Modifier.weight(1f))
            if (step < 4) PrimaryButton("Continue", { step++ }, Modifier.weight(2f), enabled = stepValid)
            else PrimaryButton("Start my journey", {
                actions.run(onDone = onDone) {
                    repo.completeOnboarding(form.toProfile(), form.goals)
                    settings.setOnboarded(true)
                }
            }, Modifier.weight(2f))
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScrollSafe().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (step > 0) {
                LinearProgressIndicator({ step / 4f }, Modifier.fillMaxWidth(), color = FD.Accent, trackColor = FD.Border)
                Text("Step $step of 4", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            }
            when (step) {
                0 -> Welcome { step = 1 }
                1 -> PersonalStep(form)
                2 -> FitnessStep(form)
                3 -> NutritionStep(form)
                4 -> TargetsStep(form)
            }
        }
    }
}

@Composable
private fun Welcome(onStart: () -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(top = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        BrandLogo(180.dp)
        Wordmark(fontSize = 34)
        Text(Brand.TAGLINE, style = MaterialTheme.typography.labelLarge, color = FD.TextMuted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        FDCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, null, tint = FD.Accent)
                Spacer(Modifier.width(10.dp))
                Text(if (com.fitdecoded.india.BuildConfig.ACCOUNTS_ENABLED) "Private by design. Your data stays on this phone, and optional cloud sync is end-to-end encrypted. No ads, no tracking, and AI features ask before anything leaves your device." else "Private by design. Your data stays on this phone: no account needed, no ads, no tracking. AI features are optional and ask before anything leaves your device.",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
        }
        PrimaryButton("Get started", onStart, Modifier.fillMaxWidth())
        Spacer(Modifier.height(24.dp))
        DeveloperCredit { openUrl(ctx, Brand.DEVELOPER_URL) }
    }
}

@Composable
fun DeveloperCredit(onClick: () -> Unit) {
    TextButton(onClick) {
        Text("Developed by ", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        Text(Brand.DEVELOPER, style = MaterialTheme.typography.bodySmall, color = FD.Accent, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalStep(form: ProfileForm, showWeight: Boolean = true) {
    var showDate by remember { mutableStateOf(false) }
    Text("About you", style = MaterialTheme.typography.headlineMedium)
    TextInput(form.name, { form.name = it }, "Name")
    OutlinedButton({ showDate = true }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Icon(Icons.Default.CalendarMonth, null); Spacer(Modifier.width(8.dp))
        Text("Date of birth: ${Dates.fmtDay(form.dob)} (age ${Dates.age(form.dob)})", color = FD.Text)
    }
    if (showDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = Dates.startOfDayMillis(form.dob) + 12 * 3_600_000,
            selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis < System.currentTimeMillis() })
        DatePickerDialog(onDismissRequest = { showDate = false }, confirmButton = {
            TextButton({ state.selectedDateMillis?.let { form.dob = it / 86_400_000 }; showDate = false }) { Text("OK", color = FD.Accent) }
        }) { DatePicker(state) }
    }
    Text("Gender (optional, improves calorie estimate)", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
    ChoiceChips(listOf("male", "female", "other", null), form.gender, { it?.replaceFirstChar { c -> c.uppercase() } ?: "Prefer not to say" }, { form.gender = it })
    NumberField(form.height, { form.height = it }, "Height", Modifier.fillMaxWidth(), "cm", isError = form.height.isNotEmpty() && (form.heightCm ?: 0.0) !in 100.0..250.0)
    Text("Height is entered once and reused across the whole app. You can change it later in Profile.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
    if (showWeight) NumberField(form.weight, { form.weight = it }, "Current weight", Modifier.fillMaxWidth(), "kg", isError = form.weight.isNotEmpty() && (form.weightKg ?: 0.0) !in 25.0..300.0)
    NumberField(form.target, { form.target = it }, "Target weight", Modifier.fillMaxWidth(), "kg", isError = form.target.isNotEmpty() && (form.targetKg ?: 0.0) !in 25.0..300.0)
    Text("Units", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
    ChoiceChips(listOf("metric"), form.units, { "Metric (kg, cm)" }, { form.units = it })
}

@Composable
fun FitnessStep(form: ProfileForm, showGoal: Boolean = true) {
    Text("Your training", style = MaterialTheme.typography.headlineMedium)
    if (showGoal) {
        Label("Your goals (pick one or more)")
        GoalPicker(form.goals) { form.goals = it }
    }
    Label("Training experience"); ChoiceChips(listOf("beginner", "intermediate", "advanced"), form.experience, { it.replaceFirstChar { c -> c.uppercase() } }, { form.experience = it })
    Label("Current fitness level"); ChoiceChips(listOf("low", "average", "good", "excellent"), form.fitnessLevel, { it.replaceFirstChar { c -> c.uppercase() } }, { form.fitnessLevel = it })
    Label("Where do you train?"); ChoiceChips(listOf("gym", "home"), form.location, { if (it == "gym") "Gym" else "Home" }, { form.location = it })
    Label("Workout days per week: ${form.days}")
    Slider(form.days.toFloat(), { form.days = it.toInt() }, valueRange = 1f..7f, steps = 5, colors = SliderDefaults.colors(thumbColor = FD.Accent, activeTrackColor = FD.Accent))
    Label("Preferred workout duration: ${form.minutes} min")
    Slider(form.minutes.toFloat(), { form.minutes = (it / 15).toInt() * 15 }, valueRange = 15f..150f, colors = SliderDefaults.colors(thumbColor = FD.Accent, activeTrackColor = FD.Accent))
    Label("Available equipment")
    MultiChips(EQUIPMENT, form.equipment, { it }, { e -> form.equipment = if (e in form.equipment) form.equipment - e else form.equipment + e })
    Label("Daily activity level (outside workouts)")
    ChoiceChips(ActivityLevel.entries, form.activity, { it.label }, { form.activity = it })
    Text(form.activity.hint, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
    TextInput(form.preferences, { form.preferences = it }, "Training preferences (optional), e.g. no running, likes supersets")
}

@Composable
fun NutritionStep(form: ProfileForm) {
    Text("Your nutrition", style = MaterialTheme.typography.headlineMedium)
    Label("Dietary preference"); ChoiceChips(DietType.entries, form.diet, { it.label }, { form.diet = it })
    if (form.diet == DietType.VEGETARIAN || form.diet == DietType.VEGAN)
        Text("Food suggestions will never include meat, fish${if (form.diet == DietType.VEGAN) ", eggs or dairy" else " or eggs"}.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
    if (form.diet == DietType.CUSTOM) TextInput(form.customDiet, { form.customDiet = it }, "Describe your diet")
    TextInput(form.allergies, { form.allergies = it }, "Food allergies (comma separated)")
    TextInput(form.intolerances, { form.intolerances = it }, "Food intolerances, e.g. lactose")
    TextInput(form.avoid, { form.avoid = it }, "Foods to avoid")
    TextInput(form.mealPrefs, { form.mealPrefs = it }, "Meal preferences, e.g. 4 meals/day, light dinner")
}

@Composable
private fun TargetsStep(form: ProfileForm) {
    val w = form.weightKg ?: return; val h = form.heightCm ?: return
    val bmi = BodyCalculator.bmi(w, h)!!
    val t = BodyCalculator.targets(w, h, Dates.age(form.dob), form.gender, form.activity, form.planGoal)
    Text("Your starting targets", style = MaterialTheme.typography.headlineMedium)
    FDCard {
        KpiRow(2) { StatTile("BMI", bmi.fmt1(), Modifier, sub = BodyCalculator.bmiCategory(bmi)); StatTile("Maintenance", "${t.maintenance}", Modifier, "kcal", "estimated") }
        Spacer(Modifier.height(12.dp))
        KpiRow(2) { StatTile("Daily target", "${t.calories}", Modifier, "kcal", "range ${t.caloriesMin}–${t.caloriesMax}", accent = FD.Accent); StatTile("Water", "${t.waterMl}", Modifier, "ml") }
        Spacer(Modifier.height(12.dp))
        KpiRow(4) { StatTile("Protein", "${t.proteinG}", Modifier, "g"); StatTile("Carbs", "${t.carbsG}", Modifier, "g"); StatTile("Fat", "${t.fatG}", Modifier, "g"); StatTile("Fibre", "${t.fibreG}", Modifier, "g") }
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
