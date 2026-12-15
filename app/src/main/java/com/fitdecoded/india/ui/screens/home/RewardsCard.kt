package com.fitdecoded.india.ui.screens.home

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.domain.Analytics
import com.fitdecoded.india.domain.DailyChallenge
import com.fitdecoded.india.domain.Rewards
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import kotlinx.coroutines.flow.first

/** Finished multi-day challenges don't change, so their result is worked out once per app run. */
private val finishedChallengeCache = java.util.concurrent.ConcurrentHashMap<Long, Rewards.ChallengeResult>()

/** Days with a meal or a finished workout logged: what the daily streak counts. */
suspend fun FitRepository.activeDays(today: Long): Set<Long> =
    (mealDao.dailyTotals(today - 3650, today).map { it.epochDay } +
        sessionDao.completedInRange(today - 3650, today).map { it.epochDay }).toSet()

/** Reads what's logged and works out streak, XP, level and rewards (see [Rewards]). */
suspend fun FitRepository.rewardsSummary(today: Long = Dates.today()): Rewards.Summary {
    val experience = profile.first()?.experience.orEmpty()
    val workouts = sessionDao.completedSetCounts(today).map { Rewards.Workout(it.epochDay, it.workingSets) }
    val active = (mealDao.dailyTotals(today - 3650, today).map { it.epochDay } + workouts.map { it.epochDay }).toSet()
    val dcDays = challengeDays(habitDao.observeLogs(today - 3650, today).first())
    val dcXp = dcDays.sumOf { d -> DailyChallenge.points(DailyChallenge.forDay(d, experience).template, experience, 0) }
    val analytics = Analytics(this)
    val challenges = habitDao.observeChallenges().first().mapNotNull { ch ->
        val lastDay = ch.startEpochDay + ch.durationDays - 1
        // Only a challenge whose last day has arrived can be fully complete.
        if (lastDay > today) return@mapNotNull null
        finishedChallengeCache[ch.id]?.takeIf { lastDay < today && it.durationDays == ch.durationDays }
            ?: analytics.challengeProgress(ch).let { p -> Rewards.ChallengeResult(ch.id, ch.name, ch.durationDays, p.completedDays) }
                .also { if (lastDay < today) finishedChallengeCache[ch.id] = it }
    }
    return Rewards.summarize(active, workouts, dcXp, challenges, today)
}

/** The rewards summary, refreshed whenever [key] changes. Null while loading. */
@Composable
fun rememberRewards(key: Any?): Rewards.Summary? {
    val repo = LocalContext.current.container.repo
    val state by produceState<Rewards.Summary?>(null, key) { value = runCatching { repo.rewardsSummary() }.getOrNull() }
    return state
}

/**
 * Level, XP to the next level, daily streak with shields, the next streak reward and the badges earned.
 * [compact] (Today) keeps the level, XP bar, next reward and Claim; the shield details, badges and how XP
 * is earned show on Challenges & habits, where the card is opened.
 */
@Composable
fun RewardsCard(s: Rewards.Summary, compact: Boolean = false, onClick: (() -> Unit)? = null) {
    FDCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.MilitaryTech, null, tint = FD.Warning)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("LEVEL & REWARDS", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
                Text("Level ${s.level} · ${s.title}", style = MaterialTheme.typography.titleMedium)
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics {
                contentDescription = "${s.streak.current} day streak, ${s.streak.shields} streak shields"
            }) {
                Icon(Icons.Default.LocalFireDepartment, null, tint = if (s.streak.current > 0) FD.Warning else FD.TextFaint, modifier = Modifier.size(20.dp))
                Text("${s.streak.current}", style = MaterialTheme.typography.titleMedium, color = if (s.streak.current > 0) FD.Warning else FD.TextFaint)
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Default.Shield, null, tint = if (s.streak.shields > 0) FD.Accent2 else FD.TextFaint, modifier = Modifier.size(18.dp))
                Text("${s.streak.shields}", style = MaterialTheme.typography.titleMedium, color = if (s.streak.shields > 0) FD.Accent2 else FD.TextFaint)
            }
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator({ s.levelProgress }, Modifier.fillMaxWidth(), color = FD.Accent, trackColor = FD.Border)
        Spacer(Modifier.height(4.dp))
        Text("${s.xpIntoLevel} / ${s.xpForNextLevel} XP to level ${s.level + 1} · ${s.xp} XP total",
            style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
        Spacer(Modifier.height(8.dp))
        s.nextStreakMilestone?.let { m ->
            val left = m.days - s.streak.current
            Text("Next streak reward: ${m.name} at ${m.days} days · +${m.xp} XP" + (if (left > 0) " ($left to go)" else ""),
                style = MaterialTheme.typography.bodySmall)
        }
        if (compact) {
            ProRewardRow(s)
            if (onClick != null) Text("Tap for shields, badges and how to earn XP", style = MaterialTheme.typography.labelSmall,
                color = FD.Accent, modifier = Modifier.padding(top = 6.dp))
            return@FDCard
        }
        Text(
            when {
                s.streak.shields >= Rewards.MAX_SHIELDS -> "Streak shields full: a missed day won't break your streak."
                s.streak.shields > 0 -> "${s.streak.shields} streak shield ready · next in ${s.streak.daysToNextShield} active day${if (s.streak.daysToNextShield == 1) "" else "s"}"
                else -> "Earn a streak shield in ${s.streak.daysToNextShield} active day${if (s.streak.daysToNextShield == 1) "" else "s"}: it saves your streak on a missed day."
            },
            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted,
        )
        s.nextTitle?.let { Text("Level ${it.fromLevel} unlocks the title \"${it.title}\"", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) }
        ProRewardRow(s)
        val badges = s.rewards.filter { it.kind != Rewards.Kind.LEVEL || Rewards.isTitle(it) }
        if (badges.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                badges.asReversed().forEach { r ->
                    Badge(
                        when (r.kind) { Rewards.Kind.STREAK -> "🔥 "; Rewards.Kind.LEVEL -> "⭐ "; Rewards.Kind.CHALLENGE -> "🏆 " } + r.title.substringBefore(" · "),
                        if (r.kind == Rewards.Kind.CHALLENGE) FD.Accent else FD.Warning,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("XP: workout +${Rewards.XP_PER_WORKOUT} (+${Rewards.XP_PER_SET} per working set) · daily challenge points · finished challenge +${Rewards.XP_PER_CHALLENGE_DAY} per day · streak rewards",
            style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
    }
}

/**
 * Free Pro days for streak milestones, when the owner has them switched on. The server checks the streak against
 * the days it saw this account check in, so the claim can be refused with a reason (shown as a message).
 */
@Composable
private fun ProRewardRow(s: Rewards.Summary) {
    val c = LocalContext.current.container
    if (!c.owner.configured) return
    val actions = rememberActions()
    val remote by c.owner.state.collectAsStateWithLifecycle()
    val table = remote.rewardProDays
    if (table.isEmpty()) return
    val claim = Rewards.proRewardToClaim(table, remote.claimedRewards, s.streak.current)
    val next = Rewards.nextProReward(table, remote.claimedRewards, s.streak.current)
    Spacer(Modifier.height(8.dp))
    if (claim != null) {
        PrimaryButton("Claim ${claim.proDays} free Pro days", {
            actions.run(guardKey = "claim_pro_reward") {
                val days = owner.claimReward(claim.milestone)
                actions.toast(if (days > 0) "$days free Pro days added. Enjoy Pro!" else "Already claimed")
            }
        }, Modifier.fillMaxWidth(), icon = Icons.Default.CardGiftcard)
        Text("For your ${claim.milestone}-day streak. Needs sign-in, and the app opened with internet on those days.",
            style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
    } else if (next != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CardGiftcard, null, tint = FD.Accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("${next.proDays} free Pro days at a ${next.milestone}-day streak (${next.milestone - s.streak.current} to go)",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

/**
 * Pops up once for rewards earned since the last visit (a new level, a streak milestone or a
 * finished challenge), with a share button. The first time, it shows what was already earned.
 */
@Composable
fun RewardsCelebration(s: Rewards.Summary?) {
    val ctx = LocalContext.current
    val c = ctx.container
    val actions = rememberActions()
    val prefs by c.settings.settings.collectAsStateWithLifecycle(null)
    var dismissed by remember(s) { mutableStateOf(false) }
    val st = prefs ?: return
    if (s == null || dismissed) return
    val seen = st.seenRewards ?: emptySet()
    val fresh = s.rewards.filter { it.id !in seen }
    if (fresh.isEmpty()) return
    val ids = s.rewards.map { it.id }.toSet()
    fun close() { dismissed = true; actions.run { settings.markRewardsSeen(ids) } }
    // Plain level-ups are folded into one line so the list stays short.
    val levelUps = fresh.filter { it.kind == Rewards.Kind.LEVEL && !Rewards.isTitle(it) }
    val shown = fresh.filter { it.kind != Rewards.Kind.LEVEL || Rewards.isTitle(it) }
    val headline = shown.lastOrNull()?.title ?: "Level ${s.level} · ${s.title}"
    FDDialog(
        title = if (fresh.size == 1) "Reward unlocked!" else "Rewards unlocked!",
        onDismiss = { close() },
        confirmLabel = "Share",
        onConfirm = {
            close()
            actions.run(guardKey = "share_reward") {
                com.fitdecoded.india.backup.ShareCardExporter(ctx).shareStreakMilestone(
                    title = "Reward unlocked",
                    headline = headline,
                    rows = listOf(
                        "Level" to "${s.level} · ${s.title}",
                        "Current Streak" to "${s.streak.current} day${if (s.streak.current == 1) "" else "s"}",
                        "Total XP" to "${s.xp}",
                    ),
                )
            }
        },
        dismissLabel = "Nice!",
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.MilitaryTech, null, tint = FD.Warning, modifier = Modifier.size(36.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Level ${s.level} · ${s.title}", style = MaterialTheme.typography.titleMedium)
                Text("${s.xp} XP · ${s.streak.current}-day streak", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
        }
        if (levelUps.isNotEmpty()) RewardLine(Icons.AutoMirrored.Filled.TrendingUp, FD.Accent, "Level up!", "You reached level ${s.level}")
        shown.takeLast(6).asReversed().forEach { r ->
            RewardLine(
                when (r.kind) { Rewards.Kind.STREAK -> Icons.Default.LocalFireDepartment; Rewards.Kind.LEVEL -> Icons.Default.Star; Rewards.Kind.CHALLENGE -> Icons.Default.EmojiEvents },
                if (r.kind == Rewards.Kind.CHALLENGE) FD.Accent else FD.Warning, r.title, r.detail,
            )
        }
        if (shown.size > 6) Text("and ${shown.size - 6} more", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
    }
}

@Composable
private fun RewardLine(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: androidx.compose.ui.graphics.Color, title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        }
    }
}
