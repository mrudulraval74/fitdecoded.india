package com.fitdecoded.india.ui.screens.home

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.DailyNutrition
import com.fitdecoded.india.domain.AdaptiveCoach
import com.fitdecoded.india.domain.MealType
import com.fitdecoded.india.domain.ReadinessEngine
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.domain.WorkoutRecommender
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.ui.theme.FDRadius
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0

/**
 * Today: one screen that answers "how am I doing and what do I do next?".
 * Top to bottom: who/streak, this week's logging strip, calories left with three macro rings, the
 * one-tap Snap button, today's meals, water/steps/readiness, and what's up next. Everything else
 * (trends, health, progress) lives under the You tab so this page stays calm.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: (String) -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val actions = rememberActions()
    val proGuard = com.fitdecoded.india.ui.screens.pro.rememberProGuard()
    // Database queries are remembered per day: building them on every redraw restarted all of them each time.
    val today = rememberToday()
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    val goal by repo.goal.collectAsStateWithLifecycle(null)
    val targets by repo.targets.collectAsStateWithLifecycle(null)
    val nutrition by remember(repo, today) { repo.mealDao.observeDayTotals(today) }.collectAsStateWithLifecycle(DailyNutrition(0.0, 0.0, 0.0, 0.0, 0.0))
    val meals by remember(repo, today) { repo.mealDao.observeDay(today) }.collectAsStateWithLifecycle(emptyList())
    val mealItems by remember(repo, today) { repo.mealDao.observeDayItems(today) }.collectAsStateWithLifecycle(emptyList())
    val water by remember(repo, today) { repo.lifestyleDao.observeWaterTotal(today) }.collectAsStateWithLifecycle(0)
    val sleep by remember(repo, today) { repo.lifestyleDao.observeSleepOn(today) }.collectAsStateWithLifecycle(null)
    val recovery by remember(repo, today) { repo.lifestyleDao.observeRecoveryOn(today) }.collectAsStateWithLifecycle(null)
    val activity by remember(repo, today) { repo.lifestyleDao.observeActivityOn(today) }.collectAsStateWithLifecycle(emptyList())
    val todayHealth by remember(repo, today) { repo.healthDao.observeRange(today, today) }.collectAsStateWithLifecycle(emptyList())
    val openSession by remember(repo) { repo.sessionDao.observeOpen() }.collectAsStateWithLifecycle(null)
    val todaySessions by remember(repo, today) { repo.sessionDao.observeCompletedOn(today) }.collectAsStateWithLifecycle(emptyList())
    val supIntake by remember(repo, today) { repo.supplementDao.observeIntakeOn(today) }.collectAsStateWithLifecycle(emptyList())
    val sups by remember(repo) { repo.supplementDao.observeAll() }.collectAsStateWithLifecycle(emptyList())
    val meds by repo.medications.collectAsStateWithLifecycle(emptyList())
    val itemSchedules by repo.itemSchedules.collectAsStateWithLifecycle(emptyList())
    val medIntakeToday by remember(repo, today) { repo.medicalDao.observeIntakeOn(today) }.collectAsStateWithLifecycle(emptyList())
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val dow = remember(today) { Dates.date(today).dayOfWeek.value }
    val dueDoses = remember(dow, itemSchedules, meds, sups, medIntakeToday, supIntake) {
        com.fitdecoded.india.ui.screens.lifestyle.buildTodayDoseList(dow, itemSchedules, meds, sups, medIntakeToday, supIntake)
    }

    val calTargetNote = targets?.let { t ->
        AdaptiveCoach.targetBreakdown(
            baseKcal = t.calories,
            trainedToday = todaySessions.isNotEmpty(),
            cyclingEnabled = settings?.calorieCyclingEnabled == true,
            cyclingBonusKcal = settings?.calorieCyclingBonusKcal ?: 250,
            activeKcal = todayHealth.firstOrNull { it.type == "active_kcal" }?.value,
            activeCreditPct = settings?.activeCalorieCreditPct ?: 0,
        )
    }
    val calTarget = targets?.let { t ->
        val activeKcal = todayHealth.firstOrNull { it.type == "active_kcal" }?.value
        AdaptiveCoach.effectiveDailyCalories(
            baseKcal = t.calories,
            trainedToday = todaySessions.isNotEmpty(),
            cyclingEnabled = settings?.calorieCyclingEnabled == true,
            cyclingBonusKcal = settings?.calorieCyclingBonusKcal ?: 250,
            activeKcal = activeKcal,
            activeCreditPct = settings?.activeCalorieCreditPct ?: 0,
        )
    }

    var loggedDays by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var nutritionDays by remember { mutableIntStateOf(0) }
    var tip by remember { mutableStateOf<WorkoutRecommender.Recommendation?>(null) }
    var activeStreak by remember { mutableIntStateOf(0) }
    var scheduledTodayDay by remember { mutableStateOf<com.fitdecoded.india.data.db.PlanDay?>(null) }
    var readiness by remember { mutableStateOf<ReadinessEngine.Readiness?>(null) }
    LaunchedEffect(todaySessions.size, openSession?.id, sleep?.id, recovery?.id, activity.size, meals.size) {
        val mealDays = repo.mealDao.dailyTotals(today - 30, today).map { it.epochDay }
        loggedDays = mealDays.toSet()
        nutritionDays = mealDays.count { it > today - 7 }
        activeStreak = computeActiveStreak(today, repo.activeDays(today))
        scheduledTodayDay = repo.planDao.active()?.let { pl ->
            repo.planDao.days(pl.id).firstOrNull {
                !it.isRestDay &&
                    com.fitdecoded.india.ui.screens.train.isScheduledToday(it.weekdays, dow) &&
                    repo.planDao.dayExercises(it.id).isNotEmpty()
            }
        }
        tip = runCatching { WorkoutRecommender(repo).recommend() }.getOrNull()
        readiness = repo.computeReadinessToday(today)
    }

    var confirmSyncAction by remember { mutableStateOf<String?>(null) }

    // Long-press + on the Water tile: log a different amount.
    var waterPicker by remember { mutableStateOf(false) }
    if (waterPicker) {
        val imperial = Units.isImperial(unitSys)
        val presets = if (imperial) listOf(4, 8, 12, 16, 24) else listOf(100, 150, 330, 500, 750)
        var custom by remember { mutableStateOf("") }
        fun log(ml: Int) {
            waterPicker = false
            actions.run("Logged ${Units.fmtWater(ml, unitSys)}") { repo.addWater(ml) }
        }
        FDDialog("Log water", { waterPicker = false }, "Log", confirmEnabled = (custom.toIntOrNull() ?: 0) > 0,
            onConfirm = { custom.toIntOrNull()?.let { log(if (imperial) (it * 29.5735).toInt() else it) } }) {
            Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.forEach { v -> FDChip(if (imperial) "$v oz" else "$v ml", false) { log(if (imperial) (v * 29.5735).toInt() else v) } }
            }
            Spacer(Modifier.height(10.dp))
            NumberField(custom, { custom = it }, "Other amount", Modifier.fillMaxWidth(), if (imperial) "oz" else "ml", decimal = false)
        }
    }

    // Pull down to sync with the cloud right away (when cloud sync is on).
    var refreshing by remember { mutableStateOf(false) }
    val pullScope = rememberCoroutineScope()
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            pullScope.launch {
                refreshing = true
                try {
                    if (c.sync.enabled) {
                        val s = c.sync.syncNow()
                        actions.toast(if (s.state == com.fitdecoded.india.auth.CloudSync.State.ERROR) "Sync problem: ${s.message ?: "try again"}" else "Synced")
                    }
                } finally { refreshing = false }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
    var sharingDay by remember { mutableStateOf(false) }
        if (sharingDay) com.fitdecoded.india.ui.components.ShareSheet("Share my progress", onDismiss = { sharingDay = false }) {
            val steps = com.fitdecoded.india.health.HealthConnectSync.effectiveSteps(activity)
            val factory = com.fitdecoded.india.backup.ShareCardFactory
            val kcal = kotlin.math.round(nutrition.kcal).toInt()
            val stats = buildList {
                if (kcal > 0) add(com.fitdecoded.india.backup.ShareCard.Stat("%,d".format(java.util.Locale.US, kcal), "kcal eaten"))
                if (kcal > 0) add(com.fitdecoded.india.backup.ShareCard.Stat("${factory.number(nutrition.protein)} g", "Protein"))
                if (water > 0) add(com.fitdecoded.india.backup.ShareCard.Stat(Units.fmtWater(water, unitSys), "Water"))
            }
            val trained = todaySessions.sumOf { (it.accumulatedActiveMs / 60_000L).toInt() }
            val myDay = when {
                // The strongest thing of the day leads: training, then steps, then protein.
                trained > 0 -> Triple("$trained", "min", "of training: " + todaySessions.joinToString(" + ") { it.name })
                (steps ?: 0) > 0 -> Triple("%,d".format(java.util.Locale.US, steps), "", "steps today")
                kcal > 0 -> Triple(factory.number(nutrition.protein), "g", "protein today")
                else -> null
            }?.let { (big, unit, label) ->
                com.fitdecoded.india.backup.ShareCard(
                    com.fitdecoded.india.backup.ShareCard.Kind.STATS, "My day", "My day", big, unit, label,
                    stats = stats.filter { trained > 0 || (steps ?: 0) > 0 || it.label != "Protein" } + listOfNotNull(steps?.takeIf { trained > 0 && it > 0 }?.let { com.fitdecoded.india.backup.ShareCard.Stat("%,d".format(java.util.Locale.US, it), "Steps") }),
                    picture = com.fitdecoded.india.R.drawable.hero_home_today, quotes = com.fitdecoded.india.backup.ShareQuotes.Theme.HABIT,
                    caption = "My day: ${listOf(big, unit).filter { it.isNotEmpty() }.joinToString(" ")} $label.", filePrefix = "fitdecoded_day",
                )
            }
            listOfNotNull(myDay, factory.week(repo, today), activeStreak.takeIf { it > 1 }?.let { factory.streak(it) })
        }
    Column(Modifier.fillMaxSize().verticalScrollSafe().padding(bottom = 16.dp)) {
        // Header: photo, greeting and streak; Jump to and your profile on top, the rest in the ⋯ menu.
        FDHeroHeader(
            imageRes = com.fitdecoded.india.R.drawable.hero_auth_welcome,
            title = "Today",
            height = 250.dp,
            actions = {
                com.fitdecoded.india.ui.screens.log.JumpButton(nav, onPhoto = true)
                Spacer(Modifier.width(4.dp))
                ProfileAvatar(profile?.name, 40.dp, Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Open profile") { nav(R.PROFILE) })
                com.fitdecoded.india.ui.components.MoreMenu(listOf(
                    com.fitdecoded.india.ui.components.MenuEntry("Activity log", Icons.Default.History) { nav(R.ACTIVITY_LOG) },
                    com.fitdecoded.india.ui.components.MenuEntry("Share today", Icons.Default.Share) { sharingDay = true },
                ), onHero = true)
            },
        ) {
            HeroEyebrow(Dates.fmtDow(today))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val first = profile?.name?.split(" ")?.firstOrNull().orEmpty()
                // Re-checked every minute so the greeting changes while the app stays open.
                val hour by produceState(java.time.LocalTime.now().hour) {
                    while (true) { kotlinx.coroutines.delay(60_000); value = java.time.LocalTime.now().hour }
                }
                val hello = greeting(hour)
                Text(if (first.isBlank()) hello else "$hello, $first", style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                StreakChip(activeStreak) { nav(R.CHALLENGES) }
            }
            if (c.auth.configured) com.fitdecoded.india.ui.screens.account.SyncStatusLine(compact = true,
                modifier = Modifier.heightIn(min = 28.dp).clickable(role = Role.Button) { nav(R.ACCOUNT) })
        }
    Column(Modifier.padding(horizontal = 16.dp).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {

        WeekStrip(today, loggedDays) { d -> com.fitdecoded.india.ui.screens.fuel.FuelDiaryDay.requested.value = d; nav(R.FUEL) }

        com.fitdecoded.india.owner.OwnerNotices()

        // Sync conflict / update: one-tap resolution, with a confirmation guard.
        val syncStatus by c.sync.status.collectAsStateWithLifecycle()
        val ctx = LocalContext.current
        if (c.auth.configured && (syncStatus.state == com.fitdecoded.india.auth.CloudSync.State.CONFLICT || syncStatus.state == com.fitdecoded.india.auth.CloudSync.State.UPDATE_AVAILABLE)) {
            val isConflict = syncStatus.state == com.fitdecoded.india.auth.CloudSync.State.CONFLICT
            FDCard(padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (isConflict) Icons.Default.SyncProblem else Icons.Default.CloudDownload, null, tint = FD.Warning)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (isConflict) "Sync conflict" else "Cloud update available", style = MaterialTheme.typography.titleSmall, color = FD.Warning)
                        Text(syncStatus.message ?: "Choose which copy to keep.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                    TextButton({ nav(R.ACCOUNT) }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Details", color = FD.Accent2) }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("Keep this phone", { confirmSyncAction = "phone" }, Modifier.weight(1f))
                    SecondaryButton("Use cloud", { confirmSyncAction = "cloud" }, Modifier.weight(1f))
                }
            }
        }
        when (confirmSyncAction) {
            "phone" -> ConfirmDialog(
                title = "Keep this phone's data?",
                text = "Your cloud backup will be updated with this phone's current data.",
                confirm = "Keep this phone",
                onConfirm = { actions.run("Cloud updated with this phone's data", guardKey = "sync_keep_phone") { sync.keepThisPhone() } },
                onDismiss = { confirmSyncAction = null },
            )
            "cloud" -> ConfirmDialog(
                title = "Use cloud data?",
                text = "Data on this phone will be replaced by your synced cloud data (a local safety copy is kept). The app will restart.",
                confirm = "Replace & restart",
                onConfirm = {
                    actions.run(guardKey = "sync_use_cloud") {
                        sync.applyCloud()
                        com.fitdecoded.india.ui.screens.account.restartApp(ctx)
                    }
                },
                onDismiss = { confirmSyncAction = null },
            )
        }

        // Resume an in-progress workout: always first, it's time-sensitive.
        openSession?.let { s ->
            FDCard(onClick = { nav(R.SESSION) }, padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PlayCircle, null, tint = FD.Accent, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (s.status == "paused") "Workout paused" else "Workout in progress", style = MaterialTheme.typography.titleMedium)
                        Text("${s.name} · tap to resume", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                }
            }
        }

        // Right now: the one thing to do at this time of day (breakfast in the morning, the workout in the
        // evening, the daily report at night). Everything else stays on this page below; only the top card changes.
        if (openSession == null) {
            val now = rightNow(
                hour = java.time.LocalTime.now().hour,
                loggedMeals = meals.map { MealType.of(it.mealType) }.toSet(),
                workoutDone = todaySessions.isNotEmpty(),
                workoutName = scheduledTodayDay?.name ?: tip?.takeIf { !it.isRestDay }?.title,
            )
            now?.let { n ->
                RightNowCard(n) {
                    when (n.kind) {
                        RightNow.Kind.MEAL -> nav(R.foodAdd(n.meal!!.name, today))
                        RightNow.Kind.WORKOUT -> scheduledTodayDay?.let { sd ->
                            actions.run(onDone = { nav(R.SESSION) }) { repo.startSession(sd.name, sd.id) }
                        } ?: nav(R.COACH_WORKOUT)
                        RightNow.Kind.REPORT -> nav(R.REPORTS)
                    }
                }
            }
        }

        // Calories left + macro rings
        CaloriesCard(nutrition, calTarget, targets, calTargetNote, onOpen = { nav(R.FUEL) }, onSetTargets = { nav(R.TARGETS) })

        // What you've eaten today
        TodayMealsCard(meals, mealItems, onOpen = { nav(R.FUEL) }, pro = proGuard.isPro,
            onSnap = { if (proGuard.isPro) nav(R.SNAP) else { com.fitdecoded.india.ui.screens.fuel.FoodSearchFocus.request(); nav(R.foodAdd(defaultMeal().name, today)) } })

        // Shows only when nothing protects the data; "Not now" hides it for a week.
        BackupReminder(nav)

        // Water / steps / readiness (the readiness score is Pro)
        val rd = readiness?.takeIf { proGuard.isPro }
        val stepGoal = settings?.stepGoal ?: 8000
        val steps = com.fitdecoded.india.health.HealthConnectSync.effectiveSteps(activity)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val wGoal = targets?.waterMl ?: 3000
            val wAdd = if (Units.isImperial(unitSys)) 237 to "+8 oz" else 250 to "+250 ml"
            HomeTile(Icons.Default.WaterDrop, FD.Accent, Units.fmtWater(water, unitSys),
                "of ${Units.fmtWater(wGoal, unitSys)}", Modifier.weight(1f), onClick = { nav(R.WATER) },
                action = wAdd.second to { actions.run("Logged ${wAdd.second}", guardKey = "home_water_${wAdd.first}") { repo.addWater(wAdd.first) } },
                onLongAction = { waterPicker = true })
            HomeTile(Icons.AutoMirrored.Filled.DirectionsWalk, FD.Accent, steps?.let { "%,d".format(it) } ?: "–",
                "of %,d steps".format(stepGoal), Modifier.weight(1f), onClick = { nav(R.ACTIVITY) })
            HomeTile(Icons.Default.Bolt, FD.Accent, if (!proGuard.isPro) "PRO" else rd?.score?.let { "$it%" } ?: "–", rd?.band?.let { "readiness · $it" } ?: "readiness", Modifier.weight(1f),
                onClick = { proGuard.run(com.fitdecoded.india.billing.ProPlans.Feature.HABITS) { nav(R.RECOVERY) } })
        }

        // Your shortcuts: the few tools you use most (pinned from All tools), so the other 40+ stay
        // out of the way until you need them.
        val allTools = rememberTools()
        val pinnedTools = remember(allTools, settings?.pinnedTools, goal?.primaryGoal) {
            val byId = allTools.associateBy { it.id }
            (settings?.pinnedTools ?: defaultPinnedFor(goal?.primaryGoal)).mapNotNull { byId[it] }
        }
        SectionTitle(if (settings?.pinnedTools == null && goal != null) "Your top tools" else "Shortcuts", action = "Edit", onAction = { nav(R.features()) })
        // The "All tools" button fills the last cell while there's room; with all 10 pinned, "Edit" above still opens it.
        ShortcutStrip(pinnedTools, onOpen = { nav(it.route) }, modifier = Modifier.offset(y = (-8).dp),
            trailing = if (pinnedTools.size < MAX_PINNED_TOOLS) { m -> ShortcutButton(Icons.Default.Apps, "All tools", m) { nav(R.features()) } } else null)

        // Discover: one feature you haven't opened yet, so the rest of the app doesn't stay hidden.
        val used = settings?.usedTools.orEmpty()
        val notTried = remember(allTools, used) { allTools.filter { it.group != ToolGroup.APP && it.id !in used } }
        // Only while someone is still finding their way around (under 10 features tried).
        if (settings != null && notTried.isNotEmpty() && used.size < 10) {
            DiscoverCard(
                tried = allTools.count { it.id in used },
                total = allTools.size,
                suggestion = notTried[(today % notTried.size).toInt()],
                onTry = { t -> nav(t.route) },
                onSeeAll = { nav(R.features()) },
            )
        }

        // Up next: one clear suggestion instead of a wall of coach lines.
        SectionTitle("Up next")
        val sd = scheduledTodayDay
        val t = tip
        if (openSession == null) {
            val (title, sub) = when {
                todaySessions.isNotEmpty() -> "Workout done today" to "Nice work. Recover well and hit your protein."
                sd != null -> "Today: ${sd.name}" to "Scheduled in your plan · tap to start"
                t == null -> "Build your training plan" to "A plan made for your goal, gear and days"
                t.isRestDay -> "Rest or light cardio" to t.explanation.take(90)
                else -> "Today: ${t.title}" to (t.focus.takeIf { it.isNotEmpty() }?.joinToString() ?: "Suggested by your coach")
            }
            NextRow(Icons.Default.FitnessCenter, title, sub) {
                when {
                    todaySessions.isEmpty() && sd != null -> actions.run(onDone = { nav(R.SESSION) }) { repo.startSession(sd.name, sd.id) }
                    t == null && todaySessions.isEmpty() -> nav(R.PLAN_BUILDER)
                    todaySessions.isNotEmpty() -> nav(R.HISTORY)
                    else -> nav(R.COACH_WORKOUT)
                }
            }
        }
        // A running fast is time-critical, so it shows on Today until it is ended.
        val fast by repo.fastingDao.observeActive().collectAsStateWithLifecycle(null)
        fast?.let { f ->
            val elapsed = System.currentTimeMillis() - f.startAt
            NextRow(Icons.Default.Timer, "Fasting · ${Dates.fmtDuration(elapsed)} of ${f.targetHours}h",
                if (elapsed >= f.targetHours * 3_600_000L) "Goal reached · tap to end your fast" else "Started ${Dates.fmtTime(f.startAt)} · tap to see or end it") { nav(R.FASTING) }
        }
        // At most one more card after the workout: the most useful thing for today, never a Pro upsell first.
        val program = settings?.transformation
        val takenCount = dueDoses.count { it.takenAtMs != null }
        val nextDue = dueDoses.firstOrNull { it.takenAtMs == null && !it.skipped }
        when {
            nextDue != null -> NextRow(Icons.Default.Vaccines, "Next dose: ${nextDue.title}",
                "$takenCount of ${dueDoses.size} taken · due ${com.fitdecoded.india.ui.screens.lifestyle.formatScheduleTime(nextDue.schedule.hour, nextDue.schedule.minute)}") { nav(R.MEDICATIONS) }
            program != null && today <= program.endEpochDay -> {
                val n = (today - program.startEpochDay + 1).toInt().coerceIn(1, program.lengthDays)
                val phase = com.fitdecoded.india.domain.Transformation.phases(program.lengthDays).first { it.contains(n) }
                NextRow(Icons.Default.RocketLaunch, "Day $n of ${program.lengthDays}", "${program.goal.label} · ${phase.name} phase · see your roadmap") { nav(R.TRANSFORMATION) }
            }
            program != null && today <= program.endEpochDay + 7 ->
                NextRow(Icons.Default.EmojiEvents, "${program.lengthDays}-day program complete", "Compare your photos and start the next one") { nav(R.TRANSFORMATION) }
            (settings?.lastAdaptiveCheckInDay ?: 0L) + 7 <= today && nutritionDays >= 5 ->
                NextRow(Icons.Default.Insights, "Weekly check-in ready", "Review your 7-day trend and calorie guidance") { nav(R.NUTRITION_INSIGHTS) }
            proGuard.isPro -> NextRow(Icons.Default.AutoAwesome, "Ask your coach", "Food, training or recovery questions, answered from your data") { nav(R.coachChat()) }
            else -> NextRow(Icons.Default.RocketLaunch, "Start a transformation · PRO", "30–100 days: workout plan, meal plan and reminders in one") { nav(R.TRANSFORMATION) }
        }

        // Level, streak and badges; a pop-up celebrates anything newly earned.
        val rewards = rememberRewards(listOf(todaySessions.size, meals.size, activeStreak))
        rewards?.let { RewardsCard(it, compact = true) { nav(R.CHALLENGES) } }
        RewardsCelebration(rewards)
    }
    }
    }
}

/** "You've tried 18 of 52 features" with one you haven't opened yet and a Try button. */
@Composable
private fun DiscoverCard(tried: Int, total: Int, suggestion: Tool, onTry: (Tool) -> Unit, onSeeAll: () -> Unit) {
    FDCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(if (total == 0) 0f else tried.toFloat() / total, size = 46.dp, stroke = 5.dp, color = FD.Accent2) {
                Text("$tried", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                HeroEyebrow("Discover", FD.Accent2)
                Text("You've tried $tried of $total features", style = MaterialTheme.typography.titleSmall)
            }
            TextButton(onSeeAll) { Text("See all", color = FD.Accent) }
        }
        Spacer(Modifier.height(10.dp))
        Surface(onClick = { onTry(suggestion) }, shape = RoundedCornerShape(FDRadius.Button), color = FD.CardRaised, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(suggestion.icon, null, tint = FD.Accent, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(suggestion.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(suggestion.subtitle, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Surface(color = FD.AccentFill, shape = RoundedCornerShape(12.dp)) {
                    Text("Try", color = FD.OnAccentFill, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }
        }
    }
}

/** 🔥 streak: days in a row with a meal or workout logged (shields cover a missed day). Shown from day 0 so starting one feels like a goal. */
@Composable
private fun StreakChip(days: Int, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = if (days > 0) FD.Warning.copy(alpha = 0.16f) else FD.BgSecondary,
        modifier = Modifier.semantics { contentDescription = "$days day streak" }) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.LocalFireDepartment, null, tint = if (days > 0) FD.Warning else FD.TextFaint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(3.dp))
            Text("$days", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = FD.Text)
        }
    }
}

/**
 * A week, Monday to Sunday. A filled dot marks days with food logged; today is highlighted.
 * Tap a day to open its Fuel diary; swipe right for earlier weeks (the last 4), left to come back.
 */
@Composable
private fun WeekStrip(today: Long, loggedDays: Set<Long>, onOpenDay: (Long) -> Unit) {
    var weekOffset by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val monday = today - (Dates.date(today).dayOfWeek.value - 1) + 7L * weekOffset
    Row(
        Modifier.fillMaxWidth().swipeSideways(
            onPrevious = { if (weekOffset > -4) weekOffset-- },
            onNext = { if (weekOffset < 0) weekOffset++ },
        ),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        (0 until 7).forEach { i ->
            val d = monday + i
            val isToday = d == today
            val logged = d in loggedDays
            val future = d > today
            val date = Dates.date(d)
            Column(
                Modifier.width(42.dp).clip(RoundedCornerShape(16.dp))
                    .then(if (isToday) Modifier.background(FD.AccentFill) else Modifier)
                    .then(if (!future) Modifier.clickable(onClickLabel = "Open food diary") { onOpenDay(d) } else Modifier)
                    .padding(vertical = 8.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()) +
                            if (logged) ", food logged" else if (future) "" else ", nothing logged"
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val ink = if (isToday) FD.OnAccentFill else if (future) FD.TextFaint else FD.TextMuted
                Text(date.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall, color = ink)
                Text("${date.dayOfMonth}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    color = if (isToday) FD.OnAccentFill else if (future) FD.TextFaint else FD.Text)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.size(6.dp).clip(CircleShape).background(when {
                    logged && isToday -> FD.OnAccentFill
                    logged -> FD.Accent
                    else -> androidx.compose.ui.graphics.Color.Transparent
                }))
            }
        }
    }
}

/** One big "kcal left" number, with protein, carbs and fat as three rings underneath. */
@Composable
private fun CaloriesCard(
    n: DailyNutrition, calTarget: Int?, targets: com.fitdecoded.india.data.db.NutritionTargets?, targetNote: String?,
    onOpen: () -> Unit, onSetTargets: () -> Unit,
) {
    FDCard(onClick = onOpen, padding = 18.dp) {
        val rem = calTarget?.let { (it - n.kcal).toInt() }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("%,d".format(if (rem == null) n.kcal.toInt() else kotlin.math.abs(rem)),
                    style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold,
                    color = if (rem != null && rem < 0) FD.Warning else FD.Text)
                Text(when {
                    rem == null -> "kcal eaten today"
                    rem >= 0 -> "kcal left of %,d".format(calTarget)
                    else -> "kcal over your %,d target".format(calTarget)
                }, style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
                // Why today's target moved (training day, watch activity), so a changing number never looks random.
                targetNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint) }
            }
            ProgressRing(if (calTarget != null && calTarget > 0) (n.kcal / calTarget).toFloat() else 0f, size = 72.dp, stroke = 9.dp) {
                Icon(Icons.Default.LocalFireDepartment, null, tint = FD.Accent, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        if (targets == null) {
            Text("Set your daily targets to track protein, carbs and fat.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            TextButton(onSetTargets, contentPadding = PaddingValues(0.dp)) { Text("Set targets", color = FD.Accent) }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MacroRing("Protein", n.protein, targets.proteinG.toDouble(), FD.Accent2)
                MacroRing("Carbs", n.carbs, targets.carbsG.toDouble(), FD.Carbs)
                MacroRing("Fat", n.fat, targets.fatG.toDouble(), FD.Fat)
            }
        }
    }
}

@Composable
private fun MacroRing(label: String, value: Double, target: Double, color: androidx.compose.ui.graphics.Color) {
    val left = (target - value).toInt()
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics(mergeDescendants = true) {
        contentDescription = "$label ${value.toInt()} of ${target.toInt()} grams"
    }) {
        ProgressRing(if (target > 0) (value / target).toFloat() else 0f, size = 76.dp, stroke = 8.dp, color = color) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${kotlin.math.abs(left)}g", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    color = if (left < 0) FD.Warning else FD.Text)
                Text(if (left >= 0) "left" else "over", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
    }
}

/** Today's meals in one compact card: slot, calories and what was in it. */
@Composable
private fun TodayMealsCard(
    meals: List<com.fitdecoded.india.data.db.Meal>, items: List<com.fitdecoded.india.data.db.MealItem>,
    onOpen: () -> Unit, pro: Boolean, onSnap: () -> Unit,
) {
    SectionTitle("Today's meals", action = if (meals.isNotEmpty()) "Diary" else null, onAction = onOpen)
    val byMeal = items.groupBy { it.mealId }
    val logged = meals.filter { byMeal[it.id].orEmpty().isNotEmpty() }
    if (logged.isEmpty()) {
        FDCard(onClick = onSnap, padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Restaurant, null, tint = FD.TextFaint, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Nothing logged yet", style = MaterialTheme.typography.titleSmall)
                    Text(if (pro) "Snap your plate and the calories fill in for you." else "Search or speak what you ate, e.g. \"2 roti and dal\".", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
            }
        }
        return
    }
    FDCard(onClick = onOpen, padding = 6.dp) {
        logged.forEach { m ->
            val its = byMeal[m.id].orEmpty()
            val label = if (MealType.of(m.mealType) == MealType.CUSTOM && m.customName.isNotBlank()) m.customName else MealType.of(m.mealType).label
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (m.photoPath != null) {
                    coil.compose.AsyncImage(java.io.File(m.photoPath), null, Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                } else {
                    Surface(shape = RoundedCornerShape(12.dp), color = FD.BgSecondary, modifier = Modifier.size(44.dp)) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Restaurant, null, tint = FD.TextFaint, modifier = Modifier.size(20.dp)) }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.titleSmall)
                    Text(its.joinToString { it.name }, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Text("${kotlin.math.round(its.sumOf { it.kcal }).toInt()} kcal", style = MaterialTheme.typography.labelLarge, color = FD.Text)
            }
        }
    }
}

@Composable
private fun NextRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    FDCard(onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = FD.Accent.copy(alpha = 0.14f), modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(20.dp)) }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
        }
    }
}

fun defaultMeal(): MealType = when (java.time.LocalTime.now().hour) {
    in 4..10 -> MealType.BREAKFAST; in 11..11 -> MealType.MORNING_SNACK; in 12..15 -> MealType.LUNCH; in 16..18 -> MealType.EVENING_SNACK; else -> MealType.DINNER
}

/** Days in a row with something logged; a streak shield covers a missed day (see [com.fitdecoded.india.domain.Rewards.streak]). */
internal fun computeActiveStreak(today: Long, activeDays: Set<Long>): Int =
    com.fitdecoded.india.domain.Rewards.streak(activeDays, today).current

internal fun formatRemainingMacrosSummary(pLeft: Int, cLeft: Int, fLeft: Int): String {
    fun fmt(name: String, v: Int) = if (v >= 0) "$name ${v}g left" else "$name +${-v}g"
    return listOf(fmt("P", pLeft), fmt("C", cLeft), fmt("F", fLeft)).joinToString(" · ")
}

/** Compact metric tile from the redesign: tinted icon, big number, caption, optional quick-add chip. */
@Composable
private fun HomeTile(
    icon: ImageVector, tint: androidx.compose.ui.graphics.Color, value: String, caption: String, modifier: Modifier = Modifier,
    onClick: () -> Unit, action: Pair<String, () -> Unit>? = null, onLongAction: (() -> Unit)? = null,
) {
    FDCard(modifier, onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.weight(1f))
            if (action != null) {
                // Tap: the quick amount. Long-press (if offered): pick another amount.
                Box(
                    Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.16f))
                        .combinedClickable(onClick = action.second, onLongClick = onLongAction, onLongClickLabel = if (onLongAction != null) "Choose amount" else null)
                        .semantics { contentDescription = "Add ${action.first}" }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Add, null, tint = tint, modifier = Modifier.size(16.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text(caption, style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, maxLines = 2)
    }
}


@Composable
fun MiniCard(title: String, value: String, sub: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FDCard(modifier, onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = FD.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The card at the top of Today: what to do right now. */
internal data class RightNow(val kind: Kind, val title: String, val sub: String, val button: String, val meal: MealType? = null) {
    enum class Kind { MEAL, WORKOUT, REPORT }
}

/**
 * Picks the "Right now" card from the time of day and what is already done: the next unlogged meal,
 * the planned workout from late afternoon, and the daily report at night. Null when nothing is due.
 */
internal fun rightNow(hour: Int, loggedMeals: Set<MealType>, workoutDone: Boolean, workoutName: String?): RightNow? {
    fun meal(m: MealType) = RightNow(RightNow.Kind.MEAL, "Time for ${m.label.lowercase()}", "Snap it, scan it or search 1 lakh+ foods", "Log ${m.label.lowercase()}", m)
    return when {
        hour in 5..10 && MealType.BREAKFAST !in loggedMeals -> meal(MealType.BREAKFAST)
        hour in 12..15 && MealType.LUNCH !in loggedMeals -> meal(MealType.LUNCH)
        hour in 16..20 && !workoutDone && workoutName != null ->
            RightNow(RightNow.Kind.WORKOUT, "Start $workoutName", "Your workout for today", "Start workout")
        hour in 19..22 && MealType.DINNER !in loggedMeals -> meal(MealType.DINNER)
        hour >= 21 || hour < 2 -> RightNow(RightNow.Kind.REPORT, "Your day in review", "Calories, protein, workout and steps for today", "Open daily report")
        else -> null
    }
}

@Composable
private fun RightNowCard(n: RightNow, onClick: () -> Unit) {
    val icon = when (n.kind) {
        RightNow.Kind.MEAL -> Icons.Default.Restaurant
        RightNow.Kind.WORKOUT -> Icons.Default.FitnessCenter
        RightNow.Kind.REPORT -> Icons.Default.Insights
    }
    FDCard(padding = 14.dp) {
        Text("RIGHT NOW", style = MaterialTheme.typography.labelSmall, color = FD.Accent, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(FD.Accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(n.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(n.sub, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(10.dp))
        PrimaryButton(n.button, onClick, Modifier.fillMaxWidth())
    }
}

/** Good morning (5:00–11:59), Good afternoon (12:00–16:59), otherwise Good evening. */
internal fun greeting(hour: Int): String = when (hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}
