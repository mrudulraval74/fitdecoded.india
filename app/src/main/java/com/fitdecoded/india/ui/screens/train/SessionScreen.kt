package com.fitdecoded.india.ui.screens.train

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.Exercise
import com.fitdecoded.india.data.db.SetRow
import com.fitdecoded.india.data.db.WorkoutExercise
import com.fitdecoded.india.data.db.WorkoutSession
import com.fitdecoded.india.data.db.WorkoutSet
import com.fitdecoded.india.domain.TrainingMath
import com.fitdecoded.india.notify.Alerts
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.trimmed
import kotlinx.coroutines.delay

@Composable
fun SessionScreen(nav: (String) -> Unit, pickedExercise: Long?, consumePick: () -> Unit, back: () -> Unit, onFinished: (Long) -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val repo = c.repo
    val actions = rememberActions()
    val haptic = LocalHapticFeedback.current
    val session by repo.sessionDao.observeOpen().collectAsStateWithLifecycle(null)
    val s = session
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(400); loaded = true }
    if (s == null) {
        ScreenScaffold("Workout", back) {
            if (loaded) EmptyState(Icons.Default.FitnessCenter, "No workout in progress", "Start a workout from TRAIN.", action = "Go to TRAIN") { back() }
        }
        return
    }
    val exercises by remember(s.id) { repo.sessionDao.observeExercises(s.id) }.collectAsStateWithLifecycle(emptyList())
    val sets by remember(s.id) { repo.sessionDao.observeSets(s.id) }.collectAsStateWithLifecycle(emptyList())
    val library = remember { mutableStateMapOf<Long, Exercise>() }
    val previous = remember { mutableStateMapOf<Long, List<SetRow>>() }
    LaunchedEffect(exercises.map { it.exerciseId }) {
        exercises.forEach { we ->
            if (we.exerciseId !in library) repo.exerciseDao.get(we.exerciseId)?.let { library[we.exerciseId] = it }
            if (we.exerciseId !in previous) previous[we.exerciseId] = repo.lastSessionSets(we.exerciseId)
        }
    }
    LaunchedEffect(pickedExercise) { if (pickedExercise != null) { actions.run { repo.addExerciseToSession(s.id, pickedExercise) }; consumePick() } }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    var restEndsAt by rememberSaveable { mutableLongStateOf(0L) }
    var restTotal by rememberSaveable { mutableIntStateOf(0) }
    val restLeft = ((restEndsAt - now) / 1000).toInt()
    LaunchedEffect(restLeft <= 0 && restEndsAt > 0) { if (restEndsAt > 0 && restLeft <= 0) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); restEndsAt = 0 } }
    // Rest alert also fires when the app is in the background or the screen is off.
    fun scheduleRest(at: Long) = Alerts.schedule(ctx, Alerts.REST, at, "Rest over 💪", "Time for your next set.")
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
            if (restEndsAt > 0 && restLeft > 0) RestBar(restLeft, restTotal, onAdd = { restEndsAt += 15_000; restTotal += 15; scheduleRest(restEndsAt) }, onSkip = { restEndsAt = 0; Alerts.cancel(ctx, Alerts.REST) })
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
                        StatTile(if (s.status == "paused") "Paused" else "Active time", Dates.fmtDuration(repo.activeMs(s, now)).let { if (repo.activeMs(s, now) < 60_000) "${repo.activeMs(s, now) / 1000}s" else it }, Modifier, accent = if (s.status == "paused") FD.Warning else FD.Accent)
                        StatTile("Sets done", "${done.size}/${sets.size}", Modifier)
                        StatTile("Volume", "%.0f".format(done.filter { !it.isWarmup }.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }), Modifier, "kg")
                    }
                }
            }
            if (exercises.isEmpty()) item { EmptyState(Icons.Default.Add, "No exercises yet", "Add exercises to start logging sets.") }
            items(exercises, key = { it.id }) { we ->
                val ex = library[we.exerciseId]
                if (ex != null) ExerciseBlock(we, ex, sets.filter { it.workoutExerciseId == we.id }, previous[we.exerciseId].orEmpty(),
                    isFirst = we == exercises.first(), isLast = we == exercises.last(), nav = nav,
                    onSetCompleted = { rest -> if (rest > 0) { restTotal = rest; restEndsAt = System.currentTimeMillis() + rest * 1000L; scheduleRest(restEndsAt) } })
            }
            item { SecondaryButton("Add exercise", { nav(R.exercises(pick = true)) }, Modifier.fillMaxWidth(), icon = Icons.Default.Add) }
            item {
                var notes by remember(s.id) { mutableStateOf(s.notes) }
                OutlinedTextField(notes, { notes = it; actions.run { repo.sessionDao.update(s.copy(notes = it)) } }, Modifier.fillMaxWidth(), label = { Text("Workout notes") }, colors = fieldColors(), minLines = 2)
            }
        }
    }

    if (finishing) FinishDialog(s, onDismiss = { finishing = false }) { notes, effort ->
        actions.run(onDone = { finishing = false }) {
            Alerts.cancel(ctx, Alerts.REST)
            val prs = repo.finishSession(s.id, notes, effort)
            actions.toast(if (prs > 0) "Workout saved · $prs new personal record${if (prs > 1) "s" else ""}! 🏆" else "Workout saved")
            onFinished(s.id)
        }
    }
    if (discarding) ConfirmDialog("Discard workout?", "All sets logged in this session will be deleted.", "Discard", { actions.run("Workout discarded", onDone = back) { repo.discardSession(s.id) } }, { discarding = false }, destructive = true)
    if (renaming) {
        var name by remember { mutableStateOf(s.name) }
        AlertDialog({ renaming = false }, containerColor = FD.Panel, title = { Text("Workout name") }, text = { TextInput(name, { name = it }, "Name") },
            confirmButton = { TextButton({ actions.run(onDone = { renaming = false }) { repo.sessionDao.update(s.copy(name = name.ifBlank { s.name })) } }) { Text("Save", color = FD.Accent) } })
    }
}

@Composable
private fun RestBar(left: Int, total: Int, onAdd: () -> Unit, onSkip: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Timer, null, tint = FD.Accent); Spacer(Modifier.width(8.dp))
            Text("Rest  %d:%02d".format(left / 60, left % 60), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onAdd) { Text("+15s", color = FD.Accent) }
            TextButton(onSkip) { Text("Skip", color = FD.TextMuted) }
        }
        LinearProgressIndicator({ if (total > 0) left / total.toFloat() else 0f }, Modifier.fillMaxWidth(), color = FD.Accent, trackColor = FD.Border)
    }
}

@Composable
private fun ExerciseBlock(we: WorkoutExercise, ex: Exercise, sets: List<WorkoutSet>, previous: List<SetRow>, isFirst: Boolean, isLast: Boolean, nav: (String) -> Unit, onSetCompleted: (Int) -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    var menu by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(we.notes.isNotBlank()) }
    var plateCalc by remember { mutableStateOf(false) }
    val hint = remember(previous) { TrainingMath.progression(previous, ex.repRangeMin, ex.repRangeMax, ex.primaryMuscle in TrainingMath.LOWER_BODY) }
    FDCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TextButton({ nav(R.exercise(ex.id)) }, contentPadding = PaddingValues(0.dp)) { Text(ex.name, style = MaterialTheme.typography.titleMedium, color = FD.Text) }
                Text("${ex.primaryMuscle} · ${ex.equipment} · target ${ex.repRangeMin}–${ex.repRangeMax} reps · rest ${we.restSeconds}s", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Exercise options") }
                DropdownMenu(menu, { menu = false }, containerColor = FD.CardRaised) {
                    if (!isFirst) DropdownMenuItem({ Text("Move up") }, { menu = false; actions.run { repo.moveExercise(we.sessionId, we.id, -1) } }, leadingIcon = { Icon(Icons.Default.ArrowUpward, null) })
                    if (!isLast) DropdownMenuItem({ Text("Move down") }, { menu = false; actions.run { repo.moveExercise(we.sessionId, we.id, 1) } }, leadingIcon = { Icon(Icons.Default.ArrowDownward, null) })
                    DropdownMenuItem({ Text("Notes") }, { menu = false; showNotes = true }, leadingIcon = { Icon(Icons.Default.Notes, null) })
                    if (ex.equipment.contains("Barbell", true) || ex.trackingType == "weight_reps") DropdownMenuItem({ Text("Plate calculator") }, { menu = false; plateCalc = true }, leadingIcon = { Icon(Icons.Default.Calculate, null) })
                    listOf(60, 90, 120, 180).forEach { r -> DropdownMenuItem({ Text("Rest ${r}s") }, { menu = false; actions.run { repo.sessionDao.updateExercise(we.copy(restSeconds = r)) } }) }
                    DropdownMenuItem({ Text("Remove exercise", color = FD.Error) }, { menu = false; actions.run { repo.sessionDao.deleteExercise(we) } }, leadingIcon = { Icon(Icons.Default.Delete, null, tint = FD.Error) })
                }
            }
        }
        hint?.let { Text("↗ ${it.reason}", style = MaterialTheme.typography.bodySmall, color = FD.Accent, modifier = Modifier.padding(vertical = 4.dp)) }
        if (showNotes) {
            var n by remember(we.id) { mutableStateOf(we.notes) }
            OutlinedTextField(n, { n = it; actions.run { repo.sessionDao.updateExercise(we.copy(notes = it)) } }, Modifier.fillMaxWidth(), label = { Text("Exercise notes") }, colors = fieldColors())
        }
        Spacer(Modifier.height(6.dp))
        val type = ex.trackingType
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Text("SET", Modifier.width(36.dp), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
            Text("PREVIOUS", Modifier.weight(1.2f), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
            when (type) {
                "weight_reps" -> { Text("KG", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint); Text("REPS", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint) }
                "bodyweight_reps" -> { Text("+KG", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint); Text("REPS", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint) }
                "duration" -> Text("SECONDS", Modifier.weight(2f), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
                else -> { Text("KM", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint); Text("MIN", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint) }
            }
            Spacer(Modifier.width(48.dp))
        }
        sets.forEachIndexed { i, set -> SetRowUi(i, set, previous.getOrNull(i), type, onCompleted = { onSetCompleted(we.restSeconds) }) }
        if (sets.isNotEmpty()) Text("Tap a set number to mark it as a warm-up (W). Warm-ups don't count towards volume or PRs.", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.padding(top = 2.dp))
        if (plateCalc) PlateCalculatorDialog(sets.lastOrNull { it.weightKg != null }?.weightKg) { plateCalc = false }
        Row {
            TextButton({ actions.run { repo.addSet(we.id) } }) { Icon(Icons.Default.Add, null, tint = FD.Accent); Text(" Add set", color = FD.Accent) }
            if (sets.isNotEmpty()) TextButton({ actions.run { repo.sessionDao.deleteSet(sets.last()) } }) { Text("Remove last set", color = FD.TextFaint) }
        }
    }
}

@Composable
private fun SetRowUi(i: Int, set: WorkoutSet, prev: SetRow?, type: String, onCompleted: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    var w by remember(set.id) { mutableStateOf(set.weightKg?.trimmed() ?: "") }
    var r by remember(set.id) { mutableStateOf(set.reps?.toString() ?: "") }
    var d by remember(set.id) { mutableStateOf(set.durationSec?.let { if (type == "distance_duration") (it / 60).toString() else it.toString() } ?: "") }
    var km by remember(set.id) { mutableStateOf(set.distanceM?.let { (it / 1000).trimmed() } ?: "") }
    fun save(completed: Boolean = set.completed) {
        val updated = set.copy(
            weightKg = w.toDoubleOrNull(), reps = r.toIntOrNull(),
            durationSec = d.toIntOrNull()?.let { if (type == "distance_duration") it * 60 else it },
            distanceM = km.toDoubleOrNull()?.let { it * 1000 },
            completed = completed, completedAt = if (completed) (set.completedAt ?: System.currentTimeMillis()) else null,
        )
        actions.run { repo.updateSet(updated) }
    }
    val prevText = prev?.let {
        when (type) {
            "weight_reps", "bodyweight_reps" -> listOfNotNull(it.weightKg?.takeIf { w -> w > 0 }?.let { w -> "${w.trimmed()}kg" }, it.reps?.let { r -> "×$r" }).joinToString("")
            "duration" -> "${it.durationSec ?: 0}s"
            else -> "${((it.distanceM ?: 0.0) / 1000).trimmed()}km ${(it.durationSec ?: 0) / 60}m"
        }
    } ?: "–"
    val bg = if (set.completed) FD.Accent.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(bg).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (set.isWarmup) "W" else "${i + 1}", Modifier.width(36.dp).heightIn(min = 40.dp).clickable(onClickLabel = if (set.isWarmup) "Mark as working set" else "Mark as warm-up") {
            actions.run { repo.updateSet(set.copy(isWarmup = !set.isWarmup)) } }.padding(start = 8.dp, top = 10.dp), fontWeight = FontWeight.Bold, color = if (set.isWarmup) FD.Warning else FD.Text)
        Text(prevText, Modifier.weight(1.2f), style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        when (type) {
            "weight_reps", "bodyweight_reps" -> {
                CompactField(w, { w = it; save() }, Modifier.weight(1f))
                CompactField(r, { r = it; save() }, Modifier.weight(1f), decimal = false)
            }
            "duration" -> CompactField(d, { d = it; save() }, Modifier.weight(2f), decimal = false)
            else -> { CompactField(km, { km = it; save() }, Modifier.weight(1f)); CompactField(d, { d = it; save() }, Modifier.weight(1f), decimal = false) }
        }
        IconButton({ val nowDone = !set.completed; save(nowDone); if (nowDone) onCompleted() }, Modifier.size(48.dp)) {
            Icon(if (set.completed) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, if (set.completed) "Set ${i + 1} done" else "Mark set ${i + 1} done", tint = if (set.completed) FD.Accent else FD.TextMuted)
        }
    }
}

@Composable
private fun CompactField(value: String, onChange: (String) -> Unit, modifier: Modifier, decimal: Boolean = true) {
    OutlinedTextField(value, { v -> if (v.isEmpty() || v.matches(Regex(if (decimal) "^\\d{0,4}([.,]\\d{0,2})?$" else "^\\d{0,5}$"))) onChange(v.replace(',', '.')) },
        modifier.padding(horizontal = 3.dp).heightIn(min = 48.dp), singleLine = true, textStyle = MaterialTheme.typography.bodyMedium, colors = fieldColors(),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = if (decimal) androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Number))
}

@Composable
private fun FinishDialog(s: WorkoutSession, onDismiss: () -> Unit, onFinish: (String, Int?) -> Unit) {
    var notes by remember { mutableStateOf(s.notes) }
    var effort by remember { mutableIntStateOf(0) }
    AlertDialog(onDismiss, containerColor = FD.Panel, title = { Text("Finish workout") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Unticked sets are dropped; only completed sets are saved.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            Text("How hard was it? (optional)  ${if (effort > 0) "$effort/10" else ""}", style = MaterialTheme.typography.labelMedium)
            Slider(effort.toFloat(), { effort = it.toInt() }, valueRange = 0f..10f, steps = 9, colors = SliderDefaults.colors(thumbColor = FD.Accent, activeTrackColor = FD.Accent))
            TextInput(notes, { notes = it }, "Notes", singleLine = false)
        }
    }, confirmButton = { TextButton({ onFinish(notes, effort.takeIf { it > 0 }) }) { Text("Save workout", color = FD.Accent, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onDismiss) { Text("Keep training") } })
}

@Composable
private fun PlateCalculatorDialog(initial: Double?, onDismiss: () -> Unit) {
    var target by remember { mutableStateOf(initial?.trimmed() ?: "60") }
    var bar by remember { mutableStateOf(20.0) }
    val t = target.toDoubleOrNull() ?: 0.0
    val (perSide, achieved) = TrainingMath.plates(t, bar)
    AlertDialog(onDismiss, containerColor = FD.Panel, title = { Text("Plate calculator") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(target, { target = it }, "Total weight", suffix = "kg")
            Text("Bar", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            ChoiceChips(listOf(20.0, 15.0, 10.0, 0.0), bar, { if (it == 0.0) "No bar" else "${it.trimmed()} kg" }, { bar = it })
            if (t > 0) {
                if (perSide.isEmpty()) Text(if (t <= bar) "Just the bar." else "Too light for standard plates.", color = FD.TextMuted)
                else {
                    Text("Each side", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        perSide.forEach { p -> Badge("${p.trimmed()} kg", if (p >= 20) FD.Accent else if (p >= 10) FD.Accent2 else FD.Warning) }
                    }
                }
                if (kotlin.math.abs(achieved - t) > 0.01) Text("Closest you can load: ${achieved.trimmed()} kg", style = MaterialTheme.typography.bodySmall, color = FD.Warning)
                else Text("Total: ${achieved.trimmed()} kg", style = MaterialTheme.typography.bodySmall, color = FD.Accent)
            }
        }
    }, confirmButton = { TextButton(onDismiss) { Text("Done", color = FD.Accent) } })
}
