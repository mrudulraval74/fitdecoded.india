package com.fitdecoded.india.ui.screens.lifestyle

import com.fitdecoded.india.ui.i18n.Text
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.*
import com.fitdecoded.india.domain.MUSCLE_GROUPS
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.domain.WaterLimit
import com.fitdecoded.india.health.HealthConnectSync
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt1
import java.time.LocalTime
import kotlin.math.roundToInt

@Composable
fun WaterScreen(back: () -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val actions = rememberActions()
    val today = rememberToday()
    val entries by remember(repo, today) { repo.lifestyleDao.observeWater(today) }.collectAsStateWithLifecycle(emptyList())
    val total by remember(repo, today) { repo.lifestyleDao.observeWaterTotal(today) }.collectAsStateWithLifecycle(0)
    val targets by repo.targets.collectAsStateWithLifecycle(null)
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val wUnit = Units.waterUnit(unitSys)
    val imperial = Units.isImperial(unitSys)
    var history by remember { mutableStateOf<List<DayAmount>>(emptyList()) }
    var custom by remember { mutableStateOf("") }
    LaunchedEffect(total) { history = repo.lifestyleDao.waterByDay(today - 13, today) }
    ScreenScaffold("Water", back) {
        val target = targets?.waterMl ?: 2500
        val room = WaterLimit.roomMl(total)
        val quickPresets = if (imperial) listOf(237 to "+8 oz", 355 to "+12 oz", 473 to "+16 oz", 710 to "+24 oz")
            else listOf(150 to "+150", 250 to "+250", 500 to "+500", 750 to "+750")
        FDHeroCoverCard(
            imageRes = AppR.drawable.hero_fasting_habits,
            title = "${Units.fmtWater(total, unitSys)} of ${Units.fmtWater(target, unitSys)}",
            subtitle = if (total >= target) "Goal reached today" else "${Units.fmtWater((target - total).coerceAtLeast(0), unitSys)} more to go today",
            badge = "Water · ${(total * 100 / target.coerceAtLeast(1)).coerceAtMost(999)}%",
            coverHeight = 100.dp,
        ) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressRing(total / target.toFloat(), size = 120.dp, color = FD.Water) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Units.fmtWater(total, unitSys, withUnit = false), style = MaterialTheme.typography.headlineSmall)
                        Text("of ${Units.fmtWater(target, unitSys)}", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { quickPresets.take(2).forEach { (ml, lbl) -> PrimaryButton(lbl, { actions.run { repo.addWater(ml, units = unitSys) } }, Modifier.weight(1f), enabled = ml <= room) } }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { quickPresets.drop(2).forEach { (ml, lbl) -> PrimaryButton(lbl, { actions.run { repo.addWater(ml, units = unitSys) } }, Modifier.weight(1f), enabled = ml <= room) } }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(custom, { custom = it }, "Custom amount", Modifier.weight(1f), wUnit, decimal = imperial)
                SecondaryButton("Add", {
                    custom.toDoubleOrNull()?.let { v ->
                        val ml = Units.displayToMl(v, unitSys).roundToInt()
                        if (ml > 0) actions.run(onDone = { custom = "" }) { repo.addWater(ml, units = unitSys) }
                    }
                }, enabled = room > 0)
            }
            if (room < quickPresets.maxOf { it.first }) {
                Spacer(Modifier.height(8.dp))
                val limit = Units.fmtWater(WaterLimit.DAILY_ML, unitSys)
                Text(
                    if (room == 0) "Daily limit of $limit reached. Remove an entry below if you logged too much."
                    else "Daily limit is $limit. You can add ${Units.fmtWater(room, unitSys)} more today.",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted,
                )
            }
        }
        SectionTitle("Last 14 days")
        FDCard { BarChart(history.map { Bar(Dates.fmtShort(it.epochDay).substringBefore(" "), Units.mlToDisplay(it.amount.roundToInt(), unitSys), FD.Water) }, target = Units.mlToDisplay(target, unitSys)) }
        SectionTitle("Today")
        if (entries.isEmpty()) Text("Nothing logged today.", color = FD.TextFaint)
        if (entries.isNotEmpty()) Text("Swipe an entry left to remove it", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
        entries.forEach { w -> key(w.id) {
            SwipeToDelete({ actions.run { repo.lifestyleDao.deleteWater(w) }; actions.undoable("Removed ${Units.fmtWater(w.amountMl, unitSys)}") { repo.lifestyleDao.insertWater(w) } }, what = "this water entry") {
            Row(Modifier.fillMaxWidth().background(FD.Bg).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.WaterDrop, null, tint = FD.Accent); Spacer(Modifier.width(8.dp))
                Text(Units.fmtWater(w.amountMl, unitSys), Modifier.weight(1f)); Text(Dates.fmtTime(w.timestamp), color = FD.TextMuted)
                ConfirmDeleteButton("this water entry", { actions.run { repo.lifestyleDao.deleteWater(w) }; actions.undoable("Removed ${Units.fmtWater(w.amountMl, unitSys)}") { repo.lifestyleDao.insertWater(w) } }, icon = Icons.Default.Close)
            }
            }
        } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepScreen(back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val entries by repo.lifestyleDao.observeSleep().collectAsStateWithLifecycle(emptyList())
    var bed by remember { mutableStateOf(LocalTime.of(23, 0)) }
    var wake by remember { mutableStateOf(LocalTime.of(7, 0)) }
    var wakeDay by remember { mutableLongStateOf(Dates.today()) }
    var quality by remember { mutableIntStateOf(3) }
    var notes by remember { mutableStateOf("") }
    var editingSleep by remember { mutableStateOf<SleepEntry?>(null) }
    var picking by remember { mutableStateOf<String?>(null) }
    var pickingWakeDate by remember { mutableStateOf(false) }
    val wakeMs = Dates.date(wakeDay).atTime(wake).atZone(Dates.zone).toInstant().toEpochMilli()
    val bedDate = if (bed.isAfter(wake)) Dates.date(wakeDay).minusDays(1) else Dates.date(wakeDay)
    val bedMs = bedDate.atTime(bed).atZone(Dates.zone).toInstant().toEpochMilli()
    val hours = (wakeMs - bedMs) / 3_600_000.0
    ScreenScaffold("Sleep", back, actions = {
        ShareButton("Share my sleep") {
            if (entries.isEmpty()) null else {
                val mins = { e: SleepEntry -> ((e.sleepEnd - e.sleepStart) / 60_000).toInt() }
                val hm = { m: Int -> "${m / 60}h ${m % 60}m" }
                val last = entries.first()
                val week = entries.filter { it.epochDay > Dates.today() - 7 }
                com.fitdecoded.india.backup.ShareCard(
                    com.fitdecoded.india.backup.ShareCard.Kind.STATS, "Sleep", "Sleep", hm(mins(last)), "", "of sleep last night", date = Dates.fmtShort(last.epochDay),
                    stats = buildList {
                        add(com.fitdecoded.india.backup.ShareCard.Stat(listOf("Poor", "Poor", "Fair", "Okay", "Good", "Great")[last.quality.coerceIn(0, 5)], "Quality"))
                        if (week.size > 1) add(com.fitdecoded.india.backup.ShareCard.Stat(hm(week.map(mins).average().toInt()), "7-night average"))
                        if (week.isNotEmpty()) add(com.fitdecoded.india.backup.ShareCard.Stat("${week.count { mins(it) >= 420 }} of ${week.size}", "Nights over 7 h"))
                    },
                    picture = com.fitdecoded.india.R.drawable.hero_health_wellness, quotes = com.fitdecoded.india.backup.ShareQuotes.Theme.REST,
                    caption = "Slept ${hm(mins(last))} last night. Recovery starts in bed.", filePrefix = "fitdecoded_sleep",
                )
            }
        }
    }) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_health_wellness,
            title = entries.firstOrNull()?.let { e -> val m = ((e.sleepEnd - e.sleepStart) / 60_000).toInt(); "${m / 60}h ${m % 60}m · " + listOf("poor", "poor", "fair", "okay", "good", "great")[e.quality.coerceIn(0, 5)] } ?: "No sleep logged yet",
            subtitle = entries.firstOrNull()?.let { e ->
                val ago = Dates.today() - Dates.dayOf(e.sleepEnd)
                val whenTxt = if (ago <= 0L) "Last night" else "Latest: night to ${Dates.fmtShort(Dates.dayOf(e.sleepEnd))}"
                "$whenTxt · ${entries.size} ${if (entries.size == 1) "night" else "nights"} logged"
            } ?: "Log last night below",
            badge = "Sleep",
            height = 100.dp,
        )
        FDCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (editingSleep != null) "Edit sleep" else "Record sleep", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (editingSleep != null) TextButton({ editingSleep = null; notes = ""; quality = 3 }) { Text("Cancel edit", color = FD.TextMuted) }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton({ picking = "bed" }, Modifier.weight(1f).heightIn(min = 56.dp)) { Column { Text("Slept", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted); Text("$bed", color = FD.Text) } }
                OutlinedButton({ picking = "wake" }, Modifier.weight(1f).heightIn(min = 56.dp)) { Column { Text("Woke", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted); Text("$wake", color = FD.Text) } }
            }
            Text("Woke up", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted, modifier = Modifier.padding(top = 8.dp))
            FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FDChip("Today", wakeDay == Dates.today()) { wakeDay = Dates.today() }
                FDChip("Yesterday", wakeDay == Dates.today() - 1) { wakeDay = Dates.today() - 1 }
                // Only a date once an older day is picked; "26 Dec" next to "Today" (the same day) was confusing.
                FDChip(if (wakeDay < Dates.today() - 1) Dates.fmtShort(wakeDay) else "Other day", wakeDay < Dates.today() - 1) { pickingWakeDate = true }
            }
            Text("Duration: ${Dates.fmtDuration((hours * 3_600_000).toLong())}", style = MaterialTheme.typography.titleMedium, color = FD.Accent, modifier = Modifier.padding(vertical = 8.dp))
            RatingRow("Sleep quality", quality, { quality = it }, "Poor", "Great")
            TextInput(notes, { notes = it }, "Notes (optional)")
            Spacer(Modifier.height(8.dp))
            PrimaryButton(if (editingSleep != null) "Update sleep" else "Save sleep", {
                actions.run("Sleep saved", guardKey = "save_sleep", onDone = { editingSleep = null; notes = "" }) {
                    repo.saveSleep(SleepEntry(id = editingSleep?.id ?: 0L, epochDay = wakeDay, sleepStart = bedMs, sleepEnd = wakeMs, quality = quality, notes = notes))
                }
            }, Modifier.fillMaxWidth())
        }
        if (entries.isNotEmpty()) {
            SectionTitle("Trend")
            FDCard { BarChart(entries.take(14).reversed().map { Bar(Dates.fmtShort(it.epochDay).substringBefore(" "), (it.sleepEnd - it.sleepStart) / 3_600_000.0, FD.Carbs) }, target = 8.0, valueFormat = { it.fmt1() }) }
            Text("Average (last ${entries.take(14).size}): ${Dates.fmtDuration(entries.take(14).map { it.sleepEnd - it.sleepStart }.average().toLong())}", color = FD.TextMuted)
        }
        SectionTitle("History")
        if (entries.isEmpty()) Text("No sleep logged yet.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        // Health Connect adds a night every day: show the newest first and load older ones on request.
        var shownSleep by remember { mutableIntStateOf(30) }
        entries.take(shownSleep).forEach { s -> key(s.id) {
            SwipeToDelete({ actions.run { repo.lifestyleDao.deleteSleep(s) }; actions.undoable("Sleep entry deleted") { repo.lifestyleDao.insertSleep(s) } }, what = "this sleep entry") {
            FDCard(onClick = {
                editingSleep = s
                wakeDay = s.epochDay
                bed = java.time.Instant.ofEpochMilli(s.sleepStart).atZone(Dates.zone).toLocalTime().withSecond(0).withNano(0)
                wake = java.time.Instant.ofEpochMilli(s.sleepEnd).atZone(Dates.zone).toLocalTime().withSecond(0).withNano(0)
                quality = s.quality
                notes = s.notes
                actions.toast("Loaded sleep entry above to edit")
            }, padding = 10.dp) {
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${((s.sleepEnd - s.sleepStart) / 3_600_000.0).fmt1()} h · quality ${s.quality}/5")
                        Text("Woke ${Dates.fmtDow(s.epochDay)} · ${Dates.fmtTime(s.sleepStart)}–${Dates.fmtTime(s.sleepEnd)}" + if (s.notes.isNotBlank()) " · ${s.notes}" else "", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                    ConfirmDeleteButton("this sleep entry", { actions.run { repo.lifestyleDao.deleteSleep(s) }; actions.undoable("Sleep entry deleted") { repo.lifestyleDao.insertSleep(s) } })
                }
            }
            }
        } }
        if (entries.size > shownSleep) SecondaryButton("Show more (${entries.size - shownSleep} older)", { shownSleep += 60 }, Modifier.fillMaxWidth())
    }
    if (pickingWakeDate) FDDatePickerDialog(wakeDay, allowFuture = false, onSelect = { wakeDay = it; pickingWakeDate = false }, onDismiss = { pickingWakeDate = false })
    picking?.let { which ->
        val init = if (which == "bed") bed else wake
        FDTimePickerDialog(if (which == "bed") "Bed time" else "Wake time", init.hour, init.minute, true, onSelect = { h, m ->
            val t = LocalTime.of(h, m)
            if (which == "bed") bed = t else wake = t
            picking = null
        }, onDismiss = { picking = null })
    }
}

/**
 * Recovery & readiness: today's readiness score and what it is made of (Pro), then the daily check-in and its history.
 * One page for both (UX tracker A12); Health › Today and the Today page link here.
 */
@Composable
fun RecoveryScreen(back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val entries by repo.lifestyleDao.observeRecovery().collectAsStateWithLifecycle(emptyList())
    val guard = com.fitdecoded.india.ui.screens.pro.rememberProGuard()
    var readiness by remember { mutableStateOf<com.fitdecoded.india.domain.ReadinessEngine.Readiness?>(null) }
    LaunchedEffect(entries.firstOrNull()?.id, guard.isPro) { if (guard.isPro) readiness = runCatching { repo.computeReadinessToday() }.getOrNull() }
    var soreness by remember { mutableIntStateOf(2) }; var fatigue by remember { mutableIntStateOf(2) }; var energy by remember { mutableIntStateOf(3) }
    var motivation by remember { mutableIntStateOf(3) }; var overall by remember { mutableIntStateOf(3) }
    var sore by remember { mutableStateOf(setOf<String>()) }; var rest by remember { mutableStateOf(false) }; var notes by remember { mutableStateOf("") }
    ScreenScaffold("Recovery & readiness", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_health_wellness,
            title = "How do you feel today?",
            subtitle = "Soreness, fatigue and energy set today's workout",
            badge = "Recovery",
            height = 100.dp,
        )
        if (guard.isPro) ReadinessCard(readiness)
        else com.fitdecoded.india.ui.screens.pro.ProLockedCard(com.fitdecoded.india.billing.ProPlans.Feature.HABITS, guard,
            title = "Daily readiness score", text = "One score from your sleep, check-ins, watch and training load. The check-in below is free.")
        SectionTitle("Today's check-in")
        FDCard {
            RatingRow("Muscle soreness", soreness, { soreness = it }, "None", "Very sore")
            Spacer(Modifier.height(8.dp)); RatingRow("Fatigue", fatigue, { fatigue = it }, "Fresh", "Exhausted")
            Spacer(Modifier.height(8.dp)); RatingRow("Energy", energy, { energy = it })
            Spacer(Modifier.height(8.dp)); RatingRow("Motivation", motivation, { motivation = it })
            Spacer(Modifier.height(8.dp)); RatingRow("Overall recovery", overall, { overall = it }, "Poor", "Excellent")
        }
        Text("Sore muscle groups", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        MultiChips(MUSCLE_GROUPS.filter { it != "Cardio" }, sore, { it }, { m -> sore = if (m in sore) sore - m else sore + m })
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(rest, { rest = it }, colors = CheckboxDefaults.colors(checkedColor = FD.Accent)); Text("Today is a rest day") }
        TextInput(notes, { notes = it }, "Notes")
        PrimaryButton("Save check-in", { actions.run("Check-in saved", guardKey = "save_recovery", onDone = back) { repo.saveRecovery(RecoveryEntry(epochDay = Dates.today(), soreness = soreness, fatigue = fatigue, energy = energy, motivation = motivation, overall = overall, soreMuscles = sore.joinToString(","), isRestDay = rest, notes = notes)) } }, Modifier.fillMaxWidth())
        Disclaimer("Check-ins help the coach plan your training. Persistent pain, unusual fatigue or illness needs a doctor, not a workout plan.")
        SectionTitle("History")
        entries.take(20).forEach { r -> key(r.id) {
            SwipeToDelete({ actions.run { repo.lifestyleDao.deleteRecovery(r) }; actions.undoable("Check-in deleted") { repo.lifestyleDao.insertRecovery(r) } }, what = "this check-in") {
            FDCard(padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${Dates.fmtDow(r.epochDay)} · overall ${r.overall}/5" + if (r.isRestDay) " · rest day" else "", style = MaterialTheme.typography.titleSmall)
                        Text("Soreness ${r.soreness} · fatigue ${r.fatigue} · energy ${r.energy} · motivation ${r.motivation}" + if (r.soreMuscles.isNotBlank()) "\nSore: ${r.soreMuscles}" else "", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                    ConfirmDeleteButton("this check-in", { actions.run { repo.lifestyleDao.deleteRecovery(r) }; actions.undoable("Check-in deleted") { repo.lifestyleDao.insertRecovery(r) } })
                }
            }
            }
        } }
    }
}

/** Today's readiness: the score, what to do about it, and each signal it was worked out from. */
@Composable
private fun ReadinessCard(r: com.fitdecoded.india.domain.ReadinessEngine.Readiness?) {
    FDCard {
        Text("Readiness today", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        when {
            r == null -> Text("Working it out…", style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
            r.score == null -> {
                Text("No score yet", style = MaterialTheme.typography.titleLarge)
                Text("Log last night's sleep or the check-in below to get today's score.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
            else -> {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${r.score}%", style = MaterialTheme.typography.headlineMedium, color = FD.Accent)
                    Spacer(Modifier.width(10.dp))
                    Text(r.band, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp))
                }
                Text(r.advice, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                if (r.components.isNotEmpty()) {
                    HorizontalDivider(color = FD.Border, modifier = Modifier.padding(vertical = 8.dp))
                    Text("Based on", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                    r.components.forEach { comp ->
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(comp.label, style = MaterialTheme.typography.titleSmall)
                                Text(comp.detail, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                            }
                            Text("${comp.score}%", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ActivityScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val actions = rememberActions()
    val entries by c.repo.lifestyleDao.observeActivity().collectAsStateWithLifecycle(emptyList())
    val prefs by c.settings.settings.collectAsStateWithLifecycle(null)
    val hc = remember { HealthConnectSync(ctx, c.repo) }
    var hasPerm by remember { mutableStateOf(false) }
    val permLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        hasPerm = granted.any { it in hc.permissions }
        if (hasPerm) actions.run("Health Connect connected") { settings.setHealthConnect(true); HealthConnectSync(appContext, repo).sync() } else actions.toast("Permission not granted. Manual entry still works.")
    }
    LaunchedEffect(Unit) { hasPerm = runCatching { hc.hasPermissions() }.getOrDefault(false) }
    val dUnit = Units.distanceUnit(prefs?.unitSystem)
    val unitSys = prefs?.unitSystem
    var type by remember { mutableStateOf("walking") }
    var steps by remember { mutableStateOf("") }; var km by remember { mutableStateOf("") }; var min by remember { mutableStateOf("") }; var kcal by remember { mutableStateOf("") }
    ScreenScaffold("Activity", back, actions = {
        ShareButton("Share my steps") {
            val today = Dates.today()
            val stepsOn = { d: Long -> entries.filter { it.epochDay == d }.sumOf { it.steps ?: 0 } }
            val week = (0 until 7).map { stepsOn(today - it) }
            if (week.sum() == 0) null else {
                val km = entries.filter { it.epochDay > today - 7 }.sumOf { it.distanceKm ?: 0.0 }
                val fmt = { n: Int -> "%,d".format(java.util.Locale.US, n) }
                com.fitdecoded.india.backup.ShareCard(
                    com.fitdecoded.india.backup.ShareCard.Kind.STATS, "Steps", "Steps", fmt(if (week[0] > 0) week[0] else week.sum()), "", if (week[0] > 0) "steps today" else "steps this week",
                    stats = buildList {
                        if (week[0] > 0) add(com.fitdecoded.india.backup.ShareCard.Stat(fmt(week.sum()), "This week"))
                        add(com.fitdecoded.india.backup.ShareCard.Stat(fmt(week.max()), "Best day"))
                        if (km > 0) add(com.fitdecoded.india.backup.ShareCard.Stat(Units.fmtDistance(km, unitSys), "Distance"))
                        else add(com.fitdecoded.india.backup.ShareCard.Stat("${week.count { it >= 10_000 }} of 7", "10k days"))
                    },
                    picture = com.fitdecoded.india.R.drawable.hero_home_today, quotes = com.fitdecoded.india.backup.ShareQuotes.Theme.HABIT,
                    caption = "${fmt(week.sum())} steps this week. Keep moving.", filePrefix = "fitdecoded_steps",
                )
            }
        }
    }) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_home_today,
            title = entries.filter { it.epochDay == com.fitdecoded.india.util.Dates.today() }.sumOf { it.steps ?: 0 }.let { if (it > 0) "%,d steps today".format(it) else "Steps & cardio" },
            subtitle = "From your watch, or add a walk or run below",
            badge = "Steps",
            height = 100.dp,
        )
        FDCard {
            Text("Watch & Health Connect", style = MaterialTheme.typography.titleMedium)
            when {
                !hc.isAvailable() -> Text("Health Connect isn't available on this device. Use manual entry below.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                hasPerm -> {
                    Text("Connected. Steps and workouts from your watch are imported; days are replaced, not added, so nothing is counted twice. Heart rate, sleep and SpO₂ are in Profile › Watch & health.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    Spacer(Modifier.height(8.dp)); SecondaryButton("Sync last 14 days", { actions.run { val r = HealthConnectSync(appContext, repo).sync(); actions.toast("Imported ${r.imported}, sent ${r.exported} to Health Connect") } }, Modifier.fillMaxWidth(), icon = Icons.Default.Sync)
                }
                else -> {
                    Text("Connect Health Connect to import steps, workouts, heart rate and sleep from your watch. Data stays on your phone.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    Spacer(Modifier.height(8.dp)); PrimaryButton("Connect", { permLauncher.launch(hc.permissions) }, Modifier.fillMaxWidth())
                }
            }
        }
        StepGoalCard(entries)
        SectionTitle("Add manually")
        FDCard {
            ChoiceChips(listOf("walking", "running", "cycling", "cardio", "steps"), type, { it.replaceFirstChar { c -> c.uppercase() } }, { type = it }, scrollable = true)
            Spacer(Modifier.height(8.dp))
            if (type == "steps") NumberField(steps, { steps = it }, "Steps", Modifier.fillMaxWidth(), decimal = false)
            else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(min, { min = it }, "Duration", Modifier.weight(1f), "min", decimal = false); NumberField(km, { km = it }, "Distance", Modifier.weight(1f), dUnit) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(steps, { steps = it }, "Steps (optional)", Modifier.weight(1f), decimal = false); NumberField(kcal, { kcal = it }, "Active kcal (optional)", Modifier.weight(1f)) }
            }
            if (type == "steps" && entries.any { it.epochDay == Dates.today() && it.source == "health_connect" && it.type == "steps" })
                Text("Health Connect already reports today's steps; manual steps for today won't be added on top.", style = MaterialTheme.typography.bodySmall, color = FD.Warning)
            Spacer(Modifier.height(8.dp))
            PrimaryButton("Save", {
                actions.run("Activity saved", guardKey = "save_activity", onDone = { steps = ""; km = ""; min = ""; kcal = "" }) {
                    val distKm = km.toDoubleOrNull()?.let { Units.displayToKm(it, unitSys) }
                    repo.saveActivity(ActivityEntry(epochDay = Dates.today(), type = type, steps = steps.toIntOrNull(), distanceKm = distKm, durationMin = min.toIntOrNull(), activeKcal = kcal.toDoubleOrNull()))
                }
            }, Modifier.fillMaxWidth())
        }
        SectionTitle("History")
        if (entries.isEmpty()) EmptyState(Icons.AutoMirrored.Filled.DirectionsWalk, "No activity yet", "Log walks, runs, rides and steps.")
        entries.take(40).forEach { a -> key(a.id) {
            val row: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth().background(FD.Bg).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(a.type.replaceFirstChar { it.uppercase() } + listOfNotNull(a.steps?.let { " · $it steps" }, a.durationMin?.let { " · $it min" }, a.distanceKm?.let { " · ${Units.fmtDistance(it, unitSys)}" }).joinToString(""))
                    Text(Dates.fmtDow(a.epochDay) + if (a.source == "health_connect") " · Health Connect" else "", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
                if (a.source == "manual") ConfirmDeleteButton("this activity", { actions.run { repo.lifestyleDao.deleteActivity(a) }; actions.undoable("Activity deleted") { c.repo.lifestyleDao.insertActivity(a) } })
            }
            }
            // Only manual entries can be removed; Health Connect ones would come back on the next sync.
            if (a.source == "manual") SwipeToDelete({ actions.run { repo.lifestyleDao.deleteActivity(a) }; actions.undoable("Activity deleted") { c.repo.lifestyleDao.insertActivity(a) } }, what = "this activity", content = row) else row()
        } }
    }
}

@Composable
private fun StepGoalCard(entries: List<com.fitdecoded.india.data.db.ActivityEntry>) {
    val c = LocalContext.current.container
    val actions = rememberActions()
    val goal = c.settings.settings.collectAsStateWithLifecycle(null).value?.stepGoal ?: 8000
    val today = Dates.today()
    val todaySteps = com.fitdecoded.india.health.HealthConnectSync.effectiveSteps(entries.filter { it.epochDay == today }) ?: 0
    val week = (today - 6..today).map { d -> d to (com.fitdecoded.india.health.HealthConnectSync.effectiveSteps(entries.filter { it.epochDay == d }) ?: 0) }
    FDCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(todaySteps / goal.toFloat(), size = 104.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("%,d".format(todaySteps), style = MaterialTheme.typography.titleMedium)
                    Text("of %,d".format(goal), style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Daily step goal", style = MaterialTheme.typography.titleSmall)
                Text("Goal met on ${week.count { it.second >= goal }} of the last 7 days", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Spacer(Modifier.height(6.dp))
                ChoiceChips(listOf(5000, 8000, 10000, 12000), goal, { "${it / 1000}k" }, { g -> actions.run { c.settings.setStepGoal(g) } })
            }
        }
        if (week.any { it.second > 0 }) {
            Spacer(Modifier.height(10.dp))
            BarChart(week.map { (d, n) -> Bar(Dates.fmtShort(d).substringBefore(" "), n.toDouble(), if (n >= goal) FD.Accent else FD.Accent2) }, height = 110.dp, target = goal.toDouble())
        }
    }
}
