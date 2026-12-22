package com.fitdecoded.india.ui.screens.train

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.WorkoutSet
import com.fitdecoded.india.domain.Hyrox
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.delay

/**
 * HYROX race simulation: before the race it shows the format, your station PRs and past races; during the race
 * it is a split timer (one tap ends the current run or station). The race is a normal workout session underneath.
 */
@Composable
fun HyroxScreen(nav: (String) -> Unit, back: () -> Unit, onFinished: (Long, Int) -> Unit) {
    val repo = LocalContext.current.container.repo
    val open by remember(repo) { repo.sessionDao.observeOpen() }.collectAsStateWithLifecycle(null)
    val s = open
    if (s != null && Hyrox.isHyroxSession(s.name)) HyroxRace(s.id, back, onFinished)
    else HyroxHome(nav, back, otherWorkoutOpen = s != null)
}

/** Best split per segment kind, keyed by exercise name. */
@Composable
private fun rememberStationBests(): Map<String, Int> {
    val repo = LocalContext.current.container.repo
    val records by remember(repo) { repo.sessionDao.observeRecords() }.collectAsStateWithLifecycle(emptyList())
    val bests = remember { mutableStateMapOf<String, Int>() }
    LaunchedEffect(records) {
        bests.clear()
        records.filter { it.recordType == Hyrox.FASTEST }.forEach { r ->
            repo.exerciseDao.get(r.exerciseId)?.name?.let { bests[it] = r.value.toInt() }
        }
    }
    return bests
}

@Composable
private fun HyroxHome(nav: (String) -> Unit, back: () -> Unit, otherWorkoutOpen: Boolean) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val bests = rememberStationBests()
    val completed by remember(repo) { repo.sessionDao.observeCompleted() }.collectAsStateWithLifecycle(emptyList())
    var races by remember { mutableStateOf<List<Hyrox.Race>>(emptyList()) }
    LaunchedEffect(completed.size) { races = runCatching { repo.hyroxRaces() }.getOrDefault(emptyList()) }
    val best = Hyrox.bestRace(races)

    ScreenScaffold("HYROX", back) {
        FDHeroBanner(
            imageRes = com.fitdecoded.india.R.drawable.hero_train_workout,
            title = "Race simulation",
            subtitle = "Train for HYROX with race-specific splits",
            badge = "HYROX · run + 8 stations",
            height = 168.dp,
        )
        FDCard {
            HeroEyebrow("Race simulation")
            Text("8 × 1 km runs + 8 stations", style = MaterialTheme.typography.titleLarge)
            Text("Tap once as you finish each run or station. Every split is saved, and you get a total race time and a PR for each station.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            Spacer(Modifier.height(10.dp))
            if (otherWorkoutOpen) {
                Text("You have another workout open. Finish or discard it before starting a race.", style = MaterialTheme.typography.bodySmall, color = FD.Warning)
                Spacer(Modifier.height(6.dp))
                SecondaryButton("Go to open workout", { nav(R.SESSION) }, Modifier.fillMaxWidth())
            } else {
                PrimaryButton("Start race", {
                    actions.run(guardKey = "start_hyrox") { repo.startHyroxSession() }
                }, Modifier.fillMaxWidth(), icon = Icons.Default.PlayArrow)
                Text("The clock starts as soon as you tap. Run first.", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.padding(top = 6.dp))
            }
        }

        KpiRow(3) {
            StatTile("Best race", best?.let { Hyrox.clock(it.total) } ?: "—", Modifier)
            StatTile("Races", "${races.count { it.isComplete }}", Modifier, sub = races.count { !it.isComplete }.takeIf { it > 0 }?.let { "+$it partial" })
            StatTile("Best 1 km", bests[Hyrox.RUN.exerciseName]?.let { Hyrox.clock(it) } ?: "—", Modifier)
        }

        SectionTitle("Format & your PRs")
        FDCard(padding = 12.dp) {
            Hyrox.SEGMENTS.forEachIndexed { i, st ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.width(24.dp))
                    Text(Hyrox.segmentLabel(i), style = MaterialTheme.typography.bodyMedium, fontWeight = if (st.isRun) FontWeight.Normal else FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(st.target, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(end = 12.dp))
                    Text(bests[st.exerciseName]?.let { Hyrox.clock(it) } ?: "—", style = MaterialTheme.typography.bodySmall, color = FD.Accent, fontFamily = FontFamily.Monospace)
                }
            }
            Text("PR = your fastest time for that run or station. Use your division's sled, kettlebell, sandbag and wall ball weights.",
                style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.padding(top = 8.dp))
        }

        if (races.isNotEmpty()) {
            SectionTitle("Past races")
            races.take(10).forEach { r ->
                FDCard(onClick = { nav(R.sessionDetail(r.sessionId)) }, padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(Hyrox.clock(r.total), style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Monospace)
                                if (r.sessionId == best?.sessionId) Badge("PR", FD.Accent)
                                if (!r.isComplete) Badge("${r.segmentsDone}/16", FD.TextMuted)
                            }
                            Text("${Dates.relative(Dates.dayOf(r.startedAt))} · runs ${Hyrox.clock(r.runTotal)} · stations ${Hyrox.clock(r.stationTotal)}",
                                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        }
                        Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
                    }
                }
            }
        }
    }
}

@Composable
private fun HyroxRace(sid: Long, back: () -> Unit, onFinished: (Long, Int) -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val haptic = LocalHapticFeedback.current
    val session by remember(sid) { repo.sessionDao.observe(sid) }.collectAsStateWithLifecycle(null)
    val allSets by remember(sid) { repo.sessionDao.observeSets(sid) }.collectAsStateWithLifecycle(emptyList())
    val exercises by remember(sid) { repo.sessionDao.observeExercises(sid) }.collectAsStateWithLifecycle(emptyList())
    // One set per segment, in segment order.
    val segments: List<WorkoutSet?> = remember(allSets, exercises) {
        val byWe = allSets.groupBy { it.workoutExerciseId }
        exercises.map { byWe[it.id]?.firstOrNull() }
    }
    val bests = rememberStationBests()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(250) } }
    var editing by remember { mutableStateOf<Pair<Int, WorkoutSet>?>(null) }
    var finishing by remember { mutableStateOf(false) }
    var discarding by remember { mutableStateOf(false) }

    val s = session ?: return
    val elapsed = (repo.activeMs(s, now) / 1000).toInt()
    val logged = segments.sumOf { if (it?.completed == true) it.durationSec ?: 0 else 0 }
    val current = segments.indexOfFirst { it != null && !it.completed }.takeIf { it >= 0 }
    val doneCount = segments.count { it?.completed == true }
    val allDone = segments.isNotEmpty() && current == null
    val paused = s.status == "paused"
    val raceTime = if (allDone) logged else elapsed

    LaunchedEffect(allDone) { if (allDone) finishing = true }

    Scaffold(containerColor = FD.Clear, topBar = {
        FDTopBar("HYROX race", back) {
            if (!allDone) {
                if (paused) IconButton({ actions.run { repo.resumeSession(s) } }) { Icon(Icons.Default.PlayArrow, "Resume") }
                else IconButton({ actions.run { repo.pauseSession(s) } }) { Icon(Icons.Default.Pause, "Pause") }
            }
        }
    }, bottomBar = {
        Row(Modifier.background(FD.BgSecondary).navigationBarsPadding().fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Discard", { discarding = true }, Modifier.weight(1f), color = FD.Error)
            PrimaryButton("Finish", { finishing = true }, Modifier.weight(2f), icon = Icons.Default.Flag)
        }
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FDCard {
                    Text(if (paused) "Paused" else if (allDone) "Race complete" else "Race time", style = MaterialTheme.typography.labelMedium, color = if (paused) FD.Warning else FD.TextMuted)
                    Text(Hyrox.clock(raceTime), fontSize = 56.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    if (current != null) {
                        val st = Hyrox.SEGMENTS.getOrNull(current)
                        val split = (elapsed - logged).coerceAtLeast(0)
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Now · ${current + 1} of 16", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
                                Text("${Hyrox.segmentLabel(current)} · ${st?.target.orEmpty()}", style = MaterialTheme.typography.titleMedium)
                                st?.exerciseName?.let { bests[it] }?.let { Text("PR ${Hyrox.clock(it)}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) }
                            }
                            Text(Hyrox.clock(split), fontSize = 28.sp, fontFamily = FontFamily.Monospace, color = FD.Accent)
                        }
                        Spacer(Modifier.height(12.dp))
                        val nextLabel = if (current + 1 < Hyrox.SEGMENTS.size) "Done · next: ${Hyrox.segmentLabel(current + 1)}" else "Done · finish race"
                        PrimaryButton(nextLabel, {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            actions.run(guardKey = "hyrox_lap") { repo.hyroxLap(sid) }
                        }, Modifier.fillMaxWidth().heightIn(min = 64.dp), enabled = !paused, icon = Icons.Default.SkipNext)
                        if (paused) Text("Resume to keep timing.", style = MaterialTheme.typography.labelSmall, color = FD.Warning, modifier = Modifier.padding(top = 4.dp))
                    }
                    if (doneCount > 0) {
                        TextButton({ actions.run { repo.hyroxUndoLap(sid) } }, contentPadding = PaddingValues(0.dp)) {
                            Icon(Icons.AutoMirrored.Filled.Undo, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Undo last split")
                        }
                    }
                }
            }
            item { Text("Splits · tap a finished split to correct it", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted, modifier = Modifier.padding(top = 4.dp)) }
            itemsIndexed(segments) { i, set ->
                val st = Hyrox.SEGMENTS.getOrNull(i)
                val done = set?.completed == true
                val isNow = i == current
                val best = st?.exerciseName?.let { bests[it] }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (isNow) FD.CardRaised else FD.Clear)
                        .clickable(enabled = done) { set?.let { editing = i to it } }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        when { done -> Icons.Default.CheckCircle; isNow -> Icons.Default.PlayCircle; else -> Icons.Default.RadioButtonUnchecked },
                        null, tint = if (done || isNow) FD.Accent else FD.TextFaint, modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(Hyrox.segmentLabel(i), style = MaterialTheme.typography.bodyMedium, fontWeight = if (st?.isRun == true) FontWeight.Normal else FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (done) {
                        val sec = set?.durationSec ?: 0
                        if (best != null) Text(Hyrox.delta(sec, best), style = MaterialTheme.typography.labelSmall,
                            color = if (sec < best) FD.Success else if (sec > best) FD.TextMuted else FD.TextFaint, modifier = Modifier.padding(end = 10.dp))
                        Text(Hyrox.clock(sec), fontFamily = FontFamily.Monospace)
                    } else Text(st?.target.orEmpty(), style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                }
            }
        }
    }

    editing?.let { (i, set) ->
        var text by remember(set.id) { mutableStateOf(Hyrox.clock(set.durationSec ?: 0)) }
        val parsed = Hyrox.parseClock(text)
        FDDialog(
            title = "Edit ${Hyrox.segmentLabel(i)}",
            onDismiss = { editing = null },
            confirmEnabled = parsed != null,
            onConfirm = { parsed?.let { v -> editing = null; actions.run("Split updated") { repo.hyroxSetSplit(set, v) } } },
        ) {
            TextInput(text, { text = it }, "Time (m:ss)", Modifier.fillMaxWidth())
            Text(if (parsed == null) "Enter a time like 4:05 or 1:02:03" else "Changing a split also changes the time left on the segment you are on now.",
                style = MaterialTheme.typography.bodySmall, color = if (parsed == null) FD.Error else FD.TextMuted)
        }
    }
    if (finishing) ConfirmDialog(
        if (allDone) "Race complete: ${Hyrox.clock(logged)}" else "Finish the race now?",
        if (allDone) "Save this race to your history and update your station PRs?"
        else "$doneCount of 16 segments are done. The unfinished ones won't be saved, and a partial race doesn't count for your best race time.",
        "Save race",
        {
            actions.run(guardKey = "finish_hyrox") {
                val prs = repo.finishSession(sid, s.notes, s.perceivedEffort, Hyrox.SESSION_NAME)
                actions.toast(if (prs > 0) "Race saved · $prs new PR${if (prs > 1) "s" else ""}! 🏆" else "Race saved")
                onFinished(sid, prs)
            }
        },
        { finishing = false },
    )
    if (discarding) ConfirmDialog("Discard race?", "All splits from this race will be deleted.", "Discard",
        { actions.run("Race discarded", onDone = back) { repo.discardSession(sid) } }, { discarding = false }, destructive = true)
}
