package com.fitdecoded.india.ui.screens.train

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.Exercise
import com.fitdecoded.india.data.db.PersonalRecord
import com.fitdecoded.india.data.db.SetRow
import com.fitdecoded.india.data.repo.autoFillEmptyPlan
import com.fitdecoded.india.domain.MUSCLE_GROUPS
import com.fitdecoded.india.domain.TrainingMath
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.trimmed

@Composable
fun TrainScreen(nav: (String) -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val open by remember(repo) { repo.sessionDao.observeOpen() }.collectAsStateWithLifecycle(null)
    val plan by remember(repo) { repo.planDao.observeActive() }.collectAsStateWithLifecycle(null)
    val days by remember(plan?.id) { plan?.let { repo.planDao.observeDays(it.id) } ?: kotlinx.coroutines.flow.flowOf(emptyList()) }.collectAsStateWithLifecycle(emptyList())
    val recent by remember(repo) { repo.sessionDao.observeCompleted() }.collectAsStateWithLifecycle(emptyList())
    val dayExCounts = remember { mutableStateMapOf<Long, Int>() }
    var coachTip by remember { mutableStateOf<com.fitdecoded.india.domain.WorkoutRecommender.Recommendation?>(null) }
    var showRestDays by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var planRefresh by remember { mutableIntStateOf(0) }
    var pendingStart by remember { mutableStateOf<Pair<String, Long?>?>(null) }
    LaunchedEffect(days, planRefresh, recent.size, open?.id) {
        days.forEach { d -> dayExCounts[d.id] = repo.planDao.dayExercises(d.id).size }
        coachTip = runCatching { com.fitdecoded.india.domain.WorkoutRecommender(repo).recommend() }.getOrNull()
    }
    var section by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("Train") }
    val resumeRoute = if (com.fitdecoded.india.domain.Hyrox.isHyroxSession(open?.name)) R.HYROX else R.SESSION
    fun start(name: String, dayId: Long?) {
        if (open != null) pendingStart = name to dayId
        else actions.run(guardKey = "start_session", onDone = { nav(R.SESSION) }) { repo.startSession(name, dayId) }
    }

    val musclesTab = section == "Muscles" || section == "Muscles & PRs"
    androidx.activity.compose.BackHandler(enabled = musclesTab) { section = "Train" }
    val stepsToday by remember(repo) { repo.lifestyleDao.observeActivityOn(Dates.today()) }.collectAsStateWithLifecycle(emptyList())
    // The plan day whose exercises are open under the plan strip.
    var openDay by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Long?>(null) }
    Column(Modifier.fillMaxSize().swipeTabs(listOf("Train", "Muscles & PRs"), if (musclesTab) "Muscles & PRs" else "Train") { section = it }.verticalScrollSafe().padding(bottom = 16.dp)) {
        val todayDow = Dates.date(Dates.today()).dayOfWeek.value
        val trainingDays = days.filter { !it.isRestDay && (dayExCounts[it.id] ?: 0) > 0 }
        val restOrEmptyDays = days.filter { it !in trainingDays }
        val todayDay = trainingDays.firstOrNull { isScheduledToday(it.weekdays, todayDow) }
        val nextUp = todayDay ?: trainingDays.firstOrNull()

        FDHeroHeader(
            imageRes = if (musclesTab) AppR.drawable.hero_progress_transform else AppR.drawable.hero_train_workout,
            title = if (musclesTab) "Muscles & records" else "Train",
            subtitle = if (musclesTab) "What you trained this week and your best lifts" else "Plan, lift and track, all in one place",
            actions = {
                com.fitdecoded.india.ui.screens.log.JumpButton(nav, onPhoto = true)
                com.fitdecoded.india.ui.components.MoreMenu(listOf(
                    com.fitdecoded.india.ui.components.MenuEntry("Workout history", Icons.Default.History) { nav(R.HISTORY) },
                    com.fitdecoded.india.ui.components.MenuEntry("Personal records", Icons.Default.EmojiEvents) { nav(R.RECORDS) },
                    com.fitdecoded.india.ui.components.MenuEntry("Exercise library", Icons.AutoMirrored.Filled.List) { nav(R.EXERCISES) },
                ), onHero = true)
            },
        )
    Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(BentoGap)) {
        if (musclesTab) SegmentBar(listOf("Train", "Muscles & PRs"), "Muscles & PRs", { if (it == "Train") "Workouts" else it }, { section = it })

        if (musclesTab) open?.let { s ->
            FDCard(onClick = { nav(resumeRoute) }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PlayCircle, null, tint = FD.Accent, modifier = Modifier.size(32.dp)); Spacer(Modifier.width(10.dp))
                    Column { Text("Resume: ${s.name}", style = MaterialTheme.typography.titleMedium); Text(if (s.status == "paused") "Paused · tap to continue" else "In progress · tap to continue", color = FD.TextMuted, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }

        if (!musclesTab) {
                val proUser = com.fitdecoded.india.ui.screens.pro.rememberIsPro()
                fun pro(route: String) = !proUser && com.fitdecoded.india.billing.ProPlans.featureForPath(route) != null
                val tip = coachTip
                val session = open
                // With no plan the app suggests nothing: the two cards are the user's own exercises and a plan made with AI.
                val nothingPlanned = session == null && nextUp == null
                BentoTop(
                    big = { m ->
                        when {
                            session != null -> BigTile(Icons.Default.PlayArrow, "Resume workout",
                                session.name + if (session.status == "paused") " · paused" else " · in progress", m) { nav(resumeRoute) }
                            nextUp != null -> BigTile(Icons.Default.FitnessCenter, "Start ${nextUp.name}",
                                "${dayExCounts[nextUp.id] ?: 0} exercises · " + if (todayDay != null) "scheduled today" else "next in plan", m) { start(nextUp.name, nextUp.id) }
                            else -> BigTile(Icons.Default.Add, "Your exercises", "Pick your own and start", m) { start("Workout", null) }
                        }
                    },
                    top = { m ->
                        if (nothingPlanned) SmallTile(Icons.Default.AutoAwesome, "Generate with AI", "A 4, 6 or 8-week plan", m, pro = pro(R.PLAN_BUILDER)) { nav(R.PLAN_BUILDER) }
                        else SmallTile(Icons.Default.AutoAwesome, "Coach pick", tip?.takeIf { !it.isRestDay }?.title ?: "Ready for today", m, pro = pro(R.COACH_WORKOUT)) { nav(R.COACH_WORKOUT) }
                    },
                    bottom = { m -> SmallTile(Icons.Default.Accessibility, "Muscle map", "Muscles and best lifts", m, pill = TilePill("This week"), strong = true) { section = "Muscles & PRs" } },
                )
                BentoRow(
                    left = { m -> SmallTile(Icons.Default.CalendarMonth, "Workout plans", plan?.name ?: "None yet", m,
                        pill = if (plan != null) TilePill("Active") else null) { nav(R.PLANS) } },
                    right = { m ->
                        val steps = com.fitdecoded.india.health.HealthConnectSync.effectiveSteps(stepsToday)
                        SmallTile(Icons.AutoMirrored.Filled.DirectionsWalk, "Steps & cardio", steps?.let { "%,d today".format(it) } ?: "Log a walk or run", m) { nav(R.ACTIVITY) }
                    },
                )
                SectionTitle("More ways to train", action = "See all", onAction = { nav(R.features("TRAINING")) })
                IconGrid(listOf(
                    R.EXERCISES to GridItem(Icons.AutoMirrored.Filled.List, "Exercises") { nav(R.exercises()) },
                    R.PLAN_BUILDER to GridItem(Icons.Default.Psychology, "Plan builder", pro = pro(R.PLAN_BUILDER)) { nav(R.PLAN_BUILDER) },
                    R.TRANSFORMATION to GridItem(Icons.Default.RocketLaunch, "Transform", pro = pro(R.TRANSFORMATION), description = "Transformation program") { nav(R.TRANSFORMATION) },
                    R.HISTORY to GridItem(Icons.Default.History, "History") { nav(R.HISTORY) },
                    R.RECORDS to GridItem(Icons.Default.EmojiEvents, "Records", pro = pro(R.RECORDS)) { nav(R.RECORDS) },
                    R.YOGA to GridItem(Icons.Default.SelfImprovement, "Yoga") { nav(R.yoga()) },
                    R.HYROX to GridItem(Icons.Default.Timer, "HYROX") { nav(R.HYROX) },
                    // The big card is already Your exercises when nothing is planned, so Coach pick keeps its place here.
                    if (nothingPlanned) R.COACH_WORKOUT to GridItem(Icons.Default.AutoAwesome, "Coach pick", pro = pro(R.COACH_WORKOUT)) { nav(R.COACH_WORKOUT) }
                    else R.SESSION to GridItem(Icons.Default.Add, "Your exercises") { start("Workout", null) },
                ).filterNot { (route, _) -> com.fitdecoded.india.LaunchFeatures.hides(route) }.map { it.second })

                SectionTitle(plan?.let { it.name } ?: "Workout plan", action = if (plan == null) "See plans" else "Manage", onAction = { nav(R.PLANS) })
                if (plan == null) {
                    FDCard { EmptyState(Icons.Default.CalendarMonth, "No workout plan yet", "Generate one with AI, or pick your own exercises.", action = "Generate with AI") { nav(R.PLAN_BUILDER) } }
                } else if (trainingDays.isEmpty()) {
                    FDCard(padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, null, tint = FD.Warning)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("This plan has no workout exercises yet", style = MaterialTheme.typography.titleSmall)
                                Text("All ${days.size} day(s) are set to Rest or empty. Auto-fill matching exercises or switch to a ready split.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrimaryButton("Auto-fill exercises", {
                                actions.run("Plan populated with exercises", onDone = { planRefresh++ }) {
                                    repo.autoFillEmptyPlan(plan!!.id)
                                }
                            }, Modifier.weight(1f), icon = Icons.Default.AutoFixHigh)
                            SecondaryButton("Switch plan", { nav(R.PLANS) }, Modifier.weight(1f))
                        }
                    }
                } else {
                    // Each training day; tap one to see its exercises and start it.
                    IconGrid(trainingDays.map { d ->
                        val next = open == null && d.id == nextUp?.id
                        GridItem(if (d.id == openDay) Icons.Default.ExpandLess else if (next) Icons.Default.PlayArrow else Icons.Default.FitnessCenter, d.name,
                            note = if (next) (if (todayDay != null) "Today" else "Up next") else weekdayLabel(d.weekdays).ifBlank { "${dayExCounts[d.id] ?: 0} exercises" },
                            noteAccent = next) { openDay = if (openDay == d.id) null else d.id }
                    }, columns = if (trainingDays.size in 3..5) trainingDays.size else if (trainingDays.size < 3) 3 else 4)
                    trainingDays.filter { it.id == openDay }.forEach { d ->
                        val liveDayEx by remember(d.id) { repo.planDao.observeDayExercises(d.id) }.collectAsStateWithLifecycle(emptyList())
                        val exCount = liveDayEx.size
                        val scheduledToday = isScheduledToday(d.weekdays, todayDow)
                        val isHeroDay = open == null && d.id == nextUp?.id
                        // Tapping a day shows its exercises here; editing the plan is a separate, deliberate step.
                        var expanded by remember(d.id) { mutableStateOf(true) }
                        val exNames = remember(d.id) { mutableStateMapOf<Long, String>() }
                        LaunchedEffect(expanded, liveDayEx) {
                            if (expanded) liveDayEx.forEach { if (it.exerciseId !in exNames) exNames[it.exerciseId] = repo.exerciseDao.get(it.exerciseId)?.name ?: "" }
                        }
                        FDCard(padding = 12.dp, onClick = { expanded = !expanded }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(d.name, style = MaterialTheme.typography.titleSmall)
                                        if (scheduledToday) Badge("TODAY", FD.Accent)
                                        else if (isHeroDay) Badge("UP NEXT", FD.Accent2)
                                    }
                                    val sub = listOfNotNull(
                                        weekdayLabel(d.weekdays).takeIf { it.isNotBlank() },
                                        "$exCount exercises",
                                    ).joinToString(" · ")
                                    Text(sub, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                                }
                                LimeButton("Start", { start(d.name, d.id) })
                                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (expanded) "Hide exercises" else "Show exercises", tint = FD.TextFaint)
                            }
                            if (expanded) {
                                Spacer(Modifier.height(8.dp))
                                liveDayEx.forEach { pe ->
                                    Row(Modifier.padding(vertical = 3.dp)) {
                                        Text(exNames[pe.exerciseId] ?: "", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                        Text("${pe.sets} × ${pe.repMin}–${pe.repMax}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                                    }
                                }
                                TextButton({ nav(R.plan(d.planId)) }, contentPadding = PaddingValues(0.dp)) {
                                    Icon(Icons.Default.Edit, null, tint = FD.Accent, modifier = Modifier.size(16.dp)); Text("  Edit plan", color = FD.Accent)
                                }
                            }
                        }
                    }
                    if (restOrEmptyDays.isNotEmpty()) {
                        FDCard(onClick = { showRestDays = !showRestDays }, padding = 12.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${restOrEmptyDays.size} rest / unscheduled day${if (restOrEmptyDays.size > 1) "s" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FD.TextMuted,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(if (showRestDays) "Hide" else "Show", style = MaterialTheme.typography.labelSmall, color = FD.Accent)
                            }
                            if (showRestDays) {
                                Spacer(Modifier.height(6.dp))
                                restOrEmptyDays.forEach { d ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(d.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                        Text(if (d.isRestDay) "Rest day" else "No exercises", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
                                    }
                                }
                                TextButton({ nav(R.plan(plan!!.id)) }, contentPadding = PaddingValues(0.dp)) {
                                    Text("Edit days in plan →", color = FD.Accent)
                                }
                            }
                        }
                    }
                }
                SectionTitle("Recent workouts", action = "See all", onAction = { nav(R.HISTORY) })
                if (recent.isEmpty()) Text("No completed workouts yet.", color = FD.TextFaint)
                ListCard(recent.take(3).map { s ->
                    { ListRow(Icons.Default.CheckCircle, s.name, "${Dates.relative(s.epochDay)} · ${Dates.fmtDuration(s.accumulatedActiveMs)}") { nav(R.sessionDetail(s.id)) } }
                })
        } else {
            val guard = com.fitdecoded.india.ui.screens.pro.rememberProGuard()
            if (guard.isPro) WeekSummary(plan?.daysPerWeek, recent.size, nav)
            else com.fitdecoded.india.ui.screens.pro.ProLockedCard(com.fitdecoded.india.billing.ProPlans.Feature.HISTORY, guard,
                title = "Muscle map & PRs", text = "See which muscles you trained this week, your weekly volume and lifetime personal records.")
            // Personal records are always free, so this card shows for everyone.
            RecentPrsCard(nav)
        }
    }
    }
    pendingStart?.let { (newName, newDayId) ->
        FDDialog(
            title = "Active workout in progress",
            onDismiss = { pendingStart = null },
            confirmLabel = "Discard & start new",
            onConfirm = {
                pendingStart = null
                actions.run(guardKey = "replace_session", onDone = { nav(R.SESSION) }) {
                    open?.id?.let { repo.discardSession(it) }
                    repo.startSession(newName, newDayId)
                }
            },
            dismissLabel = "Resume current",
        ) {
            Text("You already have \"${open?.name ?: "Workout"}\" open. Starting \"$newName\" will discard the unfinished workout.", color = FD.TextMuted)
            Spacer(Modifier.height(4.dp))
            PrimaryButton("Resume ${open?.name ?: "workout"}", { pendingStart = null; nav(resumeRoute) }, Modifier.fillMaxWidth())
        }
    }
}

fun weekdayLabel(csv: String): String = csv.split(",").mapNotNull { it.trim().toIntOrNull() }.sorted()
    .joinToString { java.time.DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault()) }

internal fun isScheduledToday(weekdaysCsv: String, dayOfWeekValue: Int): Boolean =
    weekdaysCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.any { it == dayOfWeekValue }

@Composable
fun ExerciseLibraryScreen(pickMode: Boolean, nav: (String) -> Unit, onPick: (Long) -> Unit, back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val ctx = LocalContext.current
    val all by remember(repo) { repo.exerciseDao.observeAll() }.collectAsStateWithLifecycle(emptyList())
    val lastDoneRows by remember(repo) { repo.sessionDao.observeExerciseLastDone() }.collectAsStateWithLifecycle(emptyList())
    val lastDone = remember(lastDoneRows) { lastDoneRows.associate { it.exerciseId to it.lastDay } }
    // Filters live outside this screen so they stay selected after picking an exercise and coming back.
    val f = ExerciseLibraryFilters
    var query by f.query
    var muscle by f.muscle
    var equipment by f.equipment
    var difficulty by f.difficulty
    var curatedOnly by f.curatedOnly
    var doneWithin by f.doneWithin
    val today = Dates.today()
    val curatedNames = remember { com.fitdecoded.india.data.seed.Seeder.curatedNames }
    val equipmentOptions = remember { listOf("Barbell", "Dumbbell", "Cable", "Machine", "Bodyweight", "Kettlebell") }
    val difficultyOptions = remember { listOf("beginner", "intermediate", "advanced") }
    // Hundreds of exercises are filtered and sorted here, so only when the list, search or a filter changes.
    val list = remember(all, lastDone, today, query, muscle, equipment, difficulty, curatedOnly, doneWithin) { all.filter {
        (muscle == null || it.primaryMuscle == muscle) &&
            (equipment == null || it.equipment.contains(equipment!!, ignoreCase = true)) &&
            (difficulty == null || it.difficulty.equals(difficulty!!, ignoreCase = true)) &&
            (!curatedOnly || it.isCustom || it.name.lowercase() in curatedNames) &&
            (doneWithin == null || (lastDone[it.id]?.let { d -> today - d < doneWithin!! } ?: false)) &&
            (query.isBlank() || it.name.contains(query, true) || it.equipment.contains(query, true))
    }.sortedWith(
        compareByDescending<Exercise> { if (doneWithin != null) lastDone[it.id] ?: Long.MIN_VALUE else 0L }
            .thenByDescending { it.isCustom }
            .thenByDescending { it.name.lowercase() in curatedNames }
            .thenBy { it.name },
    ) }
    var showFilters by f.showFilters
    val activeFilterCount = listOfNotNull(muscle, equipment, difficulty, curatedOnly.takeIf { it }, doneWithin).size
    Scaffold(topBar = { FDTopBar(if (pickMode) "Add exercise" else "Exercise library", back) { IconButton({ nav(R.exerciseEdit()) }) { Icon(Icons.Default.AddBox, "Create custom exercise") } } }, containerColor = FD.Clear) { pad ->
        Column(Modifier.padding(pad).padding(start = 16.dp, end = 16.dp, top = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FDSearchField(query, { query = it }, "Search exercise or equipment", Modifier.weight(1f))
                FDChip(if (activeFilterCount > 0) "Filter ($activeFilterCount)" else "Filter", showFilters || activeFilterCount > 0) {
                    showFilters = !showFilters
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScrollSafe(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FDChip("Done today", doneWithin == 1L) { doneWithin = if (doneWithin == 1L) null else 1L }
                FDChip("Last 7 days", doneWithin == 7L) { doneWithin = if (doneWithin == 7L) null else 7L }
                FDChip("All muscles", muscle == null) { muscle = null }
                MUSCLE_GROUPS.forEach { m -> FDChip(m, muscle == m) { muscle = m } }
            }
            if (showFilters) {
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScrollSafe(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FDChip("Curated", curatedOnly) { curatedOnly = !curatedOnly }
                    equipmentOptions.forEach { eq -> FDChip(eq, equipment == eq) { equipment = if (equipment == eq) null else eq } }
                    difficultyOptions.forEach { df -> FDChip(df.replaceFirstChar(Char::uppercase), difficulty == df) { difficulty = if (difficulty == df) null else df } }
                }
            }
            Text("${list.size} exercises" + if (activeFilterCount > 0 || query.isNotBlank()) " match" else " in your library", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(6.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 32.dp)) {
                item {
                    FDHeroBanner(
                        imageRes = AppR.drawable.hero_train_workout,
                        title = if (pickMode) "Pick exercises" else "Exercise library",
                        subtitle = "Filter by muscle, equipment and level",
                        badge = "Exercises",
                        height = 104.dp,
                    )
                }
                if (list.isEmpty()) item {
                    val hasFilters = activeFilterCount > 0 || query.isNotBlank()
                    EmptyState(
                        Icons.Default.SearchOff,
                        "No exercises found",
                        if (hasFilters) "Clear filters or create a custom exercise." else "Create a custom exercise.",
                        action = if (hasFilters) "Reset filters" else "Create custom exercise",
                    ) {
                        if (hasFilters) f.reset()
                        else nav(R.exerciseEdit())
                    }
                }
                items(list, key = { it.id }) { e ->
                    FDCard(padding = 12.dp, onClick = { if (pickMode) onPick(e.id) else nav(R.exercise(e.id)) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MuscleIcon(e.primaryMuscle)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(e.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f, fill = false))
                                    lastDone[e.id]?.let { d ->
                                        val ago = today - d
                                        if (ago == 0L) Badge("TODAY", FD.Accent) else if (ago in 1L..6L) Badge("${ago}d ago", FD.Accent2)
                                    }
                                }
                                Text("${e.primaryMuscle} · ${e.equipment} · ${e.difficulty}" + if (e.isCustom) " · custom" else "", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                            }
                            if (pickMode) Icon(Icons.Default.AddCircle, "Add ${e.name}", tint = FD.Accent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Modifier.horizontalScrollSafe(): Modifier = this.then(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()))

/** Library filters kept for the whole app session, so a chosen muscle (e.g. Triceps) stays selected between adds. */
object ExerciseLibraryFilters {
    val query = mutableStateOf("")
    val muscle = mutableStateOf<String?>(null)
    val equipment = mutableStateOf<String?>(null)
    val difficulty = mutableStateOf<String?>(null)
    val curatedOnly = mutableStateOf(false)
    /** Show only exercises done within this many days (1 = today), or null for all. */
    val doneWithin = mutableStateOf<Long?>(null)
    val showFilters = mutableStateOf(false)

    fun reset() {
        query.value = ""; muscle.value = null; equipment.value = null; difficulty.value = null
        curatedOnly.value = false; doneWithin.value = null
    }
}

/** Visual guidance: a muscle-group badge, the same for every exercise in the list. */
@Composable
fun MuscleIcon(muscle: String) {
    val icon = when (muscle) {
        "Cardio" -> Icons.AutoMirrored.Filled.DirectionsRun; "Abs" -> Icons.Default.GridView; "Full body" -> Icons.Default.Accessibility
        "Quadriceps", "Hamstrings", "Glutes", "Calves" -> Icons.Default.Hiking; else -> Icons.Default.FitnessCenter
    }
    Surface(shape = androidx.compose.foundation.shape.CircleShape, color = FD.BgSecondary, modifier = Modifier.size(40.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(22.dp)) }
    }
}

@Composable
fun ExerciseDetailScreen(id: Long, nav: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val wUnit = Units.weightUnit(unitSys)
    val ex by remember(repo, id) { repo.exerciseDao.observe(id) }.collectAsStateWithLifecycle(null)
    var history by remember { mutableStateOf<List<SetRow>>(emptyList()) }
    var prs by remember { mutableStateOf<List<PersonalRecord>>(emptyList()) }
    var missing by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) { missing = repo.exerciseDao.get(id) == null; history = repo.sessionDao.exerciseHistory(id); prs = repo.sessionDao.records(id) }
    val e = ex ?: run { if (missing) MissingItemScreen("Exercise", back); return }
    ScreenScaffold(e.name, back, actions = { IconButton({ nav(R.exerciseEdit(e.id)) }) { Icon(Icons.Default.Edit, "Edit exercise") } }) {
        FDHeroCoverCard(
            imageRes = AppR.drawable.hero_train_workout,
            title = e.name,
            subtitle = "${e.primaryMuscle} · ${e.equipment} · ${e.difficulty.replaceFirstChar { it.uppercase() }}",
            badge = e.primaryMuscle,
            coverHeight = 104.dp,
        ) {
            if (e.secondaryMuscles.isNotBlank()) Text("Also works: ${e.secondaryMuscles}", style = MaterialTheme.typography.bodySmall, color = FD.Accent)
            Spacer(Modifier.height(6.dp))
            Text(e.description, color = FD.TextMuted)
            Spacer(Modifier.height(10.dp))
            val (tLabel, tValue, tUnit) = targetText(e)
            KpiRow(3) { StatTile("Sets", "${e.defaultSets}", Modifier); StatTile(tLabel, tValue, Modifier, tUnit); StatTile("Rest", "${e.restSeconds}", Modifier, "s") }
        }
        val muscleScores = remember(e.primaryMuscle, e.secondaryMuscles) {
            com.fitdecoded.india.domain.ExerciseMuscles.scores(e.primaryMuscle, e.secondaryMuscles)
        }
        if (muscleScores.isNotEmpty()) {
            SectionTitle("Muscles worked")
            FDCard(padding = 12.dp) {
                MuscleHeatmap(muscleScores = muscleScores, showLegend = false)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Badge("Main: ${e.primaryMuscle}", FD.Accent)
                    if (e.secondaryMuscles.isNotBlank()) Text("Also: ${e.secondaryMuscles}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
            }
        }
        ExerciseDemo(e)
        SectionTitle("How to")
        FDCard { e.instructions.split("\n").filter { it.isNotBlank() }.forEachIndexed { i, s -> Row(Modifier.padding(vertical = 3.dp)) { Text("${i + 1}.", color = FD.Accent, modifier = Modifier.width(24.dp)); Text(s) } } }
        val ctx = LocalContext.current
        SecondaryButton("Watch tutorial on YouTube", { openUrl(ctx, youtubeTutorialUrl(e.name)) }, Modifier.fillMaxWidth(), icon = Icons.Default.PlayCircle)
        SectionTitle("Safety")
        Disclaimer(e.safetyTips.ifBlank { "Use controlled technique and a weight you can handle with good form." } + " Stop if you feel sharp pain. This isn't medical advice.")
        SectionTitle("Personal records")
        if (prs.isEmpty()) Text("No records yet. Complete a set to start tracking.", color = FD.TextFaint)
        else FDCard { prs.forEach { KeyValue(prLabel(it.recordType), prValue(it, unitSys) + " · " + Dates.fmtDay(Dates.dayOf(it.achievedAt))) } }
        if (history.isNotEmpty()) {
            val (trendTitle, chartUnit, pts) = when (e.trackingType) {
                "bodyweight_reps" -> Triple(
                    "Progress (best reps per session)",
                    "reps",
                    history.groupBy { it.sessionId }.mapNotNull { (_, s) ->
                        s.mapNotNull { it.reps?.toDouble() }.maxOrNull()?.let { v ->
                            ChartPoint(s.first().epochDay.toDouble(), v, Dates.fmtShort(s.first().epochDay))
                        }
                    },
                )
                "duration" -> Triple(
                    "Progress (best duration per session)",
                    "s",
                    history.groupBy { it.sessionId }.mapNotNull { (_, s) ->
                        s.mapNotNull { it.durationSec?.toDouble() }.maxOrNull()?.let { v ->
                            ChartPoint(s.first().epochDay.toDouble(), v, Dates.fmtShort(s.first().epochDay))
                        }
                    },
                )
                "distance_duration" -> Triple(
                    "Progress (best distance per session)",
                    Units.distanceUnit(unitSys),
                    history.groupBy { it.sessionId }.mapNotNull { (_, s) ->
                        s.mapNotNull { it.distanceM?.let { m -> Units.kmToDisplay(m / 1000.0, unitSys) } }.maxOrNull()?.let { v ->
                            ChartPoint(s.first().epochDay.toDouble(), v, Dates.fmtShort(s.first().epochDay))
                        }
                    },
                )
                else -> Triple(
                    "Progress (best est. 1RM per session)",
                    wUnit,
                    history.groupBy { it.sessionId }.mapNotNull { (_, s) ->
                        s.mapNotNull { r -> TrainingMath.estimated1rm(r.weightKg ?: 0.0, r.reps ?: 0) }.maxOrNull()?.let { v ->
                            ChartPoint(s.first().epochDay.toDouble(), Units.kgToDisplay(v, unitSys), Dates.fmtShort(s.first().epochDay))
                        }
                    },
                )
            }
            SectionTitle(trendTitle)
            FDCard {
                if (pts.size >= 2) LineChart(pts, unit = chartUnit, description = trendTitle) else Text("Log this exercise in at least two sessions to see a trend.", color = FD.TextFaint)
            }
            SectionTitle("History")
            history.groupBy { it.sessionId }.entries.reversed().take(10).forEach { (_, s) ->
                FDCard(padding = 12.dp) {
                    Text(Dates.fmtDay(s.first().epochDay), style = MaterialTheme.typography.titleSmall)
                    Text(s.joinToString("  ") { r -> setText(r, unitSys) }, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
            }
        }
    }
}

/** "Reps 8–12", "Time 20–40 s" or "Time 20–60 min" for the detail page. */
fun targetText(e: com.fitdecoded.india.data.db.Exercise): Triple<String, String, String> = when {
    e.trackingType == "distance_duration" -> Triple("Time", "${e.repRangeMin}–${e.repRangeMax}", "min")
    e.trackingType == "duration" && e.repRangeMax >= 120 -> Triple("Time", "${e.repRangeMin / 60}–${e.repRangeMax / 60}", "min")
    e.trackingType == "duration" -> Triple("Time", "${e.repRangeMin}–${e.repRangeMax}", "s")
    else -> Triple("Reps", "${e.repRangeMin}–${e.repRangeMax}", "")
}

/**
 * Shows real-person photos of the start and the finish when there are any, else an animated step guide.
 * The photos change by themselves until the user pauses or picks one. With animations turned off on the
 * phone they stay still. Photos seen once stay on the phone, so they also show without internet.
 */
@Composable
fun ExerciseDemo(exercise: Exercise) {
    val name = exercise.name
    val ctx = LocalContext.current
    var photos by remember(name) { mutableStateOf<com.fitdecoded.india.data.seed.OpenExercises.Photos?>(null) }
    val images = photos?.urls.orEmpty()
    var failed by remember(name) { mutableStateOf(false) }
    LaunchedEffect(name) {
        photos = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.fitdecoded.india.data.seed.OpenExercises.photos(ctx, name)
        }
    }
    if (images.isNotEmpty() && !failed) {
        var frame by remember(images) { mutableIntStateOf(0) }
        var loadedFrames by remember(images) { mutableStateOf(emptySet<Int>()) }
        var playing by remember(images) { mutableStateOf(animationsOn(ctx)) }
        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
        LaunchedEffect(images, playing, lifecycle) {
            // Stops while the app is in the background.
            if (playing && images.size > 1) lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                while (true) { kotlinx.coroutines.delay(1100); frame = (frame + 1) % images.size }
            }
        }
        FDCard(padding = 0.dp) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1.5f).clip(MaterialTheme.shapes.medium).background(FD.Panel),
                contentAlignment = Alignment.Center,
            ) {
                if (frame !in loadedFrames) Text("Loading demo...", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                androidx.compose.animation.Crossfade(frame, label = "demo") { f ->
                    coil.compose.AsyncImage(images[f], "$name, " + if (images.size == 1) "position" else if (f == 0) "start position" else "finish position", photoLoader(ctx), Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        onSuccess = { loadedFrames = loadedFrames + f },
                        onError = { failed = true })
                }
                if (frame in loadedFrames && images.size > 1) {
                    Surface(color = FD.Accent, shape = MaterialTheme.shapes.small, modifier = Modifier.align(Alignment.TopStart).padding(8.dp)) {
                        Text(if (frame == 0) "START" else "FINISH", style = MaterialTheme.typography.labelSmall, color = FD.OnAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }
            }
        }
        if (images.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FDChip("Start", !playing && frame == 0) { playing = false; frame = 0 }
            FDChip("Finish", !playing && frame == 1) { playing = false; frame = 1 }
            Spacer(Modifier.weight(1f))
            IconButton({ playing = !playing }) { Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "Pause photos" else "Play photos", tint = FD.Accent) }
        }
        photos?.note?.takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) }
        Text("Demo photos: free-exercise-db", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
    } else if (photos != null) {
        ExerciseStepGuide(exercise)
    }
}

/** False when the user turned animations off in the phone's settings. */
private fun animationsOn(ctx: android.content.Context): Boolean =
    android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

@Volatile private var photoLoader: coil.ImageLoader? = null

/** GitHub marks its photos as outdated after 5 minutes, so the usual loader would drop them without internet. This one keeps them. */
private fun photoLoader(ctx: android.content.Context): coil.ImageLoader = photoLoader ?: coil.ImageLoader.Builder(ctx.applicationContext)
    .respectCacheHeaders(false).build().also { photoLoader = it }

@Composable
private fun ExerciseStepGuide(exercise: Exercise) {
    val steps = remember(exercise.name, exercise.instructions) { exercise.instructions.lines().filter { it.isNotBlank() } }
    var activeStep by remember(exercise.name, exercise.instructions) { mutableIntStateOf(0) }
    LaunchedEffect(exercise.name, steps.size) {
        if (steps.size > 1) while (true) {
            kotlinx.coroutines.delay(3200)
            activeStep = (activeStep + 1) % steps.size
        }
    }
    FDCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MuscleIcon(exercise.primaryMuscle)
            Column(Modifier.weight(1f)) {
                Text("STEP-BY-STEP GUIDE", style = MaterialTheme.typography.labelSmall, color = FD.Accent)
                Text(exercise.name, style = MaterialTheme.typography.titleSmall)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (steps.isEmpty()) {
            Text("No written steps are saved for this exercise yet. Use the video tutorial below or add instructions with Edit.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        } else {
            androidx.compose.animation.Crossfade(activeStep, label = "exercise_step") { index ->
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Badge("${index + 1}/${steps.size}", FD.Accent)
                    Text(steps[index], style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                steps.indices.forEach { i ->
                    Surface(
                        modifier = Modifier.weight(1f).height(4.dp),
                        color = if (i == activeStep) FD.Accent else FD.TextFaint.copy(alpha = 0.35f),
                        shape = MaterialTheme.shapes.small,
                    ) {}
                }
            }
        }
        Text("Visual guide", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.padding(top = 8.dp))
    }
}

fun setText(r: SetRow, unitSys: String? = null): String = when {
    com.fitdecoded.india.domain.Hyrox.isHyroxExercise(r.exerciseName) -> com.fitdecoded.india.domain.Hyrox.clock(r.durationSec ?: 0)
    else -> setTextByTracking(r, unitSys)
}

private fun setTextByTracking(r: SetRow, unitSys: String?): String = when (r.trackingType) {
    "duration" -> "${r.durationSec ?: 0}s"
    "distance_duration" -> "${Units.kmToDisplay((r.distanceM ?: 0.0) / 1000, unitSys).trimmed()} ${Units.distanceUnit(unitSys)}/${(r.durationSec ?: 0) / 60} min"
    else -> listOfNotNull(r.weightKg?.takeIf { it > 0 }?.let { "${Units.kgToDisplay(it, unitSys).trimmed()} ${Units.weightUnit(unitSys)}" }, r.reps?.let { "× $it" }).joinToString(" ")
}

fun prLabel(t: String) = when (t) {
    "max_weight" -> "Heaviest weight"; "max_reps" -> "Most reps (one set)"; "est_1rm" -> "Estimated 1RM"
    "max_volume" -> "Best session volume"; "longest_duration" -> "Longest set"; "longest_distance" -> "Longest distance"
    com.fitdecoded.india.domain.Hyrox.FASTEST -> "Fastest time"; else -> t
}

fun prValue(r: PersonalRecord, unitSys: String? = null): String {
    val wUnit = Units.weightUnit(unitSys)
    return when (r.recordType) {
        "max_weight" -> "${Units.kgToDisplay(r.value, unitSys).trimmed()} $wUnit" + (r.reps?.let { " × $it" } ?: "")
        "max_reps" -> "${r.value.toInt()} reps" + (r.weightKg?.takeIf { it > 0 }?.let { " @ ${Units.kgToDisplay(it, unitSys).trimmed()} $wUnit" } ?: "")
        "est_1rm" -> "%.1f $wUnit".format(Units.kgToDisplay(r.value, unitSys))
        "max_volume" -> "%.0f $wUnit".format(Units.kgToDisplay(r.value, unitSys))
        "longest_duration" -> "${r.value.toInt()} s"
        com.fitdecoded.india.domain.Hyrox.FASTEST -> com.fitdecoded.india.domain.Hyrox.clock(r.value.toInt())
        "longest_distance" -> "%.2f %s".format(Units.kmToDisplay(r.value / 1000, unitSys), Units.distanceUnit(unitSys))
        else -> r.value.trimmed()
    }
}

/** This week at a glance: workouts vs plan, volume, and hard sets per muscle against the 10–20 set growth range. */
@Composable
private fun WeekSummary(planDays: Int?, completedCount: Int, nav: (String) -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val today = Dates.today()
    val weekStart = today - Math.floorMod(today + 3, 7)
    var r by remember { mutableStateOf<com.fitdecoded.india.domain.Analytics.Report?>(null) }
    LaunchedEffect(completedCount) { r = com.fitdecoded.india.domain.Analytics(repo).report(weekStart, today) }
    val w = r?.workouts ?: return
    var selectedMuscle by remember { mutableStateOf<String?>(null) }
    FDCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("THIS WEEK", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted, modifier = Modifier.weight(1f))
            TextButton({ nav(R.HISTORY) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Text("History →", color = FD.Accent2)
            }
        }
        Spacer(Modifier.height(4.dp))
        KpiRow(3) {
            StatTile("Workouts", "${w.sessions}${planDays?.let { "/$it" } ?: ""}", Modifier, accent = if (planDays != null && w.sessions >= planDays) FD.Accent else FD.Text)
            StatTile("Hard sets", "${w.totalSets}", Modifier)
            StatTile("Volume", "%.0f".format(Units.kgToDisplay(w.totalVolume, unitSys)), Modifier, Units.weightUnit(unitSys))
        }
        Spacer(Modifier.height(10.dp))
        WeekTip(muscleTip(w.muscleSets))
        if (w.muscleSets.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("No sets logged yet this week.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        } else {
            Spacer(Modifier.height(10.dp))
            Text("Tap a muscle to see its sets", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            Spacer(Modifier.height(6.dp))
            MuscleHeatmap(w.muscleSets, selectedMuscle = selectedMuscle, onSelectMuscle = { m -> selectedMuscle = if (selectedMuscle == m) null else m })
            selectedMuscle?.let { m ->
                val count = w.muscleSets.entries.firstOrNull { it.key.equals(m, ignoreCase = true) }?.value ?: 0
                val verdict = com.fitdecoded.india.domain.TrainingMath.weeklySetsVerdict(count)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("$m · $count sets ($verdict)", style = MaterialTheme.typography.labelMedium, color = FD.Accent, modifier = Modifier.weight(1f))
                    TextButton({ nav(R.exercises()) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text("Browse exercises", color = FD.Accent2) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Sets per muscle (aim for 10–20 a week for growth)", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            w.muscleSets.entries.take(10).forEach { (m, n) ->
                val verdict = com.fitdecoded.india.domain.TrainingMath.weeklySetsVerdict(n)
                Meter("$m · $verdict", n.toDouble(), 20.0, "sets", if (n in 10..20) FD.Accent else if (n > 20) FD.Warning else FD.Accent2, Modifier.padding(top = 6.dp))
            }
        }
    }
}


/** YouTube search for a form tutorial. A search (not a fixed video) never goes stale and works for custom exercises. */
fun youtubeTutorialUrl(exerciseName: String): String =
    "https://www.youtube.com/results?search_query=" + java.net.URLEncoder.encode("$exerciseName exercise proper form tutorial", "UTF-8")


/** One plain-language nudge for the week, based on which big muscle groups have no sets yet. */
internal fun muscleTip(muscleSets: Map<String, Int>): String {
    val trained = muscleSets.filterValues { it > 0 }.keys.map { it.lowercase() }.toSet()
    fun missing(vararg m: String) = m.none { it.lowercase() in trained }
    return when {
        trained.isEmpty() -> "Nothing trained yet this week. Start with a full-body workout."
        missing("Quadriceps", "Hamstrings", "Glutes") -> "Legs not trained this week. Try a leg day."
        missing("Back") -> "Back not trained this week. Try a pull day."
        missing("Chest", "Shoulders", "Triceps") -> "Chest and shoulders not trained this week. Try a push day."
        missing("Abs") -> "Core not trained this week. Add a few sets of planks or crunches."
        else -> "Every major muscle group trained this week. Nice work."
    }
}

@Composable
private fun WeekTip(text: String) {
    Row(
        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .background(FD.Accent.copy(alpha = if (FD.isDark) 0.14f else 0.12f)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Lightbulb, null, tint = FD.Accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = FD.Text)
    }
}

/** Latest personal records, one per exercise, newest first. Records from the last 7 days get a "New" badge. */
@Composable
private fun RecentPrsCard(nav: (String) -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val records by remember(repo) { repo.sessionDao.observeRecords() }.collectAsStateWithLifecycle(emptyList())
    val names = remember { mutableStateMapOf<Long, String>() }
    // Newest record per exercise, preferring the headline types (heaviest weight, then estimated 1RM).
    val latest = remember(records) {
        val rank = listOf("max_weight", "est_1rm", com.fitdecoded.india.domain.Hyrox.FASTEST, "max_reps", "longest_distance", "longest_duration", "max_volume")
        records.groupBy { it.exerciseId }.values
            .map { list ->
                val newestAt = list.maxOf { it.achievedAt }
                val pick = list.minByOrNull { r -> rank.indexOf(r.recordType).let { if (it < 0) rank.size else it } } ?: list.first()
                pick to newestAt
            }
            .sortedByDescending { it.second }
            .take(3)
    }
    LaunchedEffect(latest) { latest.forEach { (r, _) -> if (r.exerciseId !in names) names[r.exerciseId] = repo.exerciseDao.get(r.exerciseId)?.name ?: "" } }
    val today = Dates.today()
    FDCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.EmojiEvents, null, tint = FD.Accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("RECENT PRs", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted, modifier = Modifier.weight(1f))
            TextButton({ nav(R.RECORDS) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Text("All records →", color = FD.Accent2)
            }
        }
        if (latest.isEmpty()) {
            Text("No records yet. Finish a workout and your best lifts show up here.", style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted, modifier = Modifier.padding(top = 4.dp))
        }
        latest.forEach { (r, newestAt) ->
            val day = Dates.dayOf(newestAt)
            val isNew = today - day < 7
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .background(FD.CardRaised).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(names[r.exerciseId].orEmpty().ifBlank { "Exercise" }, style = MaterialTheme.typography.titleSmall, color = FD.Text, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text("${prLabel(r.recordType)} · ${Dates.relative(day)}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(prValue(r, unitSys), style = MaterialTheme.typography.titleMedium, color = FD.Accent)
                    if (isNew) Badge("New best")
                }
            }
        }
    }
}
