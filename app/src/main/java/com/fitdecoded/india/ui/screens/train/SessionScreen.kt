package com.fitdecoded.india.ui.screens.train

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.fitdecoded.india.ui.i18n.Text
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.Exercise
import com.fitdecoded.india.data.db.SetRow
import com.fitdecoded.india.data.db.WorkoutExercise
import com.fitdecoded.india.data.db.WorkoutSession
import com.fitdecoded.india.data.db.WorkoutSet
import com.fitdecoded.india.domain.TrainingMath
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.notify.Alerts
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.trimmed
import kotlinx.coroutines.delay

@Composable
fun SessionScreen(nav: (String) -> Unit, pickedExercise: Long?, consumePick: () -> Unit, back: () -> Unit, onFinished: (Long, Int) -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val repo = c.repo
    val actions = rememberActions()
    val session by remember(repo) { repo.sessionDao.observeOpen() }.collectAsStateWithLifecycle(null)
    val s = session
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(400); loaded = true }
    if (s == null) {
        ScreenScaffold("Workout", back) {
            if (loaded) EmptyState(Icons.Default.FitnessCenter, "No workout in progress", "Start a workout from Train.", action = "Go to Train") { back() }
        }
        return
    }
    // A HYROX race opened from a "Resume workout" shortcut shows the race timer instead of the set logger.
    if (com.fitdecoded.india.domain.Hyrox.isHyroxSession(s.name)) { HyroxScreen(nav, back, onFinished); return }
    val exercises by remember(s.id) { repo.sessionDao.observeExercises(s.id) }.collectAsStateWithLifecycle(emptyList())
    // The active plan's training days (with exercise counts), offered while this workout is still empty.
    val planDays by produceState(emptyList<Pair<com.fitdecoded.india.data.db.PlanDay, Int>>(), s.id, exercises.isEmpty()) {
        value = if (exercises.isNotEmpty()) emptyList() else repo.planDao.active()?.let { pl ->
            repo.planDao.days(pl.id).filter { !it.isRestDay }.map { it to repo.planDao.dayExercises(it.id).size }.filter { it.second > 0 }
        }.orEmpty()
    }
    val planDayEx by remember(s.planDayId) {
        s.planDayId?.let { repo.planDao.observeDayExercises(it) } ?: kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsStateWithLifecycle(emptyList())
    val planTargets = remember(planDayEx) { planDayEx.associateBy { it.exerciseId } }
    val sets by remember(s.id) { repo.sessionDao.observeSets(s.id) }.collectAsStateWithLifecycle(emptyList())
    val records by remember(repo) { repo.sessionDao.observeRecords() }.collectAsStateWithLifecycle(emptyList())
    val prByEx = remember(records) { records.groupBy { it.exerciseId } }
    val library = remember { mutableStateMapOf<Long, Exercise>() }
    val previous = remember { mutableStateMapOf<Long, List<SetRow>>() }
    var swappingWeId by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) { Alerts.restoreIfActive(ctx) }
    LaunchedEffect(exercises.map { it.exerciseId }) {
        // Shown together once all are read, so the cards don't pop in one by one and push each other down.
        val ids = exercises.map { it.exerciseId }.distinct()
        val last = ids.filter { it !in previous }.associateWith { repo.lastSessionSets(it) }
        val found = ids.filter { it !in library }.mapNotNull { repo.exerciseDao.get(it) }.associateBy { it.id }
        previous.putAll(last)
        library.putAll(found)
    }
    LaunchedEffect(pickedExercise, s.id) {
        val picked = pickedExercise ?: return@LaunchedEffect
        val swapId = swappingWeId
        swappingWeId = null
        actions.run {
            val swapTarget = swapId?.let { sid -> repo.sessionDao.exercises(s.id).firstOrNull { it.id == sid } }
            if (swapTarget != null) {
                repo.swapSessionExercise(swapTarget, picked)
                actions.toast("Exercise swapped")
            } else {
                repo.addExerciseToSession(s.id, picked)
                actions.toast("Exercise added")
            }
        }
        consumePick()
    }

    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    var askedNotifyPerm by rememberSaveable { mutableStateOf(false) }
    val notifyPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }
    // Only exercises whose details are read: an empty card has no height, so the list would build every exercise at once.
    val shown = exercises.filter { it.exerciseId in library }
    val setsByExercise = rememberGroups(sets) { it.workoutExerciseId }
    // Held here (not in the list) so "Finish" always has the latest words, saved or not.
    val notes = remember(s.id) { mutableStateOf(s.notes) }
    var finishing by remember { mutableStateOf(false) }
    var discarding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }

    Scaffold(containerColor = FD.Clear, topBar = {
        FDTopBar(s.name, back) {
            IconButton({ renaming = true }) { Icon(Icons.Default.Edit, "Rename workout") }
            if (s.status == "in_progress") IconButton({ actions.run { repo.pauseSession(s) } }) { Icon(Icons.Default.Pause, "Pause") }
            else IconButton({ actions.run { repo.resumeSession(s) } }) { Icon(Icons.Default.PlayArrow, "Resume") }
        }
    }, bottomBar = {
        Column(Modifier.background(FD.BgSecondary).navigationBarsPadding()) {
            RestTimer()
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Discard", { discarding = true }, Modifier.weight(1f), color = FD.Error)
                PrimaryButton("Finish", { finishing = true }, Modifier.weight(2f), icon = Icons.Default.Flag)
            }
        }
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                val done = sets.filter { it.completed }
                FDCard {
                    KpiRow(3) {
                        ActiveTimeTile(s)
                        StatTile("Sets done", "${done.size}/${sets.size}", Modifier)
                        StatTile("Volume", "%.0f".format(Units.kgToDisplay(done.filter { !it.isWarmup && it.setType != "warmup" }.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }, unitSys)), Modifier, Units.weightUnit(unitSys))
                    }
                }
            }
            if (exercises.isEmpty()) item {
                EmptyState(Icons.Default.Add, "No exercises yet", if (planDays.isEmpty()) "Add exercises to start logging sets." else "Load a day from your plan, or add exercises.")
                // A workout started as "Your exercises" can still use the plan: one tap loads that day's exercises.
                planDays.forEach { (d, n) ->
                    SecondaryButton("Load ${d.name} from your plan · $n exercises", { actions.run("Loaded ${d.name}") { repo.loadPlanDay(s.id, d.id) } },
                        Modifier.fillMaxWidth().padding(top = 8.dp), icon = Icons.Default.PlayArrow)
                }
            }
            items(shown.size, key = { shown[it].id }) { idx ->
                val we = shown[idx]
                val nextWe = shown.getOrNull(idx + 1)
                val supersetWithNext = nextWe != null && we.supersetGroup != null && we.supersetGroup == nextWe.supersetGroup
                val ex = library[we.exerciseId]
                if (ex != null) ExerciseBlock(
                    we = we,
                    ex = ex,
                    planTarget = planTargets[ex.id],
                    sets = setsByExercise[we.id].orEmpty(),
                    previous = previous[we.exerciseId].orEmpty(),
                    exRecords = prByEx[we.exerciseId].orEmpty(),
                    isFirst = idx == 0,
                    isLast = idx == shown.lastIndex,
                    supersetWithNext = supersetWithNext,
                    unitSys = unitSys,
                    nav = nav,
                    onSwap = { swappingWeId = we.id; nav(R.exercises(pick = true)) },
                    onToggleSuperset = { actions.run { repo.toggleSupersetWithNext(we.sessionId, we.id) } },
                    onSetCompleted = { rest, isWarmup ->
                        if (rest > 0 && !isWarmup && !supersetWithNext) {
                            if (Build.VERSION.SDK_INT >= 33 && !askedNotifyPerm && !com.fitdecoded.india.notify.Reminders.canNotify(ctx)) {
                                askedNotifyPerm = true
                                notifyPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            Alerts.startRest(ctx, rest)
                        }
                    },
                )
            }
            item { SecondaryButton("Add exercise", { swappingWeId = null; nav(R.exercises(pick = true)) }, Modifier.fillMaxWidth(), icon = Icons.Default.Add) }
            item {
                AutoSave(notes.value, s.id) { repo.sessionDao.setSessionNotes(s.id, it) }
                OutlinedTextField(notes.value, { notes.value = it }, Modifier.fillMaxWidth(), label = { Text("Workout notes") }, colors = fieldColors(), minLines = 2)
            }
        }
    }

    val untickedFilledCount = sets.count { !it.completed && ((it.weightKg ?: 0.0) > 0 || (it.reps ?: 0) > 0 || (it.durationSec ?: 0) > 0 || (it.distanceM ?: 0.0) > 0) }
    val suggestedName = remember(exercises, library.size) {
        com.fitdecoded.india.domain.WorkoutNaming.suggest(exercises.mapNotNull { library[it.exerciseId]?.primaryMuscle })
    }
    if (finishing) FinishDialog(s, notes.value, suggestedName, untickedFilledCount, onDismiss = { finishing = false }, onTickAll = {
        actions.run {
            sets.filter { !it.completed && ((it.weightKg ?: 0.0) > 0 || (it.reps ?: 0) > 0 || (it.durationSec ?: 0) > 0 || (it.distanceM ?: 0.0) > 0) }.forEach { row ->
                repo.updateSet(row.copy(completed = true, completedAt = row.completedAt ?: System.currentTimeMillis()))
            }
        }
    }) { name, notes, effort ->
        actions.run(guardKey = "finish_session", onDone = { finishing = false }) {
            Alerts.cancelRest(ctx)
            val prs = repo.finishSession(s.id, notes, effort, name)
            actions.toast(if (prs > 0) "Workout saved · $prs new personal record${if (prs > 1) "s" else ""}! 🏆" else "Workout saved")
            onFinished(s.id, prs)
        }
    }
    if (discarding) ConfirmDialog("Discard workout?", "All sets logged in this session will be deleted.", "Discard", { actions.run("Workout discarded", onDone = back) { Alerts.cancelRest(ctx); repo.discardSession(s.id) } }, { discarding = false }, destructive = true)
    if (renaming) {
        var name by remember { mutableStateOf(s.name) }
        AlertDialog({ renaming = false }, containerColor = FD.Panel, title = { Text("Workout name") }, text = { TextInput(name, { name = it }, "Name") },
            confirmButton = { TextButton({ actions.run(onDone = { renaming = false }) { repo.sessionDao.update(s.copy(name = name.ifBlank { s.name })) } }) { Text("Save", color = FD.Accent) } })
    }
}

/** The current time, once a second. Read it in the smallest composable that shows it: every reader redraws each second. */
@Composable
private fun rememberNow(): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) { value = System.currentTimeMillis(); delay(1000) }
}

/** Ticks on its own, so the running clock doesn't redraw every exercise and set on the page. */
@Composable
private fun ActiveTimeTile(s: WorkoutSession) {
    val repo = LocalContext.current.container.repo
    val now by rememberNow()
    val ms = repo.activeMs(s, now)
    val paused = s.status == "paused"
    StatTile(if (paused) "Paused" else "Active time", if (ms < 60_000) "${ms / 1000}s" else Dates.fmtDuration(ms), Modifier, accent = if (paused) FD.Warning else FD.Accent)
}

/** The rest countdown above the Finish button; buzzes and clears itself when the rest is over. */
@Composable
private fun RestTimer() {
    val rest by Alerts.restState.collectAsStateWithLifecycle()
    if (rest.endsAtMs <= 0) return
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val left by produceState(secondsLeft(rest.endsAtMs), rest.endsAtMs) {
        while (true) { value = secondsLeft(rest.endsAtMs); if (value <= 0) break; delay(1000) }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        Alerts.clearRestBanner(ctx)
    }
    if (left > 0) RestBar(
        left = left,
        total = rest.totalSec,
        onTrim = { Alerts.extendRest(ctx, -15) },
        onAdd = { Alerts.extendRest(ctx, 15) },
        onSkip = { Alerts.cancelRest(ctx) },
    )
}

private fun secondsLeft(endsAtMs: Long): Int =
    kotlin.math.ceil((endsAtMs - System.currentTimeMillis()) / 1000.0).toInt().coerceAtLeast(0)

@Composable
private fun RestBar(left: Int, total: Int, onTrim: () -> Unit, onAdd: () -> Unit, onSkip: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Timer, null, tint = FD.Accent); Spacer(Modifier.width(8.dp))
            Text("Rest  %d:%02d".format(left / 60, left % 60), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onTrim) { Text("-15s", color = FD.TextMuted) }
            TextButton(onAdd) { Text("+15s", color = FD.Accent) }
            TextButton(onSkip) { Text("Skip", color = FD.TextMuted) }
        }
        LinearProgressIndicator({ if (total > 0) left / total.toFloat() else 0f }, Modifier.fillMaxWidth(), color = FD.Accent, trackColor = FD.Border)
    }
}

@Composable
private fun ExerciseBlock(
    we: WorkoutExercise,
    ex: Exercise,
    planTarget: com.fitdecoded.india.data.db.PlanDayExercise?,
    sets: List<WorkoutSet>,
    previous: List<SetRow>,
    exRecords: List<com.fitdecoded.india.data.db.PersonalRecord>,
    isFirst: Boolean,
    isLast: Boolean,
    supersetWithNext: Boolean,
    unitSys: String?,
    nav: (String) -> Unit,
    onSwap: () -> Unit,
    onToggleSuperset: () -> Unit,
    onSetCompleted: (Int, Boolean) -> Unit,
) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    var menu by remember { mutableStateOf(false) }
    // "exercise" or "last" (set) while the delete confirmation is open.
    var confirmRemove by remember { mutableStateOf<String?>(null) }
    var restDialog by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(we.notes.isNotBlank()) }
    var plateCalc by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    // Weight unit for this exercise only (a dumbbell rack in lb, a machine in kg); defaults to the app's unit.
    var wUnits by remember(ex.id, unitSys) { mutableStateOf(ExerciseUnits.get(ctx, ex.id) ?: unitSys ?: "metric") }
    fun toggleUnits() {
        val next = if (Units.isImperial(wUnits)) "metric" else "imperial"
        wUnits = next
        ExerciseUnits.set(ctx, ex.id, if (next == (unitSys ?: "metric")) null else next)
        actions.toast("${ex.name}: weights in ${Units.weightUnit(next)}")
    }
    val repMin = planTarget?.repMin ?: ex.repRangeMin
    val repMax = planTarget?.repMax ?: ex.repRangeMax
    val hint = remember(previous, repMin, repMax, wUnits) {
        TrainingMath.progression(previous, repMin, repMax, ex.primaryMuscle in TrainingMath.LOWER_BODY, wUnits)
    }
    val bestWeight = remember(exRecords) { exRecords.firstOrNull { it.recordType == "max_weight" }?.value ?: 0.0 }
    val best1Rm = remember(exRecords) { exRecords.firstOrNull { it.recordType == "est_1rm" }?.value ?: 0.0 }
    val cardMod = if (we.supersetGroup != null) Modifier.border(1.5.dp, FD.Accent2.copy(alpha = 0.55f), RoundedCornerShape(24.dp)) else Modifier
    FDCard(modifier = cardMod, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton({ nav(R.exercise(ex.id)) }, contentPadding = PaddingValues(0.dp)) { Text(ex.name, style = MaterialTheme.typography.titleMedium, color = FD.Text) }
                    we.supersetGroup?.let { g -> Badge("SS #$g", FD.Accent2) }
                }
                Text("${ex.primaryMuscle} · ${ex.equipment} · target $repMin–$repMax reps · rest ${we.restSeconds}s", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Exercise options") }
                DropdownMenu(menu, { menu = false }, containerColor = FD.CardRaised) {
                    DropdownMenuItem({ Text("Swap exercise") }, { menu = false; onSwap() }, leadingIcon = { Icon(Icons.Default.SwapHoriz, null) })
                    if (!isLast) DropdownMenuItem(
                        { Text(if (supersetWithNext) "Unlink superset" else "Superset with next") },
                        { menu = false; onToggleSuperset() },
                        leadingIcon = { Icon(Icons.Default.Link, null) },
                    )
                    if (!isFirst) DropdownMenuItem({ Text("Move up") }, { menu = false; actions.run { repo.moveExercise(we.sessionId, we.id, -1) } }, leadingIcon = { Icon(Icons.Default.ArrowUpward, null) })
                    if (!isLast) DropdownMenuItem({ Text("Move down") }, { menu = false; actions.run { repo.moveExercise(we.sessionId, we.id, 1) } }, leadingIcon = { Icon(Icons.Default.ArrowDownward, null) })
                    DropdownMenuItem({ Text("Notes & rest (${we.restSeconds}s)") }, { menu = false; showNotes = true; restDialog = true }, leadingIcon = { Icon(Icons.Default.Timer, null) })
                    if (ex.trackingType == "weight_reps" || ex.trackingType == "bodyweight_reps") DropdownMenuItem(
                        { Text(if (Units.isImperial(wUnits)) "Use kg for this exercise" else "Use lb for this exercise") },
                        { menu = false; toggleUnits() }, leadingIcon = { Icon(Icons.Default.SwapHoriz, null) },
                    )
                    if (ex.equipment.contains("Barbell", true) || ex.trackingType == "weight_reps") DropdownMenuItem({ Text("Plate calculator") }, { menu = false; plateCalc = true }, leadingIcon = { Icon(Icons.Default.Calculate, null) })
                    DropdownMenuItem({ Text("Remove exercise", color = FD.Error) }, { menu = false; confirmRemove = "exercise" }, leadingIcon = { Icon(Icons.Default.Delete, null, tint = FD.Error) })
                }
            }
        }
        hint?.let { Text("↗ ${it.reason}", style = MaterialTheme.typography.bodySmall, color = FD.Accent, modifier = Modifier.padding(vertical = 4.dp)) }
        if (showNotes) {
            var n by remember(we.id) { mutableStateOf(we.notes) }
            AutoSave(n, we.id) { repo.sessionDao.setExerciseNotes(we.id, it) }
            OutlinedTextField(n, { n = it }, Modifier.fillMaxWidth(), label = { Text("Exercise notes") }, colors = fieldColors())
        }
        Spacer(Modifier.height(6.dp))
        // Mobility drills and stretches counted in reps (World's Greatest Stretch…) take no weight: reps only.
        val type = if (ex.trackingType == "bodyweight_reps" &&
            (com.fitdecoded.india.domain.Stretches.isYogaOrStretch(ex) || ex.name in com.fitdecoded.india.domain.Stretches.WARMUPS)) "reps_only" else ex.trackingType
        val wHdr = Units.weightUnit(wUnits).uppercase() + " ⇄"
        val wHdrMod = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClickLabel = "Switch kg and lb for this exercise") { toggleUnits() }
        val dHdr = Units.distanceUnit(unitSys).uppercase()
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            com.fitdecoded.india.ui.i18n.FitText("SET", 12.sp, Modifier.width(34.dp).padding(end = 4.dp), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
            Text("PREV", Modifier.weight(1.0f), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
            when (type) {
                "weight_reps" -> { Text(wHdr, Modifier.weight(0.95f).then(wHdrMod), style = MaterialTheme.typography.labelSmall, color = FD.Accent); Text("REPS", Modifier.weight(0.85f), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint) }
                "bodyweight_reps" -> { Text("+$wHdr", Modifier.weight(0.95f).then(wHdrMod), style = MaterialTheme.typography.labelSmall, color = FD.Accent); Text("REPS", Modifier.weight(0.85f), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint) }
                "duration" -> Text("SECONDS", Modifier.weight(1.8f), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
                "reps_only" -> Text("REPS", Modifier.weight(1.8f), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
                else -> { Text(dHdr, Modifier.weight(0.95f), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint); Text("MIN", Modifier.weight(0.85f), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint) }
            }
            Text("RPE", Modifier.width(44.dp), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
            Spacer(Modifier.width(42.dp))
        }
        if (sets.isNotEmpty()) Text("Swipe a set right to tick it, left to delete", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
        sets.forEachIndexed { i, set -> key(set.id) {
            SetRowUi(
                i, set, previous.getOrNull(i), type, bestWeight, best1Rm, unitSys, wUnits,
                onCompleted = { isWarmup -> onSetCompleted(we.restSeconds, isWarmup) },
            )
        } }
        if (restDialog) {
            FDDialog("Rest timer · ${ex.name}", { restDialog = false }, "Done", onConfirm = { restDialog = false }, dismissLabel = null) {
                Text("Select rest duration between working sets:", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 45, 60, 90, 120, 180, 240).forEach { r ->
                        FDChip(if (r == 0) "Off" else "${r}s", we.restSeconds == r) {
                            actions.run { repo.sessionDao.updateExercise(we.copy(restSeconds = r)) }
                            restDialog = false
                        }
                    }
                }
            }
        }
        if (plateCalc) PlateCalculatorDialog(sets.lastOrNull { it.weightKg != null }?.weightKg, wUnits) { plateCalc = false }
        Row {
            TextButton({ actions.run { repo.addSet(we.id) } }) { Icon(Icons.Default.Add, null, tint = FD.Accent); Text(" Add set", color = FD.Accent) }
            if (sets.isNotEmpty()) TextButton({ confirmRemove = "last" }) { Text("Remove last set", color = FD.TextFaint) }
        }
        when (confirmRemove) {
            "exercise" -> DeleteConfirm("${ex.name} from this workout", { actions.run { repo.sessionDao.deleteExercise(we) } }) { confirmRemove = null }
            "last" -> sets.lastOrNull()?.let { last -> DeleteConfirm("set ${sets.size}", { actions.run { repo.sessionDao.deleteSet(last) } }) { confirmRemove = null } }
        }
    }
}

@Composable
private fun SetRowUi(i: Int, set: WorkoutSet, prev: SetRow?, type: String, bestWeight: Double, best1Rm: Double, unitSys: String?, wUnits: String?, onCompleted: (Boolean) -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val haptic = LocalHapticFeedback.current
    var w by remember(set.id, wUnits) { mutableStateOf(set.weightKg?.let { Units.kgToDisplay(it, wUnits).trimmed() } ?: "") }
    var r by remember(set.id) { mutableStateOf(set.reps?.toString() ?: "") }
    var d by remember(set.id) { mutableStateOf(set.durationSec?.let { if (type == "distance_duration") (it / 60).toString() else it.toString() } ?: "") }
    var km by remember(set.id, unitSys) { mutableStateOf(set.distanceM?.let { Units.kmToDisplay(it / 1000, unitSys).trimmed() } ?: "") }
    var rpeMenu by remember { mutableStateOf(false) }
    var setMenu by remember { mutableStateOf(false) }
    var confirmDeleteSet by remember { mutableStateOf(false) }
    if (confirmDeleteSet) DeleteConfirm("set ${i + 1}", { actions.run { repo.sessionDao.deleteSet(set) } }) { confirmDeleteSet = false }

    /** Saves what's in the fields. [completed] null keeps the tick as it is saved: typing never ticks or unticks a set. */
    suspend fun persistSet(completed: Boolean?) = repo.editSet(set.id) { fresh ->
        val done = completed ?: fresh.completed
        fresh.copy(
            // Unchanged on screen (e.g. just after a kg/lb switch): keep the stored value, so switching back and forth doesn't drift.
            weightKg = fresh.weightKg?.takeIf { Units.kgToDisplay(it, wUnits).trimmed() == w } ?: w.toDoubleOrNull()?.let { Units.displayToKg(it, wUnits) },
            reps = r.toIntOrNull(),
            durationSec = d.toIntOrNull()?.let { if (type == "distance_duration") it * 60 else it },
            distanceM = km.toDoubleOrNull()?.let { Units.displayToKm(it, unitSys) * 1000 },
            completed = done,
            completedAt = if (done) (fresh.completedAt ?: System.currentTimeMillis()) else null,
        )
    }

    AutoSave(listOf(w, r, d, km), key = listOf(set.id, wUnits, unitSys)) { persistSet(null) }

    val wVal = w.toDoubleOrNull()?.let { Units.displayToKg(it, wUnits) } ?: 0.0
    val rVal = r.toIntOrNull() ?: 0
    val e1rm = TrainingMath.estimated1rm(wVal, rVal) ?: 0.0
    val isLivePr = set.completed && set.setType != "warmup" && !set.isWarmup && wVal > 0 && (
        (bestWeight > 0 && wVal > bestWeight) || (best1Rm > 0 && e1rm > best1Rm)
        )
    val prevText = prev?.let {
        when (type) {
            "reps_only" -> it.reps?.let { rp -> "×$rp" }.orEmpty()
            "weight_reps", "bodyweight_reps" -> listOfNotNull(it.weightKg?.takeIf { wt -> wt > 0 }?.let { wt -> "${Units.kgToDisplay(wt, wUnits).trimmed()}${Units.weightUnit(wUnits)}" }, it.reps?.let { rp -> "×$rp" }).joinToString("")
            "duration" -> "${it.durationSec ?: 0}s"
            else -> "${Units.kmToDisplay((it.distanceM ?: 0.0) / 1000, unitSys).trimmed()}${Units.distanceUnit(unitSys)} ${(it.durationSec ?: 0) / 60}m"
        }
    } ?: "–"
    val bg = if (set.completed) FD.Accent.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent
    val isWarmupSet = set.isWarmup || set.setType == "warmup"
    val typeLabel = when (set.setType) {
        "warmup" -> "W"
        "dropset" -> "D"
        "failure" -> "F"
        else -> if (set.isWarmup) "W" else "${i + 1}"
    }
    val typeColor = when (typeLabel) {
        "W" -> FD.Warning
        "D" -> FD.Accent2
        "F" -> FD.Error
        else -> FD.Text
    }
    fun toggleDone() {
        val nowDone = !set.completed
        // An empty set can't be ticked: it would count as done but is dropped when the workout is saved.
        if (nowDone && (r.toIntOrNull() ?: 0) <= 0 && (d.toIntOrNull() ?: 0) <= 0 && (km.toDoubleOrNull() ?: 0.0) <= 0.0) {
            actions.toast(when (type) { "duration" -> "Enter the seconds first"; "distance_duration" -> "Enter the distance or minutes first"; else -> "Enter the reps first" })
            return
        }
        actions.run { persistSet(nowDone) }
        if (nowDone) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onCompleted(isWarmupSet)
        }
    }
    // Swipe right to tick the set done (or undo it), left to delete it (asks first, then Undo).
    SwipeBothWays(
        onRight = { toggleDone() },
        onLeft = {
            actions.run { repo.sessionDao.deleteSet(set) }
            actions.undoable("Set ${i + 1} deleted") { repo.sessionDao.insertSets(listOf(set)) }
        },
        rightDone = set.completed,
        leftWhat = "set ${i + 1}",
    ) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(FD.Card).background(bg).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(34.dp)) {
            Column(
                Modifier.fillMaxWidth().heightIn(min = 42.dp).clickable(onClickLabel = "Set type options") { setMenu = true }.padding(start = 6.dp, top = 8.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                Text(typeLabel, fontWeight = FontWeight.Bold, color = typeColor)
                if (isLivePr) Text("PR!", style = MaterialTheme.typography.labelSmall, color = FD.Warning)
            }
            DropdownMenu(setMenu, { setMenu = false }, containerColor = FD.CardRaised) {
                listOf("normal" to "Working set", "warmup" to "Warm-up (W)", "dropset" to "Drop set (D)", "failure" to "Failure (F)").forEach { (k, lbl) ->
                    DropdownMenuItem({ Text(lbl) }, {
                        setMenu = false
                        actions.run {
                            repo.editSet(set.id) { it.copy(setType = k, isWarmup = k == "warmup") }
                        }
                    })
                }
                DropdownMenuItem({ Text("Delete set", color = FD.Error) }, {
                    setMenu = false
                    confirmDeleteSet = true
                })
            }
        }
        val canCopyPrev = !set.completed && prev != null
        Text(
            prevText,
            Modifier.weight(1.0f).clip(RoundedCornerShape(6.dp)).clickable(enabled = canCopyPrev) {
                prev?.let { p ->
                    p.weightKg?.takeIf { it > 0 }?.let { w = Units.kgToDisplay(it, wUnits).trimmed() }
                    p.reps?.takeIf { it > 0 }?.let { r = it.toString() }
                    p.durationSec?.takeIf { it > 0 }?.let { d = (if (type == "distance_duration") it / 60 else it).toString() }
                    p.distanceM?.takeIf { it > 0 }?.let { km = Units.kmToDisplay(it / 1000.0, unitSys).trimmed() }
                    actions.toast("Copied previous set")
                }
            }.padding(vertical = 6.dp, horizontal = 2.dp),
            style = MaterialTheme.typography.bodySmall,
            color = if (canCopyPrev) FD.Accent2 else FD.TextFaint,
        )
        when (type) {
            "weight_reps", "bodyweight_reps" -> {
                CompactField(w, { w = it }, Modifier.weight(0.95f), desc = "Set ${i + 1} weight")
                CompactField(r, { r = it }, Modifier.weight(0.85f), decimal = false, desc = "Set ${i + 1} reps")
            }
            "duration" -> CompactField(d, { d = it }, Modifier.weight(1.8f), decimal = false, desc = "Set ${i + 1} seconds")
            "reps_only" -> CompactField(r, { r = it }, Modifier.weight(1.8f), decimal = false, desc = "Set ${i + 1} reps")
            else -> { CompactField(km, { km = it }, Modifier.weight(0.95f), desc = "Set ${i + 1} distance"); CompactField(d, { d = it }, Modifier.weight(0.85f), decimal = false, desc = "Set ${i + 1} minutes") }
        }
        Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) {
            Text(
                set.rpe?.trimmed() ?: "–",
                Modifier.clip(RoundedCornerShape(8.dp)).clickable { rpeMenu = true }.padding(horizontal = 8.dp, vertical = 10.dp),
                style = MaterialTheme.typography.labelMedium,
                color = if (set.rpe != null) FD.Accent else FD.TextFaint,
            )
            DropdownMenu(rpeMenu, { rpeMenu = false }, containerColor = FD.CardRaised) {
                listOf<Double?>(null, 6.5, 7.0, 7.5, 8.0, 8.5, 9.0, 9.5, 10.0).forEach { v ->
                    DropdownMenuItem(
                        { Text(v?.let { "RPE ${it.trimmed()}" } ?: "Clear RPE") },
                        {
                            rpeMenu = false
                            actions.run {
                                repo.editSet(set.id) { it.copy(rpe = v) }
                            }
                        },
                    )
                }
            }
        }
        IconButton({ toggleDone() }, Modifier.size(42.dp)) {
            Icon(if (set.completed) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, if (set.completed) "Set ${i + 1} done" else "Mark set ${i + 1} done", tint = if (set.completed) FD.Accent else FD.TextMuted)
        }
    }
    }
}

@Composable
private fun CompactField(value: String, onChange: (String) -> Unit, modifier: Modifier, decimal: Boolean = true, desc: String) {
    // A plain field with a border instead of OutlinedTextField: a workout shows dozens of these, and the Material one
    // (label, icon and animation layers this field never uses) made the list stutter as exercises scrolled in.
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = OutlinedTextFieldDefaults.shape
    BasicTextField(
        value, { v -> if (v.isEmpty() || v.matches(if (decimal) DECIMAL_INPUT else WHOLE_INPUT)) onChange(v.replace(',', '.')) },
        modifier.padding(horizontal = 3.dp).semantics { contentDescription = desc },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = FD.Text),
        cursorBrush = SolidColor(FD.Accent),
        interactionSource = interaction,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        decorationBox = { field ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).background(FD.BgSecondary, shape)
                    .border(if (focused) 2.dp else 1.dp, if (focused) FD.Accent else FD.Border, shape).padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) { field() }
        },
    )
}

private val DECIMAL_INPUT = Regex("^\\d{0,4}([.,]\\d{0,2})?$")
private val WHOLE_INPUT = Regex("^\\d{0,5}$")

@Composable
private fun FinishDialog(s: WorkoutSession, savedNotes: String, suggestedName: String, untickedFilledCount: Int, onDismiss: () -> Unit, onTickAll: () -> Unit, onFinish: (String, String, Int?) -> Unit) {
    val generic = com.fitdecoded.india.domain.WorkoutNaming.isGeneric(s.name)
    var name by remember { mutableStateOf(if (generic && !com.fitdecoded.india.domain.WorkoutNaming.isGeneric(suggestedName)) suggestedName else s.name) }
    var notes by remember { mutableStateOf(savedNotes) }
    var effort by remember { mutableIntStateOf(0) }
    AlertDialog(onDismiss, containerColor = FD.Panel, title = { Text("Finish workout") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TextInput(name, { name = it }, "Workout name")
            val ideas = listOf(suggestedName, "Push day", "Pull day", "Leg day", "Upper body", "Lower body")
                .filter { !com.fitdecoded.india.domain.WorkoutNaming.isGeneric(it) }.distinct()
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ideas.forEach { idea -> FDChip(idea, name == idea) { name = idea } }
            }
            if (untickedFilledCount > 0) {
                FDBanner(
                    title = "$untickedFilledCount unticked set${if (untickedFilledCount == 1) "" else "s"} with numbers",
                    message = "Unticked sets won't be saved unless ticked done.",
                    tone = FDBannerTone.WARNING,
                    actionLabel = "Tick all",
                    onAction = onTickAll,
                )
            } else {
                Text("Unticked sets are dropped; only completed sets are saved.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
            Text("How hard was it? (optional)  ${if (effort > 0) "$effort/10" else ""}", style = MaterialTheme.typography.labelMedium)
            Slider(effort.toFloat(), { effort = it.toInt() }, valueRange = 0f..10f, steps = 9, colors = SliderDefaults.colors(thumbColor = FD.Accent, activeTrackColor = FD.Accent, inactiveTrackColor = FD.Border))
            TextInput(notes, { notes = it }, "Notes", singleLine = false)
        }
    }, confirmButton = { TextButton({ onFinish(name, notes, effort.takeIf { it > 0 }) }) { Text("Save workout", color = FD.Accent, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onDismiss) { Text("Keep training") } })
}

@Composable
private fun PlateCalculatorDialog(initialKg: Double?, unitSys: String?, onDismiss: () -> Unit) {
    val imp = Units.isImperial(unitSys)
    val wUnit = Units.weightUnit(unitSys)
    val bars = if (imp) listOf(45.0, 35.0, 15.0, 0.0) else listOf(20.0, 15.0, 10.0, 0.0)
    val platesAvail = if (imp) listOf(45.0, 35.0, 25.0, 10.0, 5.0, 2.5) else TrainingMath.STANDARD_PLATES
    var target by remember { mutableStateOf(initialKg?.let { Units.kgToDisplay(it, unitSys).trimmed() } ?: if (imp) "135" else "60") }
    var bar by remember { mutableStateOf(bars.first()) }
    val t = target.toDoubleOrNull() ?: 0.0
    val (perSide, achieved) = TrainingMath.plates(t, bar, platesAvail)
    AlertDialog(onDismiss, containerColor = FD.Panel, title = { Text("Plate calculator") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(target, { target = it }, "Total weight", suffix = wUnit)
            Text("Bar", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            ChoiceChips(bars, bar, { if (it == 0.0) "No bar" else "${it.trimmed()} $wUnit" }, { bar = it })
            if (t > 0) {
                if (perSide.isEmpty()) Text(if (t <= bar) "Just the bar." else "Too light for standard plates.", color = FD.TextMuted)
                else {
                    Text("Each side", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        perSide.forEach { p -> Badge("${p.trimmed()} $wUnit", if (p >= (if (imp) 45.0 else 20.0)) FD.Accent else if (p >= (if (imp) 25.0 else 10.0)) FD.Accent2 else FD.Warning) }
                    }
                }
                if (kotlin.math.abs(achieved - t) > 0.01) Text("Closest you can load: ${achieved.trimmed()} $wUnit", style = MaterialTheme.typography.bodySmall, color = FD.Warning)
                else Text("Total: ${achieved.trimmed()} $wUnit", style = MaterialTheme.typography.bodySmall, color = FD.Accent)
            }
        }
    }, confirmButton = { TextButton(onDismiss) { Text("Done", color = FD.Accent) } })
}

/** Weight unit chosen for one exercise ("metric" or "imperial"), when it differs from the app's unit. Kept on this phone. */
internal object ExerciseUnits {
    private fun prefs(ctx: android.content.Context): android.content.SharedPreferences {
        val namespace = ctx.applicationContext.container.localStorageNamespace
        val name = if (namespace == "legacy") "fd_exercise_units" else "fd_exercise_units_$namespace"
        return ctx.getSharedPreferences(name, android.content.Context.MODE_PRIVATE)
    }
    fun get(ctx: android.content.Context, exerciseId: Long): String? = prefs(ctx).getString(exerciseId.toString(), null)
    fun set(ctx: android.content.Context, exerciseId: Long, units: String?) =
        prefs(ctx).edit().apply { if (units == null) remove(exerciseId.toString()) else putString(exerciseId.toString(), units) }.apply()
}
