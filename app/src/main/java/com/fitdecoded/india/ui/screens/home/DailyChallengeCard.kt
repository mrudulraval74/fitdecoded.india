package com.fitdecoded.india.ui.screens.home

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.HabitLog
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.domain.DailyChallenge
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.screens.train.youtubeTutorialUrl
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.launch

/** Days on which the daily challenge was completed (latest entry per day wins). */
fun challengeDays(logs: List<HabitLog>): Set<Long> = logs.filter { it.habit == DailyChallenge.HABIT }
    .groupBy { it.epochDay }.mapNotNull { (d, l) -> d.takeIf { l.maxBy { it.id }.done } }.toSet()

suspend fun FitRepository.setChallengeDone(day: Long, done: Boolean) {
    val existing = habitDao.log(day, DailyChallenge.HABIT)
    habitDao.upsertLog(HabitLog(id = existing?.id ?: 0, epochDay = day, habit = DailyChallenge.HABIT, done = done))
}

/** Today's challenge with streak, points and badges, and a small celebration when it's completed. */
@Composable
fun DailyChallengeCard() {
    val ctx = LocalContext.current
    val repo = ctx.container.repo
    val actions = rememberActions()
    val today = Dates.today()
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    val logs by remember { repo.habitDao.observeLogs(today - 730, today) }.collectAsStateWithLifecycle(emptyList())
    val level = profile?.experience.orEmpty()
    val ch = remember(level) { DailyChallenge.forDay(today, level) }
    val days = challengeDays(logs)
    val done = today in days
    val streak = DailyChallenge.streak(days, today)
    val total = days.size
    val points = days.sumOf { d -> DailyChallenge.forDay(d, level).let { DailyChallenge.points(it.template, level, 0) } }

    // Celebration: the check pops and "+N points" floats up when the user completes it.
    val pop = remember { Animatable(1f) }
    val floatUp = remember { Animatable(0f) }
    var celebrate by remember { mutableStateOf(false) }
    LaunchedEffect(celebrate) {
        if (!celebrate) return@LaunchedEffect
        launch { pop.snapTo(0.4f); pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 300f)) }
        floatUp.snapTo(0f); floatUp.animateTo(1f, tween(1400, easing = FastOutSlowInEasing))
        celebrate = false
    }

    var sharing by remember { mutableStateOf(false) }
    if (sharing) ShareSheet("Share my challenge", onDismiss = { sharing = false }) {
        listOf(
            if (streak > 1) com.fitdecoded.india.backup.ShareCardFactory.streak(streak, "of daily challenges").copy(tab = "Challenge")
            else com.fitdecoded.india.backup.ShareCard(
                com.fitdecoded.india.backup.ShareCard.Kind.STATS, "Challenge", ch.template.title, "$total", if (total == 1) "win" else "wins", "${ch.template.title}: ${ch.text}",
                stats = listOf(com.fitdecoded.india.backup.ShareCard.Stat("$points", "Points")),
                picture = com.fitdecoded.india.R.drawable.hero_train_workout, quotes = com.fitdecoded.india.backup.ShareQuotes.Theme.HABIT,
                caption = "Daily challenge done: ${ch.template.title}, ${ch.text}.", filePrefix = "fitdecoded_challenge",
            ),
        )
    }

    FDCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.EmojiEvents, null, tint = FD.Accent)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("DAILY CHALLENGE · ${ch.template.kind.label.uppercase()}", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
                Text(ch.template.title, style = MaterialTheme.typography.titleMedium)
            }
            if (done || streak > 0) {
                IconButton({
                    sharing = true
                }) { Icon(Icons.Default.Share, "Share streak", tint = FD.Accent, modifier = Modifier.size(18.dp)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LocalFireDepartment, null, tint = if (streak > 0) FD.Warning else FD.TextFaint, modifier = Modifier.size(20.dp))
                Text("$streak", style = MaterialTheme.typography.titleMedium, color = if (streak > 0) FD.Warning else FD.TextFaint)
            }
        }
        Spacer(Modifier.height(8.dp))
        Box {
            Column {
                Text(ch.text, style = MaterialTheme.typography.headlineSmall, color = FD.Accent)
                Text(ch.template.how, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
            if (floatUp.value in 0.01f..0.99f) {
                Text("+${DailyChallenge.points(ch.template, level, streak)} points", style = MaterialTheme.typography.titleMedium, color = FD.Warning,
                    modifier = Modifier.align(Alignment.TopEnd).graphicsLayer { translationY = -60.dp.toPx() * floatUp.value; alpha = 1f - floatUp.value })
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (done) {
                Surface(shape = CircleShape, color = FD.AccentFill, modifier = Modifier.size(40.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Check, "Done", tint = FD.OnAccentFill) }
                }
                Column(Modifier.weight(1f)) {
                    Text("Done! Come back tomorrow for a new one.", style = MaterialTheme.typography.bodyMedium)
                    TextButton({ actions.run(guardKey = "daily_challenge_undo") { this.repo.setChallengeDone(today, false) } }) { Text("Undo", color = FD.TextMuted) }
                }
            } else {
                PrimaryButton("I did it", { actions.run(guardKey = "daily_challenge_done", onDone = { celebrate = true }) { this.repo.setChallengeDone(today, true) } }, Modifier.weight(1f), icon = Icons.Default.Check)
                SecondaryButton("Tutorial", { openUrl(ctx, youtubeTutorialUrl(ch.template.exercise)) }, icon = Icons.Default.PlayCircle)
            }
        }
        Spacer(Modifier.height(8.dp))
        val next = DailyChallenge.nextBadge(total)
        Text(buildString {
            append("$total done · $points points · best streak ${DailyChallenge.bestStreak(days)}")
            DailyChallenge.badges(total).lastOrNull()?.let { append(" · 🏅 ${it.name}") }
            next?.let { append(" · next badge in ${it.need - total}") }
        }, style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
    }
}
