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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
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
        if (program == null) TransformationSetup()
        else TransformationRoadmap(program, s.unitSystem, nav)
    }
}

@Composable
private fun TransformationSetup() {
    val c = LocalContext.current.container
    val ctx = LocalContext.current
    val actions = rememberActions()
    val profile by c.repo.profile.collectAsStateWithLifecycle(null)
    val goalRow by c.repo.goal.collectAsStateWithLifecycle(null)
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)

    var length by remember { mutableIntStateOf(100) }
    var goals by remember { mutableStateOf(setOf<Goal>()) }
    var days by remember { mutableIntStateOf(4) }
    var minutes by remember { mutableIntStateOf(60) }
    var location by remember { mutableStateOf("gym") }
    var reminders by remember { mutableStateOf(true) }
    var hour by remember { mutableIntStateOf(18) }
    var minute by remember { mutableIntStateOf(0) }
    var pickTime by remember { mutableStateOf(false) }
    var prefilled by remember { mutableStateOf(false) }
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
        prefilled = true
    }
    var canNotify by remember { mutableStateOf(Reminders.canNotify(ctx)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = it }

    FDHeroCoverCard(
        imageRes = AppR.drawable.hero_progress_transform,
        title = "Transform in $length days",
        subtitle = "One plan for training, food, habits and reminders",
        badge = "$length days",
        coverHeight = 108.dp,
    ) {
        Text("We build your workout plan, size your meal plan to your targets, start a habit challenge and remind you on training days. Every part stays editable.",
            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
    }
    SectionTitle("How long?")
    ChoiceChips(Transformation.LENGTHS, length, { "$it days" }, { length = it })
    SectionTitle("Goal")
    MultiChips(Goal.entries.toList(), goals, { it.label }, { g -> goals = if (g in goals) goals - g else goals + g })
    SectionTitle("Training days per week")
    ChoiceChips((2..6).toList(), days, { "$it days" }, { days = it })
    SectionTitle("Session length")
    ChoiceChips(listOf(30, 45, 60, 75, 90), minutes, { "$it min" }, { minutes = it })
    SectionTitle("Where do you train?")
    ChoiceChips(listOf("gym", "home"), location, { if (it == "gym") "Gym" else "Home" }, { location = it })

    SectionTitle("Your phases")
    FDCard {
        Transformation.phases(length).forEach { ph ->
            Row(Modifier.padding(vertical = 4.dp)) {
                Text("Days ${ph.firstDay}–${ph.lastDay}", style = MaterialTheme.typography.labelMedium, color = FD.Accent, modifier = Modifier.width(96.dp))
                Column(Modifier.weight(1f)) {
                    Text(ph.name, style = MaterialTheme.typography.titleSmall)
                    Text(ph.focus, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
            }
        }
        Text("Each phase but the last ends with a lighter deload week so you recover and keep progressing.",
            style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.padding(top = 6.dp))
    }

    SectionTitle("Reminders")
    FDCard {
        FDSwitchRow("Remind me", reminders, { v ->
            reminders = v
            if (v && !canNotify && Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }, subtitle = "Workout on training days, meals, morning weigh-in, weekly check-in and evening habits")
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

    PrimaryButton("Start my $length-day transformation", {
        val p = profile ?: return@PrimaryButton
        val choices = PlanBuilder.Choices(
            goals = goals, experience = p.experience.ifBlank { "beginner" }, daysPerWeek = days, minutes = minutes,
            location = location, equipment = p.equipment.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet(),
            notes = p.trainingPreferences, healthAvoid = health?.exerciseAvoid.orEmpty(),
        )
        actions.run("Your $length-day transformation has started", guardKey = "start_transformation") {
            startTransformation(length, goals, choices, p.targetWeightKg.takeIf { it > 0 }, reminders, hour, minute)
        }
    }, Modifier.fillMaxWidth(), enabled = goals.isNotEmpty() && profile != null, icon = Icons.Default.RocketLaunch)
    if (settings?.transformation == null) Disclaimer("General fitness guidance, not medical advice. If you have an injury or a health condition, check with a doctor first.")
}

private data class Stats(val planDays: List<Transformation.PlanDayInfo>, val planned: Int, val done: Int, val recentKg: Double?)

@Composable
private fun TransformationRoadmap(p: Transformation.Program, units: String?, nav: (String) -> Unit) {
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
    phases.forEach { ph ->
        val current = ph.contains(day.dayNumber) && day.status == Transformation.Status.ACTIVE
        FDCard(padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("DAYS ${ph.firstDay}–${ph.lastDay} · ${Dates.fmtShort(p.startEpochDay + ph.firstDay - 1)} – ${Dates.fmtShort(p.startEpochDay + ph.lastDay - 1)}",
                        style = MaterialTheme.typography.labelSmall, color = if (current) FD.Accent else FD.TextFaint)
                    Text(ph.name, style = MaterialTheme.typography.titleMedium)
                }
                when {
                    current -> Badge("Now")
                    day.dayNumber > ph.lastDay || day.status == Transformation.Status.FINISHED -> Icon(Icons.Default.CheckCircle, "Done", tint = FD.Accent)
                    else -> {}
                }
            }
            Text(ph.focus, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 4.dp))
            Text(ph.training, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 2.dp))
            ph.deloadFromDay?.let { Text("Deload: days $it–${ph.lastDay}", style = MaterialTheme.typography.labelSmall, color = FD.Accent2, modifier = Modifier.padding(top = 4.dp)) }
        }
    }

    SectionTitle("Your plan")
    FDSettingRow(Icons.Default.FitnessCenter, "Workout plan", st.planDays.filter { it.weekdays.isNotEmpty() }.joinToString { d ->
        d.weekdays.sorted().joinToString("/") { java.time.DayOfWeek.of(it).name.take(3).lowercase().replaceFirstChar(Char::uppercase) } + " " + d.name
    }.ifEmpty { "Open your plan" }, onClick = { nav(R.plan(p.planId)) })
    FDSettingRow(Icons.Default.RestaurantMenu, "Meal plan & grocery list", "Sized to your calories and protein", onClick = { nav(R.MEAL_PLAN) })
    FDSettingRow(Icons.Default.Insights, "Weekly check-in", "Adjust calories from your weight trend", onClick = { nav(R.NUTRITION_INSIGHTS) })
    FDSettingRow(Icons.Default.PhotoCamera, "Progress photos", "Before, halfway and after", onClick = { nav(R.PHOTOS) })
    FDSettingRow(Icons.Default.EmojiEvents, "Habit challenge", "Log food and hit your water every day", onClick = { nav(R.CHALLENGES) })
    FDSettingRow(Icons.Default.Notifications, "Reminders", "Change times or turn them off", onClick = { nav(R.REMINDERS) })
    if (day.status != Transformation.Status.FINISHED) SecondaryButton("End program", { ending = true }, Modifier.fillMaxWidth(), icon = Icons.Default.Close, color = FD.TextMuted)
    if (ending) ConfirmDialog(
        "End this program?", "Your workout plan, logs and reminders stay. The program's roadmap and challenge stop.", "End program",
        onConfirm = { ending = false; actions.run("Program ended") { endTransformation() } }, onDismiss = { ending = false }, destructive = true,
    )
}
