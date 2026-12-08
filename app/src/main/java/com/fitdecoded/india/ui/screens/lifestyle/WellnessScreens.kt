package com.fitdecoded.india.ui.screens.lifestyle

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.BiomarkerEntry
import com.fitdecoded.india.data.db.CycleLog
import com.fitdecoded.india.domain.Biomarkers
import com.fitdecoded.india.domain.Breathwork
import com.fitdecoded.india.domain.CycleTracker
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.trimmed
import kotlinx.coroutines.delay

/** Guided breathing & post-workout mobility protocols with animated phase pacing. */
@Composable
fun BreathworkScreen(back: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var selected by remember { mutableStateOf(Breathwork.PROTOCOLS.first()) }
    var running by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var roundIdx by remember { mutableIntStateOf(0) }
    var phaseIdx by remember { mutableIntStateOf(0) }
    var secLeft by remember { mutableIntStateOf(selected.phases.first().seconds) }

    fun reset(proto: Breathwork.Protocol = selected) {
        running = false
        done = false
        roundIdx = 0
        phaseIdx = 0
        secLeft = proto.phases.first().seconds
    }

    LaunchedEffect(running, selected.id) {
        if (!running) return@LaunchedEffect
        while (running) {
            delay(1000)
            if (secLeft > 1) {
                secLeft--
            } else {
                val nextPhase = phaseIdx + 1
                if (nextPhase < selected.phases.size) {
                    phaseIdx = nextPhase
                    secLeft = selected.phases[nextPhase].seconds
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                } else {
                    val nextRound = roundIdx + 1
                    if (nextRound < selected.rounds) {
                        roundIdx = nextRound
                        phaseIdx = 0
                        secLeft = selected.phases.first().seconds
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    } else {
                        running = false
                        done = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }
            }
        }
    }

    val currentPhase = selected.phases.getOrNull(phaseIdx) ?: selected.phases.first()
    val targetScale = when {
        !running -> 0.72f
        currentPhase.label.contains("Inhale", ignoreCase = true) ||
            currentPhase.label.contains("sip", ignoreCase = true) -> 1.0f
        currentPhase.label.contains("Hold empty", ignoreCase = true) ||
            currentPhase.label.contains("Exhale", ignoreCase = true) -> 0.56f
        else -> 0.92f
    }
    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = if (running) 900 else 300),
        label = "breathScale",
    )

    ScreenScaffold("Breathwork & mobility", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_health_wellness,
            title = "Guided calm & recovery breathing",
            subtitle = "Down-regulate stress after hard training or before sleep",
            badge = "${Breathwork.PROTOCOLS.size} Protocols",
            height = 100.dp,
        )
        ChoiceChips(Breathwork.PROTOCOLS, selected, { it.name }, { p ->
            selected = p
            reset(p)
        })
        FDCard {
            Text(selected.name, style = MaterialTheme.typography.titleMedium)
            Text("${selected.subtitle} · ${selected.rounds} rounds (${selected.totalSeconds / 60}m ${selected.totalSeconds % 60}s)",
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth().height(210.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(185.dp)
                        .scale(animatedScale)
                        .clip(CircleShape)
                        .background(if (done) FD.Success.copy(alpha = 0.22f) else FD.Accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(135.dp)
                            .clip(CircleShape)
                            .background(if (done) FD.Success.copy(alpha = 0.30f) else FD.Accent.copy(alpha = 0.28f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (done) "Complete!" else currentPhase.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (done) FD.Success else FD.Accent,
                            )
                            if (!done) {
                                Text("${secLeft}s", style = MaterialTheme.typography.headlineLarge, color = FD.Text)
                                Text("Round ${roundIdx + 1} / ${selected.rounds}", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(
                    if (done) "Restart" else if (running) "Pause" else "Start",
                    {
                        if (done) reset()
                        running = !running
                    },
                    Modifier.weight(1f),
                    icon = if (running) Icons.Default.Pause else Icons.Default.PlayArrow,
                )
                SecondaryButton("Reset", { reset() }, Modifier.weight(1f), icon = Icons.Default.Refresh)
            }
        }
        SectionTitle("Protocol phases")
        FDCard {
            selected.phases.forEachIndexed { idx, ph ->
                val active = running && idx == phaseIdx
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(ph.label, Modifier.weight(1f), color = if (active) FD.Accent else FD.Text, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                    Text("${ph.seconds}s", color = if (active) FD.Accent else FD.TextMuted)
                }
            }
        }
    }
}

/** Clinical vitals & lab biomarkers (Blood Pressure, Glucose, HbA1c, Vitamin D/B12, Iron, Lipids, Thyroid). */
@Composable
fun BiomarkersScreen(back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val entries by repo.habitDao.observeBiomarkers().collectAsStateWithLifecycle(emptyList())
    var selectedType by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    val ai = LocalContext.current.container.ai
    var scanning by remember { mutableStateOf(false) }
    var scanned by remember { mutableStateOf<List<ScanRow>?>(null) }
    var scanDay by remember { mutableLongStateOf(Dates.today()) }
    var scanLab by remember { mutableStateOf("") }

    val filtered = remember(entries, selectedType) {
        if (selectedType == null) entries else entries.filter { it.type == selectedType }
    }

    ScreenScaffold("Vitals & lab biomarkers", back, fab = {
        FDFab("Add result", Icons.Default.Add, { adding = true })
    }) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_health_wellness,
            title = "Blood labs & vital trends",
            subtitle = "Monitor BP, HbA1c, lipids, thyroid, Vitamin D & B12 longitudinally",
            badge = "${entries.size} Results",
            height = 100.dp,
        )
        Disclaimer("Track lab results and blood pressure in one place alongside training and nutrition. For reference only — always interpret labs with a qualified clinician.")
        FDCard {
            Text("Add from a photo", style = MaterialTheme.typography.titleMedium)
            Text("Snap a lab report, BP monitor or glucometer screen. The values are read for you to check before saving.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            Spacer(Modifier.height(8.dp))
            ScanFromPhotoButtons("Scan report", scanning, { uri ->
                scanning = true
                actions.run(guardKey = "scan_report", onFinally = { scanning = false }) {
                    val found = com.fitdecoded.india.ai.DocumentScan.readHealthReport(ai, uri)
                    if (found.isEmpty()) actions.toast("No supported results found. Try a sharper, well-lit photo, or tap Add result.")
                    else {
                        scanDay = found.firstNotNullOfOrNull { it.epochDay } ?: Dates.today()
                        scanLab = found.first().labName
                        scanned = found.map { ScanRow(it.type, it.value.trimmed(), it.secondary?.trimmed().orEmpty()) }
                    }
                }
            }, busyLabel = "Reading report…")
        }
        ChoiceChips(
            listOf<String?>(null) + Biomarkers.TYPES.map { it.key },
            selectedType,
            { k -> if (k == null) "All" else Biomarkers.byKey(k)?.label ?: k },
            { selectedType = it },
            scrollable = true,
        )

        selectedType?.let { key ->
            val spec = Biomarkers.byKey(key)
            val series = filtered.sortedBy { it.epochDay }
            if (spec != null) {
                FDCard {
                    Text(spec.label, style = MaterialTheme.typography.titleSmall)
                    Text(spec.note, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 4.dp))
                    if (series.size >= 2) {
                        Spacer(Modifier.height(10.dp))
                        if (key == "blood_pressure") {
                            LineChart(
                                series.map { ChartPoint(it.epochDay.toDouble(), it.value, Dates.fmtShort(it.epochDay)) },
                                height = 140.dp,
                                target = spec.maxNormal,
                                unit = spec.unit,
                                description = "Blood pressure (systolic vs diastolic)",
                                secondaryPoints = series.mapNotNull { b -> b.secondaryValue?.let { ChartPoint(b.epochDay.toDouble(), it, Dates.fmtShort(b.epochDay)) } },
                                secondaryLabel = "Diastolic",
                            )
                        } else {
                            LineChart(
                                series.map { ChartPoint(it.epochDay.toDouble(), it.value, Dates.fmtShort(it.epochDay)) },
                                height = 140.dp,
                                target = spec.maxNormal,
                                unit = spec.unit,
                                description = spec.label,
                            )
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            EmptyState(Icons.Default.Biotech, "No biomarker results yet", "Tap Add result to log BP, fasting glucose, HbA1c, Vitamin D/B12, lipids or TSH, or sync BP & glucose from Health Connect.")
        }

        filtered.forEach { b ->
            val spec = Biomarkers.byKey(b.type)
            val status = spec?.let { Biomarkers.status(it, b.value, b.secondaryValue) } ?: ""
            val inRange = status.contains("typical range", ignoreCase = true)
            val valStr = if (b.type == "blood_pressure" && b.secondaryValue != null) {
                "${b.value.trimmed()}/${b.secondaryValue.trimmed()} ${b.unit}"
            } else {
                "${b.value.trimmed()} ${b.unit}"
            }
            FDCard(padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(spec?.label ?: b.type, style = MaterialTheme.typography.titleSmall)
                            if (b.source == "health_connect") Badge("Watch/HC", FD.Accent2)
                        }
                        Text(valStr, style = MaterialTheme.typography.titleMedium, color = FD.Accent)
                        Text(
                            listOfNotNull(
                                Dates.fmtDow(b.epochDay),
                                status.takeIf { it.isNotBlank() },
                                b.notes.takeIf { it.isNotBlank() },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (inRange || status.isBlank()) FD.TextMuted else FD.Warning,
                        )
                    }
                    IconButton({ actions.run("Removed") { repo.habitDao.deleteBiomarker(b) } }) {
                        Icon(Icons.Default.DeleteOutline, "Remove", tint = FD.TextFaint)
                    }
                }
            }
        }
    }

    scanned?.let { rows ->
        ScannedReportSheet(rows, scanDay, scanLab, { scanDay = it }, { scanned = null }) { chosen ->
            actions.run("Saved ${chosen.size} result(s)", guardKey = "save_scanned", onDone = { scanned = null }) {
                chosen.forEach { r ->
                    val spec = Biomarkers.byKey(r.type) ?: return@forEach
                    repo.habitDao.upsertBiomarker(BiomarkerEntry(epochDay = scanDay, type = spec.key, value = r.value.toDouble(),
                        secondaryValue = if (spec.key == "blood_pressure") r.secondary.toDoubleOrNull() else null, unit = spec.unit,
                        source = "manual", notes = listOf("From photo", scanLab).filter { it.isNotBlank() }.joinToString(" · ")))
                }
            }
        }
    }

    if (adding) {
        var spec by remember { mutableStateOf(Biomarkers.byKey(selectedType ?: "") ?: Biomarkers.TYPES.first()) }
        var valStr by remember { mutableStateOf("") }
        var secStr by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var labDay by remember { mutableLongStateOf(Dates.today()) }
        var pickingDate by remember { mutableStateOf(false) }
        val primary = valStr.toDoubleOrNull()
        val secondary = secStr.toDoubleOrNull()
        val valid = primary != null && primary > 0 && (spec.key != "blood_pressure" || (secondary != null && secondary > 0))
        FDDialog("Log biomarker", { adding = false }, "Save", confirmEnabled = valid, onConfirm = {
            val pVal = primary ?: return@FDDialog
            actions.run("Saved ${spec.label}", guardKey = "save_biomarker", onDone = { adding = false }) {
                repo.habitDao.upsertBiomarker(
                    BiomarkerEntry(
                        epochDay = labDay,
                        type = spec.key,
                        value = pVal,
                        secondaryValue = if (spec.key == "blood_pressure") secondary else null,
                        unit = spec.unit,
                        source = "manual",
                        notes = notes.trim(),
                    ),
                )
            }
        }) {
            ChoiceChips(Biomarkers.TYPES, spec, { it.label }, { spec = it; valStr = ""; secStr = "" }, scrollable = true)
            Text(spec.note, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            SecondaryButton("Date: ${Dates.fmtDay(labDay)}", { pickingDate = true }, Modifier.fillMaxWidth(), icon = Icons.Default.CalendarToday)
            if (spec.key == "blood_pressure") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(valStr, { valStr = it }, "Systolic", Modifier.weight(1f), "mmHg", decimal = false)
                    NumberField(secStr, { secStr = it }, "Diastolic", Modifier.weight(1f), "mmHg", decimal = false)
                }
            } else {
                NumberField(valStr, { valStr = it }, spec.label, Modifier.fillMaxWidth(), spec.unit)
            }
            TextInput(notes, { notes = it }, "Notes / fasting / lab name (optional)")
        }
        if (pickingDate) FDDatePickerDialog(labDay, allowFuture = false, onSelect = { labDay = it; pickingDate = false }, onDismiss = { pickingDate = false })
    }
}

/** Opt-in menstrual cycle & symptom tracker stored strictly locally on device. */
@Composable
fun CycleScreen(back: () -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val actions = rememberActions()
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val logs by repo.habitDao.observeCycleLogs().collectAsStateWithLifecycle(emptyList())
    val enabled = settings?.cycleTrackingEnabled == true
    val today = remember { Dates.today() }
    var selectedDay by remember { mutableLongStateOf(today) }
    var pickingCycleDate by remember { mutableStateOf(false) }
    val existingForDay = logs.firstOrNull { it.epochDay == selectedDay }

    var flow by remember(existingForDay?.id, selectedDay) { mutableStateOf(existingForDay?.flow ?: "none") }
    var isStart by remember(existingForDay?.id, selectedDay) { mutableStateOf(existingForDay?.isPeriodStart ?: false) }
    var symptoms by remember(existingForDay?.id, selectedDay) {
        mutableStateOf(existingForDay?.symptoms?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet())
    }
    var notes by remember(existingForDay?.id, selectedDay) { mutableStateOf(existingForDay?.notes ?: "") }

    ScreenScaffold("Cycle & symptoms", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_health_wellness,
            title = "Cycle & symptom insights",
            subtitle = "Private opt-in cycle calendar stored locally on this phone",
            badge = if (enabled) "Active" else "Opt-In",
            height = 100.dp,
        )
        if (!enabled) {
            FDCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Favorite, null, tint = FD.Accent)
                    Spacer(Modifier.width(10.dp))
                    Text("Private opt-in cycle tracking", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Track cycle phases, period start days, and symptoms like fatigue or cramps to tailor training effort and recovery. Data stays strictly on this phone unless you enable encrypted cloud sync.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FD.TextMuted,
                )
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Enable cycle tracking", { actions.run { c.settings.setCycleTrackingEnabled(true) } }, Modifier.fillMaxWidth())
            }
            return@ScreenScaffold
        }

        val summary = remember(logs, today) { CycleTracker.summarize(logs, today) }
        FDCard {
            val phase = summary.phase
            if (phase == null) {
                Text("Log your first Day 1", style = MaterialTheme.typography.titleMedium)
                Text("Mark \"Period Day 1\" on a bleeding day below to estimate cycle phases and predicted start dates.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("DAY ${summary.currentCycleDay} · ${phase.label.uppercase()} PHASE", style = MaterialTheme.typography.labelMedium, color = FD.Accent)
                        Text(
                            summary.daysUntilNext?.let { d ->
                                when {
                                    d > 0 -> "Next estimated period in $d day${if (d == 1L) "" else "s"} (~${Dates.fmtShort(summary.nextPeriodDay!!)})"
                                    d == 0L -> "Estimated period start around today"
                                    else -> "Avg cycle: ${summary.avgCycleLength} days"
                                }
                            } ?: "Avg cycle: ${summary.avgCycleLength} days",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    Badge("${summary.avgCycleLength}d avg", FD.Accent2)
                }
                Spacer(Modifier.height(10.dp))
                Text("Training guidance", style = MaterialTheme.typography.labelMedium, color = FD.Accent)
                Text(phase.trainingTip, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Spacer(Modifier.height(6.dp))
                Text("Nutrition & hydration", style = MaterialTheme.typography.labelMedium, color = FD.Accent)
                Text(phase.nutritionTip, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
        }

        SectionTitle("Log cycle day (${Dates.fmtShort(selectedDay)})", action = "Pick date", onAction = { pickingCycleDate = true })
        FDCard {
            Text("Flow", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            ChoiceChips(CycleTracker.FLOWS, flow, { it.replaceFirstChar(Char::uppercase) }, { flow = it })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(isStart, { isStart = it }, colors = CheckboxDefaults.colors(checkedColor = FD.Accent))
                Text("Period Day 1 (start of cycle)")
            }
            Text("Symptoms", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            MultiChips(CycleTracker.SYMPTOMS, symptoms, { it }, { s -> symptoms = if (s in symptoms) symptoms - s else symptoms + s })
            Spacer(Modifier.height(6.dp))
            TextInput(notes, { notes = it }, "Notes (optional)")
            Spacer(Modifier.height(8.dp))
            PrimaryButton(if (existingForDay != null) "Update log" else "Save log", {
                actions.run("Cycle log saved", guardKey = "save_cycle_log") {
                    repo.habitDao.upsertCycleLog(
                        CycleLog(
                            id = existingForDay?.id ?: 0,
                            epochDay = selectedDay,
                            flow = flow,
                            isPeriodStart = isStart,
                            symptoms = symptoms.joinToString(", "),
                            notes = notes.trim(),
                        ),
                    )
                }
            }, Modifier.fillMaxWidth())
        }

        if (logs.isNotEmpty()) {
            SectionTitle("Recent logs")
            logs.take(24).forEach { l ->
                FDCard(padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(Dates.fmtDow(l.epochDay), style = MaterialTheme.typography.titleSmall)
                                if (l.isPeriodStart) Badge("Day 1", FD.Accent)
                                if (l.flow != "none") Badge(l.flow.replaceFirstChar(Char::uppercase), FD.Warning)
                            }
                            if (l.symptoms.isNotBlank()) Text(l.symptoms, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                            if (l.notes.isNotBlank()) Text(l.notes, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                        }
                        IconButton({ actions.run("Removed") { repo.habitDao.deleteCycleLog(l) } }) {
                            Icon(Icons.Default.DeleteOutline, "Remove", tint = FD.TextFaint)
                        }
                    }
                }
            }
        }

        TextButton({ actions.run("Cycle tracking hidden") { c.settings.setCycleTrackingEnabled(false) } }, Modifier.fillMaxWidth()) {
            Text("Pause / hide cycle tracking", color = FD.TextFaint)
        }
        Disclaimer("Phase estimates are general wellness information and assume typical cycles. Do not use for contraception, fertility planning, or medical diagnosis.")
    }
    if (pickingCycleDate) FDDatePickerDialog(selectedDay, allowFuture = false, onSelect = { selectedDay = it; pickingCycleDate = false }, onDismiss = { pickingCycleDate = false })
}


/** One editable row in the scanned-report review sheet. */
class ScanRow(val type: String, value: String, secondary: String) {
    var include by mutableStateOf(true)
    var value by mutableStateOf(value)
    var secondary by mutableStateOf(secondary)
    fun valid() = (value.toDoubleOrNull() ?: 0.0) > 0 && (type != "blood_pressure" || (secondary.toDoubleOrNull() ?: 0.0) > 0)
}

@Composable
private fun ScannedReportSheet(rows: List<ScanRow>, day: Long, lab: String, onDay: (Long) -> Unit, onDismiss: () -> Unit, onSave: (List<ScanRow>) -> Unit) {
    var pickingDate by remember { mutableStateOf(false) }
    FDBottomSheet(onDismiss, title = "Check what was read") {
        Text("Compare each value with your report and fix anything that's wrong. Untick results you don't want to save.",
            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        SecondaryButton("Date: ${Dates.fmtDay(day)}", { pickingDate = true }, Modifier.fillMaxWidth(), icon = Icons.Default.CalendarToday)
        if (lab.isNotBlank()) Text("Source: $lab", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        Column(Modifier.heightIn(max = 380.dp).verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { r ->
                val spec = Biomarkers.byKey(r.type) ?: return@forEach
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(r.include, { r.include = it })
                    Column(Modifier.weight(1f)) {
                        Text(spec.label, style = MaterialTheme.typography.titleSmall)
                        if (r.type == "blood_pressure") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumberField(r.value, { r.value = it }, "Systolic", Modifier.weight(1f), "mmHg", decimal = false)
                            NumberField(r.secondary, { r.secondary = it }, "Diastolic", Modifier.weight(1f), "mmHg", decimal = false)
                        } else NumberField(r.value, { r.value = it }, "Result", Modifier.fillMaxWidth(), spec.unit)
                    }
                }
            }
        }
        val chosen = rows.filter { it.include && it.valid() }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Cancel", onDismiss, Modifier.weight(1f))
            PrimaryButton("Save ${chosen.size}", { onSave(chosen) }, Modifier.weight(1f), enabled = chosen.isNotEmpty())
        }
    }
    if (pickingDate) FDDatePickerDialog(day, allowFuture = false, onSelect = { onDay(it); pickingDate = false }, onDismiss = { pickingDate = false })
}
