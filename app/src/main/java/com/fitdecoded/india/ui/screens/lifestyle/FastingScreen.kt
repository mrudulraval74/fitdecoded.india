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

    fun beginFast() {
        actions.run(if (Reminders.canNotify(ctx)) "Fast started. We'll notify you at the end" else "Fast started (enable notifications in Settings for end alerts)") {
            val start = System.currentTimeMillis()
            repo.fastingDao.insert(FastingSession(startAt = start, targetHours = plan))
            Alerts.schedule(ctx, Alerts.FAST, start + plan * 3_600_000L, "Fast complete 🎉", "You reached your ${plan}h fasting goal. Break it with a balanced, protein-rich meal.")
        }
    }
    val notifyPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        beginFast()
    }

    ScreenScaffold("Fasting", back) {
        val a = active
        FDCard {
            if (a == null) {
                Text("INTERMITTENT FASTING", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                Spacer(Modifier.height(6.dp))
                Text("Choose a fasting window", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                ChoiceChips(Fasting.PLANS, plan, { "$it:${24 - it}" }, { plan = it })
                Text(Fasting.planNote(plan), style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Start ${plan}h fast now", {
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
                StatTile("Average", done.takeIf { it.isNotEmpty() }?.let { l -> "%.1f".format(l.map { (it.endAt!! - it.startAt) / 3_600_000.0 }.average()) } ?: "–", Modifier, "h")
                StatTile("Longest", done.maxOfOrNull { (it.endAt!! - it.startAt) / 3_600_000.0 }?.let { "%.1f".format(it) } ?: "–", Modifier, "h")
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
            FDCard(padding = 12.dp, onClick = { deleting = f }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${Dates.fmtDay(Dates.dayOf(f.startAt))} · ${Dates.fmtTime(f.startAt)} → ${Dates.fmtTime(f.endAt)}", style = MaterialTheme.typography.bodyMedium)
                        Text("Goal ${f.targetHours}h", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    }
                    Text("%.1f h".format(h), style = MaterialTheme.typography.titleMedium, color = if (h >= f.targetHours) FD.Accent else FD.Warning)
                }
            }
        }
        Disclaimer("Fasting isn't suitable for everyone. Avoid it if you're pregnant, diabetic, underweight or have a history of eating disorders, and talk to a doctor first if you have a medical condition.")
    }

    if (ending) active?.let { a ->
        ConfirmDialog("End fast?", "You've fasted ${Fasting.clock(now - a.startAt)} of ${a.targetHours}h.", "End fast", {
            actions.run("Fast saved", onDone = { ending = false }) { repo.fastingDao.update(a.copy(endAt = System.currentTimeMillis())); Alerts.cancel(ctx, Alerts.FAST) }
        }, { ending = false })
    }
    deleting?.let { f -> ConfirmDialog("Delete this fast?", "It will be removed from your history and stats.", "Delete", { actions.run("Deleted", onDone = { deleting = null }) { repo.fastingDao.delete(f) } }, { deleting = null }, destructive = true) }
}
