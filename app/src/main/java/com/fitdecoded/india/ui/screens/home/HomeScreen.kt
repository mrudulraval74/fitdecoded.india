package com.fitdecoded.india.ui.screens.home

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.semantics.selected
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
import com.fitdecoded.india.ui.help.coachTarget
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.ui.theme.FDBrand
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0

/**
 * Today: one screen that answers "how am I doing and what do I do next?".
 * Top to bottom: who/streak, this week's logging strip, a card grid (what to do now, calories, workout,
 * water, steps), macros, your shortcuts and what's up next. Meals live on Food; trends, health and
 * progress live under the You tab, so this page stays calm.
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
    var historyLoaded by remember { mutableStateOf(false) }
    var nutritionDays by remember { mutableIntStateOf(0) }
    var tip by remember { mutableStateOf<WorkoutRecommender.Recommendation?>(null) }
    var activeStreak by remember { mutableIntStateOf(0) }
    var scheduledTodayDay by remember { mutableStateOf<com.fitdecoded.india.data.db.PlanDay?>(null) }
    var readiness by remember { mutableStateOf<ReadinessEngine.Readiness?>(null) }
    LaunchedEffect(todaySessions.size, openSession?.id, sleep?.id, recovery?.id, activity.size, meals.size) {
        val mealDays = repo.mealDao.dailyTotals(today - 90, today).map { it.epochDay }
        loggedDays = mealDays.toSet()
        nutritionDays = mealDays.count { it > today - 7 }
        activeStreak = computeActiveStreak(today, repo.activeDays(today))
        historyLoaded = true
        scheduledTodayDay = repo.planDao.active()?.let { pl ->
            val training = repo.planDao.days(pl.id).filter { !it.isRestDay && repo.planDao.dayExercises(it.id).isNotEmpty() }
            training.firstOrNull { com.fitdecoded.india.ui.screens.train.isScheduledToday(it.weekdays, dow) }
                // A plan whose days have no weekdays picked still offers its first training day.
                ?: training.firstOrNull { it.weekdays.isBlank() }
        }
        // No plan, no suggestion: Today only proposes a workout once the user has a plan of their own.
        tip = if (repo.planDao.active() == null) null else runCatching { WorkoutRecommender(repo).recommend() }.getOrNull()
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
            actions.run("Logged ${Units.fmtWater(ml, unitSys)}") { repo.addWater(ml, units = unitSys) }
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
                        actions.toast(when (s.state) {
                            com.fitdecoded.india.auth.CloudSync.State.ERROR -> "Sync problem: ${s.message ?: "try again"}"
                            com.fitdecoded.india.auth.CloudSync.State.CONFLICT, com.fitdecoded.india.auth.CloudSync.State.UPDATE_AVAILABLE -> "Not synced yet. See the sync card on Today."
                            else -> "Synced"
                        })
                    }
                } finally { refreshing = false }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
    var sharingDay by remember { mutableStateOf(false) }
    var showLevel by remember { mutableStateOf(false) }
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
        // Header: photo, greeting and today's status; your profile, search and streak on top, the rest in the ⋯ menu.
        val firstName = profile?.name?.split(" ")?.firstOrNull().orEmpty()
        // Re-checked every minute so the greeting changes while the app stays open.
        val hour by produceState(java.time.LocalTime.now().hour) {
            while (true) { kotlinx.coroutines.delay(60_000); value = java.time.LocalTime.now().hour }
        }
        val hello = greeting(hour)
        val kcalLeft = calTarget?.let { (it - nutrition.kcal).toInt() }
        FDHeroHeader(
            imageRes = com.fitdecoded.india.R.drawable.hero_auth_welcome,
            title = if (firstName.isBlank()) hello else "$hello, ${com.fitdecoded.india.ui.i18n.Phrases.keep(firstName)}",
            subtitle = when {
                kcalLeft == null -> Dates.fmtDow(today)
                kcalLeft >= 0 -> "%,d kcal left today".format(kcalLeft)
                else -> "%,d kcal over your target today".format(-kcalLeft)
            },
            leading = {
                com.fitdecoded.india.ui.screens.account.ProfileMenuButton(profile?.name, profile?.gender, nav)
            },
            actions = {
                StreakChip(activeStreak) { if (com.fitdecoded.india.LaunchFeatures.hides(R.CHALLENGES)) showLevel = true else nav(R.CHALLENGES) }
                com.fitdecoded.india.ui.screens.log.JumpButton(nav, onPhoto = true)
                com.fitdecoded.india.ui.components.MoreMenu(listOf(
                    com.fitdecoded.india.ui.components.MenuEntry("Activity log", Icons.Default.History) { nav(R.ACTIVITY_LOG) },
                    com.fitdecoded.india.ui.components.MenuEntry("Share today", Icons.Default.Share) { sharingDay = true },
                ), onHero = true)
            },
        ) {
            if (c.auth.configured) com.fitdecoded.india.ui.screens.account.SyncStatusLine(compact = true,
                modifier = Modifier.heightIn(min = 28.dp).clickable(role = Role.Button) { nav(R.ACCOUNT) })
        }
    Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(BentoGap)) {

        // The day picked in the week strip: null is today. A new day (midnight) starts on today again.
        var pickedDay by androidx.compose.runtime.saveable.rememberSaveable(today) { mutableStateOf<Long?>(null) }
        var weekOffset by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
        val pastDay = pickedDay?.takeIf { it < today }
        WeekStrip(today, pastDay ?: today, loggedDays, weekOffset, { weekOffset = it }) { d -> pickedDay = d.takeIf { it < today } }

        com.fitdecoded.india.owner.OwnerNotices()

        if (pastDay == null) com.fitdecoded.india.ui.screens.pro.AiCreditChip(nav, Modifier.align(Alignment.End))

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
                if (syncStatus.needsPassphrase) PrimaryButton("Enter passphrase", { nav(R.ACCOUNT) }, Modifier.fillMaxWidth())
                else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

        // The big card is the one thing to do now: resume an open workout (time-sensitive), else what fits the time of
        // day (breakfast in the morning, the workout in the evening, the daily report at night), else log food.
        val session = openSession
        val sd = scheduledTodayDay
        val t = tip
        val now = if (session == null) rightNow(
            hour = hour,
            loggedMeals = meals.map { MealType.of(it.mealType) }.toSet(),
            workoutDone = todaySessions.isNotEmpty(),
            workoutName = sd?.name ?: t?.takeIf { !it.isRestDay }?.title,
        ) else null
        fun startToday() {
            if (sd != null) actions.run(guardKey = "start_session", onDone = { nav(R.SESSION) }) { repo.startSession(sd.name, sd.id) }
            else nav(R.COACH_WORKOUT)
        }
        val nextMeal = nextMealToLog(defaultMeal(), meals.map { MealType.of(it.mealType) }.toSet())
        val logSlot = nextMeal ?: defaultMeal()
        val logTitle = nextMeal?.let { "Log ${it.label.lowercase()}" } ?: "Log food"

        // Everything the cards need is read here, before the cards, so moving a card on the Arrange page (FIT-185)
        // never moves a remembered value to another card.
        val stepGoal = settings?.stepGoal ?: 8000
        val steps = com.fitdecoded.india.health.HealthConnectSync.effectiveSteps(activity)
        val wGoal = targets?.waterMl ?: 3000
        val wAdd = if (Units.isImperial(unitSys)) 237 to "+8 oz" else 250 to "+250 ml"
        val allTools = rememberTools()
        val pinnedTools = remember(allTools, settings?.pinnedTools, goal?.primaryGoal) {
            val byId = allTools.associateBy { it.id }
            canonicalToolIds(settings?.pinnedTools ?: defaultPinnedFor(goal?.primaryGoal)).mapNotNull { byId[it] }
        }
        val fast by remember(repo) { repo.fastingDao.observeActive() }.collectAsStateWithLifecycle(null)
        val program = settings?.transformation
        val takenCount = dueDoses.count { it.takenAtMs != null }
        val nextDue = dueDoses.firstOrNull { it.takenAtMs == null && !it.skipped }
        val used = settings?.usedTools.orEmpty()
        val notTried = remember(allTools, used) { allTools.filter { it.group != ToolGroup.APP && it.id !in used } }
        val rewards = rememberRewards(listOf(todaySessions.size, meals.size, activeStreak))
        val tourSeen = settings?.tourSeen == true && !com.fitdecoded.india.ui.help.TourRequests.coachOpen.value
        val hasSleepOrRecovery by remember(repo) { repo.lifestyleDao.observeHasSleepOrRecovery() }.collectAsStateWithLifecycle(false)
        val layout = remember(profile?.todayLayout, goal?.primaryGoal) {
            com.fitdecoded.india.domain.TodayLayout.parse(profile?.todayLayout, goal?.primaryGoal?.let { com.fitdecoded.india.domain.Goal.of(it) })
        }
        // The First week card is on screen (running, and not switched off on the Arrange page).
        val firstWeekShown = rememberFirstWeekOn(today, tourSeen) &&
            layout.any { it.card == com.fitdecoded.india.domain.TodayLayout.Card.FIRST_WEEK && it.shown }

        // Nothing logged yet, ever (in the last 90 days): show goals and what to do first instead of zeros and empty bars.
        val firstDay = historyLoaded && loggedDays.isEmpty() && activeStreak == 0 && nutrition.kcal <= 0

        // Rows that always show, even with Up next switched off: a running fast and the next dose are time-critical.
        val fastRow: (@Composable () -> Unit)? = fast?.let { f -> {
            val elapsed = System.currentTimeMillis() - f.startAt
            ListRow(Icons.Default.Timer, "Fasting · ${Dates.fmtDuration(elapsed)} of ${f.targetHours}h",
                if (elapsed >= f.targetHours * 3_600_000L) "Goal reached · tap to end your fast" else "Started ${Dates.fmtTime(f.startAt)} · tap to see or end it") { nav(R.FASTING) }
        } }
        val doseRow: (@Composable () -> Unit)? = nextDue?.let { d -> {
            ListRow(Icons.Default.Vaccines, "Next dose: ${d.title}",
                "$takenCount of ${dueDoses.size} taken · due ${com.fitdecoded.india.ui.screens.lifestyle.formatScheduleTime(d.schedule.hour, d.schedule.minute)}",
                trailing = {
                    LimeButton("Take", {
                        actions.run("Logged ${d.title}", guardKey = "home_dose_${d.schedule.id}") {
                            com.fitdecoded.india.ui.screens.lifestyle.takeDose(repo, d, sups, today)
                        }
                    })
                }) { nav(R.MEDICATIONS) }
        } }

        @Composable fun MainCard() {
        BentoTop(
            big = { m ->
                when {
                    session != null -> BigTile(Icons.Default.PlayArrow, "Resume workout",
                        session.name + if (session.status == "paused") " · paused" else " · in progress", m) {
                        nav(if (com.fitdecoded.india.domain.Hyrox.isHyroxSession(session.name)) R.HYROX else R.SESSION)
                    }
                    now != null -> BigTile(
                        when (now.kind) {
                            RightNow.Kind.MEAL -> Icons.Default.Restaurant
                            RightNow.Kind.WORKOUT -> Icons.Default.FitnessCenter
                            RightNow.Kind.REPORT -> Icons.Default.Insights
                        },
                        if (now.kind == RightNow.Kind.WORKOUT) now.title else now.button,
                        when (now.kind) {
                            RightNow.Kind.MEAL -> "Snap, scan or search"
                            RightNow.Kind.WORKOUT -> now.sub
                            RightNow.Kind.REPORT -> "Food, workout and steps"
                        }, m, pro = now.kind == RightNow.Kind.REPORT && !proGuard.isPro,
                    ) {
                        when (now.kind) {
                            RightNow.Kind.MEAL -> nav(R.foodAdd(now.meal!!.name, today))
                            RightNow.Kind.WORKOUT -> startToday()
                            RightNow.Kind.REPORT -> nav(R.REPORTS)
                        }
                    }
                    proGuard.isPro -> BigTile(Icons.Default.PhotoCamera, "Snap a meal", "Photo or packet label", m) { nav(R.SNAP) }
                    else -> BigTile(Icons.Default.Restaurant, "Log food", "1 lakh+ foods, or just speak", m) {
                        com.fitdecoded.india.ui.screens.fuel.FoodSearchFocus.request(); nav(R.foodAdd(logSlot.name, today))
                    }
                }
            },
            top = { m ->
                val eaten = kotlin.math.round(nutrition.kcal).toInt()
                if (firstDay && calTarget != null) SmallTile(Icons.Default.LocalFireDepartment, "%,d kcal".format(calTarget), "Your goal for today", m) { nav(R.FUEL) }
                else SmallTile(Icons.Default.LocalFireDepartment, "%,d kcal eaten".format(eaten),
                    calTarget?.let { "of %,d today".format(it) } ?: "Open your food diary", m,
                    pill = calTarget?.takeIf { it > 0 }?.let { TilePill("${eaten * 100 / it}%") }) { nav(R.FUEL) }
            },
            bottom = { m ->
                val bigIsWorkout = session != null || now?.kind == RightNow.Kind.WORKOUT
                when {
                    bigIsWorkout -> SmallTile(Icons.Default.Restaurant, logTitle, if (nextMeal == null) "All meals logged · add more" else "Snap, scan or search", m, strong = true) { nav(R.foodAdd(logSlot.name, today)) }
                    todaySessions.isNotEmpty() -> SmallTile(Icons.Default.FitnessCenter, todaySessions.first().name, "Nice work, recover well", m,
                        pill = TilePill("Done"), strong = true) { nav(R.HISTORY) }
                    sd != null -> SmallTile(Icons.Default.FitnessCenter, sd.name, "In your plan, tap to start", m, pill = TilePill("Today"), strong = true) { startToday() }
                    t == null -> SmallTile(Icons.Default.FitnessCenter, "Workout", "Your exercises or AI", m, strong = true) { nav(R.TRAIN) }
                    t.isRestDay -> SmallTile(Icons.Default.Spa, "Rest day", "Or light cardio", m, pill = TilePill("Today"), strong = true) { nav(R.COACH_WORKOUT) }
                    else -> SmallTile(Icons.Default.FitnessCenter, t.title, t.focus.takeIf { it.isNotEmpty() }?.joinToString() ?: "Suggested by your coach", m,
                        pill = TilePill("Today"), strong = true) { nav(R.COACH_WORKOUT) }
                }
            },
        )
        }

        // Water and steps
        @Composable fun WaterSteps() {
        BentoRow(
            left = { m ->
                SmallTile(Icons.Default.WaterDrop, "Water", if (firstDay && water == 0) "Goal: ${Units.fmtWater(wGoal, unitSys)}" else "${Units.fmtWater(water, unitSys)} of ${Units.fmtWater(wGoal, unitSys)}", m,
                    pill = TilePill(wAdd.second, onClick = { actions.run("Logged ${wAdd.second}", guardKey = "home_water_${wAdd.first}") { repo.addWater(wAdd.first, units = unitSys) } },
                        onLongClick = { waterPicker = true }, longClickLabel = "Choose amount", description = "Add ${wAdd.second}")) { nav(R.WATER) }
            },
            right = { m ->
                SmallTile(Icons.AutoMirrored.Filled.DirectionsWalk, "Steps", if (firstDay && steps == null) "Goal: %,d".format(stepGoal) else (steps?.let { "%,d".format(it) } ?: "–") + " of %,d".format(stepGoal), m,
                    pill = steps?.takeIf { stepGoal > 0 }?.let { TilePill("${it * 100 / stepGoal}%") }) { nav(R.ACTIVITY) }
            },
        )
        }

        // Protein, carbs, fat and fibre against today's targets
        @Composable fun Nutrients() {
        val tg = targets
        if (tg == null) ListCard(listOf {
            ListRow(Icons.Default.Tune, "Set your daily targets", "Track protein, carbs and fat against a goal") { nav(R.TARGETS) }
        }) else if (firstDay) ListCard(listOf {
            ListRow(Icons.Default.Tune, "Your daily targets", "${tg.proteinG} g protein · ${tg.carbsG} g carbs · ${tg.fatG} g fat · ${tg.fibreG} g fibre") { nav(R.FUEL) }
        }) else MacroStrip(listOf(
            Triple("Protein", nutrition.protein, tg.proteinG.toDouble()), Triple("Carbs", nutrition.carbs, tg.carbsG.toDouble()),
            Triple("Fat", nutrition.fat, tg.fatG.toDouble()), Triple("Fibre", nutrition.fibre, tg.fibreG.toDouble()),
        // Why today's target moved (training day, watch activity), so a changing number never looks random.
        ), note = calTargetNote) { nav(R.FUEL) }
        }

        // Your shortcuts: the few tools you use most (pinned from All tools), so the other 40+ stay
        // out of the way until you need them.
        @Composable fun Shortcuts() {
        SectionTitle("Your shortcuts", action = "Edit", onAction = { nav(R.features(EDIT_SHORTCUTS)) })
        ShortcutGrid(pinnedTools, onOpen = { nav(it.route) }, onAll = { nav(R.features()) })
        }

        // Up next: what is due now, one row each.
        @Composable fun UpNext() {
        ListCard(buildList {
            // A running fast is time-critical, so it shows on Today until it is ended.
            fastRow?.let { add(it) }
            // At most one more row: the most useful thing for today, never a Pro upsell first.
            when {
                doseRow != null -> add(doseRow)
                program != null && today <= program.endEpochDay -> {
                    val n = (today - program.startEpochDay + 1).toInt().coerceIn(1, program.lengthDays)
                    val phase = com.fitdecoded.india.domain.Transformation.phases(program.lengthDays).first { it.contains(n) }
                    add { ListRow(Icons.Default.RocketLaunch, "Day $n of ${program.lengthDays}", "${program.goal.label} · ${phase.name} phase · see your roadmap") { nav(R.TRANSFORMATION) } }
                }
                program != null && today <= program.endEpochDay + 7 && !com.fitdecoded.india.LaunchFeatures.hides(R.TRANSFORMATION) ->
                    add { ListRow(Icons.Default.EmojiEvents, "${program.lengthDays}-day program complete", "Compare your photos and start the next one") { nav(R.TRANSFORMATION) } }
                (settings?.lastAdaptiveCheckInDay ?: 0L) + 7 <= today && nutritionDays >= 5 ->
                    add { ListRow(Icons.Default.Insights, "Weekly check-in ready", "Review your 7-day trend and calorie guidance") { nav(R.NUTRITION_INSIGHTS) } }
                proGuard.isPro -> add { ListRow(Icons.Default.AutoAwesome, "Ask your coach", "Food, training or recovery questions") { nav(R.coachChat()) } }
                com.fitdecoded.india.LaunchFeatures.hides(R.TRANSFORMATION) ->
                    add { ListRow(Icons.Default.Insights, "See your progress", "Weight trend, records and photos") { nav(R.PROGRESS) } }
                else -> add { ListRow(Icons.Default.RocketLaunch, "Start a transformation · PRO", "30–100 days: workouts, meals and reminders") { nav(R.TRANSFORMATION) } }
            }
            // Readiness from sleep, soreness and training load (Pro). Free users see it only once they log sleep or a
            // recovery check-in, so it isn't a daily Pro advert on an empty score (FIT-53).
            if (!com.fitdecoded.india.LaunchFeatures.hides(R.RECOVERY) && (proGuard.isPro || hasSleepOrRecovery)) add {
                val rd = readiness?.takeIf { proGuard.isPro }
                ListRow(Icons.Default.Bolt, "Readiness" + (rd?.score?.let { " $it%" } ?: ""), rd?.band ?: "One score from sleep, soreness and training",
                    trailing = {
                        if (!proGuard.isPro) com.fitdecoded.india.ui.screens.pro.ProBadge()
                        else Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
                    }) { proGuard.run(com.fitdecoded.india.billing.ProPlans.Feature.HABITS) { nav(R.RECOVERY) } }
            }
            // One feature you haven't opened yet, only while someone is still finding their way around (under 10 tried),
            // and not while the First week card shows, which already leads the way (FIT-53).
            if (settings != null && notTried.isNotEmpty() && used.size < 10 && !firstWeekShown) {
                val s = notTried[(today % notTried.size).toInt()]
                add { ListRow(s.icon, s.title, "New to you · ${allTools.count { it.id in used }} of ${allTools.size} tried",
                    trailing = { LimeButton("Try", { nav(s.route) }) }) { nav(s.route) } }
            }
        })
        }

        // Streak shields, badges and how XP is earned: on Challenges & habits when that page shows, here when it is hidden.
        if (showLevel) rewards?.let { r ->
            com.fitdecoded.india.ui.components.FDBottomSheet(onDismiss = { showLevel = false }, title = "Your level and streak") { RewardsCard(r) }
        }

        // A pop-up celebrates anything newly earned, even with the Rewards card off.
        RewardsCelebration(rewards)

        // An earlier day picked in the week strip: that day's log, here on Today, instead of today's cards.
        if (pastDay != null) PastDayView(pastDay, nav) { pickedDay = null; weekOffset = 0 }
        else {
            // The cards in the user's order (FIT-185). key() keeps each card's own state with it when it moves.
            // The backup reminder (never hidden) goes right after the first card that is on, so it stays near the top.
            val firstOn = layout.indexOfFirst { it.shown }
            layout.forEachIndexed { index, e ->
                androidx.compose.runtime.key(e.card.id) {
                    when (e.card) {
                        com.fitdecoded.india.domain.TodayLayout.Card.MAIN -> when {
                            e.shown -> MainCard()
                            // Off, but a workout is running: its card still shows, because it is time-sensitive.
                            session != null -> BigTile(Icons.Default.PlayArrow, "Resume workout",
                                session.name + if (session.status == "paused") " · paused" else " · in progress", Modifier.fillMaxWidth().height(150.dp)) {
                                nav(if (com.fitdecoded.india.domain.Hyrox.isHyroxSession(session.name)) R.HYROX else R.SESSION)
                            }
                        }
                        com.fitdecoded.india.domain.TodayLayout.Card.WATER_STEPS -> if (e.shown) WaterSteps()
                        com.fitdecoded.india.domain.TodayLayout.Card.NUTRIENTS -> if (e.shown) Nutrients()
                        // New users only: seven small steps for the first week (FIT-184).
                        com.fitdecoded.india.domain.TodayLayout.Card.FIRST_WEEK -> if (e.shown)
                            FirstWeekCard(nav, today, tourSeen = tourSeen)
                        com.fitdecoded.india.domain.TodayLayout.Card.SHORTCUTS -> if (e.shown) Shortcuts()
                        com.fitdecoded.india.domain.TodayLayout.Card.UP_NEXT -> when {
                            e.shown -> UpNext()
                            // Off, but a fast is running or a dose is due: those rows still show.
                            fastRow != null || doseRow != null -> ListCard(listOfNotNull(fastRow, doseRow))
                        }
                        // Level, streak and badges.
                        com.fitdecoded.india.domain.TodayLayout.Card.REWARDS -> if (e.shown) rewards?.let { RewardsCard(it, compact = true) { if (com.fitdecoded.india.LaunchFeatures.hides(R.CHALLENGES)) showLevel = true else nav(R.CHALLENGES) } }
                    }
                }
                // Shows only when nothing protects the data; "Not now" hides it for a week. Never hidden by the layout.
                if (index == firstOn) androidx.compose.runtime.key("backup") { BackupReminder(nav) }
            }
            if (firstOn < 0) androidx.compose.runtime.key("backup") { BackupReminder(nav) }

            // Always at the end, so the page can be arranged again even with every card off.
            TextButton({ nav(R.ARRANGE_TODAY) }, Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)) {
                Icon(Icons.Default.Dashboard, null, Modifier.size(18.dp), tint = FD.Accent2)
                Spacer(Modifier.width(6.dp))
                Text("Arrange this page", color = FD.Accent2)
            }
        }
    }
    }
    }
}

/** 🔥 streak: days in a row with a meal or workout logged (shields cover a missed day). Shown from day 0 so starting one feels like a goal. */
@Composable
private fun StreakChip(days: Int, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = FD.HeaderButton,
        modifier = Modifier.heightIn(min = 44.dp).semantics { contentDescription = "$days day streak" }) {
        Row(Modifier.padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.LocalFireDepartment, null, tint = if (days > 0) FD.Accent else FD.OnHeader.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("$days", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = FD.OnHeader)
        }
    }
}

/**
 * A week, Monday to Sunday. A filled dot marks days with food logged; today is highlighted.
 * Tap a day to see it here on Today ([selected] is marked); swipe right for earlier weeks (the last 12), left to come back. The strip follows
 * the finger and each week slides in, with the dates and "Back to this week" shown while looking at an earlier one.
 */
@Composable
private fun WeekStrip(today: Long, selected: Long, loggedDays: Set<Long>, weekOffset: Int, onWeek: (Int) -> Unit, onPickDay: (Long) -> Unit) {
    val monday = today - (Dates.date(today).dayOfWeek.value - 1) + 7L * weekOffset
    Column(Modifier.fillMaxWidth().coachTarget("week")) {
    androidx.compose.animation.AnimatedVisibility(weekOffset != 0) {
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (weekOffset == -1) "Last week · ${Dates.fmtShort(monday)} – ${Dates.fmtShort(monday + 6)}" else "${Dates.fmtShort(monday)} – ${Dates.fmtShort(monday + 6)}",
                style = MaterialTheme.typography.labelLarge, color = FD.TextMuted, modifier = Modifier.weight(1f))
            androidx.compose.material3.TextButton({ onWeek(0) }) { Text("Back to this week", color = FD.Accent) }
        }
    }
    Row(
        Modifier.fillMaxWidth().swipeSideways(
            onPrevious = if (weekOffset > -12) ({ onWeek(weekOffset - 1) }) else null,
            onNext = if (weekOffset < 0) ({ onWeek(weekOffset + 1) }) else null,
            follow = true,
        ).slideOnChange(weekOffset.toLong()),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        (0 until 7).forEach { i ->
            val d = monday + i
            val isSelected = d == selected
            val logged = d in loggedDays
            val future = d > today
            val date = Dates.date(d)
            Column(
                Modifier.width(42.dp).clip(RoundedCornerShape(16.dp))
                    .then(when {
                        isSelected -> Modifier.background(FD.Strong)
                        d == today -> Modifier.border(1.dp, FD.Border, RoundedCornerShape(16.dp)) // still easy to find while another day is shown
                        else -> Modifier
                    })
                    .then(if (!future) Modifier.clickable(onClickLabel = "Show this day") { onPickDay(d) } else Modifier)
                    .padding(vertical = 5.dp)
                    .semantics(mergeDescendants = true) {
                        this.selected = isSelected
                        contentDescription = date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()) +
                            if (logged) ", food logged" else if (future) "" else ", nothing logged"
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val ink = if (isSelected) FD.OnStrong else if (future) FD.TextFaint else FD.TextMuted
                Text(date.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall, color = ink)
                Text("${date.dayOfMonth}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    color = if (isSelected) FD.OnStrong else if (future) FD.TextFaint else FD.Text)
                Spacer(Modifier.height(2.dp))
                Box(Modifier.size(5.dp).clip(CircleShape).background(when {
                    logged && isSelected -> FD.OnStrong
                    logged -> FD.Accent
                    else -> androidx.compose.ui.graphics.Color.Transparent
                }))
            }
        }
    }
}
}

/** The meal to offer on Today: [now]'s, or the next one not logged yet once it is; null once all from now on are. */
internal fun nextMealToLog(now: MealType, logged: Set<MealType>): MealType? {
    val order = listOf(MealType.BREAKFAST, MealType.MORNING_SNACK, MealType.LUNCH, MealType.EVENING_SNACK, MealType.DINNER)
    return order.drop(order.indexOf(now).coerceAtLeast(0)).firstOrNull { it !in logged }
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

/** The big card at the top of Today: what to do right now. */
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

/** Good morning (5:00–11:59), Good afternoon (12:00–16:59), otherwise Good evening. */
internal fun greeting(hour: Int): String = when (hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}
