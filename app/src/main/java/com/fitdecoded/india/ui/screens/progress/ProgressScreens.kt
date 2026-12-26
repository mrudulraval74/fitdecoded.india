package com.fitdecoded.india.ui.screens.progress

import com.fitdecoded.india.ui.i18n.Text
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.shadow
import com.fitdecoded.india.domain.BodyCalculator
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.backup.Exporter
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.BodyMeasurement
import com.fitdecoded.india.data.db.ProgressPhoto
import com.fitdecoded.india.domain.Analytics
import com.fitdecoded.india.domain.DailyLog
import com.fitdecoded.india.domain.ReportPeriod
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.fmt1
import java.io.File

private enum class Period(val label: String, val days: Long?) { W("7D", 7), M("30D", 30), Q("90D", 90), Y("1Y", 365), ALL("All", null) }

/**
 * Progress hub: one place for every tracked detail (weight, body, photos, training, nutrition, lifestyle),
 * with obvious actions to log weight, upload a photo, measure and compare.
 */
@Composable
fun ProgressScreen(nav: (String) -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val actions = rememberActions()
    val weights by repo.weightDao.observeAll().collectAsStateWithLifecycle(emptyList())
    val measurements by repo.bodyDao.observeMeasurements().collectAsStateWithLifecycle(emptyList())
    val photos by repo.bodyDao.observePhotos().collectAsStateWithLifecycle(emptyList())
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    val targets by repo.targets.collectAsStateWithLifecycle(null)
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val wUnit = Units.weightUnit(unitSys)
    val lUnit = Units.lengthUnit(unitSys)
    var period by rememberSaveable { mutableStateOf(Period.M) }
    var progressTab by rememberSaveable { mutableStateOf("Overview") }
    var showAllMeasures by rememberSaveable { mutableStateOf(false) }
    var report by remember { mutableStateOf<Analytics.Report?>(null) }
    var addingPhoto by remember { mutableStateOf(false) }
    var pose by remember { mutableStateOf("front") }

    val today = Dates.today()
    val from = period.days?.let { today - it + 1 } ?: (weights.minOfOrNull { it.epochDay } ?: today).coerceAtMost(today - 6)
    LaunchedEffect(period, weights.size, measurements.size, photos.size) { report = Analytics(repo).report(from, today) }

    val picker = rememberImagePicker { uri: Uri ->
        actions.run("Photo saved. Tap it to see tracking and analysis") {
            val path = images.importToPrivate(uri, "progress", maxDim = 2000) ?: throw com.fitdecoded.india.data.repo.ValidationException("Couldn't save the photo")
            repo.bodyDao.insertPhoto(ProgressPhoto(epochDay = Dates.today(), pose = pose, filePath = path))
            images.clearCaptures()
        }
        addingPhoto = false
    }

    Column(Modifier.fillMaxSize().swipeTabs(listOf("Overview", "Body & Photos", "Performance"), progressTab) { progressTab = it }.verticalScrollSafe().padding(bottom = 110.dp)) {
        FDHeroHeader(
            imageRes = AppR.drawable.hero_progress_transform,
            title = "Your progress",
            height = 250.dp,
            actions = {
                com.fitdecoded.india.ui.components.MoreMenu(listOf(
                    com.fitdecoded.india.ui.components.MenuEntry("Progress photos", Icons.Default.PhotoLibrary) { nav(R.PHOTOS) },
                ), onHero = true)
            },
        ) {
            val now = weights.maxByOrNull { it.timestamp }
            val first = weights.minByOrNull { it.timestamp }
            if (now == null) {
                HeroEyebrow("Body transformation")
                Text("Every change you've logged, in one place", style = MaterialTheme.typography.headlineSmall)
            } else {
                HeroEyebrow("Weight now")
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(Units.fmtWeight(now.weightKg, unitSys, withUnit = false), style = MaterialTheme.typography.displaySmall, fontSize = 44.sp)
                    Text(" $wUnit", style = MaterialTheme.typography.titleMedium, color = FD.TextMuted, modifier = Modifier.padding(bottom = 6.dp))
                    Spacer(Modifier.weight(1f))
                    if (first != null && first.id != now.id) {
                        val d = now.weightKg - first.weightKg
                        Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp), color = FD.Accent2.copy(alpha = 0.16f), modifier = Modifier.padding(bottom = 6.dp)) {
                            Text(Units.fmtSignedWeight(d, unitSys) + " overall", color = FD.Accent2, style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
            }
        }
    Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {

        // Quick actions: one row, always visible. All photos and Before & after are in Body & Photos below.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickAction(Icons.Default.MonitorWeight, "Log weight", Modifier.weight(1f)) { nav(R.weightAdd()) }
            QuickAction(Icons.Default.AddAPhoto, "Add photo", Modifier.weight(1f)) { addingPhoto = true }
            QuickAction(Icons.Default.Straighten, "Measure", Modifier.weight(1f), pro = true) { nav(R.MEASUREMENTS) }
            QuickAction(Icons.Default.Assessment, "Reports", Modifier.weight(1f), pro = true) { nav(R.REPORTS) }
        }

        SegmentBar(listOf("Overview", "Body & Photos", "Performance"), progressTab, { it }, { progressTab = it })
        ChoiceChips(Period.entries, period, { it.label }, { period = it })

        val r = report
        val current = weights.maxByOrNull { it.timestamp }
        val start = weights.minByOrNull { it.timestamp }

        if (progressTab == "Overview") {
            // ---------- Body transformation hero ----------
            val startKgHero = start?.weightKg ?: current?.weightKg ?: 0.0
            val heroSub = if (current == null) "Log your weigh-ins & trend to visualize body transformation" else "${Units.fmtWeight(current.weightKg, unitSys)} · ${Units.fmtSignedWeight(current.weightKg - startKgHero, unitSys)} overall"
            FDCard(padding = 18.dp) {
                Text("Body transformation", style = MaterialTheme.typography.titleLarge)
                Text(heroSub, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Spacer(Modifier.height(12.dp))
                if (current == null) {
                    EmptyState(Icons.Default.MonitorWeight, "No weigh-ins yet", "Log your weight to see your transformation here.", action = "Log weight", onAction = { nav(R.weightAdd()) })
                } else {
                    val target = profile?.targetWeightKg
                    val startKg = start?.weightKg ?: current.weightKg
                    val totalNeeded = target?.let { it - startKg }
                    val done = current.weightKg - startKg
                    val pct = if (totalNeeded != null && kotlin.math.abs(totalNeeded) > 0.05) (done / totalNeeded).toFloat().coerceIn(0f, 1f) else 0f
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProgressRing(pct, size = 112.dp, stroke = 11.dp) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(Units.fmtWeight(current.weightKg, unitSys, withUnit = false), style = MaterialTheme.typography.titleLarge)
                                Text("$wUnit now", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            KeyValue("Start", Units.fmtWeight(startKg, unitSys))
                            KeyValue("Target", target?.let { Units.fmtWeight(it, unitSys) } ?: "Not set")
                            KeyValue("Change", Units.fmtSignedWeight(done, unitSys))
                            if (target != null) KeyValue("To go", Units.fmtWeight(kotlin.math.abs(target - current.weightKg), unitSys))
                            Text(if (target != null) "${(pct * 100).toInt()}% of the way to your target" else "Set a target in Profile to track %",
                                style = MaterialTheme.typography.bodySmall, color = FD.Accent)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    val w = r?.weight
                    val bmi = profile?.heightCm?.let { BodyCalculator.bmi(current.weightKg, it) }
                    val trendPts = remember(weights) { com.fitdecoded.india.domain.BodyTrends.trend(weights.map { com.fitdecoded.india.domain.BodyTrends.Point(it.epochDay, it.weightKg) }) }
                    val trendNow = trendPts.lastOrNull()?.kg
                    val rate = remember(trendPts) { com.fitdecoded.india.domain.BodyTrends.weeklyRate(trendPts) }
                    val eta = if (trendNow != null && target != null) com.fitdecoded.india.domain.BodyTrends.etaDay(trendNow, target, rate, today) else null
                    // The smoothed trend and goal date are free: they bring people back to weigh in every day.
                    KpiRow(4) {
                        StatTile("Trend weight", trendNow?.let { Units.fmtWeight(it, unitSys, withUnit = false) } ?: "–", Modifier, wUnit, sub = "smoothed")
                        StatTile("Goal date", eta?.let { if (it <= today) "Reached" else Dates.fmtShort(it) } ?: "–", Modifier,
                            sub = when {
                                target == null -> "set a target"
                                rate == null -> "needs 1+ week"
                                eta != null -> "${Units.fmtSignedWeight(rate, unitSys)}/wk"
                                // No date: say why, without calling good progress "off track".
                                kotlin.math.abs(rate) < 0.02 -> "trend is flat this week"
                                trendNow != null && (target - trendNow) * rate < 0 -> "trend moving away"
                                else -> "too far to estimate"
                            },
                            accent = if (eta != null) FD.Accent else FD.Text)
                        StatTile("Period change", w?.netChange?.let { Units.fmtSignedWeight(it, unitSys).substringBefore(' ') } ?: "–", Modifier, wUnit)
                        StatTile("BMI", bmi?.fmt1() ?: "–", Modifier, sub = bmi?.let { BodyCalculator.bmiCategory(it) })
                    }
                    Spacer(Modifier.height(12.dp))
                    val pts = (r?.weight?.entries ?: emptyList()).sortedBy { it.timestamp }.map { ChartPoint(it.epochDay.toDouble(), Units.kgToDisplay(it.weightKg, unitSys), Dates.fmtShort(it.epochDay)) }
                    val ewmaChartPts = remember(pts, trendPts, unitSys) {
                        val minD = pts.firstOrNull()?.x ?: Double.MAX_VALUE
                        trendPts.filter { it.epochDay.toDouble() >= minD }.map { ChartPoint(it.epochDay.toDouble(), Units.kgToDisplay(it.kg, unitSys), Dates.fmtShort(it.epochDay)) }
                    }
                    LineChart(pts, height = 140.dp, target = target?.let { Units.kgToDisplay(it, unitSys) }, unit = wUnit, description = "Weight trend", secondaryPoints = ewmaChartPts, secondaryLabel = "Trend")
                    TextButton({ nav(R.WEIGHT) }) { Text("All ${weights.size} weigh-ins →", color = FD.Accent) }
                }
            }
        }

        if (progressTab == "Body & Photos") {
            // ---------- Photos ----------
            FDCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("TRANSFORMATION PHOTOS", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                        Text("${photos.size} photo${if (photos.size == 1) "" else "s"} · private to this phone", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    }
                    TextButton({ nav(R.PHOTOS) }) { Text("All →", color = FD.Accent) }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.width(96.dp).aspectRatio(0.75f).glass(RoundedCornerShape(16.dp), strong = true).clickable { addingPhoto = true }, contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.AddAPhoto, null, tint = FD.Accent, modifier = Modifier.size(28.dp))
                            Text("Add photo", style = MaterialTheme.typography.labelSmall, color = FD.Text)
                        }
                    }
                    photos.take(12).forEach { p ->
                        Box(Modifier.width(96.dp).aspectRatio(0.75f).clip(RoundedCornerShape(16.dp)).clickable { nav(R.photo(p.id)) }) {
                            AsyncImage(File(p.filePath), "${p.pose} photo ${Dates.fmtDay(p.epochDay)}", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            Text("${p.pose} · ${Dates.fmtShort(p.epochDay)}", style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().background(FD.Bg.copy(alpha = 0.6f)).padding(4.dp))
                        }
                    }
                }
                if (photos.size >= 2) {
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton("Before & after comparison", { nav(R.COMPARE) }, Modifier.fillMaxWidth(), icon = Icons.Default.Compare)
                }
            }

            // ---------- Body measurements ----------
            FDCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("BODY MEASUREMENTS", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                        Text(measurements.firstOrNull()?.let { "Latest ${Dates.fmtDay(it.epochDay)} · ${measurements.size} entries" } ?: "Nothing measured yet", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    }
                    TextButton({ nav(R.MEASUREMENTS) }) { Text(if (measurements.isEmpty()) "Measure →" else "Open →", color = FD.Accent) }
                }
                if (measurements.isEmpty()) {
                    EmptyState(Icons.Default.Straighten, "Track what the scale can't", "Chest, waist, arms, thighs and more. Waist also gives a body-fat estimate.", action = "Add measurement", onAction = { nav(R.MEASUREMENTS) })
                } else {
                    val latest = measurements.first(); val first = measurements.last()
                    val available = Analytics.MEASUREMENT_FIELDS.mapNotNull { (label, get) ->
                        val v = get(latest) ?: measurements.firstNotNullOfOrNull(get) ?: return@mapNotNull null
                        val f = measurements.lastOrNull { get(it) != null }?.let(get)
                        val d = if (f != null && measurements.size > 1) v - f else null
                        Triple(label, v, d)
                    }
                    val shownFields = if (showAllMeasures) available else available.take(4)
                    shownFields.forEach { (label, v, d) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, color = FD.TextMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(Units.fmtCircumference(v, unitSys), style = MaterialTheme.typography.titleSmall)
                            if (d != null && kotlin.math.abs(d) >= 0.05) {
                                Spacer(Modifier.width(8.dp))
                                val dispD = Units.cmToDisplay(d, unitSys)
                                Badge((if (dispD > 0) "▲ +" else "▼ ") + dispD.fmt1(), if (d > 0) FD.Carbs else FD.Accent)
                            }
                        }
                    }
                    if (available.size > 4) {
                        TextButton({ showAllMeasures = !showAllMeasures }) {
                            Text(if (showAllMeasures) "Show fewer measurements ▲" else "Show all ${available.size} measurements ▼", color = FD.Accent)
                        }
                    }
                    if (measurements.size > 1) Text("Change since ${Dates.fmtDay(first.epochDay)}", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    val waist = measurements.firstNotNullOfOrNull { it.waist }
                    val h = profile?.heightCm
                    if (waist != null && h != null) {
                        Spacer(Modifier.height(10.dp))
                        val rfm = BodyCalculator.relativeFatMass(h, waist, profile?.gender)
                        val whtr = BodyCalculator.waistToHeight(h, waist)
                        KpiRow(2) {
                            StatTile("Est. body fat", rfm?.fmt1() ?: "–", Modifier, "%", sub = if (rfm == null) "add gender in profile" else "RFM", accent = FD.Accent)
                            StatTile("Waist ÷ height", "%.2f".format(whtr), Modifier, sub = if (whtr < 0.5) "healthy (< 0.5)" else "above 0.5", accent = if (whtr < 0.5) FD.Accent else FD.Warning)
                        }
                    }
                }
            }
        }

        if (progressTab == "Performance") {
            FDHeroBanner(
                imageRes = AppR.drawable.hero_train_workout,
                title = "Your stats",
                subtitle = "Training, food and habits for this period",
                badge = period.label,
                height = 104.dp,
            )
            // ---------- Training ----------
            r?.workouts?.let { wk ->
                FDCard(onClick = { nav(R.HISTORY) }) {
                    Text("TRAINING · ${period.label}", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                    Spacer(Modifier.height(10.dp))
                    KpiRow(5) {
                        StatTile("Workouts", "${wk.sessions}", Modifier, accent = FD.Accent)
                        StatTile("Active time", "${wk.totalMinutes}", Modifier, "min")
                        StatTile("Volume", Units.kgToDisplay(wk.totalVolume, unitSys).fmt0(), Modifier, wUnit)
                        StatTile("Sets · reps", "${wk.totalSets} · ${wk.totalReps}", Modifier)
                        StatTile("New PRs", "${wk.newRecords.size}", Modifier, accent = if (wk.newRecords.isNotEmpty()) FD.Accent else FD.Text)
                    }
                    if (wk.muscleSets.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text("Top trained muscles", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        val max = wk.muscleSets.values.max().toDouble()
                        wk.muscleSets.entries.take(5).forEach { (m, n) -> Meter(m, n.toDouble(), max, "sets", modifier = Modifier.padding(top = 6.dp)) }
                    } else if (wk.sessions == 0) {
                        Text("No completed workouts in this period.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, modifier = Modifier.padding(top = 8.dp))
                    }
                    if (wk.volumeByWeek.size >= 2) {
                        Spacer(Modifier.height(10.dp))
                        BarChart(wk.volumeByWeek.map { (d, v) -> Bar(Dates.fmtShort(d), v) }, height = 120.dp)
                    }
                }
            }

            // ---------- Nutrition ----------
            r?.nutrition?.let { n ->
                FDCard(onClick = { nav(R.NUTRITION_INSIGHTS) }) {
                    Text("NUTRITION · ${period.label}", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                    Spacer(Modifier.height(10.dp))
                    KpiRow(4) {
                        StatTile("Days logged", "${n.daysLogged}", Modifier)
                        StatTile("Avg calories", n.avgKcal?.fmt0() ?: "–", Modifier, "kcal", sub = targets?.let { "target ${it.calories}" })
                        StatTile("Calories on target", "${n.calorieTargetDays}", Modifier, "days")
                        StatTile("Protein hit", "${n.proteinTargetDays}", Modifier, "days")
                    }
                    if (n.daysLogged > 0) {
                        Spacer(Modifier.height(10.dp))
                        Meter("Protein", n.avgProtein ?: 0.0, targets?.proteinG?.toDouble(), "g", FD.Protein, Modifier.padding(top = 4.dp))
                        Meter("Carbs", n.avgCarbs ?: 0.0, targets?.carbsG?.toDouble(), "g", FD.Carbs, Modifier.padding(top = 4.dp))
                        Meter("Fat", n.avgFat ?: 0.0, targets?.fatG?.toDouble(), "g", FD.Fat, Modifier.padding(top = 4.dp))
                        Meter("Fibre", n.avgFibre ?: 0.0, targets?.fibreG?.toDouble(), "g", FD.Fibre, Modifier.padding(top = 4.dp))
                    } else Text("No meals logged in this period.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, modifier = Modifier.padding(top = 8.dp))
                }
            }

            // ---------- Lifestyle ----------
            r?.lifestyle?.let { l ->
                FDCard {
                    Text("LIFESTYLE · ${period.label}", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                    Spacer(Modifier.height(10.dp))
                    KpiRow(5) {
                        StatTile("Avg sleep", l.avgSleepHours?.fmt1() ?: "–", Modifier, "h", sub = "${l.sleepDays} nights")
                        StatTile("Sleep quality", l.avgSleepQuality?.fmt1() ?: "–", Modifier, "/5")
                        StatTile("Avg water", l.avgWaterMl?.let { (it / 1000).fmt1() } ?: "–", Modifier, "L", sub = "${l.waterDays} days")
                        StatTile("Steps", l.totalSteps?.let { "%,d".format(it) } ?: "–", Modifier, sub = "total")
                        StatTile("Recovery", l.avgRecovery?.fmt1() ?: "–", Modifier, "/5", sub = "${l.recoveryDays} check-ins")
                    }
                }
            }

            FDCard(onClick = { nav(R.REPORTS) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Assessment, null, tint = FD.Accent); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Full reports & export", style = MaterialTheme.typography.titleSmall)
                        Text("Daily to yearly reports, with PDF & CSV export", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                }
            }
        }
    }
    }

    if (addingPhoto) {
        AlertDialog({ addingPhoto = false }, containerColor = FD.Panel,
            title = { Text("Add progress photo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Which pose?", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                    ChoiceChips(POSES, pose, { it.replaceFirstChar { ch -> ch.uppercase() } }, { pose = it })
                    ImageSourceButtons(picker)
                    Text("Saved privately inside FitDecoded, not in your gallery. Location data is removed.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                }
            },
            confirmButton = { TextButton({ addingPhoto = false }) { Text("Cancel", color = FD.TextMuted) } })
    }
}

/** Glass shortcut tile with a raised accent-gradient icon badge. */
@Composable
private fun QuickAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier, pro: Boolean = false, onClick: () -> Unit) {
    Column(modifier.glass(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(40.dp).shadow(10.dp, CircleShape, ambientColor = FD.Accent, spotColor = FD.Accent).clip(CircleShape).background(AccentBrush), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = FD.OnAccent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = FD.Text, maxLines = 1)
        if (pro && !com.fitdecoded.india.ui.screens.pro.rememberIsPro()) { Spacer(Modifier.height(3.dp)); com.fitdecoded.india.ui.screens.pro.ProBadge() }
    }
}

@Composable
fun MeasurementsScreen(back: () -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val actions = rememberActions()
    val list by repo.bodyDao.observeMeasurements().collectAsStateWithLifecycle(emptyList())
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val lUnit = Units.lengthUnit(unitSys)
    var editing by remember { mutableStateOf<BodyMeasurement?>(null) }
    var deleting by remember { mutableStateOf<BodyMeasurement?>(null) }
    var chartField by remember { mutableStateOf("Waist") }
    ScreenScaffold("Body measurements", back, actions = {
        ShareButton("Share measurements") {
            val asc = list.sortedBy { it.epochDay }
            if (asc.size < 2) null else {
                val first = asc.first(); val last = asc.last()
                fun change(label: String, f: (BodyMeasurement) -> Double?): Pair<String, String>? {
                    val a = asc.firstNotNullOfOrNull(f) ?: return null; val b = asc.lastOrNull { f(it) != null }?.let(f) ?: return null
                    val d = Units.cmToDisplay(b - a, unitSys)
                    if (kotlin.math.abs(d) < 0.05) return null
                    return "%s%.1f $lUnit".format(java.util.Locale.US, if (d < 0) "−" else "+", kotlin.math.abs(d)) to label
                }
                val changes = listOfNotNull(change("Waist") { it.waist }, change("Chest") { it.chest }, change("Shoulders") { it.shoulders },
                    change("Arm") { it.rightArm ?: it.leftArm }, change("Thigh") { it.rightThigh ?: it.leftThigh })
                val days = (last.epochDay - first.epochDay).toInt().coerceAtLeast(1)
                val full = changes.firstOrNull()?.let { (big, what) ->
                    com.fitdecoded.india.backup.ShareCard(
                        com.fitdecoded.india.backup.ShareCard.Kind.STATS, "Progress", "My measurements", big, "", "${what.lowercase()} in $days days",
                        stats = changes.drop(1).take(4).map { (v, l) -> com.fitdecoded.india.backup.ShareCard.Stat(v, l) },
                        picture = com.fitdecoded.india.R.drawable.hero_onboarding_setup, quotes = com.fitdecoded.india.backup.ShareQuotes.Theme.HABIT,
                        caption = "$days days of measuring. The tape doesn't lie.", filePrefix = "fitdecoded_measure",
                    )
                }
                com.fitdecoded.india.backup.ShareCardFactory.progress(days, "of measuring my progress", com.fitdecoded.india.R.drawable.hero_onboarding_setup,
                    full?.let { com.fitdecoded.india.backup.ShareCard.PrivateVersion("Show my measurements", it) }, "fitdecoded_measure", listOf(com.fitdecoded.india.backup.ShareCard.Stat("${asc.size}", "Times measured")))
            }
        }
    }) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_onboarding_setup,
            title = if (list.isEmpty()) "No measurements yet" else "${list.size} measurements",
            subtitle = "Waist, chest, arms and body fat over time",
            badge = "Measurements",
            height = 104.dp,
        )
        PrimaryButton("Add measurement", { editing = BodyMeasurement(epochDay = Dates.today()) }, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
        if (list.isEmpty()) { EmptyState(Icons.Default.Straighten, "No measurements", "Measure in the morning, relaxed, with a soft tape. Use the same spot each time."); return@ScreenScaffold }
        ChoiceChips(Analytics.MEASUREMENT_FIELDS.map { it.first }, chartField, { it }, { chartField = it })
        FDCard {
            val getter = Analytics.MEASUREMENT_FIELDS.first { it.first == chartField }.second
            LineChart(list.sortedBy { it.epochDay }.mapNotNull { m -> getter(m)?.let { ChartPoint(m.epochDay.toDouble(), Units.cmToDisplay(it, unitSys), Dates.fmtShort(m.epochDay)) } }, unit = lUnit, description = "$chartField trend")
        }
        if (list.size >= 2) {
            SectionTitle("First vs latest")
            FDCard {
                val first = list.last(); val last = list.first()
                Text("${Dates.fmtDay(first.epochDay)} → ${Dates.fmtDay(last.epochDay)}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Analytics.MEASUREMENT_FIELDS.forEach { (l, g) ->
                    val a = g(first); val b = g(last)
                    if (a != null && b != null) {
                        val da = Units.cmToDisplay(a, unitSys); val db = Units.cmToDisplay(b, unitSys); val diff = db - da
                        KeyValue(l, "${da.fmt1()} → ${db.fmt1()} $lUnit (${(if (diff > 0) "+" else "") + diff.fmt1()})")
                    }
                }
            }
        }
        SectionTitle("History")
        list.forEach { m ->
            FDCard(onClick = { editing = m }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Dates.fmtDay(m.epochDay), style = MaterialTheme.typography.titleSmall)
                        Text(Analytics.MEASUREMENT_FIELDS.mapNotNull { (l, g) -> g(m)?.let { "$l ${Units.cmToDisplay(it, unitSys).fmt1()}" } }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                    IconButton({ deleting = m }) { Icon(Icons.Default.DeleteOutline, "Delete", tint = FD.TextFaint) }
                }
            }
        }
    }
    editing?.let { m -> MeasurementDialog(m, unitSys, { editing = null }) { actions.run("Saved", onDone = { editing = null }) { repo.saveMeasurement(it) } } }
    deleting?.let { m -> ConfirmDialog("Delete measurement?", "Entry from ${Dates.fmtDay(m.epochDay)} will be deleted.", "Delete", { actions.run("Deleted") { repo.bodyDao.deleteMeasurement(m) } }, { deleting = null }, destructive = true) }
}

@Composable
private fun MeasurementDialog(m: BodyMeasurement, unitSys: String?, onDismiss: () -> Unit, onSave: (BodyMeasurement) -> Unit) {
    val lUnit = Units.lengthUnit(unitSys)
    val keys = Analytics.MEASUREMENT_FIELDS.map { it.first }
    val values = remember(m.id, unitSys) { mutableStateMapOf<String, String>().apply { Analytics.MEASUREMENT_FIELDS.forEach { (l, g) -> put(l, g(m)?.let { Units.cmToDisplay(it, unitSys).fmt1() } ?: "") } } }
    var notes by remember { mutableStateOf(m.notes) }
    var day by remember(m.id) { mutableLongStateOf(m.epochDay) }
    var pickingDate by remember { mutableStateOf(false) }
    FDDialog(if (m.id == 0L) "New measurements" else "Edit measurements", onDismiss, "Save", onConfirm = {
        fun v(k: String) = values[k]?.toDoubleOrNull()?.let { Units.displayToCm(it, unitSys) }
        onSave(m.copy(epochDay = day, chest = v("Chest"), waist = v("Waist"), abdomen = v("Abdomen"), shoulders = v("Shoulders"), leftArm = v("Left arm"), rightArm = v("Right arm"),
            leftForearm = v("Left forearm"), rightForearm = v("Right forearm"), leftThigh = v("Left thigh"), rightThigh = v("Right thigh"), leftCalf = v("Left calf"), rightCalf = v("Right calf"), notes = notes))
    }) {
        SecondaryButton("Date: ${Dates.fmtDay(day)}", { pickingDate = true }, Modifier.fillMaxWidth(), icon = Icons.Default.CalendarToday)
        Text("Leave blank anything you didn't measure.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        keys.chunked(2).forEach { pair -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { pair.forEach { k -> NumberField(values[k] ?: "", { values[k] = it }, k, Modifier.weight(1f), lUnit) } } }
        TextInput(notes, { notes = it }, "Notes")
    }
    if (pickingDate) FDDatePickerDialog(day, allowFuture = false, onSelect = { day = it; pickingDate = false }, onDismiss = { pickingDate = false })
}

val POSES = listOf("front", "back", "left", "right", "custom")

@Composable
fun PhotosScreen(nav: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current.container
    val actions = rememberActions()
    val photos by c.repo.bodyDao.observePhotos().collectAsStateWithLifecycle(emptyList())
    var pose by remember { mutableStateOf("front") }
    var photoDay by remember { mutableLongStateOf(Dates.today()) }
    var pickingDate by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<ProgressPhoto?>(null) }
    val picker = rememberImagePicker { uri: Uri ->
        actions.run("Photo saved privately") {
            val path = images.importToPrivate(uri, "progress", maxDim = 2000) ?: throw com.fitdecoded.india.data.repo.ValidationException("Couldn't save the photo")
            repo.bodyDao.insertPhoto(ProgressPhoto(epochDay = photoDay, pose = pose, filePath = path))
            images.clearCaptures()
        }
    }
    // "Before & after comparison" below opens the compare screen; no second icon in the top bar.
    ScreenScaffold("Transformation photos", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_progress_transform,
            title = if (photos.isEmpty()) "No photos yet" else "${photos.size} photos",
            subtitle = "Private to this app. Location is removed",
            badge = "Progress photos",
            height = 104.dp,
        )
        Disclaimer("Photos are stored only inside FitDecoded's private storage: not in your gallery, not backed up to the cloud. They're included in your own encrypted backups if you choose.")
        Text("Pose & date for the next photo", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        ChoiceChips(POSES, pose, { it.replaceFirstChar { c -> c.uppercase() } }, { pose = it }, scrollable = true)
        SecondaryButton("Date: ${Dates.fmtDay(photoDay)}", { pickingDate = true }, Modifier.fillMaxWidth(), icon = Icons.Default.CalendarToday)
        ImageSourceButtons(picker)
        if (pickingDate) FDDatePickerDialog(photoDay, allowFuture = false, onSelect = { photoDay = it; pickingDate = false }, onDismiss = { pickingDate = false })
        if (photos.size >= 2) {
            SecondaryButton("Before & after comparison", { nav(R.COMPARE) }, Modifier.fillMaxWidth(), icon = Icons.Default.Compare)
        }
        if (photos.isEmpty()) EmptyState(Icons.Default.PhotoCamera, "No photos yet", "Same light, same spot, same time of day makes comparisons meaningful.")
        photos.groupBy { Dates.date(it.epochDay).withDayOfMonth(1) }.forEach { (m, list) ->
            SectionTitle("${m.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${m.year}")
            list.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { p ->
                        Box(Modifier.weight(1f)) {
                            AsyncImage(File(p.filePath), "${p.pose} photo ${Dates.fmtDay(p.epochDay)}", Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                            Surface(Modifier.align(Alignment.BottomStart).padding(4.dp), color = FD.Bg.copy(alpha = 0.7f), shape = RoundedCornerShape(6.dp)) { Text("${p.pose} · ${Dates.fmtShort(p.epochDay)}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(4.dp)) }
                            Surface(onClick = { nav(R.photo(p.id)) }, modifier = Modifier.matchParentSize(), color = androidx.compose.ui.graphics.Color.Transparent) {}
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    deleting?.let { p -> ConfirmDialog("Delete photo?", "The photo file is permanently erased from the device.", "Delete", { actions.run("Photo deleted") { repo.deletePhoto(p) } }, { deleting = null }, destructive = true) }
}

@Composable
fun CompareScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val repo = ctx.container.repo
    val photos by repo.bodyDao.observePhotos().collectAsStateWithLifecycle(emptyList())
    var pose by remember { mutableStateOf("front") }
    val ofPose = photos.filter { it.pose == pose }.sortedBy { it.epochDay }
    var beforeIdx by remember(pose, ofPose.size) { mutableIntStateOf(0) }
    var afterIdx by remember(pose, ofPose.size) { mutableIntStateOf((ofPose.size - 1).coerceAtLeast(0)) }
    var slider by remember { mutableFloatStateOf(0.5f) }
    var blend by remember { mutableStateOf(false) }
    val canCompare = ofPose.size >= 2
    val before = ofPose.getOrNull(beforeIdx.coerceIn(0, (ofPose.lastIndex).coerceAtLeast(0)))
    val after = ofPose.getOrNull(afterIdx.coerceIn(0, (ofPose.lastIndex).coerceAtLeast(0)))
    ScreenScaffold("Before & after", back, actions = {
        if (canCompare && before != null && after != null) {
            ShareButton("Share comparison") {
                val days = kotlin.math.abs((after.epochDay - before.epochDay).toInt()).coerceAtLeast(1)
                val photosCard = com.fitdecoded.india.backup.ShareCard(
                    com.fitdecoded.india.backup.ShareCard.Kind.COMPARE, "Before and after", if (days == 1) "1 day" else "$days days", "$days", if (days == 1) "day" else "days", "between these photos",
                    before = before.filePath to Dates.fmtShort(before.epochDay), after = after.filePath to Dates.fmtShort(after.epochDay),
                    quotes = com.fitdecoded.india.backup.ShareQuotes.Theme.HABIT, caption = "$days days of work, before and after.", filePrefix = "fitdecoded_compare",
                )
                com.fitdecoded.india.backup.ShareCardFactory.progress(days, "of building a stronger me", com.fitdecoded.india.R.drawable.hero_progress_transform,
                    com.fitdecoded.india.backup.ShareCard.PrivateVersion("Show my photos", photosCard), "fitdecoded_compare")
            }
        }
    }) {
        if (!canCompare) {
            FDHeroBanner(
                imageRes = AppR.drawable.hero_progress_transform,
                title = "Before & after",
                subtitle = "Pick two photos taken in the same light",
                badge = "Compare",
                height = 104.dp,
            )
        }
        ChoiceChips(POSES, pose, { it.replaceFirstChar { c -> c.uppercase() } }, { pose = it })
        if (!canCompare || before == null || after == null) { EmptyState(Icons.Default.Compare, "Need two $pose photos", "Take at least two photos with the same pose on different days."); return@ScreenScaffold }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(before to "Before", after to "After").forEach { (p, label) ->
                Column(Modifier.weight(1f)) {
                    AsyncImage(File(p.filePath), "$label photo", Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                    Text("$label · ${Dates.fmtDay(p.epochDay)}", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                }
            }
        }
        Text("Days apart: ${kotlin.math.abs(after.epochDay - before.epochDay)}", color = FD.Accent)
        SectionTitle("Overlay")
        ChoiceChips(listOf(false, true), blend, { if (it) "Blend" else "Slide" }, { blend = it })
        if (blend) {
            Box(Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(12.dp))) {
                AsyncImage(File(before.filePath), "Before", Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                AsyncImage(File(after.filePath), "After", Modifier.matchParentSize(), contentScale = ContentScale.Crop, alpha = slider)
            }
        } else {
            DragCompare(File(before.filePath), File(after.filePath), slider) { slider = it }
            Text("Drag across the photo: left shows before, right shows after", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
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
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val wUnit = Units.weightUnit(unitSys)
    val lUnit = Units.lengthUnit(unitSys)
    var period by rememberSaveable { mutableStateOf(ReportPeriod.WEEK) }
    var offset by rememberSaveable { mutableStateOf(0) }
    var report by remember { mutableStateOf<Analytics.Report?>(null) }
    LaunchedEffect(period, offset) {
        report = null
        val t = Dates.today()
        val earliest = if (period == ReportPeriod.ALL) listOfNotNull(
            c.repo.weightDao.all().firstOrNull()?.epochDay,
            c.repo.mealDao.mealsInRange(0, t).firstOrNull()?.epochDay,
            c.repo.sessionDao.completedInRange(0, t).minOfOrNull { it.epochDay },
        ).minOrNull() else null
        val (from, to) = ReportPeriod.range(period, t, offset, earliest)
        report = Analytics(c.repo).report(from, to)
    }
    // Swipe right for the previous day/week/month/year, left for the next (never past now).
    ScreenScaffold("Reports", back, contentModifier = Modifier.swipeSideways(
        onPrevious = { if (period != ReportPeriod.ALL) offset-- },
        onNext = { if (period != ReportPeriod.ALL && offset < 0) offset++ },
    )) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_coach_ai,
            title = "${ReportPeriod.LABELS[period]!!} report",
            subtitle = "Share it as a PDF or a CSV",
            badge = "Reports",
            height = 104.dp,
        )
        ChoiceChips(ReportPeriod.PERIODS, period, { ReportPeriod.LABELS[it]!! }, { period = it; offset = 0 }, scrollable = true)
        if (period != ReportPeriod.ALL) Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ offset-- }) { Icon(Icons.Default.ChevronLeft, contentDescription = "Previous", tint = FD.Text) }
            Text(
                when {
                    offset == 0 -> mapOf(ReportPeriod.DAY to "Today", ReportPeriod.WEEK to "This week", ReportPeriod.MONTH to "This month", ReportPeriod.YEAR to "This year")[period]!!
                    offset == -1 -> mapOf(ReportPeriod.DAY to "Yesterday", ReportPeriod.WEEK to "Last week", ReportPeriod.MONTH to "Last month", ReportPeriod.YEAR to "Last year")[period]!!
                    else -> ReportPeriod.range(period, Dates.today(), offset).let { (a, b) -> if (a == b) Dates.fmtDay(a) else "${Dates.fmtShort(a)} – ${Dates.fmtDay(b)}" }
                },
                style = MaterialTheme.typography.titleSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f),
            )
            IconButton({ offset++ }, enabled = offset < 0) { Icon(Icons.Default.ChevronRight, contentDescription = "Next", tint = if (offset < 0) FD.Text else FD.TextFaint) }
        }
        val r = report ?: run { InlineLoader(); return@ScreenScaffold }
        Text("${Dates.fmtDay(r.from)} – ${Dates.fmtDay(r.to)}", color = FD.TextMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Export PDF", { actions.run { shareFile(ctx, Exporter(ctx, repo).exportPdf(r, "Progress report (${ReportPeriod.LABELS[period]})", unitSys), "application/pdf", "Share report") } }, Modifier.weight(1f), icon = Icons.Default.PictureAsPdf)
            SecondaryButton("Export CSV", { actions.run { shareFile(ctx, Exporter(ctx, repo).exportCsv(), "application/zip", "Export data") } }, Modifier.weight(1f), icon = Icons.Default.TableChart)
        }
        SectionTitle("Weight")
        FDCard {
            r.weight.start?.let { KeyValue("Starting weight", "${Units.fmtWeight(it.weightKg, unitSys)} (${Dates.fmtShort(it.epochDay)})") }
            r.weight.current?.let { KeyValue("Current weight", Units.fmtWeight(it.weightKg, unitSys)) }
            r.weight.target?.let { KeyValue("Target weight", Units.fmtWeight(it, unitSys)) }
            KeyValue("Change in period", r.weight.netChange?.let { Units.fmtSignedWeight(it, unitSys) } ?: "Not enough entries")
            r.weight.weeklyRate?.let { KeyValue("Trend", "${Units.fmtSignedWeight(it, unitSys)}/week") }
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
                KeyValue("Working sets", "${r.workouts.totalSets}"); KeyValue("Total volume", "${Units.kgToDisplay(r.workouts.totalVolume, unitSys).fmt0()} $wUnit"); KeyValue("Personal records", "${r.workouts.newRecords.size}")
                Spacer(Modifier.height(8.dp)); Text("Sets by muscle group", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                BarChart(r.workouts.muscleSets.entries.take(8).map { Bar(it.key.take(5), it.value.toDouble()) }, height = 110.dp)
            }
        }
        SectionTitle("Lifestyle")
        FDCard {
            KeyValue("Water", r.lifestyle.avgWaterMl?.let { "avg ${Units.fmtWater(it.toInt(), unitSys)} (${r.lifestyle.waterDays} days)" } ?: "No data")
            KeyValue("Sleep", r.lifestyle.avgSleepHours?.let { "avg ${it.fmt1()} h (${r.lifestyle.sleepDays} nights)" } ?: "No data")
            KeyValue("Steps", r.lifestyle.totalSteps?.toString() ?: "No data"); KeyValue("Active minutes", r.lifestyle.activeMinutes?.toString() ?: "No data")
            KeyValue("Recovery", r.lifestyle.avgRecovery?.let { "avg ${it.fmt1()}/5" } ?: "No data")
        }
        SectionTitle("Transformation")
        FDCard {
            if (r.measurements.isEmpty()) Text("Fewer than two measurement entries in this period.", color = FD.TextFaint)
            r.measurements.forEach { KeyValue(it.label, "${Units.cmToDisplay(it.first, unitSys).fmt1()} → ${Units.cmToDisplay(it.last, unitSys).fmt1()} $lUnit") }
            KeyValue("Progress photos", "${r.photoCount}")
        }
        SectionTitle("Day by day")
        if (r.daily.isEmpty()) FDCard { Text("No meals, workouts or activity logged in this period.", color = FD.TextFaint) }
        r.daily.forEachIndexed { i, day ->
            key(r.from, day.epochDay) { DayLogCard(day, unitSys, initiallyOpen = i == 0) }
        }
    }
}

/** One day of the report: calories and macros eaten per meal, and every exercise done. Tap to expand. */
@Composable
private fun DayLogCard(day: DailyLog.Day, unitSys: String?, initiallyOpen: Boolean) {
    var open by rememberSaveable { mutableStateOf(initiallyOpen) }
    val wUnit = Units.weightUnit(unitSys)
    val fmtW: (Double) -> String = { "${Units.kgToDisplay(it, unitSys).fmt1().removeSuffix(".0")} $wUnit" }
    FDCard(onClick = { open = !open }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Dates.fmtDay(day.epochDay), style = MaterialTheme.typography.titleSmall)
                val bits = buildList {
                    if (day.hasFood) add("${day.totals.kcal.fmt0()} kcal · P ${day.totals.protein.fmt0()} g · C ${day.totals.carbs.fmt0()} g · F ${day.totals.fat.fmt0()} g")
                    else add("No food logged")
                    if (day.workouts.isNotEmpty()) add("${day.exerciseCount} exercise" + (if (day.exerciseCount == 1) "" else "s"))
                }
                Text(bits.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
            Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = if (open) "Collapse" else "Expand", tint = FD.TextMuted)
        }
        if (!open) return@FDCard
        Spacer(Modifier.height(8.dp))
        if (day.hasFood) {
            Text("Meals", style = MaterialTheme.typography.labelLarge, color = FD.Accent)
            day.meals.forEach { m ->
                Spacer(Modifier.height(6.dp))
                Row {
                    Text(m.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text("${m.totals.kcal.fmt0()} kcal", style = MaterialTheme.typography.bodyMedium)
                }
                Text("P ${m.totals.protein.fmt0()} g · C ${m.totals.carbs.fmt0()} g · F ${m.totals.fat.fmt0()} g · fibre ${m.totals.fibre.fmt0()} g",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                m.foods.forEach { f ->
                    Row(Modifier.padding(start = 10.dp, top = 2.dp)) {
                        Text("• ${f.name}" + (if (f.serving.isNotBlank()) " (${f.serving})" else "") + (if (f.isEstimate) " ~" else ""),
                            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.weight(1f))
                        Text("${f.macros.kcal.fmt0()} kcal · P ${f.macros.protein.fmt0()} g", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            KeyValue("Day total", "${day.totals.kcal.fmt0()} kcal")
            KeyValue("Protein · Carbs · Fat", "${day.totals.protein.fmt0()} · ${day.totals.carbs.fmt0()} · ${day.totals.fat.fmt0()} g")
            KeyValue("Fibre", "${day.totals.fibre.fmt0()} g")
        }
        if (day.workouts.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("Exercise", style = MaterialTheme.typography.labelLarge, color = FD.Accent)
            day.workouts.forEach { w ->
                Spacer(Modifier.height(6.dp))
                Row {
                    Text(w.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text("${w.activeMinutes} min", style = MaterialTheme.typography.bodyMedium)
                }
                if (w.totalVolumeKg > 0) Text("${w.totalSets} working sets · volume ${Units.kgToDisplay(w.totalVolumeKg, unitSys).fmt0()} $wUnit",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                w.exercises.forEach { e ->
                    Row(Modifier.padding(start = 10.dp, top = 2.dp)) {
                        Text("• ${e.name}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.weight(1f))
                        Text(DailyLog.exerciseSummary(e, fmtW), style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                }
            }
        }
        if (day.activities.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("Activity", style = MaterialTheme.typography.labelLarge, color = FD.Accent)
            day.activities.forEach { a -> KeyValue(a.type.replaceFirstChar { it.uppercase() }, DailyLog.activitySummary(a).ifBlank { "Logged" }) }
        }
    }
}

/** Before and after stacked, with a divider you drag (or tap) to reveal more of either photo. */
@Composable
private fun DragCompare(before: File, after: File, split: Float, onSplit: (Float) -> Unit) {
    val set by rememberUpdatedState(onSplit)
    Box(
        Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(12.dp))
            .pointerInput(Unit) {
                detectTapGestures { set((it.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ -> change.consume(); set((change.position.x / size.width).coerceIn(0f, 1f)) }
            }
    ) {
        AsyncImage(after, "After", Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        AsyncImage(before, "Before", Modifier.matchParentSize().drawWithContent {
            clipRect(right = size.width * split) { this@drawWithContent.drawContent() }
        }, contentScale = ContentScale.Crop)
        // Divider line with a handle.
        Box(Modifier.matchParentSize().drawWithContent {
            val x = size.width * split
            drawLine(androidx.compose.ui.graphics.Color.White, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), strokeWidth = 3.dp.toPx())
            drawCircle(androidx.compose.ui.graphics.Color.White, radius = 14.dp.toPx(), center = androidx.compose.ui.geometry.Offset(x, size.height / 2))
        })
        Text("Before", Modifier.align(Alignment.TopStart).padding(8.dp).background(FD.Bg.copy(alpha = 0.6f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall)
        Text("After", Modifier.align(Alignment.TopEnd).padding(8.dp).background(FD.Bg.copy(alpha = 0.6f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall)
    }
}
