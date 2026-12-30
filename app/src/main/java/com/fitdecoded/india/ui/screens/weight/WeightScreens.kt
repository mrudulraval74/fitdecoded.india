package com.fitdecoded.india.ui.screens.weight

import com.fitdecoded.india.ui.i18n.Text
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.ai.ScaleReading
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.WeightEntry
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt1
import java.time.LocalTime

@Composable
fun WeightHistoryScreen(nav: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val entries by repo.weightDao.observeAll().collectAsStateWithLifecycle(emptyList())
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val wUnit = Units.weightUnit(unitSys)
    var period by remember { mutableIntStateOf(30) }
    var editing by remember { mutableStateOf<WeightEntry?>(null) }
    var deleting by remember { mutableStateOf<WeightEntry?>(null) }
    val actions = rememberActions()
    val today = Dates.today()
    val inPeriod = entries.filter { period == 0 || it.epochDay > today - period }.sortedBy { it.timestamp }

    ScreenScaffold("Weight", back, actions = {
        ShareButton("Share weight progress") {
            if (inPeriod.size < 2) null else {
                val first = inPeriod.first(); val last = inPeriod.last()
                val diff = last.weightKg - first.weightKg
                val days = (last.epochDay - first.epochDay).toInt().coerceAtLeast(1)
                val steady = kotlin.math.abs(diff) < 0.05
                val change = if (steady) "Steady" else (if (diff < 0) "−" else "+") + Units.fmtWeight(kotlin.math.abs(diff), unitSys)
                val weighIns = com.fitdecoded.india.backup.ShareCard.Stat("${inPeriod.size}", "Weigh-ins")
                val full = com.fitdecoded.india.backup.ShareCard(
                    com.fitdecoded.india.backup.ShareCard.Kind.STATS, "Progress", "My weight", change, "", if (steady) "weight for $days days" else "in $days days", stats = buildList {
                        add(com.fitdecoded.india.backup.ShareCard.Stat(Units.fmtWeight(first.weightKg, unitSys), "Started"))
                        add(com.fitdecoded.india.backup.ShareCard.Stat(Units.fmtWeight(last.weightKg, unitSys), "Now"))
                        add(weighIns)
                    },
                    picture = com.fitdecoded.india.R.drawable.hero_onboarding_setup, quotes = com.fitdecoded.india.backup.ShareQuotes.Theme.HABIT,
                    caption = if (steady) "Weight steady for $days days." else "$change in $days days. Slow and steady.", filePrefix = "fitdecoded_weight",
                )
                com.fitdecoded.india.backup.ShareCardFactory.progress(days, "of tracking my progress", com.fitdecoded.india.R.drawable.hero_onboarding_setup,
                    com.fitdecoded.india.backup.ShareCard.PrivateVersion("Show my weight", full), "fitdecoded_weight", listOf(weighIns))
            }
        }
    }) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_progress_transform,
            title = entries.firstOrNull()?.let { Units.fmtWeight(it.weightKg, unitSys) } ?: "No weigh-ins yet",
            subtitle = profile?.let { "Goal ${Units.fmtWeight(it.targetWeightKg, unitSys)}" } ?: "Log a weigh-in to see your trend",
            badge = "Weight",
            height = 104.dp,
        )
        PrimaryButton("Add weigh-in", { nav(R.weightAdd()) }, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
        val periods = listOf(7, 30, 90, 365, 0)
        ChoiceChips(periods, period, { if (it == 0) "All" else if (it == 365) "1 year" else "$it days" }, { period = it })
        // Swipe the chart sideways for a shorter / longer period.
        FDCard(Modifier.swipeTabs(periods, period) { period = it }) {
            LineChart(inPeriod.map { ChartPoint(it.epochDay + Dates.dateTime(it.timestamp).hour / 24.0, Units.kgToDisplay(it.weightKg, unitSys), Dates.fmtShort(it.epochDay)) },
                target = profile?.targetWeightKg?.let { Units.kgToDisplay(it, unitSys) }, unit = wUnit, description = "Weight trend")
        }
        if (inPeriod.isNotEmpty()) FDCard {
            val change = inPeriod.last().weightKg - inPeriod.first().weightKg
            KpiRow(3) {
                StatTile("Change", Units.fmtSignedWeight(change, unitSys).substringBefore(' '), Modifier, wUnit, sub = if (inPeriod.size < 2) "need 2+ entries" else null)
                StatTile("Lowest", Units.fmtWeight(inPeriod.minOf { it.weightKg }, unitSys, withUnit = false), Modifier, wUnit)
                StatTile("Highest", Units.fmtWeight(inPeriod.maxOf { it.weightKg }, unitSys, withUnit = false), Modifier, wUnit)
            }
            profile?.let { p ->
                Spacer(Modifier.height(10.dp))
                val cur = entries.first().weightKg
                // Same start as the Progress tab: the first weigh-in, falling back to the profile's starting weight.
                val startKg = entries.minByOrNull { it.timestamp }?.weightKg ?: p.startWeightKg
                val toGo = com.fitdecoded.india.domain.GoalText.line(p.targetWeightKg, cur, startKg) { Units.fmtWeight(it, unitSys) }.lowercase()
                Text("Goal progress: ${Units.fmtWeight(startKg, unitSys, false)} → ${Units.fmtWeight(cur, unitSys, false)} → ${Units.fmtWeight(p.targetWeightKg, unitSys)} ($toGo)",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
        }
        if (inPeriod.size >= 2) {
            SectionTitle("Weekly averages")
            FDCard {
                val weeks = inPeriod.groupBy { it.epochDay - Math.floorMod(it.epochDay + 3, 7) }.toSortedMap().entries.toList().takeLast(8)
                weeks.forEach { (wk, list) -> KeyValue("Week of ${Dates.fmtShort(wk)}", "${Units.fmtWeight(list.map { it.weightKg }.average(), unitSys)} · ${list.size} entr${if (list.size == 1) "y" else "ies"}") }
            }
            val months = inPeriod.groupBy { Dates.date(it.epochDay).withDayOfMonth(1) }.toSortedMap().entries.toList()
            if (months.size >= 2) {
                SectionTitle("Monthly averages")
                FDCard { months.takeLast(12).forEach { (m, list) -> KeyValue(m.month.name.lowercase().replaceFirstChar { it.uppercase() } + " " + m.year, Units.fmtWeight(list.map { it.weightKg }.average(), unitSys)) } }
            }
        }
        SectionTitle("History")
        if (entries.isEmpty()) EmptyState(Icons.Default.MonitorWeight, "No weight entries", "Add your weight manually or photograph your scale.")
        // Years of weigh-ins: build the newest first and load more on request, so the screen stays smooth.
        var shown by remember { mutableIntStateOf(30) }
        entries.take(shown).forEach { e -> key(e.id) {
            // Swiping opens the same "Delete entry?" dialog as the delete button.
            SwipeToDelete({ deleting = e }, confirm = false) {
            FDCard(onClick = { editing = e }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Units.fmtWeight(e.weightKg, unitSys), style = MaterialTheme.typography.titleMedium)
                        Text("${Dates.fmtDow(e.epochDay)} · ${Dates.fmtTime(e.timestamp)}" + (if (e.source == "ocr") " · from scale photo" else "") + (if (e.notes.isNotBlank()) " · ${e.notes}" else ""),
                            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                    if (e.photoPath != null) Icon(Icons.Default.Image, "Has photo", tint = FD.TextFaint)
                    IconButton({ deleting = e }) { Icon(Icons.Default.DeleteOutline, "Delete", tint = FD.TextFaint) }
                }
            }
            }
        } }
        if (entries.size > shown) SecondaryButton("Show more (${entries.size - shown} older)", { shown += 60 }, Modifier.fillMaxWidth())
    }
    editing?.let { e ->
        var value by remember(e.id, unitSys) { mutableStateOf(Units.fmtWeight(e.weightKg, unitSys, withUnit = false)) }
        var notes by remember(e.id) { mutableStateOf(e.notes) }
        var bigJump by remember(e.id) { mutableStateOf<com.fitdecoded.india.data.db.WeightEntry?>(null) }
        val shown0 = Units.fmtWeight(e.weightKg, unitSys, withUnit = false)
        fun update(kg: Double) = actions.run("Updated", onDone = { editing = null }) { repo.updateWeight(e.copy(weightKg = kg, notes = notes)) }
        fun typedKg() = if (value == shown0) e.weightKg else value.toDoubleOrNull()?.let { Units.displayToKg(it, unitSys) }
        AlertDialog(onDismissRequest = { editing = null }, containerColor = FD.Panel, title = { Text("Edit entry") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(value, { value = it }, "Weight", suffix = wUnit); TextInput(notes, { notes = it }, "Notes") } },
            confirmButton = { TextButton({ typedKg()?.let { v -> actions.run { val far = repo.bigChange(e.copy(weightKg = v)).takeIf { v != e.weightKg }; if (far != null) bigJump = far else update(v) } } }) { Text("Save", color = FD.Accent) } },
            dismissButton = { TextButton({ editing = null }) { Text("Cancel") } })
        bigJump?.let { d -> BigWeightChangeDialog(d, unitSys, { typedKg()?.let { update(it) } }, { bigJump = null }) }
    }
    deleting?.let { e -> ConfirmDialog("Delete entry?", "${Units.fmtWeight(e.weightKg, unitSys)} on ${Dates.fmtDay(e.epochDay)} will be permanently deleted.", "Delete", { actions.run("Deleted") { repo.deleteWeight(e) } }, { deleting = null }, destructive = true) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddWeightScreen(startWithOcr: Boolean, back: () -> Unit) {
    val c = LocalContext.current.container
    val actions = rememberActions()
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val wUnit = Units.weightUnit(unitSys)
    var value by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var day by remember { mutableLongStateOf(Dates.today()) }
    var time by remember { mutableStateOf(LocalTime.now().withSecond(0).withNano(0)) }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var reading by remember { mutableStateOf<ScaleReading?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var filled by remember { mutableStateOf("") } // what the last photo put in the box
    var ocrNote by remember { mutableStateOf<String?>(null) }
    var duplicate by remember { mutableStateOf<WeightEntry?>(null) }
    var bigChange by remember { mutableStateOf<com.fitdecoded.india.data.db.WeightEntry?>(null) }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }

    val picker = rememberImagePicker { uri ->
        photo = uri; scanning = true; ocrNote = null; reading = null
        // A number from the previous photo must not stay when this one can't be read; a typed number does.
        if (value == filled) value = ""
        filled = ""
        actions.run(onDone = { scanning = false }) {
            try {
                val res = ai.readScaleDetailed(uri)
                reading = res.reading
                if (res.reading != null) {
                    value = fmtScaleWeight(Units.kgToDisplay(res.reading.weightKg, unitSys))
                    filled = value
                    ocrNote = res.hint
                } else {
                    ocrNote = res.hint ?: "Couldn't read a weight from this photo. Enter it manually. (Tip: fill the frame with the display and avoid glare.)"
                }
            } finally { scanning = false }
        }
    }
    LaunchedEffect(startWithOcr) { if (startWithOcr) picker.takePhoto() }

    fun save(allowDup: Boolean) {
        val raw = value.toDoubleOrNull() ?: run { actions.toast("Enter a weight"); return }
        val kg = Units.displayToKg(raw, unitSys)
        actions.run(onDone = {}) {
            val path = photo?.let { images.importToPrivate(it, "weight") }
            val ts = Dates.date(day).atTime(time).atZone(Dates.zone).toInstant().toEpochMilli()
            when (val r = repo.addWeight(WeightEntry(weightKg = kg, epochDay = day, timestamp = ts, notes = notes.trim(), photoPath = path, source = if (reading != null) "ocr" else "manual"), allowDup)) {
                is FitRepository.SaveResult.PossibleDuplicate -> { images.delete(path); duplicate = r.existing }
                is FitRepository.SaveResult.BigChange -> { images.delete(path); bigChange = r.existing }
                is FitRepository.SaveResult.Saved -> { images.clearCaptures(); back() }
            }
        }
    }

    ScreenScaffold("Add weight", back) {
        if (photo == null) {
            FDHeroBanner(
                imageRes = AppR.drawable.hero_onboarding_setup,
                title = "Log a weigh-in",
                subtitle = "Type it, or snap your scale and we read it",
                badge = "Weigh-in",
                height = 100.dp,
            )
        }
        FDCard {
            Text("Read from scale photo", style = MaterialTheme.typography.titleMedium)
            Text("On-device text recognition reads the display. Nothing is uploaded unless you've turned on Allow AI features in Settings.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            Spacer(Modifier.height(10.dp))
            ImageSourceButtons(picker)
            photo?.let {
                Spacer(Modifier.height(10.dp))
                AsyncImage(it, "Scale photo", Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit)
            }
            if (scanning) { Spacer(Modifier.height(8.dp)); InlineLoader() }
            reading?.let { r ->
                Spacer(Modifier.height(8.dp))
                val pct = (r.confidence * 100).toInt()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Badge("Detected ${fmtScaleWeight(Units.kgToDisplay(r.weightKg, unitSys))} $wUnit", FD.Accent); Spacer(Modifier.width(8.dp))
                    Badge("Confidence $pct%", if (pct >= 70) FD.Success else FD.Warning)
                }
                Text("Check the number below matches your scale and correct it if needed before saving.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                if (r.method == "ai") Text("AI-assisted reading may be wrong. Confirm it against the scale display before saving.", style = MaterialTheme.typography.bodySmall, color = FD.Warning)
            }
            ocrNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.Warning) }
        }
        val parsedKg = value.toDoubleOrNull()?.let { Units.displayToKg(it, unitSys) } ?: 0.0
        // The keyboard covers the Save button, so its ✓ key saves too.
        // The cursor starts in the weight box, so logging a weight is + › Weight › type › Save (FIT-53). Not when the page
        // opens on the scale camera, which needs the screen first.
        val weightFocus = remember { androidx.compose.ui.focus.FocusRequester() }
        LaunchedEffect(Unit) { if (!startWithOcr) runCatching { weightFocus.requestFocus() } }
        NumberField(value, { value = it }, "Weight", Modifier.fillMaxWidth().focusRequester(weightFocus), wUnit, isError = value.isNotEmpty() && parsedKg !in 25.0..300.0,
            onImeAction = { if (value.toDoubleOrNull() != null) save(false) })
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
        AlertDialog({ showTime = false }, containerColor = FD.Panel, confirmButton = { TextButton({ time = LocalTime.of(st.hour, st.minute); showTime = false }) { Text("OK", color = FD.Accent) } }, text = { TimePicker(st) })
    }
    bigChange?.let { d -> BigWeightChangeDialog(d, unitSys, { save(true) }, { bigChange = null }) }
    duplicate?.let { d ->
        ConfirmDialog("Possible duplicate", "You recorded ${Units.fmtWeight(d.weightKg, unitSys)} at ${Dates.fmtTime(d.timestamp)}, less than 2 minutes ago. Save another measurement anyway?", "Save anyway", { save(true) }, { duplicate = null })
    }
}

@Composable
private fun BigWeightChangeDialog(near: com.fitdecoded.india.data.db.WeightEntry, unitSys: String?, onSave: () -> Unit, onDismiss: () -> Unit) =
    ConfirmDialog("Is this weight right?", "It's a big change from ${Units.fmtWeight(near.weightKg, unitSys)} on ${Dates.fmtDay(near.epochDay)}.", "Save anyway", onSave, onDismiss)

private fun fmtScaleWeight(v: Double): String {
    val hundredths = kotlin.math.round(v * 100.0).toLong()
    return when {
        hundredths % 100L == 0L -> (hundredths / 100L).toString()
        hundredths % 10L == 0L -> String.format(java.util.Locale.US, "%.1f", hundredths / 100.0)
        else -> String.format(java.util.Locale.US, "%.2f", hundredths / 100.0)
    }
}
