package com.fitdecoded.india.ui.screens.progress

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.fitdecoded.india.backup.Exporter
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.BodyMeasurement
import com.fitdecoded.india.data.db.ProgressPhoto
import com.fitdecoded.india.domain.Analytics
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.fmt1
import java.io.File

@Composable
fun ProgressScreen(nav: (String) -> Unit) {
    val repo = LocalContext.current.container.repo
    val weights by repo.weightDao.observeAll().collectAsStateWithLifecycle(emptyList())
    val measurements by repo.bodyDao.observeMeasurements().collectAsStateWithLifecycle(emptyList())
    val photos by repo.bodyDao.observePhotos().collectAsStateWithLifecycle(emptyList())
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    Column(Modifier.fillMaxSize().verticalScrollSafe().padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("PROGRESS", style = MaterialTheme.typography.headlineMedium)
        SectionTitle("Weight", action = "Open", onAction = { nav(R.WEIGHT) })
        FDCard(onClick = { nav(R.WEIGHT) }) {
            val pts = weights.sortedBy { it.timestamp }.takeLast(90).map { ChartPoint(it.epochDay.toDouble(), it.weightKg, Dates.fmtShort(it.epochDay)) }
            LineChart(pts, target = profile?.targetWeightKg, unit = "kg", description = "Weight trend")
        }
        SectionTitle("Measurements", action = "Open", onAction = { nav(R.MEASUREMENTS) })
        FDCard(onClick = { nav(R.MEASUREMENTS) }) {
            if (measurements.isEmpty()) EmptyState(Icons.Default.Straighten, "No measurements yet", "Track chest, waist, arms and more to see changes the scale can't show.")
            else {
                val latest = measurements.first(); val first = measurements.last()
                Text("Latest: ${Dates.fmtDay(latest.epochDay)}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Analytics.MEASUREMENT_FIELDS.mapNotNull { (l, g) -> g(latest)?.let { v -> Triple(l, v, g(first)) } }.take(6).forEach { (l, v, f) ->
                    KeyValue(l, "${v.fmt1()} cm" + if (f != null && measurements.size > 1) "  (${(v - f).let { (if (it > 0) "+" else "") + it.fmt1() }})" else "")
                }
            }
        }
        SectionTitle("Transformation photos", action = "Open", onAction = { nav(R.PHOTOS) })
        FDCard(onClick = { nav(R.PHOTOS) }) {
            if (photos.isEmpty()) EmptyState(Icons.Default.PhotoCamera, "No photos yet", "Photos are stored privately inside the app, never in your gallery.")
            else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                photos.take(4).forEach { p -> AsyncImage(File(p.filePath), "Progress photo ${p.pose}", Modifier.weight(1f).aspectRatio(0.75f).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop) }
            }
        }
        SectionTitle("Reports")
        FDCard(onClick = { nav(R.REPORTS) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Assessment, null, tint = FD.Accent); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) { Text("Daily, weekly, monthly & yearly reports", style = MaterialTheme.typography.titleSmall); Text("Weight, nutrition, training, lifestyle and body changes, with PDF & CSV export", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) }
            }
        }
    }
}

@Composable
fun MeasurementsScreen(back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val list by repo.bodyDao.observeMeasurements().collectAsStateWithLifecycle(emptyList())
    var editing by remember { mutableStateOf<BodyMeasurement?>(null) }
    var deleting by remember { mutableStateOf<BodyMeasurement?>(null) }
    var chartField by remember { mutableStateOf("Waist") }
    ScreenScaffold("Body measurements", back, fab = {
        ExtendedFloatingActionButton(onClick = { editing = BodyMeasurement(epochDay = Dates.today()) }, containerColor = FD.Accent, contentColor = FD.OnAccent, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Measure") })
    }) {
        if (list.isEmpty()) { EmptyState(Icons.Default.Straighten, "No measurements", "Measure in the morning, relaxed, with a soft tape. Use the same spot each time."); return@ScreenScaffold }
        ChoiceChips(Analytics.MEASUREMENT_FIELDS.map { it.first }, chartField, { it }, { chartField = it })
        FDCard {
            val getter = Analytics.MEASUREMENT_FIELDS.first { it.first == chartField }.second
            LineChart(list.sortedBy { it.epochDay }.mapNotNull { m -> getter(m)?.let { ChartPoint(m.epochDay.toDouble(), it, Dates.fmtShort(m.epochDay)) } }, unit = "cm", description = "$chartField trend")
        }
        if (list.size >= 2) {
            SectionTitle("First vs latest")
            FDCard {
                val first = list.last(); val last = list.first()
                Text("${Dates.fmtDay(first.epochDay)} → ${Dates.fmtDay(last.epochDay)}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Analytics.MEASUREMENT_FIELDS.forEach { (l, g) ->
                    val a = g(first); val b = g(last)
                    if (a != null && b != null) KeyValue(l, "${a.fmt1()} → ${b.fmt1()} cm (${(b - a).let { (if (it > 0) "+" else "") + it.fmt1() }})")
                }
            }
        }
        SectionTitle("History")
        list.forEach { m ->
            FDCard(onClick = { editing = m }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Dates.fmtDay(m.epochDay), style = MaterialTheme.typography.titleSmall)
                        Text(Analytics.MEASUREMENT_FIELDS.mapNotNull { (l, g) -> g(m)?.let { "$l ${it.fmt1()}" } }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                    IconButton({ deleting = m }) { Icon(Icons.Default.DeleteOutline, "Delete", tint = FD.TextFaint) }
                }
            }
        }
    }
    editing?.let { m -> MeasurementDialog(m, { editing = null }) { actions.run("Saved", onDone = { editing = null }) { repo.saveMeasurement(it) } } }
    deleting?.let { m -> ConfirmDialog("Delete measurement?", "Entry from ${Dates.fmtDay(m.epochDay)} will be deleted.", "Delete", { actions.run("Deleted") { repo.bodyDao.deleteMeasurement(m) } }, { deleting = null }, destructive = true) }
}

@Composable
private fun MeasurementDialog(m: BodyMeasurement, onDismiss: () -> Unit, onSave: (BodyMeasurement) -> Unit) {
    val keys = Analytics.MEASUREMENT_FIELDS.map { it.first }
    val values = remember { mutableStateMapOf<String, String>().apply { Analytics.MEASUREMENT_FIELDS.forEach { (l, g) -> put(l, g(m)?.fmt1() ?: "") } } }
    var notes by remember { mutableStateOf(m.notes) }
    AlertDialog(onDismiss, containerColor = FD.Card, title = { Text(if (m.id == 0L) "New measurements" else "Edit measurements") }, text = {
        Column(Modifier.heightIn(max = 460.dp).verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Leave blank anything you didn't measure.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
            keys.chunked(2).forEach { pair -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { pair.forEach { k -> NumberField(values[k] ?: "", { values[k] = it }, k, Modifier.weight(1f), "cm") } } }
            TextInput(notes, { notes = it }, "Notes")
        }
    }, confirmButton = { TextButton({
        fun v(k: String) = values[k]?.toDoubleOrNull()
        onSave(m.copy(chest = v("Chest"), waist = v("Waist"), abdomen = v("Abdomen"), shoulders = v("Shoulders"), leftArm = v("Left arm"), rightArm = v("Right arm"),
            leftForearm = v("Left forearm"), rightForearm = v("Right forearm"), leftThigh = v("Left thigh"), rightThigh = v("Right thigh"), leftCalf = v("Left calf"), rightCalf = v("Right calf"), notes = notes))
    }) { Text("Save", color = FD.Accent) } }, dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}

val POSES = listOf("front", "back", "left", "right", "custom")

@Composable
fun PhotosScreen(nav: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current.container
    val actions = rememberActions()
    val photos by c.repo.bodyDao.observePhotos().collectAsStateWithLifecycle(emptyList())
    var pose by remember { mutableStateOf("front") }
    var viewing by remember { mutableStateOf<ProgressPhoto?>(null) }
    var deleting by remember { mutableStateOf<ProgressPhoto?>(null) }
    val picker = rememberImagePicker { uri: Uri ->
        actions.run("Photo saved privately") {
            val path = images.importToPrivate(uri, "progress", maxDim = 2000) ?: throw com.fitdecoded.india.data.repo.ValidationException("Couldn't save the photo")
            repo.bodyDao.insertPhoto(ProgressPhoto(epochDay = Dates.today(), pose = pose, filePath = path))
            images.clearCaptures()
        }
    }
    ScreenScaffold("Transformation photos", back, actions = { if (photos.size >= 2) IconButton({ nav(R.COMPARE) }) { Icon(Icons.Default.Compare, "Compare photos", tint = FD.Accent) } }) {
        Disclaimer("Photos are stored only inside FitDecoded's private storage: not in your gallery, not backed up to the cloud. They're included in your own encrypted backups if you choose.")
        Text("Pose for the next photo", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        ChoiceChips(POSES, pose, { it.replaceFirstChar { c -> c.uppercase() } }, { pose = it })
        ImageSourceButtons(picker)
        if (photos.size >= 2) PrimaryButton("Before & after comparison", { nav(R.COMPARE) }, Modifier.fillMaxWidth(), icon = Icons.Default.Compare)
        if (photos.isEmpty()) EmptyState(Icons.Default.PhotoCamera, "No photos yet", "Same light, same spot, same time of day makes comparisons meaningful.")
        photos.groupBy { Dates.date(it.epochDay).withDayOfMonth(1) }.forEach { (m, list) ->
            SectionTitle("${m.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${m.year}")
            list.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { p ->
                        Box(Modifier.weight(1f)) {
                            AsyncImage(File(p.filePath), "${p.pose} photo ${Dates.fmtDay(p.epochDay)}", Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                            Surface(Modifier.align(Alignment.BottomStart).padding(4.dp), color = FD.Bg.copy(alpha = 0.7f), shape = RoundedCornerShape(6.dp)) { Text("${p.pose} · ${Dates.fmtShort(p.epochDay)}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(4.dp)) }
                            Surface(onClick = { viewing = p }, modifier = Modifier.matchParentSize(), color = androidx.compose.ui.graphics.Color.Transparent) {}
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    viewing?.let { p ->
        AlertDialog({ viewing = null }, containerColor = FD.Card, title = { Text("${p.pose.replaceFirstChar { it.uppercase() }} · ${Dates.fmtDay(p.epochDay)}") },
            text = { AsyncImage(File(p.filePath), "Progress photo", Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit) },
            confirmButton = { TextButton({ viewing = null }) { Text("Close") } }, dismissButton = { TextButton({ deleting = p; viewing = null }) { Text("Delete", color = FD.Error) } })
    }
    deleting?.let { p -> ConfirmDialog("Delete photo?", "The photo file is permanently erased from the device.", "Delete", { actions.run("Photo deleted") { repo.deletePhoto(p) } }, { deleting = null }, destructive = true) }
}

@Composable
fun CompareScreen(back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val photos by repo.bodyDao.observePhotos().collectAsStateWithLifecycle(emptyList())
    var pose by remember { mutableStateOf("front") }
    val ofPose = photos.filter { it.pose == pose }.sortedBy { it.epochDay }
    var beforeIdx by remember(pose, ofPose.size) { mutableIntStateOf(0) }
    var afterIdx by remember(pose, ofPose.size) { mutableIntStateOf((ofPose.size - 1).coerceAtLeast(0)) }
    var slider by remember { mutableFloatStateOf(0.5f) }
    ScreenScaffold("Before & after", back) {
        ChoiceChips(POSES, pose, { it.replaceFirstChar { c -> c.uppercase() } }, { pose = it })
        if (ofPose.size < 2) { EmptyState(Icons.Default.Compare, "Need two $pose photos", "Take at least two photos with the same pose on different days."); return@ScreenScaffold }
        val before = ofPose[beforeIdx.coerceIn(0, ofPose.lastIndex)]; val after = ofPose[afterIdx.coerceIn(0, ofPose.lastIndex)]
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(before to "Before", after to "After").forEach { (p, label) ->
                Column(Modifier.weight(1f)) {
                    AsyncImage(File(p.filePath), "$label photo", Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                    Text("$label · ${Dates.fmtDay(p.epochDay)}", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                }
            }
        }
        Text("Days apart: ${after.epochDay - before.epochDay}", color = FD.Accent)
        SectionTitle("Overlay")
        Box(Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(12.dp))) {
            AsyncImage(File(before.filePath), "Before", Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            AsyncImage(File(after.filePath), "After", Modifier.matchParentSize(), contentScale = ContentScale.Crop, alpha = slider)
        }
        Slider(slider, { slider = it }, colors = SliderDefaults.colors(thumbColor = FD.Accent, activeTrackColor = FD.Accent))
        Text("Before date", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        ChoiceChips(ofPose.indices.toList(), beforeIdx, { Dates.fmtShort(ofPose[it].epochDay) }, { beforeIdx = it })
        Text("After date", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        ChoiceChips(ofPose.indices.toList(), afterIdx, { Dates.fmtShort(ofPose[it].epochDay) }, { afterIdx = it })
        Disclaimer("Photos show visual change only. Lighting, posture and pump affect appearance. FitDecoded doesn't estimate body-fat % or muscle mass from photos.")
    }
}

@Composable
fun ReportsScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val actions = rememberActions()
    var period by remember { mutableStateOf("week") }
    var report by remember { mutableStateOf<Analytics.Report?>(null) }
    LaunchedEffect(period) {
        val t = Dates.today(); val d = Dates.date(t)
        val from = when (period) {
            "day" -> t; "week" -> t - Math.floorMod(t + 3, 7); "month" -> d.withDayOfMonth(1).toEpochDay(); else -> d.withDayOfYear(1).toEpochDay()
        }
        report = Analytics(c.repo).report(from, t)
    }
    ScreenScaffold("Reports", back) {
        ChoiceChips(listOf("day", "week", "month", "year"), period, { mapOf("day" to "Today", "week" to "This week", "month" to "This month", "year" to "This year")[it]!! }, { period = it })
        val r = report ?: run { LinearProgressIndicator(Modifier.fillMaxWidth(), color = FD.Accent); return@ScreenScaffold }
        Text("${Dates.fmtDay(r.from)} – ${Dates.fmtDay(r.to)}", color = FD.TextMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Export PDF", { actions.run { shareFile(ctx, Exporter(ctx, repo).exportPdf(r, "Progress report (${period})"), "application/pdf", "Share report") } }, Modifier.weight(1f), icon = Icons.Default.PictureAsPdf)
            SecondaryButton("Export CSV", { actions.run { shareFile(ctx, Exporter(ctx, repo).exportCsv(), "application/zip", "Export data") } }, Modifier.weight(1f), icon = Icons.Default.TableChart)
        }
        SectionTitle("Weight")
        FDCard {
            r.weight.start?.let { KeyValue("Starting weight", "${it.weightKg.fmt1()} kg (${Dates.fmtShort(it.epochDay)})") }
            r.weight.current?.let { KeyValue("Current weight", "${it.weightKg.fmt1()} kg") }
            r.weight.target?.let { KeyValue("Target weight", "${it.fmt1()} kg") }
            KeyValue("Change in period", r.weight.netChange?.let { (if (it > 0) "+" else "") + it.fmt1() + " kg" } ?: "Not enough entries")
            r.weight.weeklyRate?.let { KeyValue("Trend", (if (it > 0) "+" else "") + it.fmt1() + " kg/week") }
        }
        SectionTitle("Nutrition")
        FDCard {
            if (r.nutrition.daysLogged == 0) Text("No food logged in this period.", color = FD.TextFaint) else {
                KeyValue("Days logged", "${r.nutrition.daysLogged}")
                KeyValue("Avg calories", "${r.nutrition.avgKcal!!.fmt0()} kcal"); KeyValue("Avg protein", "${r.nutrition.avgProtein!!.fmt0()} g")
                KeyValue("Calorie target met", "${r.nutrition.calorieTargetDays} days"); KeyValue("Protein target met", "${r.nutrition.proteinTargetDays} days")
                Spacer(Modifier.height(8.dp)); MacroDonut(r.nutrition.avgProtein!!, r.nutrition.avgCarbs!!, r.nutrition.avgFat!!)
            }
        }
        SectionTitle("Training")
        FDCard {
            if (r.workouts.sessions == 0) Text("No completed workouts in this period.", color = FD.TextFaint) else {
                KeyValue("Sessions", "${r.workouts.sessions}"); KeyValue("Active time", "${r.workouts.totalMinutes} min")
                KeyValue("Working sets", "${r.workouts.totalSets}"); KeyValue("Total volume", "${r.workouts.totalVolume.fmt0()} kg"); KeyValue("Personal records", "${r.workouts.newRecords.size}")
                Spacer(Modifier.height(8.dp)); Text("Sets by muscle group", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                BarChart(r.workouts.muscleSets.entries.take(8).map { Bar(it.key.take(5), it.value.toDouble()) }, height = 110.dp)
            }
        }
        SectionTitle("Lifestyle")
        FDCard {
            KeyValue("Water", r.lifestyle.avgWaterMl?.let { "avg ${it.fmt0()} ml (${r.lifestyle.waterDays} days)" } ?: "No data")
            KeyValue("Sleep", r.lifestyle.avgSleepHours?.let { "avg ${it.fmt1()} h (${r.lifestyle.sleepDays} nights)" } ?: "No data")
            KeyValue("Steps", r.lifestyle.totalSteps?.toString() ?: "No data"); KeyValue("Active minutes", r.lifestyle.activeMinutes?.toString() ?: "No data")
            KeyValue("Recovery", r.lifestyle.avgRecovery?.let { "avg ${it.fmt1()}/5" } ?: "No data")
        }
        SectionTitle("Transformation")
        FDCard {
            if (r.measurements.isEmpty()) Text("Fewer than two measurement entries in this period.", color = FD.TextFaint)
            r.measurements.forEach { KeyValue(it.label, "${it.first.fmt1()} → ${it.last.fmt1()} cm") }
            KeyValue("Progress photos", "${r.photoCount}")
        }
    }
}
