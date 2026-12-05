package com.fitdecoded.india.ui.screens.weight

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.fitdecoded.india.ai.ScaleReading
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.WeightEntry
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt1
import java.time.LocalTime

@Composable
fun WeightHistoryScreen(nav: (String) -> Unit, back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val entries by repo.weightDao.observeAll().collectAsStateWithLifecycle(emptyList())
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    var period by remember { mutableIntStateOf(30) }
    var editing by remember { mutableStateOf<WeightEntry?>(null) }
    var deleting by remember { mutableStateOf<WeightEntry?>(null) }
    val actions = rememberActions()
    val today = Dates.today()
    val inPeriod = entries.filter { period == 0 || it.epochDay > today - period }.sortedBy { it.timestamp }

    ScreenScaffold("Weight", back, fab = {
        ExtendedFloatingActionButton(onClick = { nav(R.weightAdd()) }, containerColor = FD.Accent, contentColor = FD.OnAccent, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Add") })
    }) {
        ChoiceChips(listOf(7, 30, 90, 365, 0), period, { if (it == 0) "All" else if (it == 365) "1 year" else "$it days" }, { period = it })
        FDCard {
            LineChart(inPeriod.map { ChartPoint(it.epochDay + Dates.dateTime(it.timestamp).hour / 24.0, it.weightKg, Dates.fmtShort(it.epochDay)) },
                target = profile?.targetWeightKg, unit = "kg", description = "Weight trend")
        }
        if (inPeriod.isNotEmpty()) FDCard {
            val change = inPeriod.last().weightKg - inPeriod.first().weightKg
            Row {
                StatTile("Change", (if (change > 0) "+" else "") + change.fmt1(), Modifier.weight(1f), "kg", sub = if (inPeriod.size < 2) "need 2+ entries" else null)
                StatTile("Lowest", inPeriod.minOf { it.weightKg }.fmt1(), Modifier.weight(1f), "kg")
                StatTile("Highest", inPeriod.maxOf { it.weightKg }.fmt1(), Modifier.weight(1f), "kg")
            }
            profile?.let { p ->
                Spacer(Modifier.height(10.dp))
                val cur = entries.first().weightKg
                Text("Goal progress: ${p.startWeightKg.fmt1()} → ${cur.fmt1()} → ${p.targetWeightKg.fmt1()} kg (${(p.targetWeightKg - cur).let { (if (it > 0) "+" else "") + it.fmt1() }} kg to go)",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
        }
        if (inPeriod.size >= 2) {
            SectionTitle("Weekly averages")
            FDCard {
                val weeks = inPeriod.groupBy { it.epochDay - Math.floorMod(it.epochDay + 3, 7) }.toSortedMap().entries.toList().takeLast(8)
                weeks.forEach { (wk, list) -> KeyValue("Week of ${Dates.fmtShort(wk)}", "${list.map { it.weightKg }.average().fmt1()} kg · ${list.size} entr${if (list.size == 1) "y" else "ies"}") }
            }
            val months = inPeriod.groupBy { Dates.date(it.epochDay).withDayOfMonth(1) }.toSortedMap().entries.toList()
            if (months.size >= 2) {
                SectionTitle("Monthly averages")
                FDCard { months.takeLast(12).forEach { (m, list) -> KeyValue(m.month.name.lowercase().replaceFirstChar { it.uppercase() } + " " + m.year, "${list.map { it.weightKg }.average().fmt1()} kg") } }
            }
        }
        SectionTitle("History")
        if (entries.isEmpty()) EmptyState(Icons.Default.MonitorWeight, "No weight entries", "Add your weight manually or photograph your scale.")
        entries.forEach { e ->
            FDCard(onClick = { editing = e }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${e.weightKg.fmt1()} kg", style = MaterialTheme.typography.titleMedium)
                        Text("${Dates.fmtDow(e.epochDay)} · ${Dates.fmtTime(e.timestamp)}" + (if (e.source == "ocr") " · from scale photo" else "") + (if (e.notes.isNotBlank()) " · ${e.notes}" else ""),
                            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                    if (e.photoPath != null) Icon(Icons.Default.Image, "Has photo", tint = FD.TextFaint)
                    IconButton({ deleting = e }) { Icon(Icons.Default.DeleteOutline, "Delete", tint = FD.TextFaint) }
                }
            }
        }
    }
    editing?.let { e ->
        var value by remember(e.id) { mutableStateOf(e.weightKg.fmt1()) }
        var notes by remember(e.id) { mutableStateOf(e.notes) }
        AlertDialog(onDismissRequest = { editing = null }, containerColor = FD.Card, title = { Text("Edit entry") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(value, { value = it }, "Weight", suffix = "kg"); TextInput(notes, { notes = it }, "Notes") } },
            confirmButton = { TextButton({ val v = value.toDoubleOrNull(); if (v != null) actions.run("Updated", onDone = { editing = null }) { repo.updateWeight(e.copy(weightKg = v, notes = notes)) } }) { Text("Save", color = FD.Accent) } },
            dismissButton = { TextButton({ editing = null }) { Text("Cancel") } })
    }
    deleting?.let { e -> ConfirmDialog("Delete entry?", "${e.weightKg.fmt1()} kg on ${Dates.fmtDay(e.epochDay)} will be permanently deleted.", "Delete", { actions.run("Deleted") { repo.deleteWeight(e) } }, { deleting = null }, destructive = true) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddWeightScreen(startWithOcr: Boolean, back: () -> Unit) {
    val c = LocalContext.current.container
    val actions = rememberActions()
    var value by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var day by remember { mutableLongStateOf(Dates.today()) }
    var time by remember { mutableStateOf(LocalTime.now().withSecond(0).withNano(0)) }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var reading by remember { mutableStateOf<ScaleReading?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var ocrNote by remember { mutableStateOf<String?>(null) }
    var duplicate by remember { mutableStateOf<WeightEntry?>(null) }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }

    val picker = rememberImagePicker { uri ->
        photo = uri; scanning = true; ocrNote = null; reading = null
        actions.run(onDone = { scanning = false }) {
            try {
                val r = ai.readScale(uri)
                reading = r
                if (r != null) value = r.weightKg.fmt1() else ocrNote = "Couldn't read a weight from this photo. Enter it manually. (Tip: fill the frame with the display and avoid glare.)"
            } finally { scanning = false }
        }
    }
    LaunchedEffect(startWithOcr) { if (startWithOcr) picker.takePhoto() }

    fun save(allowDup: Boolean) {
        val kg = value.toDoubleOrNull() ?: run { actions.toast("Enter a weight"); return }
        actions.run(onDone = {}) {
            val path = photo?.let { images.importToPrivate(it, "weight") }
            val ts = Dates.date(day).atTime(time).atZone(Dates.zone).toInstant().toEpochMilli()
            when (val r = repo.addWeight(WeightEntry(weightKg = kg, epochDay = day, timestamp = ts, notes = notes.trim(), photoPath = path, source = if (reading != null) "ocr" else "manual"), allowDup)) {
                is FitRepository.SaveResult.PossibleDuplicate -> { images.delete(path); duplicate = r.existing }
                is FitRepository.SaveResult.Saved -> { images.clearCaptures(); back() }
            }
        }
    }

    ScreenScaffold("Add weight", back) {
        FDCard {
            Text("Read from scale photo", style = MaterialTheme.typography.titleMedium)
            Text("On-device text recognition reads the display. Nothing is uploaded unless you've enabled a cloud AI fallback.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            Spacer(Modifier.height(10.dp))
            ImageSourceButtons(picker)
            photo?.let {
                Spacer(Modifier.height(10.dp))
                AsyncImage(it, "Scale photo", Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
            }
            if (scanning) { Spacer(Modifier.height(8.dp)); LinearProgressIndicator(Modifier.fillMaxWidth(), color = FD.Accent) }
            reading?.let { r ->
                Spacer(Modifier.height(8.dp))
                val pct = (r.confidence * 100).toInt()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Badge("Detected ${r.weightKg.fmt1()} kg", FD.Accent); Spacer(Modifier.width(8.dp))
                    Badge("Confidence $pct%", if (pct >= 70) FD.Success else FD.Warning)
                }
                Text("Check the number below matches your scale and correct it if needed before saving.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
            ocrNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.Warning) }
        }
        NumberField(value, { value = it }, "Weight", Modifier.fillMaxWidth(), "kg", isError = value.isNotEmpty() && (value.toDoubleOrNull() ?: 0.0) !in 25.0..300.0)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton({ showDate = true }, Modifier.weight(1f).heightIn(min = 48.dp)) { Icon(Icons.Default.CalendarMonth, null); Spacer(Modifier.width(6.dp)); Text(Dates.relative(day), color = FD.Text) }
            OutlinedButton({ showTime = true }, Modifier.weight(1f).heightIn(min = 48.dp)) { Icon(Icons.Default.Schedule, null); Spacer(Modifier.width(6.dp)); Text(time.toString(), color = FD.Text) }
        }
        TextInput(notes, { notes = it }, "Notes (optional), e.g. after workout")
        PrimaryButton(if (reading != null) "Confirm & save" else "Save", { save(false) }, Modifier.fillMaxWidth(), enabled = value.toDoubleOrNull() != null)
        Disclaimer("Body weight naturally varies 0.5–1.5 kg day to day with water, food and salt. For consistent trends, weigh at the same time each day.")
    }
    if (showDate) {
        val st = rememberDatePickerState(Dates.startOfDayMillis(day) + 12 * 3_600_000, selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= System.currentTimeMillis() })
        DatePickerDialog({ showDate = false }, { TextButton({ st.selectedDateMillis?.let { day = it / 86_400_000 }; showDate = false }) { Text("OK", color = FD.Accent) } }) { DatePicker(st) }
    }
    if (showTime) {
        val st = rememberTimePickerState(time.hour, time.minute, true)
        AlertDialog({ showTime = false }, containerColor = FD.Card, confirmButton = { TextButton({ time = LocalTime.of(st.hour, st.minute); showTime = false }) { Text("OK", color = FD.Accent) } }, text = { TimePicker(st) })
    }
    duplicate?.let { d ->
        ConfirmDialog("Possible duplicate", "You recorded ${d.weightKg.fmt1()} kg at ${Dates.fmtTime(d.timestamp)}, less than 2 minutes ago. Save another measurement anyway?", "Save anyway", { save(true) }, { duplicate = null })
    }
}
