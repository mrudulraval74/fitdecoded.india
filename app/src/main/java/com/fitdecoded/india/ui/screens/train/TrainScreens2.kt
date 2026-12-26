package com.fitdecoded.india.ui.screens.train

import com.fitdecoded.india.util.exact
import com.fitdecoded.india.ui.i18n.Text
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.backup.ShareCardExporter
import com.fitdecoded.india.backup.WorkoutImporter
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.*
import com.fitdecoded.india.data.repo.PlanTemplates
import com.fitdecoded.india.data.repo.addMatchingStretches
import com.fitdecoded.india.data.repo.autoFillPlanDay
import com.fitdecoded.india.data.repo.createEmptyPlan
import com.fitdecoded.india.data.repo.createPlanFromTemplate
import com.fitdecoded.india.data.repo.startFromRecommendation
import com.fitdecoded.india.domain.MUSCLE_GROUPS
import com.fitdecoded.india.domain.TrainingMath
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.domain.WorkoutRecommender
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.trimmed
import kotlinx.serialization.json.Json

@Composable
fun ExerciseEditScreen(id: Long, back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    var e by remember { mutableStateOf(Exercise(name = "", description = "", primaryMuscle = "Chest", secondaryMuscles = "", equipment = "Dumbbell", difficulty = "beginner", instructions = "", safetyTips = "", isCustom = true)) }
    var sets by remember { mutableStateOf("3") }; var rmin by remember { mutableStateOf("8") }; var rmax by remember { mutableStateOf("12") }; var rest by remember { mutableStateOf("90") }
    var deleting by remember { mutableStateOf(false) }
    LaunchedEffect(id) { if (id != 0L) repo.exerciseDao.get(id)?.let { e = it; sets = "${it.defaultSets}"; rmin = "${it.repRangeMin}"; rmax = "${it.repRangeMax}"; rest = "${it.restSeconds}" } }
    fun save() {
        actions.run("Saved", onDone = back) {
            repo.saveExercise(e.copy(defaultSets = sets.toIntOrNull() ?: 3, repRangeMin = rmin.toIntOrNull() ?: 8, repRangeMax = rmax.toIntOrNull() ?: 12, restSeconds = rest.toIntOrNull() ?: 90))
        }
    }
    ScreenScaffold(if (id == 0L) "Custom exercise" else "Edit exercise", back, actions = {
        TextButton({ save() }, enabled = e.name.isNotBlank()) { Text("Save", color = if (e.name.isNotBlank()) com.fitdecoded.india.ui.theme.FDBrand.NeonLime else com.fitdecoded.india.ui.theme.FDBrand.White.copy(alpha = 0.5f)) }
        if (e.isCustom && id != 0L) IconButton({ deleting = true }) { Icon(Icons.Default.DeleteOutline, "Delete exercise") }
    }) {
        TextInput(e.name, { e = e.copy(name = it) }, "Name")
        TextInput(e.description, { e = e.copy(description = it) }, "Description", singleLine = false)
        Text("Primary muscle", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        ChoiceChips(MUSCLE_GROUPS, e.primaryMuscle, { it }, { e = e.copy(primaryMuscle = it) }, scrollable = true)
        TextInput(e.secondaryMuscles, { e = e.copy(secondaryMuscles = it) }, "Secondary muscles (comma separated)")
        TextInput(e.equipment, { e = e.copy(equipment = it) }, "Equipment")
        Text("Difficulty", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        ChoiceChips(listOf("beginner", "intermediate", "advanced"), e.difficulty, { it.replaceFirstChar { c -> c.uppercase() } }, { e = e.copy(difficulty = it) })
        Text("Tracking", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        ChoiceChips(listOf("weight_reps", "bodyweight_reps", "duration", "distance_duration"), e.trackingType,
            { mapOf("weight_reps" to "Weight × reps", "bodyweight_reps" to "Bodyweight reps", "duration" to "Timed", "distance_duration" to "Distance + time")[it]!! }, { e = e.copy(trackingType = it) })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(sets, { sets = it }, "Sets", Modifier.weight(1f), decimal = false); NumberField(rmin, { rmin = it }, "Min reps", Modifier.weight(1f), decimal = false)
            NumberField(rmax, { rmax = it }, "Max reps", Modifier.weight(1f), decimal = false); NumberField(rest, { rest = it }, "Rest", Modifier.weight(1f), "s", decimal = false)
        }
        TextInput(e.instructions, { e = e.copy(instructions = it) }, "Instructions (one step per line)", singleLine = false, minLines = 3)
        TextInput(e.safetyTips, { e = e.copy(safetyTips = it) }, "Safety tips", singleLine = false)
        PrimaryButton("Save exercise", { save() }, Modifier.fillMaxWidth(), enabled = e.name.isNotBlank())
    }
    if (deleting) ConfirmDialog("Delete exercise?", "Custom exercises that appear in your history can't be deleted.", "Delete", { actions.run("Deleted", onDone = back) { repo.deleteExercise(e) } }, { deleting = false }, destructive = true)
}

@Composable
fun PlansScreen(nav: (String) -> Unit, back: () -> Unit) {
    val replacePlan = rememberReplacePlanGuard()
    val settingsStore = LocalContext.current.container.settings
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val plans by remember(repo) { repo.planDao.observePlans() }.collectAsStateWithLifecycle(emptyList())
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    var custom by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<WorkoutPlan?>(null) }
    ScreenScaffold("Workout plans", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_train_workout,
            title = if (plans.isEmpty()) "Pick a plan" else "${plans.size} saved plan" + (if (plans.size == 1) "" else "s"),
            subtitle = "Start from a template, or build one with AI",
            badge = "Plans",
            height = 104.dp,
        )
        PrimaryButton("Build my plan with AI", { nav(R.PLAN_BUILDER) }, Modifier.fillMaxWidth(), icon = Icons.Default.AutoAwesome)
        SectionTitle("Your plans")
        if (plans.isEmpty()) Text("No plans yet. Start from a template below or build your own.", color = FD.TextFaint)
        plans.forEach { p ->
            FDCard(onClick = { nav(R.plan(p.id)) }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(p.name, style = MaterialTheme.typography.titleSmall); 
                        // From the plan's days as they are now (the saved number goes stale once days are edited).
                        val perWeek by produceState(p.daysPerWeek, p.id, plans) {
                            val ds = repo.planDao.days(p.id).filter { !it.isRestDay }
                            value = com.fitdecoded.india.domain.ExerciseLimits.perWeek(ds.map { it.weekdays }, ds.size)
                        }
                        Text(if (perWeek == 1) "1 day/week" else "$perWeek days/week", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) }
                    if (p.isActive) Badge("ACTIVE") else TextButton({ actions.run("Plan activated") { repo.planDao.activate(p.id) } }) { Text("Activate", color = FD.Accent) }
                    IconButton({ deleting = p }) { Icon(Icons.Default.DeleteOutline, "Delete ${p.name}", tint = FD.TextMuted) }
                }
            }
        }
        SectionTitle("Templates")
        PlanTemplates.all.forEach { t ->
            FDCard(padding = 12.dp) {
                Text(t.name, style = MaterialTheme.typography.titleSmall)
                Text(t.description, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    t.days.forEach { (dayName, _) -> WorkoutFocusTag(dayName) }
                }
                TextButton({ replacePlan { actions.run("Plan created. Customise it any time") { val id = repo.createPlanFromTemplate(t, profile?.workoutDaysPerWeek ?: t.days.size); settingsStore.moveProgramTo(id); nav(R.plan(id)) } } }) { Text("Use template", color = FD.Accent) }
            }
        }
        SecondaryButton("Build a custom plan", { custom = true }, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
    }
    deleting?.let { p ->
        ConfirmDialog("Delete ${p.name}?", "Your completed workouts are kept; only the plan is removed." +
            if (p.isActive) " This is your active plan, so pick or build another one afterwards." else "",
            "Delete", { actions.run("Plan deleted", onDone = { deleting = null }) { repo.planDao.deletePlan(p) } }, { deleting = null }, destructive = true)
    }
    if (custom) {
        var name by remember { mutableStateOf("") }; var days by remember { mutableStateOf("4") }
        AlertDialog({ custom = false }, containerColor = FD.Panel, title = { Text("Custom plan") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { TextInput(name, { name = it }, "Plan name"); NumberField(days, { days = it }, "Training days per week", decimal = false) }
        }, confirmButton = { TextButton({ replacePlan { actions.run(onDone = { custom = false }) { val id = repo.createEmptyPlan(name, (days.toIntOrNull() ?: 4).coerceIn(1, 7)); settingsStore.moveProgramTo(id); nav(R.plan(id)) } } }) { Text("Create", color = FD.Accent) } },
            dismissButton = { TextButton({ custom = false }) { Text("Cancel") } })
    }
}

@Composable
private fun WorkoutFocusTag(dayName: String) {
    val normalized = dayName.lowercase()
    val icon = when {
        "full body" in normalized -> Icons.Default.Accessibility
        "home" in normalized -> Icons.Default.Home
        "leg" in normalized || "hip" in normalized -> Icons.AutoMirrored.Filled.DirectionsRun
        "abs" in normalized || "core" in normalized -> Icons.Default.GridView
        else -> Icons.Default.FitnessCenter
    }
    Surface(color = FD.Accent.copy(alpha = 0.12f), shape = MaterialTheme.shapes.small) {
        Row(Modifier.padding(horizontal = 9.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(icon, contentDescription = null, tint = FD.Accent, modifier = Modifier.size(15.dp))
            Text(dayName, style = MaterialTheme.typography.labelSmall, color = FD.TextMuted, maxLines = 1)
        }
    }
}

@Composable
fun PlanDetailScreen(id: Long, pickedExercise: Long?, consumePick: () -> Unit, nav: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val actions = rememberActions()
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    var plan by remember { mutableStateOf<WorkoutPlan?>(null) }
    val days by remember(repo, id) { repo.planDao.observeDays(id) }.collectAsStateWithLifecycle(emptyList())
    var addingToDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var missing by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id, refresh) { plan = repo.planDao.get(id); missing = plan == null }
    LaunchedEffect(pickedExercise) {
        val dayId = addingToDay
        if (pickedExercise != null && dayId != null) {
            actions.run("Exercise added to day") { repo.addExerciseToPlanDay(dayId, pickedExercise) }
            addingToDay = null; consumePick()
        }
    }
    val p = plan ?: run { if (missing) MissingItemScreen("Plan", back); return }
    ScreenScaffold(p.name, back, actions = { IconButton({ deleting = true }) { Icon(Icons.Default.DeleteOutline, "Delete plan") } }) {
        var name by remember(p.id) { mutableStateOf(p.name) }
        OutlinedTextField(name, { name = it; if (it.isNotBlank()) actions.run { val cur = repo.planDao.get(p.id) ?: p; repo.planDao.updatePlan(cur.copy(name = it)) } }, Modifier.fillMaxWidth(), label = { Text("Plan name") }, colors = fieldColors())
        // Workout days a week come from the days below (their weekday chips), so the number can never disagree with the plan.
        val workoutDays = days.filter { !it.isRestDay }.flatMap { d -> d.weekdays.split(",").mapNotNull { it.trim().toIntOrNull() } }.toSet().size
        LaunchedEffect(workoutDays) {
            if (workoutDays in 1..7 && workoutDays != p.daysPerWeek) actions.run { val cur = repo.planDao.get(p.id) ?: p; repo.planDao.updatePlan(cur.copy(daysPerWeek = workoutDays)); refresh++ }
        }
        Text(
            if (workoutDays == 0) "No workout days picked yet: tap the weekdays on each day below."
            else "$workoutDays workout day${if (workoutDays == 1) "" else "s"} a week · pick the weekdays on each day below",
            style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted,
        )
        settings?.mesocycleWeeksFor(p.id)?.let { weeks ->
            Badge("Mesocycle: $weeks weeks (deload week $weeks)", FD.Accent2)
        }
        if (!p.isActive) PrimaryButton("Make this my active plan", { actions.run("Activated") { repo.planDao.activate(p.id); refresh++ } }, Modifier.fillMaxWidth())
        days.forEach { d -> PlanDayCard(d, onAddExercise = { addingToDay = d.id; nav(R.exercises(pick = true)) }) }
        if (days.size < com.fitdecoded.india.domain.ExerciseLimits.MAX_PLAN_DAYS)
            SecondaryButton("Add day", { actions.run { repo.planDao.insertDay(PlanDay(planId = p.id, name = "Day ${days.size + 1}", orderIndex = days.size)) } }, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
        else Text("A plan has up to ${com.fitdecoded.india.domain.ExerciseLimits.MAX_PLAN_DAYS} days, one for each weekday.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
    }
    if (deleting) ConfirmDialog("Delete plan?", "Your completed workouts are kept; only the plan is removed.", "Delete", { actions.run("Plan deleted", onDone = back) { repo.planDao.deletePlan(p) } }, { deleting = false }, destructive = true)
}

@Composable
private fun PlanDayCard(d: PlanDay, onAddExercise: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val items by remember(d.id) { repo.planDao.observeDayExercises(d.id) }.collectAsStateWithLifecycle(emptyList())
    val names = remember { mutableStateMapOf<Long, String>() }
    val timed = remember { mutableStateMapOf<Long, Boolean>() }
    LaunchedEffect(items) {
        items.forEach {
            if (it.exerciseId !in names) repo.exerciseDao.get(it.exerciseId).let { e ->
                names[it.exerciseId] = e?.name ?: "?"
                timed[it.exerciseId] = e?.trackingType == "duration"
            }
        }
    }
    val isStretch: (PlanDayExercise) -> Boolean = { pe -> names[pe.exerciseId]?.let { n -> com.fitdecoded.india.domain.Stretches.isYogaOrStretchName(n) } == true }
    var editing by remember { mutableStateOf<PlanDayExercise?>(null) }
    FDCard(padding = 12.dp) {
        var name by remember(d.id) { mutableStateOf(d.name) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(name, { name = it; actions.run { val cur = repo.planDao.day(d.id) ?: d; repo.planDao.updateDay(cur.copy(name = it)) } }, Modifier.weight(1f), singleLine = true, colors = fieldColors())
            ConfirmDeleteButton("day \"${d.name}\" and its exercises", { actions.run { repo.planDao.deleteDay(d) } }, icon = Icons.Default.Close, description = "Remove day")
        }
        Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val sel = d.weekdays.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
            (1..7).forEach { wd ->
                val label = java.time.DayOfWeek.of(wd).getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.getDefault())
                FilterChip(wd in sel, {
                    actions.run {
                        val cur = repo.planDao.day(d.id) ?: d
                        val curSel = cur.weekdays.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
                        repo.planDao.updateDay(cur.copy(weekdays = (if (wd in curSel) curSel - wd else curSel + wd).sorted().joinToString(",")))
                    }
                }, label = { Text(label, Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1) },
                    modifier = Modifier.weight(1f),
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = FD.Accent, selectedLabelColor = FD.OnAccent))
            }
        }
        // Only offered for days without exercises (or already marked rest), so a workout day never shows a rest-day box.
        if (d.isRestDay || items.isEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(d.isRestDay, { v -> actions.run { val cur = repo.planDao.day(d.id) ?: d; repo.planDao.updateDay(cur.copy(isRestDay = v)) } }, colors = CheckboxDefaults.colors(checkedColor = FD.Accent))
            Text("Make this a rest day")
        }
        if (!d.isRestDay) {
            if (items.isEmpty()) Text("No exercises yet — tap Add exercise below before starting this day.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, modifier = Modifier.padding(vertical = 4.dp))
            val nameRoom = 130.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
            items.forEachIndexed { i, pe ->
                // The buttons move under the name when there is no room for both on one line.
                FlowRow(Modifier.fillMaxWidth().heightIn(min = 44.dp), horizontalArrangement = Arrangement.End, itemVerticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.widthIn(min = nameRoom).weight(1f)) {
                        Text(names[pe.exerciseId] ?: "", style = MaterialTheme.typography.bodyMedium)
                        val stretch = isStretch(pe)
                        Text(when {
                            stretch && pe.repMin >= 10 -> "Yoga / stretch · ${pe.sets} × ${pe.repMin}–${pe.repMax}s hold"
                            timed[pe.exerciseId] == true -> "${pe.sets} × ${pe.repMin}–${pe.repMax} s · rest ${pe.restSeconds}s"
                            else -> "${pe.sets} × ${pe.repMin}–${pe.repMax} reps · rest ${pe.restSeconds}s"
                        },
                            style = MaterialTheme.typography.bodySmall, color = if (stretch) FD.Accent2 else FD.TextMuted)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                    if (i > 0) IconButton({ actions.run { repo.planDao.updateDayExercise(pe.copy(orderIndex = i - 1)); repo.planDao.updateDayExercise(items[i - 1].copy(orderIndex = i)) } }) { Icon(Icons.Default.ArrowUpward, "Move up", tint = FD.TextFaint) }
                    if (i < items.lastIndex) IconButton({ actions.run { repo.planDao.updateDayExercise(pe.copy(orderIndex = i + 1)); repo.planDao.updateDayExercise(items[i + 1].copy(orderIndex = i)) } }) { Icon(Icons.Default.ArrowDownward, "Move down", tint = FD.TextFaint) }
                    IconButton({ editing = pe }) { Icon(Icons.Default.Tune, "Edit sets and reps", tint = FD.TextFaint) }
                    ConfirmDeleteButton("this exercise from the day", { actions.run { repo.planDao.deleteDayExercise(pe) } }, icon = Icons.Default.Close, description = "Remove")
                    }
                }
            }
            com.fitdecoded.india.domain.ExerciseLimits.overLimit(items.size, items.count { isStretch(it) })?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = FD.Warning, modifier = Modifier.padding(top = 6.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onAddExercise) { Icon(Icons.Default.Add, null, tint = FD.Accent); Text(" Add exercise", color = FD.Accent) }
                if (items.isEmpty()) {
                    TextButton({ actions.run("Auto-filled ${d.name}") { repo.autoFillPlanDay(d) } }) {
                        Icon(Icons.Default.AutoFixHigh, null, tint = FD.Accent); Text(" Auto-fill", color = FD.Accent2)
                    }
                }
            }
            // Stretches picked for the muscles this day's exercises train (chest work gets a chest stretch, and so on).
            if (items.any { !isStretch(it) }) {
                TextButton({
                    actions.run {
                        val r = repo.addMatchingStretches(d)
                        val parts = listOfNotNull(r.warmup?.let { "warm-up: $it" }, r.stretches.takeIf { it > 0 }?.let { "$it matching stretch${if (it == 1) "" else "es"}" })
                        actions.toast(if (parts.isEmpty()) "This day already has a warm-up and stretches for these muscles" else "Added ${parts.joinToString(" and ")} to ${d.name}")
                    }
                }) {
                    Icon(Icons.Default.SelfImprovement, null, tint = FD.Accent); Text(" Add warm-up & matching stretches", color = FD.Accent)
                }
            }
        }
    }
    editing?.let { pe ->
        var s by remember { mutableStateOf("${pe.sets}") }; var a by remember { mutableStateOf("${pe.repMin}") }; var b by remember { mutableStateOf("${pe.repMax}") }; var r by remember { mutableStateOf("${pe.restSeconds}") }
        AlertDialog({ editing = null }, containerColor = FD.Panel, title = { Text(names[pe.exerciseId] ?: "") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(s, { s = it }, "Sets", Modifier.weight(1f), decimal = false); NumberField(r, { r = it }, "Rest", Modifier.weight(1f), "s", decimal = false) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(a, { a = it }, "Min reps", Modifier.weight(1f), decimal = false); NumberField(b, { b = it }, "Max reps", Modifier.weight(1f), decimal = false) }
            }
        }, confirmButton = { TextButton({
            val sets = (s.toIntOrNull() ?: pe.sets).coerceIn(1, 20); val mn = (a.toIntOrNull() ?: pe.repMin).coerceAtLeast(1); val mx = (b.toIntOrNull() ?: pe.repMax).coerceAtLeast(mn)
            actions.run(onDone = { editing = null }) { repo.planDao.updateDayExercise(pe.copy(sets = sets, repMin = mn, repMax = mx, restSeconds = (r.toIntOrNull() ?: pe.restSeconds).coerceIn(0, 900))) }
        }) { Text("Save", color = FD.Accent) } }, dismissButton = { TextButton({ editing = null }) { Text("Cancel") } })
    }
}

@Composable
fun HistoryScreen(nav: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val repo = ctx.container.repo
    val actions = rememberActions()
    val allSessions by remember(repo) { repo.sessionDao.observeCompleted() }.collectAsStateWithLifecycle(emptyList())
    var pendingCsvText by remember { mutableStateOf<String?>(null) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) actions.run {
            val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            }
            if (text.isBlank()) { actions.toast("File appears empty"); return@run }
            if (WorkoutImporter.needsUnitConfirmation(text)) {
                pendingCsvText = text
            } else {
                val res = WorkoutImporter.importWorkouts(repo, text)
                actions.toast("Imported ${res.sessionsImported} workouts (${res.setsImported} sets)")
            }
        }
    }
    val guard = com.fitdecoded.india.ui.screens.pro.rememberProGuard()
    val cutoff = Dates.today() - com.fitdecoded.india.billing.ProPlans.FREE_HISTORY_DAYS
    val olderHidden = if (guard.isPro) 0 else allSessions.count { it.epochDay < cutoff }
    val sessions = if (guard.isPro) allSessions else allSessions.filter { it.epochDay >= cutoff }
    ScreenScaffold("Workout history", back, actions = {
        IconButton({ guard.run(com.fitdecoded.india.billing.ProPlans.Feature.HISTORY) { importLauncher.launch(arrayOf("text/*", "text/csv", "application/csv", "*/*")) } }) {
            Icon(Icons.Default.FileOpen, "Import Strong or Hevy CSV")
        }
    }) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_train_workout,
            title = if (sessions.isEmpty()) "No workouts yet" else "${sessions.size} workout${if (sessions.size == 1) "" else "s"} logged",
            subtitle = "Past sets, share cards and Strong/Hevy import",
            badge = "History",
            height = 104.dp,
        )
        if (sessions.isEmpty()) EmptyState(Icons.Default.History, "No workouts yet", "Completed workouts appear here, or import a Strong/Hevy CSV above.")
        val byMonth = sessions.groupBy { Dates.date(it.epochDay).withDayOfMonth(1) }
        // Years of workouts: build the latest months first and load older ones on request.
        var monthsShown by remember { mutableIntStateOf(3) }
        byMonth.entries.take(monthsShown).forEach { (m, list) ->
            SectionTitle("${m.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${m.year} · ${list.size} ${if (list.size == 1) "workout" else "workouts"}")
            list.forEach { s ->
                FDCard(onClick = { nav(R.sessionDetail(s.id)) }, padding = 12.dp) {
                    Text(s.name, style = MaterialTheme.typography.titleSmall)
                    Text("${Dates.fmtDow(s.epochDay)} · ${Dates.fmtDuration(s.accumulatedActiveMs)}" + (s.perceivedEffort?.let { " · effort $it/10" } ?: ""), style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
            }
        }
        if (byMonth.size > monthsShown) {
            val more = byMonth.entries.drop(monthsShown).sumOf { it.value.size }
            SecondaryButton("Show older months ($more workouts)", { monthsShown += 6 }, Modifier.fillMaxWidth())
        }
        if (olderHidden > 0) com.fitdecoded.india.ui.screens.pro.ProLockedCard(
            com.fitdecoded.india.billing.ProPlans.Feature.HISTORY, guard,
            title = "$olderHidden older workout${if (olderHidden == 1) "" else "s"}",
            text = "Free shows the last ${com.fitdecoded.india.billing.ProPlans.FREE_HISTORY_DAYS} days. Your older workouts are kept safe; Pro shows them all.",
        )
    }
    pendingCsvText?.let { csv ->
        FDDialog("Confirm CSV weight units", { pendingCsvText = null }, "Kilograms (kg)", onConfirm = {
            pendingCsvText = null
            actions.run {
                val res = WorkoutImporter.importWorkouts(repo, csv, weightInLbs = false)
                actions.toast("Imported ${res.sessionsImported} workouts (${res.setsImported} sets)")
            }
        }, dismissLabel = "Pounds (lb)") {
            Text("Your CSV file uses plain \"Weight\" headers without units. Choose what unit was recorded:", color = FD.TextMuted)
            Spacer(Modifier.height(6.dp))
            SecondaryButton("Import as Pounds (lb)", {
                pendingCsvText = null
                actions.run {
                    val res = WorkoutImporter.importWorkouts(repo, csv, weightInLbs = true)
                    actions.toast("Imported ${res.sessionsImported} workouts (${res.setsImported} sets)")
                }
            }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun SessionDetailScreen(id: Long, celebratePrs: Int = 0, back: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val repo = c.repo
    val actions = rememberActions()
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    var session by remember { mutableStateOf<WorkoutSession?>(null) }
    var sets by remember { mutableStateOf<List<SetRow>>(emptyList()) }
    var deleting by remember { mutableStateOf(false) }
    var pickingShareStyle by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var blocks by remember { mutableStateOf<List<Triple<WorkoutExercise, Exercise?, List<WorkoutSet>>>>(emptyList()) }
    var editingSet by remember { mutableStateOf<Triple<WorkoutExercise, String, WorkoutSet>?>(null) }
    var removingExercise by remember { mutableStateOf<Pair<WorkoutExercise, String>?>(null) }
    var missing by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id, reload) {
        session = repo.sessionDao.get(id)
        missing = session == null
        sets = repo.sessionDao.sessionSets(id)
        blocks = repo.sessionDao.exercises(id)
            .map { we -> Triple(we, repo.exerciseDao.get(we.exerciseId), repo.sessionDao.sets(we.id).filter { it.completed }) }
            .filter { it.third.isNotEmpty() }
    }
    val s = session ?: run { if (missing) MissingItemScreen("Workout", back); return }
    fun launchShare(style: ShareCardExporter.CardStyle) {
        actions.run { ShareCardExporter(ctx).shareSession(s, sets, style = style, prCount = celebratePrs).getOrThrow() }
    }
    val guard = com.fitdecoded.india.ui.screens.pro.rememberProGuard()
    ScreenScaffold(s.name, back, actions = {
        IconButton({ guard.run(com.fitdecoded.india.billing.ProPlans.Feature.HISTORY) { pickingShareStyle = true } }) { Icon(Icons.Default.Share, "Share workout card") }
        IconButton({ deleting = true }) { Icon(Icons.Default.DeleteOutline, "Delete workout") }
    }) {
        if (celebratePrs > 0 || s.epochDay == Dates.today()) {
            FDCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.EmojiEvents, null, tint = if (celebratePrs > 0) FD.Warning else FD.Accent, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (celebratePrs > 0) "$celebratePrs New Personal Record${if (celebratePrs > 1) "s" else ""}!" else "Share this session", style = MaterialTheme.typography.titleMedium, color = FD.Accent)
                        Text("Export a 4:5 card, 9:16 story, or transparent gym-selfie sticker.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShareCardExporter.CardStyle.entries.forEach { st ->
                        SecondaryButton(st.label.substringAfter(" "), { launchShare(st) }, Modifier.weight(1f))
                    }
                }
            }
        }
        FDCard {
            Text(Dates.fmtDow(s.epochDay) + " · started " + Dates.fmtTime(s.startedAt), color = FD.TextMuted)
            Spacer(Modifier.height(8.dp))
            KpiRow(4) {
                StatTile("Duration", Dates.fmtDuration(s.accumulatedActiveMs), Modifier)
                StatTile("Sets", "${sets.count { !it.isWarmup && it.setType != "warmup" }}", Modifier)
                StatTile("Reps", "${TrainingMath.totalReps(sets)}", Modifier)
                StatTile("Volume", "%.0f".format(Units.kgToDisplay(TrainingMath.volume(sets), unitSys)), Modifier, Units.weightUnit(unitSys))
            }
            Text("Volume = Σ weight × reps of completed weighted sets (bodyweight and cardio listed separately).", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, modifier = Modifier.padding(top = 6.dp))
        }
        if (blocks.isNotEmpty()) Text("Tap a set to edit or delete it. Use ⋮ to add a set or remove an exercise.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        blocks.forEach { (we, ex, rows) -> key(we.id) {
            val exName = ex?.name ?: "Exercise"
            val tracking = ex?.trackingType ?: "weight_reps"
            var menu by remember { mutableStateOf(false) }
            FDCard(padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(exName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Box {
                        IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Exercise options") }
                        DropdownMenu(menu, { menu = false }, containerColor = FD.CardRaised) {
                            DropdownMenuItem({ Text("Add set") }, { menu = false; actions.run("Set added", onDone = { reload++ }) { repo.addCompletedSet(we) } }, leadingIcon = { Icon(Icons.Default.Add, null) })
                            DropdownMenuItem({ Text("Remove exercise", color = FD.Error) }, { menu = false; removingExercise = we to exName }, leadingIcon = { Icon(Icons.Default.Delete, null, tint = FD.Error) })
                        }
                    }
                }
                rows.forEachIndexed { i, set ->
                    val tag = when (set.setType) {
                        "warmup" -> " [W]"
                        "dropset" -> " [D]"
                        "failure" -> " [F]"
                        else -> if (set.isWarmup) " [W]" else ""
                    }
                    val rpeTag = set.rpe?.let { " · RPE ${it.trimmed()}" } ?: ""
                    Row(
                        Modifier.fillMaxWidth().clickable { editingSet = Triple(we, tracking, set) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Set ${i + 1}$tag: ${if (com.fitdecoded.india.domain.Hyrox.isHyroxExercise(exName)) com.fitdecoded.india.domain.Hyrox.clock(set.durationSec ?: 0) else completedSetText(set, tracking, unitSys)}$rpeTag", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.Edit, "Edit set ${i + 1}", tint = FD.TextFaint, modifier = Modifier.size(16.dp))
                    }
                }
            }
        } }
        if (s.notes.isNotBlank()) FDCard { Text("Notes", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted); Text(s.notes) }
    }
    if (deleting) ConfirmDialog("Delete workout?", "This workout's sets will be removed and personal records recalculated from your remaining history.", "Delete",
        { actions.run("Workout deleted", onDone = back) { repo.deleteCompletedSession(s.id) } }, { deleting = false }, destructive = true)
    editingSet?.let { (we, tracking, set) ->
        EditCompletedSetDialog(set, tracking, unitSys,
            onDismiss = { editingSet = null },
            onSave = { updated -> editingSet = null; actions.run("Set updated", onDone = { reload++ }) { repo.updateCompletedSet(we, updated) } },
            onDelete = { editingSet = null; actions.run("Set deleted", onDone = { reload++ }) { repo.deleteCompletedSet(we, set) } },
        )
    }
    removingExercise?.let { (we, name) ->
        ConfirmDialog("Remove $name?", "All of its sets in this workout will be deleted and personal records recalculated.", "Remove",
            { actions.run("Exercise removed", onDone = { reload++ }) { repo.deleteCompletedExercise(we) } }, { removingExercise = null }, destructive = true)
    }
    if (pickingShareStyle) AlertDialog(
        { pickingShareStyle = false },
        containerColor = FD.Panel,
        title = { Text("Share workout") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choose a format for Instagram, WhatsApp, or Stories:", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                ShareCardExporter.CardStyle.entries.forEach { st ->
                    SecondaryButton(st.label.substringAfter(" "), { pickingShareStyle = false; launchShare(st) }, Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = { TextButton({ pickingShareStyle = false }) { Text("Close") } },
    )
}

private fun completedSetText(set: WorkoutSet, tracking: String, unitSys: String?): String = when (tracking) {
    "duration" -> "${set.durationSec ?: 0}s"
    "distance_duration" -> "${Units.kmToDisplay((set.distanceM ?: 0.0) / 1000, unitSys).trimmed()} ${Units.distanceUnit(unitSys)}/${(set.durationSec ?: 0) / 60} min"
    else -> when (val w = set.weightKg?.takeIf { it > 0 }) {
        null -> set.reps?.let { "$it ${if (it == 1) "rep" else "reps"}" } ?: "–"
        else -> listOfNotNull("${Units.kgToDisplay(w, unitSys).trimmed()} ${Units.weightUnit(unitSys)}", set.reps?.let { "× $it" }).joinToString(" ")
    }
}

/** Edits the values of one set in a finished workout, with the fields that fit the exercise's tracking type. */
@Composable
private fun EditCompletedSetDialog(set: WorkoutSet, tracking: String, unitSys: String?, onDismiss: () -> Unit, onSave: (WorkoutSet) -> Unit, onDelete: () -> Unit) {
    // A field the user didn't touch keeps the saved value: showing it rounded must not change it.
    val w0 = set.weightKg?.let { Units.kgToDisplay(it, unitSys).exact() } ?: ""
    val mins0 = set.durationSec?.let { if (tracking == "distance_duration") (it / 60).toString() else it.toString() } ?: ""
    val dist0 = set.distanceM?.let { Units.kmToDisplay(it / 1000, unitSys).exact() } ?: ""
    var w by remember(set.id) { mutableStateOf(w0) }
    var reps by remember(set.id) { mutableStateOf(set.reps?.toString() ?: "") }
    var mins by remember(set.id) { mutableStateOf(mins0) }
    var dist by remember(set.id) { mutableStateOf(dist0) }
    var confirmDelete by remember(set.id) { mutableStateOf(false) }
    if (confirmDelete) {
        ConfirmDialog("Delete set?", "This set will be removed from the workout and personal records recalculated.", "Delete", onDelete, { confirmDelete = false }, destructive = true)
        return
    }
    AlertDialog(onDismiss, containerColor = FD.Panel, title = { Text("Edit set") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (tracking) {
                "duration" -> NumberField(mins, { mins = it }, "Time", Modifier.fillMaxWidth(), "s", decimal = false)
                "distance_duration" -> {
                    NumberField(dist, { dist = it }, "Distance", Modifier.fillMaxWidth(), Units.distanceUnit(unitSys))
                    NumberField(mins, { mins = it }, "Time", Modifier.fillMaxWidth(), "min", decimal = false)
                }
                else -> {
                    if (tracking == "weight_reps" || set.weightKg != null) NumberField(w, { w = it }, "Weight", Modifier.fillMaxWidth(), Units.weightUnit(unitSys))
                    NumberField(reps, { reps = it }, "Reps", Modifier.fillMaxWidth(), decimal = false)
                }
            }
            TextButton({ confirmDelete = true }) {
                Icon(Icons.Default.Delete, null, tint = FD.Error); Spacer(Modifier.width(6.dp)); Text("Delete set", color = FD.Error)
            }
        }
    }, confirmButton = {
        TextButton({
            onSave(when (tracking) {
                "duration" -> set.copy(durationSec = mins.toIntOrNull())
                "distance_duration" -> set.copy(
                    distanceM = if (dist == dist0) set.distanceM else dist.toDoubleOrNull()?.let { Units.displayToKm(it, unitSys) * 1000 },
                    durationSec = if (mins == mins0) set.durationSec else mins.toIntOrNull()?.let { it * 60 },
                )
                else -> set.copy(weightKg = if (w == w0) set.weightKg else w.toDoubleOrNull()?.let { Units.displayToKg(it, unitSys) }, reps = reps.toIntOrNull())
            })
        }) { Text("Save", color = FD.Accent) }
    }, dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}

@Composable
fun RecordsScreen(nav: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val repo = c.repo
    val actions = rememberActions()
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val records by remember(repo) { repo.sessionDao.observeRecords() }.collectAsStateWithLifecycle(emptyList())
    val names = remember { mutableStateMapOf<Long, String>() }
    LaunchedEffect(records) { records.forEach { if (it.exerciseId !in names) names[it.exerciseId] = repo.exerciseDao.get(it.exerciseId)?.name ?: "" } }
    ScreenScaffold("Personal records", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_progress_transform,
            title = "Your personal bests",
            subtitle = "Heaviest lifts, volume and estimated 1RM",
            badge = "Records",
            height = 108.dp,
        )
        if (records.isEmpty()) EmptyState(Icons.Default.EmojiEvents, "No records yet", "Records are calculated automatically from completed sets.")
        records.groupBy { it.exerciseId }.forEach { (exId, list) ->
            val exName = names[exId] ?: ""
            val sorted = list.sortedBy { it.recordType }
            FDCard(onClick = { nav(R.exercise(exId)) }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(exName, style = MaterialTheme.typography.titleSmall, color = FD.Accent, modifier = Modifier.weight(1f))
                    IconButton({
                        actions.run {
                            val rows = sorted.map { prLabel(it.recordType) to prValue(it, unitSys) }
                            val latestDay = Dates.fmtDay(Dates.dayOf(sorted.maxOf { it.achievedAt }))
                            ShareCardExporter(ctx).sharePrRecord(exName.ifBlank { "Personal Record" }, rows, latestDay).getOrThrow()
                        }
                    }, Modifier.size(32.dp)) { Icon(Icons.Default.Share, "Share $exName PR", tint = FD.Accent, modifier = Modifier.size(18.dp)) }
                }
                sorted.forEach { KeyValue(prLabel(it.recordType), prValue(it, unitSys)) }
            }
        }
    }
}

@Composable
fun CoachWorkoutScreen(nav: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val actions = rememberActions()
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    var rec by remember { mutableStateOf<WorkoutRecommender.Recommendation?>(null) }
    var swapIdx by remember { mutableStateOf<Int?>(null) }
    val openSession by remember(repo) { repo.sessionDao.observeOpen() }.collectAsStateWithLifecycle(null)
    LaunchedEffect(Unit) { rec = runCatching { WorkoutRecommender(repo).recommend() }.getOrNull() }

    suspend fun recordChoice(r: WorkoutRecommender.Recommendation, status: String) {
        val id = repo.habitDao.insertRecommendation(
            AiRecommendation(kind = "next_workout", title = r.title, body = r.exercises.joinToString { it.exercise.name }, explanation = r.explanation, source = "rules"),
        )
        repo.habitDao.setRecommendationStatus(id, status)
    }

    ScreenScaffold("Next workout", back) {
        val r = rec
        if (r == null) { InlineLoader(); return@ScreenScaffold }
        openSession?.let { op ->
            FDBanner("Workout already open: ${op.name}", "Finish or resume your open session before starting a Coach pick.", FDBannerTone.WARNING, actionLabel = "Resume", onAction = { nav(R.SESSION) })
        }
        FDHeroCoverCard(
            imageRes = AppR.drawable.hero_coach_ai,
            title = r.title,
            subtitle = r.focus.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: "Tailored to recovery & training history",
            badge = if (r.isRestDay) "Recovery pick" else "Coach pick",
            coverHeight = 112.dp,
        ) {
            Text("Why", style = MaterialTheme.typography.labelMedium, color = FD.Accent)
            Text(r.explanation, style = MaterialTheme.typography.bodyMedium)
        }
        r.exercises.forEachIndexed { idx, s ->
            FDCard(padding = 12.dp, onClick = { nav(R.exercise(s.exercise.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.exercise.name, style = MaterialTheme.typography.titleSmall)
                        Text("${s.sets} sets × ${s.repMin}–${s.repMax} reps" + (s.suggestedWeightKg?.let { " @ ${Units.kgToDisplay(it, unitSys).trimmed()} ${Units.weightUnit(unitSys)}" } ?: "") + " · rest ${s.restSeconds}s", color = FD.Accent, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (s.alternatives.isNotEmpty()) {
                        TextButton({ swapIdx = idx }) { Text("Swap", color = FD.Accent2) }
                    }
                }
                Text(s.note, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                if (s.alternatives.isNotEmpty()) Text("Alternatives: " + s.alternatives.joinToString { it.name }, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
            }
        }
        if (!r.isRestDay && r.exercises.isNotEmpty()) {
            PrimaryButton("Accept & start", { actions.run(guardKey = "coach_start", onDone = { nav(R.SESSION) }) { recordChoice(r, "accepted"); repo.startFromRecommendation(r) } }, Modifier.fillMaxWidth(), enabled = openSession == null, icon = Icons.Default.PlayArrow)
            SecondaryButton("Open to customize exercises", {
                actions.run(guardKey = "coach_edit", onDone = { actions.toast("Swap or add exercises inside session"); nav(R.SESSION) }) {
                    recordChoice(r, "edited"); repo.startFromRecommendation(r)
                }
            }, Modifier.fillMaxWidth(), enabled = openSession == null, icon = Icons.Default.Edit)
        } else {
            SecondaryButton("Train anyway with your exercises", { actions.run(guardKey = "coach_empty", onDone = { nav(R.SESSION) }) { recordChoice(r, "rejected"); repo.startSession("Workout", null) } }, Modifier.fillMaxWidth(), enabled = openSession == null)
            SecondaryButton("Log recovery check-in", { nav(R.RECOVERY) }, Modifier.fillMaxWidth())
        }
        TextButton({ actions.run("Suggestion dismissed", onDone = back) { recordChoice(r, "rejected") } }, Modifier.fillMaxWidth()) { Text("Reject suggestion", color = FD.TextMuted) }
        Disclaimer("Suggestions use your logged workouts, recovery check-ins, sleep and plan. Loads are only suggested, never changed automatically. This isn't medical advice: stop if something hurts.")
    }

    swapIdx?.let { idx ->
        val r = rec ?: return@let
        val cur = r.exercises.getOrNull(idx) ?: return@let
        AlertDialog({ swapIdx = null }, containerColor = FD.Panel, title = { Text("Swap ${cur.exercise.name}") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                cur.alternatives.forEach { alt ->
                    FDCard(onClick = {
                        actions.run {
                            val altPrev = repo.lastSessionSets(alt.id)
                            val altProg = TrainingMath.progression(altPrev, alt.repRangeMin, alt.repRangeMax, alt.primaryMuscle in TrainingMath.LOWER_BODY, unitSys)
                            val updatedList = r.exercises.toMutableList()
                            updatedList[idx] = cur.copy(
                                exercise = alt,
                                suggestedWeightKg = altProg?.suggestedWeightKg,
                                note = altProg?.reason ?: "No prior sets recorded for ${alt.name}. Pick a controlled starting weight.",
                                alternatives = (cur.alternatives - alt) + cur.exercise,
                            )
                            rec = r.copy(exercises = updatedList)
                            swapIdx = null
                        }
                    }, padding = 12.dp) {
                        Text(alt.name, style = MaterialTheme.typography.titleSmall)
                        Text("${alt.primaryMuscle} · ${alt.equipment}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                }
            }
        }, confirmButton = { TextButton({ swapIdx = null }) { Text("Close") } })
    }
}
