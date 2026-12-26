package com.fitdecoded.india.ui.screens.lifestyle

import com.fitdecoded.india.ui.i18n.Text
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.FastingSession
import com.fitdecoded.india.domain.Fasting
import com.fitdecoded.india.notify.Alerts
import com.fitdecoded.india.notify.Reminders
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.delay

/** Intermittent fasting timer: pick a plan, start/stop, see stage, history and streak. */
@Composable
fun FastingScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val repo = ctx.container.repo
    val actions = rememberActions()
    val active by repo.fastingDao.observeActive().collectAsStateWithLifecycle(null)
    val history by repo.fastingDao.observeHistory().collectAsStateWithLifecycle(emptyList())
    var plan by remember { mutableIntStateOf(16) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    var ending by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<FastingSession?>(null) }
    var pickStart by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }
    var customStartMs by remember { mutableStateOf<Long?>(null) }
    var customEndMs by remember { mutableStateOf<Long?>(null) }

    fun beginFast() {
        actions.run(if (Reminders.canNotify(ctx)) "Fast started. We'll notify you at the end" else "Fast started (enable notifications in Profile › Settings › Reminders)", guardKey = "start_fast") {
            if (repo.fastingDao.active() != null) return@run
            val start = (customStartMs ?: System.currentTimeMillis()).coerceAtMost(System.currentTimeMillis())
            repo.fastingDao.insert(FastingSession(startAt = start, targetHours = plan))
            Alerts.schedule(ctx, Alerts.FAST, start + plan * 3_600_000L, "Fast complete 🎉", "You reached your ${plan}h fasting goal. Break it with a balanced, protein-rich meal.")
            customStartMs = null
        }
    }
    val notifyPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        beginFast()
    }

    ScreenScaffold("Fasting", back, actions = {
        ShareButton("Share my fasting") {
            val done = history.filter { it.endAt != null }
            val a = active
            if (done.isEmpty() && a == null) null else {
                val last = done.maxByOrNull { it.endAt!! }
                val hours = { f: FastingSession -> ((f.endAt ?: System.currentTimeMillis()) - f.startAt) / 3_600_000.0 }
                val h = { v: Double -> "%.1f".format(java.util.Locale.US, v) }
                com.fitdecoded.india.backup.ShareCard(
                    com.fitdecoded.india.backup.ShareCard.Kind.STATS, "Fasting", "Fasting", h(if (a != null) hours(a) else hours(last!!)), "h", if (a != null) "into a ${a.targetHours}-hour fast" else "fast, done",
                    stats = buildList {
                        if (done.isNotEmpty()) add(com.fitdecoded.india.backup.ShareCard.Stat("${done.size}", "Fasts done"))
                        done.maxOfOrNull(hours)?.let { add(com.fitdecoded.india.backup.ShareCard.Stat("${h(it)} h", "Longest")) }
                        if (done.isNotEmpty()) add(com.fitdecoded.india.backup.ShareCard.Stat("${done.count { hours(it) >= it.targetHours }} of ${done.size}", "Goals hit"))
                    },
                    picture = com.fitdecoded.india.R.drawable.hero_fasting_habits, quotes = com.fitdecoded.india.backup.ShareQuotes.Theme.HABIT,
                    caption = if (a != null) "${h(hours(a))} hours into a ${a.targetHours}-hour fast." else "${h(hours(last!!))}-hour fast done.", filePrefix = "fitdecoded_fast",
                )
            }
        }
    }) {
        val a = active
        FDHeroCoverCard(
            imageRes = AppR.drawable.hero_fasting_habits,
            title = if (a == null) "Intermittent fasting" else "${a.targetHours}h fast active",
            subtitle = if (a == null) "Pick a window, track metabolic stages & log with hydration" else "Stay hydrated · break cleanly with protein & fibre",
            badge = if (a == null) "Clean Energy" else "Live Timer",
            coverHeight = 104.dp,
        ) {
            if (a == null) {
                Text("INTERMITTENT FASTING", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                Spacer(Modifier.height(6.dp))
                Text("Choose a fasting window", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                ChoiceChips(Fasting.PLANS, plan, { "$it:${24 - it}" }, { plan = it })
                Text(Fasting.planNote(plan), style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(6.dp))
                TextButton({ pickStart = true }) {
                    Icon(Icons.Default.Schedule, null, tint = FD.Accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(customStartMs?.let { "Start time: ${Dates.fmtTime(it)}" } ?: "Started earlier? Pick start time", color = FD.Accent)
                }
                Spacer(Modifier.height(8.dp))
                PrimaryButton("Start ${plan}h fast", {
                    if (Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(ctx)) {
                        notifyPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else beginFast()
                }, Modifier.fillMaxWidth(), icon = Icons.Default.PlayArrow)
            } else {
                val elapsed = now - a.startAt
                val target = a.targetHours * 3_600_000L
                val left = target - elapsed
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressRing((elapsed / target.toFloat()).coerceIn(0f, 1f), size = 140.dp, stroke = 14.dp) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(Fasting.clock(elapsed), style = MaterialTheme.typography.titleLarge)
                            Text("of ${a.targetHours}h", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (left > 0) "${Fasting.clock(left)} to go" else "Goal reached 🎉", style = MaterialTheme.typography.titleMedium, color = FD.Accent)
                        Text("Started ${Dates.relative(Dates.dayOf(a.startAt))}, ${Dates.fmtTime(a.startAt)}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        Text("Ends ${Dates.fmtTime(a.startAt + target)}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        val stage = Fasting.stage(elapsed)
                        Badge(stage.first)
                        Text(stage.second, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    }
                }
                Spacer(Modifier.height(12.dp))
                PrimaryButton(if (left > 0) "End fast early" else "End fast", { ending = true }, Modifier.fillMaxWidth(), icon = Icons.Default.Restaurant)
            }
        }

        // Stats
        val done = history.filter { it.endAt != null }
        val hit = done.count { (it.endAt!! - it.startAt) >= it.targetHours * 3_600_000L }
        FDCard {
            Text("YOUR FASTING", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            Spacer(Modifier.height(8.dp))
            KpiRow(4) {
                StatTile("Streak", "${Fasting.streak(done)}", Modifier, "days", sub = "goal met")
                StatTile("Fasts", "${done.size}", Modifier, sub = "$hit hit the goal")
                StatTile("Average", done.takeIf { it.isNotEmpty() }?.let { l -> fastHours(l.map { it.endAt!! - it.startAt }.average().toLong()) } ?: "–", Modifier)
                StatTile("Longest", done.maxOfOrNull { it.endAt!! - it.startAt }?.let { fastHours(it) } ?: "–", Modifier)
            }
            if (done.size >= 2) {
                Spacer(Modifier.height(10.dp))
                BarChart(done.take(14).reversed().map { Bar(Dates.fmtShort(Dates.dayOf(it.startAt)), (it.endAt!! - it.startAt) / 3_600_000.0,
                    if ((it.endAt - it.startAt) >= it.targetHours * 3_600_000L) FD.Accent else FD.Warning) }, target = done.first().targetHours.toDouble(), valueFormat = { "%.0f".format(it) })
            }
        }

        SectionTitle("History")
        if (done.isEmpty()) EmptyState(Icons.Default.Timer, "No fasts yet", "Start your first fast above. Completed fasts and streaks appear here.")
        done.forEach { f ->
            val h = (f.endAt!! - f.startAt) / 3_600_000.0
            FDCard(padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${Dates.fmtDay(Dates.dayOf(f.startAt))} · ${Dates.fmtTime(f.startAt)} → ${Dates.fmtTime(f.endAt)}", style = MaterialTheme.typography.bodyMedium)
                        Text("Goal ${f.targetHours}h", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    }
                    Text(Dates.fmtDuration(f.endAt - f.startAt), style = MaterialTheme.typography.titleMedium, color = if (h >= f.targetHours) FD.Accent else FD.Warning)
                    IconButton({ deleting = f }) {
                        Icon(Icons.Default.DeleteOutline, "Delete fast", tint = FD.TextFaint)
                    }
                }
            }
        }
        Disclaimer("Fasting isn't suitable for everyone. Avoid it if you're pregnant, diabetic, underweight or have a history of eating disorders, and talk to a doctor first if you have a medical condition.")
    }

    if (pickStart) {
        val cal = java.util.Calendar.getInstance()
        FDTimePickerDialog("Started at", cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE), true, onSelect = { h, m ->
            val target = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, m); set(java.util.Calendar.SECOND, 0)
            }.timeInMillis
            customStartMs = if (target > System.currentTimeMillis()) target - 86_400_000L else target
            pickStart = false
        }, onDismiss = { pickStart = false })
    }
    if (pickEnd) {
        val cal = java.util.Calendar.getInstance()
        FDTimePickerDialog("Ended at", cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE), true, onSelect = { h, m ->
            val target = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, m); set(java.util.Calendar.SECOND, 0)
            }.timeInMillis
            customEndMs = target
            pickEnd = false
        }, onDismiss = { pickEnd = false })
    }
    if (ending) active?.let { a ->
        val effectiveEnd = (customEndMs ?: now).coerceAtLeast(a.startAt).coerceAtMost(System.currentTimeMillis())
        // A fast ended within minutes was almost always started by mistake: discard it instead of saving a 0 h fast.
        val tooShort = effectiveEnd - a.startAt < 15 * 60_000L
        FDDialog(if (tooShort) "Discard this fast?" else "End fast?", { ending = false; customEndMs = null }, if (tooShort) "Discard" else "End fast", onConfirm = {
            actions.run(if (tooShort) "Fast discarded" else "Fast saved", guardKey = "end_fast", onDone = { ending = false; customEndMs = null }) {
                if (tooShort) repo.fastingDao.delete(a) else repo.fastingDao.update(a.copy(endAt = effectiveEnd))
                Alerts.cancel(ctx, Alerts.FAST)
            }
        }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (tooShort) "You've fasted ${Fasting.clock(effectiveEnd - a.startAt)}. Fasts under 15 minutes aren't saved to your history."
                    else "You've fasted ${Dates.fmtDuration(effectiveEnd - a.startAt)} of ${a.targetHours}h.", color = FD.TextMuted)
                TextButton({ pickEnd = true }) {
                    Icon(Icons.Default.Schedule, null, tint = FD.Accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(customEndMs?.let { "End time: ${Dates.fmtTime(it)}" } ?: "Ate earlier? Pick end time", color = FD.Accent)
                }
            }
        }
    }
    deleting?.let { f -> ConfirmDialog("Delete this fast?", "It will be removed from your history and stats.", "Delete", { actions.run("Deleted", onDone = { deleting = null }) { repo.fastingDao.delete(f) } }, { deleting = null }, destructive = true) }
}

/** Short hours for a narrow stat tile: "16.2h", or minutes under an hour. */
private fun fastHours(ms: Long): String =
    if (ms < 3_600_000L) "${ms / 60_000}m" else "%.1fh".format(java.util.Locale.US, ms / 3_600_000.0)
