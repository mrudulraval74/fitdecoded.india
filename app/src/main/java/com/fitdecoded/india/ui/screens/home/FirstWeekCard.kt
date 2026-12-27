package com.fitdecoded.india.ui.screens.home

import android.content.Context
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.backup.DriveBackup
import com.fitdecoded.india.container
import com.fitdecoded.india.domain.FirstWeek
import com.fitdecoded.india.domain.FirstWeek.Step
import com.fitdecoded.india.ui.components.FDCard
import com.fitdecoded.india.ui.components.LimeButton
import com.fitdecoded.india.ui.components.LocalSnackbar
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * True while the First week card is on Today: started, not finished or hidden, the tour seen and within its 14 days.
 * Up next leaves out its "New to you" row then, because the First week steps already lead the way (FIT-53).
 */
@Composable
fun rememberFirstWeekOn(today: Long, tourSeen: Boolean): Boolean {
    val ctx = LocalContext.current
    val version by FirstWeekPrefs.changes.collectAsStateWithLifecycle()
    return remember(version, today, tourSeen) {
        val p = FirstWeekPrefs.snapshot(ctx)
        p.startDay > 0L && !p.finished && !p.hidden && tourSeen && !FirstWeek.expired(p.startDay, today)
    }
}

/**
 * First week card on Today (FIT-184). Closed: "First week · 3 of 7 done", a segmented bar and today's step with Go.
 * "See all" opens every step with its tick. Ticks come from database flows, so they change as soon as the user is back.
 * Shows only for people who finished setup on this version ([FirstWeekPrefs.startDay] set), after the tour.
 */
@Composable
fun FirstWeekCard(nav: (String) -> Unit, today: Long, tourSeen: Boolean) {
    val ctx = LocalContext.current
    val c = ctx.container
    val repo = c.repo
    // Remembered before any early return, so the "hidden · Undo" snackbar keeps running after the card goes away.
    val snack = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val version by FirstWeekPrefs.changes.collectAsStateWithLifecycle()
    val p = remember(version, today) { FirstWeekPrefs.snapshot(ctx) }
    if (p.startDay <= 0L || p.finished) return

    val meals by remember(repo) { repo.mealDao.observeLoggedCount() }.collectAsStateWithLifecycle(0)
    val water by remember(repo) { repo.lifestyleDao.observeWaterCount() }.collectAsStateWithLifecycle(0)
    val workouts by remember(repo) { repo.sessionDao.observeCompletedCount() }.collectAsStateWithLifecycle(0)
    val weights by remember(repo) { repo.weightDao.observeUserAddedCount() }.collectAsStateWithLifecycle(0)
    val reminders by remember(repo) { repo.habitDao.observeReminders() }.collectAsStateWithLifecycle(emptyList())
    val syncStatus by c.sync.status.collectAsStateWithLifecycle()
    val healthLimit by produceState(false, repo, workouts) {
        value = runCatching { com.fitdecoded.india.domain.HealthScreening.load(repo) }.getOrNull()
            ?.let { it.needsDoctorClearance || it.stopToday.isNotEmpty() } == true
    }
    val syncOn = syncStatus.state != com.fitdecoded.india.auth.CloudSync.State.OFF && c.sync.enabled
    val facts = FirstWeek.Facts(
        mealLogged = meals > 0, waterLogged = water > 0, workoutDone = workouts > 0, weightAdded = weights > 0,
        reminderOn = reminders.any { it.enabled }, progressSeen = p.progressSeen,
        backedUp = syncOn || p.backupMade || DriveBackup.lastBackupMs(ctx) > 0L,
        healthLimit = healthLimit,
    )
    val (pick, save) = FirstWeek.highlight(facts, today, p.highlightDay, p.highlightKey)
    LaunchedEffect(pick, save, today) { if (save && pick != null) FirstWeekPrefs.saveHighlight(ctx, today, pick.key) }
    val v = FirstWeek.view(facts, p.startDay, today, pick)

    when (FirstWeek.show(p.startDay, today, v.allDone, p.hidden, p.finished, p.endDay, tourSeen)) {
        FirstWeek.Show.NONE -> return
        FirstWeek.Show.END -> {
            LaunchedEffect(today) { if (p.endDay == 0L) FirstWeekPrefs.setEndDay(ctx, today) }
            EndCard(v) { FirstWeekPrefs.finish(ctx) }
            return
        }
        FirstWeek.Show.CARD -> Unit
    }

    var open by rememberSaveable { mutableStateOf(false) }
    fun go(s: Step) = nav(routeFor(s, today))

    FDCard(Modifier.animateContentSize(), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading(); contentDescription = "First week, ${v.countLabel}" }) {
                Text("First week · day ${v.dayNumber}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(v.countLabel, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
            IconButton({
                FirstWeekPrefs.setHidden(ctx, true)
                scope.launch {
                    val r = snack.showSnackbar("First week card hidden. Bring it back in the App guide.", actionLabel = "Undo", duration = SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed) FirstWeekPrefs.setHidden(ctx, false)
                }
            }) { Icon(Icons.Default.Close, "Hide the First week card", tint = FD.TextFaint) }
        }
        Spacer(Modifier.height(8.dp))
        // One segment per step: done steps are filled.
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            v.steps.forEach { s ->
                Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp))
                    .background(if (s in v.done) FD.Accent else FD.CardRaised))
            }
        }
        Spacer(Modifier.height(10.dp))
        val t = v.today
        if (t != null && !v.todayDone) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepIcon(t, done = false, highlighted = true)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Today: ${t.title}", style = MaterialTheme.typography.titleSmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    Text(t.sub, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                LimeButton("Go", { go(t) })
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, null, tint = FD.Accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text("Today's step done. A new one tomorrow, or do more now.", style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f))
            }
        }
        if (open) {
            Spacer(Modifier.height(6.dp))
            v.steps.forEach { s ->
                val done = s in v.done
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClickLabel = "Open") { go(s) }
                        .heightIn(min = 48.dp).padding(vertical = 4.dp)
                        .semantics(mergeDescendants = true) { contentDescription = "${s.title}, ${if (done) "done" else "not done"}" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StepIcon(s, done, highlighted = s == t && !done)
                    Spacer(Modifier.width(12.dp))
                    Text(s.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                        color = if (done) FD.TextMuted else FD.Text, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    Icon(if (done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, null,
                        tint = if (done) FD.Accent else FD.TextFaint, modifier = Modifier.size(22.dp))
                }
            }
        }
        TextButton({ open = !open }, contentPadding = PaddingValues(horizontal = 0.dp)) {
            Text(if (open) "Show less" else "See all ${v.total} steps", color = FD.Accent, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun EndCard(v: FirstWeek.View, onClose: () -> Unit) {
    FDCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(FD.Accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.EmojiEvents, null, tint = FD.Accent)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                Text(if (v.allDone) "First week done. Well done!" else "Your first two weeks are up. Well done!",
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(if (v.allDone) "You know the basics. Keep logging and the trends do the rest."
                    else "${v.countLabel}. Every step is still there whenever you want it.",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
        }
        TextButton(onClose, contentPadding = PaddingValues(horizontal = 0.dp)) { Text("Close", color = FD.Accent, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun StepIcon(s: Step, done: Boolean, highlighted: Boolean) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(
            when { done -> FD.Accent.copy(alpha = 0.16f); highlighted -> FD.AccentFill; else -> FD.CardRaised }
        ),
        contentAlignment = Alignment.Center,
    ) { Icon(iconFor(s), null, tint = if (highlighted) FD.OnAccentFill else if (done) FD.Accent else FD.TextMuted, modifier = Modifier.size(20.dp)) }
}

private fun iconFor(s: Step): ImageVector = when (s) {
    Step.MEAL -> Icons.Default.Restaurant
    Step.WATER -> Icons.Default.WaterDrop
    Step.WORKOUT -> Icons.Default.FitnessCenter
    Step.WEIGHT -> Icons.Default.MonitorWeight
    Step.REMINDER -> Icons.Default.Notifications
    Step.PROGRESS -> Icons.Default.Insights
    Step.BACKUP -> Icons.Default.Backup
}

private fun routeFor(s: Step, today: Long): String = when (s) {
    Step.MEAL -> R.foodAdd(defaultMeal().name, today)
    Step.WATER -> R.WATER
    Step.WORKOUT -> R.TRAIN
    Step.WEIGHT -> R.weightAdd()
    Step.REMINDER -> R.REMINDERS
    Step.PROGRESS -> R.PROGRESS
    Step.BACKUP -> R.BACKUP
}

/** Per-account state of the First week card. Not in backups or cloud sync, so a restored account counts as existing. */
object FirstWeekPrefs {
    private const val SP = "fd_first_week"
    /** Bumped on every change so the card and the App guide recompose. */
    val changes = MutableStateFlow(0)

    data class Snapshot(
        val startDay: Long, val hidden: Boolean, val finished: Boolean, val endDay: Long,
        val progressSeen: Boolean, val backupMade: Boolean, val highlightDay: Long, val highlightKey: String?,
    )

    private fun prefs(ctx: Context): android.content.SharedPreferences {
        val namespace = ctx.applicationContext.container.localStorageNamespace
        return ctx.getSharedPreferences(if (namespace == "legacy") SP else "${SP}_$namespace", Context.MODE_PRIVATE)
    }
    private inline fun edit(ctx: Context, block: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs(ctx).edit().apply(block).apply(); changes.value++
    }

    fun snapshot(ctx: Context) = prefs(ctx).run {
        Snapshot(getLong("start", 0L), getBoolean("hidden", false), getBoolean("finished", false), getLong("end_day", 0L),
            getBoolean("progress_seen", false), getBoolean("backup_made", false), getLong("hl_day", 0L), getString("hl_key", null))
    }

    /** Called when setup is finished on this version: from now on this person sees the card. */
    fun start(ctx: Context, today: Long) = edit(ctx) { if (!prefs(ctx).contains("start")) putLong("start", today) }
    fun setHidden(ctx: Context, hidden: Boolean) = edit(ctx) { putBoolean("hidden", hidden) }
    fun setEndDay(ctx: Context, day: Long) = edit(ctx) { putLong("end_day", day) }
    fun finish(ctx: Context) = edit(ctx) { putBoolean("finished", true) }
    fun saveHighlight(ctx: Context, day: Long, key: String) = edit(ctx) { putLong("hl_day", day); putString("hl_key", key) }
    fun markProgressSeen(ctx: Context) { if (!prefs(ctx).getBoolean("progress_seen", false)) edit(ctx) { putBoolean("progress_seen", true) } }
    fun markBackupMade(ctx: Context) { if (!prefs(ctx).getBoolean("backup_made", false)) edit(ctx) { putBoolean("backup_made", true) } }

    /** The App guide offers "Show the First week card" while it is hidden and still running. */
    fun canBringBack(ctx: Context, today: Long): Boolean = snapshot(ctx).let {
        it.hidden && it.startDay > 0L && !it.finished && !FirstWeek.expired(it.startDay, today)
    }
}
