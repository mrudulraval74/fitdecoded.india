package com.fitdecoded.india.ui.screens.train

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.data.repo.ProgramChallenge
import com.fitdecoded.india.data.repo.endTransformation
import com.fitdecoded.india.data.repo.goals
import com.fitdecoded.india.data.repo.programPlanDays
import com.fitdecoded.india.data.repo.recentAverageWeight
import com.fitdecoded.india.data.repo.startTransformation
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.PlanBuilder
import com.fitdecoded.india.domain.Transformation
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.notify.Reminders
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates

/**
 * Guided transformation program (30/60/90/100 days). Without a program it shows the setup; with one it shows
 * the day-by-day roadmap: today's session and meals, the phases, weight against the expected path and milestones.
 */
@Composable
fun TransformationScreen(nav: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current.container
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val s = settings
    ScreenScaffold("Transformation program", back) {
        if (s == null) { InlineLoader(); return@ScreenScaffold }
        val program = s.transformation
        if (program == null) TransformationSetup(nav = nav)
        else TransformationRoadmap(program, s.unitSystem, s.mealPlan != null, nav)
    }
}

/**
 * AI workout and meal plan for a challenge from the Challenges page: a new one ([days], [name], [habits]) or, when
 * [challengeId] is set, one that is already running, which gets plans for the days it has left.
 */
@Composable
fun ChallengePlansScreen(days: Int, challengeId: Long, name: String, habits: String, nav: (String) -> Unit, started: () -> Unit, back: () -> Unit) {
    val c = LocalContext.current.container
    val today = Dates.today()
    val fixed by produceState<Pair<Int, ProgramChallenge>?>(null, challengeId) {
        value = if (challengeId > 0) {
            c.repo.habitDao.activeChallenges().firstOrNull { it.id == challengeId }
                ?.let { Transformation.daysLeft(it.startEpochDay, it.durationDays, today) to ProgramChallenge(it.name, it.habits, it) }
                ?: (0 to ProgramChallenge("", ""))
        } else days to ProgramChallenge(name, habits)
    }
    ScreenScaffold("AI challenge plans", back) {
        val f = fixed ?: run { InlineLoader(); return@ScreenScaffold }
        if (f.first !in Transformation.MIN_DAYS..365) {
            EmptyState(Icons.Default.EmojiEvents, "This challenge is almost over", "Start a new challenge to get a workout and meal plan made with AI.", action = "Go back") { back() }
        } else TransformationSetup(f.first, f.second, nav, started)
    }
}

/** The setup form. With [fixedDays] and [challenge] the length and habits were already chosen on the Challenges page. */
@Composable
private fun TransformationSetup(fixedDays: Int? = null, challenge: ProgramChallenge? = null, nav: (String) -> Unit, started: () -> Unit = {}) {
    val replacePlan = rememberReplacePlanGuard()
    val c = LocalContext.current.container
    val ctx = LocalContext.current
    val actions = rememberActions()
    val profile by c.repo.profile.collectAsStateWithLifecycle(null)
    val goalRow by c.repo.goal.collectAsStateWithLifecycle(null)
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)

    var length by remember { mutableIntStateOf(fixedDays ?: 100) }
    var goals by remember { mutableStateOf(setOf<Goal>()) }
    var days by remember { mutableIntStateOf(4) }
    var minutes by remember { mutableIntStateOf(60) }
    var location by remember { mutableStateOf("gym") }
    var reminders by remember { mutableStateOf(true) }
    var hour by remember { mutableIntStateOf(18) }
    var minute by remember { mutableIntStateOf(0) }
    var pickTime by remember { mutableStateOf(false) }
    var mealRequest by rememberSaveable { mutableStateOf("") }
    // Kept if only the meal plan failed, so trying again doesn't pay for the same workout plan twice.
    var workoutPlan by remember { mutableStateOf<Pair<PlanBuilder.Choices, PlanBuilder.Draft>?>(null) }
    val needsConsent by produceState(false, settings?.cloudAiConsent) { value = c.ai.availability() is com.fitdecoded.india.ai.AiService.Availability.NeedsConsent }
    var prefilled by remember { mutableStateOf(false) }
    val level = remember { TrainingLevelState() }
    val health by produceState<com.fitdecoded.india.domain.HealthScreening.Result?>(null) {
        value = runCatching { com.fitdecoded.india.domain.HealthScreening.load(c.repo) }.getOrNull()
    }
    LaunchedEffect(profile, goalRow) {
        val p = profile ?: return@LaunchedEffect
        if (prefilled) return@LaunchedEffect
        goals = goalRow?.goals?.ifEmpty { null } ?: setOf(Goal.GENERAL_FITNESS)
        days = p.workoutDaysPerWeek.coerceIn(2, 6)
        minutes = listOf(30, 45, 60, 75, 90).minBy { kotlin.math.abs(it - p.preferredWorkoutMinutes) }
        location = if (p.trainingLocation == "home") "home" else "gym"
        level.load(p.experience, p.fitnessLevel)
        prefilled = true
    }
    var canNotify by remember { mutableStateOf(Reminders.canNotify(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = it }

    FDHeroCoverCard(
        imageRes = AppR.drawable.hero_progress_transform,
        title = challenge?.name ?: "Transform in $length days",
        subtitle = "Your workouts and meals, made with AI",
        badge = "$length days",
        coverHeight = 108.dp,
    ) {
        Text(if (challenge?.existing != null) "The AI writes a workout week and a 7-day meal plan for the $length days left. Both repeat every week, and you can change them any time."
            else "The AI writes your workout week and a 7-day meal plan. Both repeat through your $length days, and you can change them any time.",
            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
    }
    if (fixedDays == null) {
        SectionTitle("How long?")
        ChoiceChips(Transformation.LENGTHS, length, { "$it days" }, { length = it })
    }
    SectionTitle("Goal")
    MultiChips(Goal.entries.toList(), goals, { it.label }, { g -> goals = if (g in goals) goals - g else goals + g })
    TrainingLevelQuestions(level)
    SectionTitle("Training days per week")
    ChoiceChips((2..6).toList(), days, { "$it days" }, { days = it })
    SectionTitle("Session length")
    ChoiceChips(listOf(30, 45, 60, 75, 90), minutes, { "$it min" }, { minutes = it })
    SectionTitle("Where do you train?")
    ChoiceChips(listOf("gym", "home"), location, { if (it == "gym") "Gym" else "Home" }, { location = it })

    SectionTitle("Meals (optional)")
    TextInput(mealRequest, { mealRequest = it }, "Anything you'd like? e.g. Gujarati food, quick breakfasts", singleLine = false)
    Text("Your diet, allergies, health details and calorie target are always used.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)

    SectionTitle("Reminders")
    FDCard {
        FDSwitchRow("Remind me", reminders, { v ->
            reminders = v
            if (v && !canNotify && Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }, subtitle = "Workouts, meals, weigh-ins and habits")
        if (reminders) {
            FDSettingRow(Icons.Default.Schedule, "Workout reminder", "%02d:%02d on training days".format(hour, minute), onClick = { pickTime = true })
            if (!canNotify) Text("Notifications are off for FitDecoded, so reminders can't show until you allow them.",
                style = MaterialTheme.typography.bodySmall, color = FD.Warning)
        }
    }
    if (pickTime) FDTimePickerDialog("Workout reminder", hour, minute, onSelect = { h, m -> hour = h; minute = m; pickTime = false }, onDismiss = { pickTime = false })

    health?.takeIf { it.cautions.isNotEmpty() || it.stopToday.isNotEmpty() }?.let { h ->
        FDCard {
            Text("HEALTH CHECK", style = MaterialTheme.typography.labelMedium, color = FD.Warning)
            (h.stopToday + h.cautions).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
            Text("Your plan leaves out movements that don't suit these.", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.padding(top = 6.dp))
        }
    }

    val replaces = buildList {
        if (settings?.transformation != null) add("your running program")
        if (settings?.mealPlan != null) add("your current meal plan")
    }
    if (replaces.isNotEmpty()) Text("Starting this replaces ${replaces.joinToString(" and ")}. If the AI can't finish, nothing changes.",
        style = MaterialTheme.typography.bodySmall, color = FD.Warning)
    if (needsConsent) {
        Text("Allow AI features first. Your training, food and health details are sent to the AI to make the plans.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        PrimaryButton("Allow AI features", { nav(R.AI_SETTINGS) }, Modifier.fillMaxWidth(), icon = Icons.Default.AutoAwesome)
        return
    }
    TrainingLevelHint(level)
    PrimaryButton("Make my plans with AI", { replacePlan {
        val p = profile ?: return@replacePlan
        val choices = PlanBuilder.Choices(
            goals = goals, experience = level.experience, daysPerWeek = days, minutes = minutes,
            location = location, equipment = p.equipment.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet(),
            notes = p.trainingPreferences, healthAvoid = health?.exerciseAvoid.orEmpty(), fitnessLevel = level.fitness,
        )
        actions.run("Your workout and meal plans are ready", guardKey = "start_transformation", onDone = started) {
            level.save(repo)
            startTransformation(length, goals, choices, p.targetWeightKg.takeIf { it > 0 }, reminders, hour, minute, challenge, mealRequest,
                workoutPlan?.takeIf { it.first == choices }?.second) { workoutPlan = choices to it }
        }
    } }, Modifier.fillMaxWidth(), enabled = goals.isNotEmpty() && level.answered && profile != null, icon = Icons.Default.AutoAwesome)
    Disclaimer("AI-made plans can be wrong, so review them before you start. General fitness guidance, not medical advice. If you have an injury or a health condition, check with a doctor first.")
}

private data class Stats(val planDays: List<Transformation.PlanDayInfo>, val planned: Int, val done: Int, val recentKg: Double?)

@Composable
private fun TransformationRoadmap(p: Transformation.Program, units: String?, hasMeals: Boolean, nav: (String) -> Unit) {
    val c = LocalContext.current.container
    val actions = rememberActions()
    val targets by c.repo.targets.collectAsStateWithLifecycle(null)
    val today = Dates.today()
    var ending by remember { mutableStateOf(false) }

    val stats by produceState<Stats?>(null, p, today) {
        val pd = c.repo.programPlanDays(p.planId)
        val done = c.repo.sessionDao.completedInRange(p.startEpochDay, minOf(today, p.endEpochDay)).map { it.epochDay }.distinct().size
        value = Stats(pd, Transformation.plannedSessions(p, today, pd), done, c.repo.recentAverageWeight(today))
    }
    val st = stats ?: run { InlineLoader(); return }
    val day = Transformation.day(p, today, st.planDays)
    val phases = Transformation.phases(p.lengthDays)

    FDHeroBanner(
        imageRes = AppR.drawable.hero_progress_transform,
        title = when (day.status) {
            Transformation.Status.FINISHED -> "You finished ${p.lengthDays} days!"
            else -> "Day ${day.dayNumber} of ${p.lengthDays}"
        },
        subtitle = "${p.goal.label} · ${day.phase.name} phase · ends ${Dates.fmtShort(p.endEpochDay)}",
        badge = "${(day.dayNumber * 100 / p.lengthDays)}%",
        height = 110.dp,
    )
    LinearProgressIndicator({ day.dayNumber / p.lengthDays.toFloat() }, Modifier.fillMaxWidth(), color = FD.Accent, trackColor = FD.Border)

    if (day.status == Transformation.Status.FINISHED) {
        FDCard {
            Text("Program complete", style = MaterialTheme.typography.titleMedium)
            Text("Take your \"after\" photos, compare them with day 1 and retest your lifts. Then start your next program whenever you're ready.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Compare photos", { nav(R.COMPARE) }, Modifier.weight(1f), icon = Icons.Default.Compare)
                PrimaryButton("New program", { actions.run { endTransformation() } }, Modifier.weight(1f), icon = Icons.Default.Refresh)
            }
        }
    } else {
        SectionTitle("Today")
        FDCard {
            val session = day.session
            Text(if (session != null) "WORKOUT" else "REST DAY", style = MaterialTheme.typography.labelMedium, color = FD.Accent)
            Text(session?.name ?: "Recover: walk, stretch and hit your protein", style = MaterialTheme.typography.titleMedium)
            if (session != null) Text(
                (if (session.exerciseCount > 0) "${session.exerciseCount} exercises · " else "") + if (day.isDeload) "Deload week: about half the sets, lighter weights" else day.phase.training,
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            targets?.let { t -> Text("Eat about ${t.calories} kcal with ${t.proteinG} g protein and ${t.waterMl / 1000.0} L water.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 6.dp)) }
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (session != null) PrimaryButton("Train", { nav(R.TRAIN) }, Modifier.weight(1f), icon = Icons.Default.FitnessCenter)
                SecondaryButton("Meal plan", { nav(R.MEAL_PLAN) }, Modifier.weight(1f), icon = Icons.Default.RestaurantMenu)
            }
        }
        if (day.milestones.isNotEmpty()) FDCard {
            Text("MILESTONES TODAY", style = MaterialTheme.typography.labelMedium, color = FD.Accent2)
            day.milestones.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
        }
    }

    SectionTitle("Progress")
    val track = Transformation.track(p, day.dayNumber, st.recentKg)
    KpiRow(3) {
        StatTile("Workouts", "${st.done}/${st.planned}", Modifier, sub = "done / planned")
        StatTile("Weight", st.recentKg?.let { Units.fmtWeight(it, units) } ?: "–", Modifier, sub = "7-day average")
        StatTile("Expected", Units.fmtWeight(Transformation.expectedWeight(p, day.dayNumber), units), Modifier, sub = track.label,
            accent = when (track) { Transformation.Track.BEHIND -> FD.Warning; Transformation.Track.NO_DATA -> FD.Text; else -> FD.Accent })
    }
    Text(buildString {
        append("Started at ${Units.fmtWeight(p.startWeightKg, units)}")
        p.targetWeightKg?.let { append(" · target ${Units.fmtWeight(it, units)}") }
        append(". ")
        append(when (track) {
            Transformation.Track.BEHIND -> "Do this week's check-in to adjust your calories."
            Transformation.Track.NO_DATA -> "Weigh in a few mornings this week to see if you're on track."
            else -> "Keep going."
        })
    }, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)

    SectionTitle("Phases")
    FDCard(padding = 14.dp) {
        phases.forEach { ph ->
            val current = ph.contains(day.dayNumber) && day.status == Transformation.Status.ACTIVE
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Days ${ph.firstDay}–${ph.lastDay}", style = MaterialTheme.typography.labelMedium, color = if (current) FD.Accent else FD.TextFaint, modifier = Modifier.width(96.dp))
                Text(ph.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                when {
                    current -> Badge("Now")
                    day.dayNumber > ph.lastDay || day.status == Transformation.Status.FINISHED -> Icon(Icons.Default.CheckCircle, "Done", tint = FD.Accent)
                    else -> {}
                }
            }
            // Only the phase the user is in is spelled out, so the page stays short.
            if (current) Text(ph.focus + (ph.deloadFromDay?.let { " Lighter week: days $it–${ph.lastDay}." } ?: ""),
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(bottom = 4.dp))
        }
    }

    SectionTitle("Your plan")
    FDSettingRow(Icons.Default.FitnessCenter, "Workout plan", st.planDays.filter { it.weekdays.isNotEmpty() }.joinToString { d ->
        d.weekdays.sorted().joinToString("/") { java.time.DayOfWeek.of(it).name.take(3).lowercase().replaceFirstChar(Char::uppercase) } + " " + d.name
    }.ifEmpty { "Open your plan" }, onClick = { nav(R.plan(p.planId)) })
    FDSettingRow(Icons.Default.RestaurantMenu, "Meal plan", if (hasMeals) "Your 7-day plan, made with AI" else "Generate one with AI for your targets", onClick = { nav(R.MEAL_PLAN) })
    FDSettingRow(Icons.Default.Insights, "Weekly check-in", "Adjust calories from your weight trend", onClick = { nav(R.NUTRITION_INSIGHTS) })
    if (day.status != Transformation.Status.FINISHED) SecondaryButton("End program", { ending = true }, Modifier.fillMaxWidth(), icon = Icons.Default.Close, color = FD.TextMuted)
    if (ending) ConfirmDialog(
        "End this program?", "Your workout plan, meal plan, logs and reminders stay. The program's roadmap and challenge stop.", "End program",
        onConfirm = { ending = false; actions.run("Program ended") { endTransformation() } }, onDismiss = { ending = false }, destructive = true,
    )
}
