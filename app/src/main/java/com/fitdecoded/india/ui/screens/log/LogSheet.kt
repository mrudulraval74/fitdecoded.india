package com.fitdecoded.india.ui.screens.log

import com.fitdecoded.india.data.repo.RepeatDoseException
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.FastingSession
import com.fitdecoded.india.data.db.SupplementIntake
import com.fitdecoded.india.data.db.WaterEntry
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.owner.UsageReport
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.screens.home.defaultMeal
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.launch

/** One tile in "Log anything": either a one-tap log ([quick]) or a page to open ([route]). */
private data class LogTile(
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val route: String? = null,
    val quick: (() -> Unit)? = null,
    val keywords: String = "",
)

/**
 * "Log anything", opened by the + in the middle of the bottom bar.
 *
 * Food comes first (Snap a meal, search, barcode, saved combos). Then the things that need no typing
 * are logged with one tap: water, starting or ending a fast, and each active supplement and daily
 * medicine. One tap saves, closes the sheet and shows "Undo". Everything else (weight, workout,
 * sleep, vitals…) opens its page. A search box filters all of it.
 *
 * [actions] must outlive the sheet so Undo keeps working after it closes.
 */
@Composable
fun LogSheet(actions: Actions, onDismiss: () -> Unit, go: (String) -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val repo = c.repo
    val today = rememberToday()
    val slot = remember { defaultMeal().name }
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val units = settings?.unitSystem
    val activeFast by remember(repo) { repo.fastingDao.observeActive() }.collectAsStateWithLifecycle(null)
    val sups by remember(repo) { repo.supplementDao.observeAll() }.collectAsStateWithLifecycle(emptyList())
    val meds by repo.medications.collectAsStateWithLifecycle(emptyList())
    var query by remember { mutableStateOf("") }

    /** Runs a one-tap log off the sheet's own scope, then offers Undo. */
    fun oneTap(tool: String, message: String, save: suspend () -> (suspend () -> Unit)) {
        onDismiss()
        actions.scope.launch {
            try {
                val undo = save()
                UsageReport.logged(ctx, tool)
                actions.undoable(message) { undo() }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (r: RepeatDoseException) { actions.askRepeat(r) } catch (t: Throwable) {
                actions.toast(friendlyMessage(t))
            }
        }
    }

    val (waterMl, waterLabel) = if (Units.isImperial(units)) 237 to "+8 oz" else 250 to "+250 ml"
    val quick = buildList {
        add(LogTile("Water $waterLabel", Icons.Default.WaterDrop, FD.Water, keywords = "drink hydration", quick = {
            oneTap("water", "Water $waterLabel logged") {
                val id = repo.addWater(waterMl, today, units)
                return@oneTap { repo.lifestyleDao.deleteWater(WaterEntry(id = id, epochDay = today, amountMl = waterMl)) }
            }
        }))
        val fast = activeFast
        if (fast == null) {
            if (com.fitdecoded.india.LaunchFeatures.later()) add(LogTile("Start fast", Icons.Default.Timer, FD.Accent2, keywords = "fasting intermittent", quick = {
                oneTap("fasting", "Fast started") {
                    val hours = repo.fastingDao.all().firstOrNull()?.targetHours ?: 16
                    val started = FastingSession(startAt = System.currentTimeMillis(), targetHours = hours)
                    val id = repo.fastingDao.insert(started)
                    com.fitdecoded.india.notify.Alerts.scheduleFast(ctx, started)
                    return@oneTap { repo.fastingDao.delete(FastingSession(id = id, startAt = 0L, targetHours = hours)) }
                }
            }))
        } else {
            add(LogTile("End fast", Icons.Default.TimerOff, FD.Accent2, keywords = "fasting intermittent stop", quick = {
                oneTap("fasting", "Fast ended") {
                    repo.fastingDao.update(fast.copy(endAt = System.currentTimeMillis()))
                    return@oneTap { repo.fastingDao.update(fast) }
                }
            }))
        }
        sups.filter { it.isActive }.take(4).forEach { s ->
            add(LogTile("Take ${s.name.substringBefore(" (").trim()}", Icons.Default.Medication, FD.Accent2, keywords = "supplement dose ${s.category}", quick = {
                oneTap("supplements", "${s.name} taken") {
                    val i = SupplementIntake(supplementId = s.id, epochDay = today, amount = s.servingSize)
                    val saved = repo.logIntake(i)
                    return@oneTap { repo.deleteIntake(saved) }
                }
            }))
        }
        meds.filter { it.isActive && !it.isAsNeeded }.take(4).forEach { m ->
            add(LogTile("Took ${m.name}", Icons.Default.Vaccines, FD.Error, keywords = "medicine medication dose pill", quick = {
                oneTap("medications", "${m.name} marked taken") {
                    // Tie the dose to today's first not-yet-logged scheduled time, so Health and Medications show it as taken too.
                    val dow = Dates.date(today).dayOfWeek.value
                    val loggedScheduleIds = repo.medicalDao.intakeRange(today, today).filter { it.medicationId == m.id }.mapNotNull { it.scheduleId }.toSet()
                    val scheduleId = repo.medicalDao.allSchedules()
                        .filter { it.itemType == "medication" && it.itemId == m.id && it.enabled && dow in com.fitdecoded.india.notify.MedReminders.parseDaysMask(it.daysMask) && it.id !in loggedScheduleIds }
                        .minByOrNull { it.hour * 60 + it.minute }?.id
                    repo.logMedicationIntake(m.id, scheduleId = scheduleId)
                    val intake = repo.medicalDao.intakeRange(today, today).filter { it.medicationId == m.id && it.status == "taken" }.maxByOrNull { it.timestamp }
                    return@oneTap { intake?.let { repo.deleteMedicationIntake(it) } }
                }
            }))
        }
    }

    val food = listOf(
        LogTile("Snap a meal", Icons.Default.PhotoCamera, FD.Accent, R.foodPhoto(slot, today, camera = true), keywords = "photo camera ai label food"),
        LogTile("Search food", Icons.Default.Search, FD.Accent, R.foodAdd(slot, today), keywords = "add meal diary supplements creatine whey"),
        LogTile("Barcode", Icons.Default.QrCodeScanner, FD.Accent, R.barcode(slot, today), keywords = "scan packet"),
        LogTile("Saved combo", Icons.Default.Bookmark, FD.Accent, R.SAVED_MEALS, keywords = "repeat meal"),
    )
    val pages = listOf(
        LogTile("Weight", Icons.Default.MonitorWeight, FD.Warning, R.weightAdd(), keywords = "scale kg"),
        LogTile("Scale photo", Icons.Default.PhotoCamera, FD.Warning, R.weightAdd(ocr = true), keywords = "weight ocr"),
        LogTile("Workout", Icons.Default.FitnessCenter, FD.Accent, R.TRAIN, keywords = "gym train session"),
        LogTile("Steps & cardio", Icons.AutoMirrored.Filled.DirectionsWalk, FD.Accent, R.ACTIVITY, keywords = "treadmill walk run cycle"),
        LogTile("Sleep", Icons.Default.Bedtime, FD.Accent2, R.SLEEP, keywords = "rest"),
        LogTile("Recovery", Icons.Default.Spa, FD.Accent2, R.RECOVERY, keywords = "soreness readiness"),
        LogTile("Measure", Icons.Default.Straighten, FD.Warning, R.MEASUREMENTS, keywords = "measurements waist chest"),
        LogTile("Progress photo", Icons.Default.PhotoLibrary, FD.Warning, R.PHOTOS, keywords = "picture"),
        LogTile("Vitals & labs", Icons.Default.MonitorHeart, FD.Error, R.BIOMARKERS, keywords = "blood pressure sugar hba1c"),
        LogTile("Medicines", Icons.Default.Vaccines, FD.Error, R.MEDICATIONS, keywords = "medication pills"),
        LogTile("Supplement tracker", Icons.Default.Medication, FD.Accent2, R.SUPPLEMENTS, keywords = "supplements creatine whey"),
        LogTile("Cycle", Icons.Default.CalendarMonth, FD.Error, R.CYCLE, keywords = "period symptoms"),
        LogTile("HYROX", Icons.Default.Timer, FD.Accent, R.HYROX, keywords = "race"),
        LogTile("Breathing", Icons.Default.SelfImprovement, FD.Accent2, R.BREATHWORK, keywords = "stretch mobility"),
    ).filterNot { com.fitdecoded.india.LaunchFeatures.hides(it.route) }

    val q = query.trim()
    fun List<LogTile>.matching() = if (q.isEmpty()) this else filter { (it.label + " " + it.keywords).contains(q, ignoreCase = true) }

    val isPro = com.fitdecoded.india.ui.screens.pro.rememberIsPro()
    fun pro(t: LogTile) = t.route != null && !isPro && com.fitdecoded.india.billing.ProPlans.featureForPath(t.route) != null
    fun tap(t: LogTile) {
        t.quick?.let { it(); return }
        if (t.label == "Search food") com.fitdecoded.india.ui.screens.fuel.FoodSearchFocus.request()
        t.route?.let(go)
    }
    fun cell(t: LogTile) = GridItem(t.icon, t.label, pro = pro(t)) { tap(t) }

    FDBottomSheet(onDismiss = onDismiss, title = "Log anything", containerColor = FD.Bg) {
        Text("One tap saves, with Undo. Anything else opens its page.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        FDSearchField(query = query, onQueryChange = { query = it }, placeholder = "Search what to log, e.g. water, weight, BP")  // Only things to log; pages are in Jump to (FIT-53)
        Column(Modifier.weight(1f, fill = false).heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(BentoGap)) {
            val links = listOf(
                GridItem(Icons.Default.History, "Activity log") { go(R.ACTIVITY_LOG) },
                GridItem(Icons.Default.Apps, "All tools") { go(R.features()) },
            )
            if (q.isNotEmpty()) {
                val hits = (food + quick + pages).matching()
                if (hits.isEmpty()) Text("Nothing called \"$q\" to log here.", style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
                IconGrid(hits.map { cell(it) } + links)
            } else {
                // One-tap logs as slim rows in one card: water, a fast, and each active supplement or medicine.
                val water = quick.first(); val fast = quick.firstOrNull { it.label == "Start fast" || it.label == "End fast" }
                SectionTitle("One tap")
                FDCard(padding = 4.dp) {
                    QuickRow(water.icon, "Water $waterLabel", "Saves at once") { tap(water) }
                    if (fast != null) QuickRow(fast.icon, fast.label, if (activeFast == null) "Uses your last length" else "Started ${Dates.fmtTime(activeFast!!.startAt)}") { tap(fast) }
                    quick.filter { it !== water && it !== fast }.forEach { t -> QuickRow(t.icon, t.label, "Saves at once") { tap(t) } }
                }
                SectionTitle("Everything else")
                IconGrid((food + pages).map { cell(it) } + links, columns = 5)
            }
        }
    }
}

/** One slim row in "One tap": icon, name and what a tap does, with a small Log button; the whole row is the button. */
@Composable
private fun QuickRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .heightIn(min = 52.dp).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape).background(FD.BgSecondary), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.clip(androidx.compose.foundation.shape.CircleShape).background(FD.Strong).padding(horizontal = 14.dp, vertical = 6.dp)) {
            Text("Log", style = MaterialTheme.typography.labelLarge, color = FD.OnStrong)
        }
    }
}
