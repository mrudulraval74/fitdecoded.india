package com.fitdecoded.india.ui.screens.home

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.DailyNutrition
import com.fitdecoded.india.domain.AdaptiveCoach
import com.fitdecoded.india.domain.Analytics
import com.fitdecoded.india.domain.BodyCalculator
import com.fitdecoded.india.domain.GoalMix
import com.fitdecoded.india.data.repo.goals
import com.fitdecoded.india.domain.MealType
import com.fitdecoded.india.domain.ReadinessEngine
import com.fitdecoded.india.domain.TrainingMath
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.domain.WorkoutRecommender
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.fmt1
import kotlinx.coroutines.flow.flowOf

@Composable
fun HomeScreen(nav: (String) -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val actions = rememberActions()
    val today = remember { Dates.today() }
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    val goal by repo.goal.collectAsStateWithLifecycle(null)
    val targets by repo.targets.collectAsStateWithLifecycle(null)
    val latest by repo.weightDao.observeLatest().collectAsStateWithLifecycle(null)
    val nutrition by repo.mealDao.observeDayTotals(today).collectAsStateWithLifecycle(DailyNutrition(0.0, 0.0, 0.0, 0.0, 0.0))
    val water by repo.lifestyleDao.observeWaterTotal(today).collectAsStateWithLifecycle(0)
    val sleep by repo.lifestyleDao.observeSleepOn(today).collectAsStateWithLifecycle(null)
    val recovery by repo.lifestyleDao.observeRecoveryOn(today).collectAsStateWithLifecycle(null)
    val activity by repo.lifestyleDao.observeActivityOn(today).collectAsStateWithLifecycle(emptyList())
    val todayHealth by repo.healthDao.observeRange(today, today).collectAsStateWithLifecycle(emptyList())
    val openSession by repo.sessionDao.observeOpen().collectAsStateWithLifecycle(null)
    val todaySessions by repo.sessionDao.observeCompletedOn(today).collectAsStateWithLifecycle(emptyList())
    val supIntake by repo.supplementDao.observeIntakeOn(today).collectAsStateWithLifecycle(emptyList())
    val sups by repo.supplementDao.observeAll().collectAsStateWithLifecycle(emptyList())
    val meds by repo.medications.collectAsStateWithLifecycle(emptyList())
    val medProfile by repo.medicalProfile.collectAsStateWithLifecycle(null)
    val itemSchedules by repo.itemSchedules.collectAsStateWithLifecycle(emptyList())
    val medIntakeToday by repo.medicalDao.observeIntakeOn(today).collectAsStateWithLifecycle(emptyList())
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val hasNutrition = nutrition.kcal > 0 || nutrition.protein > 0
    val dow = remember(today) { Dates.date(today).dayOfWeek.value }
    val dueDoses = remember(dow, itemSchedules, meds, sups, medIntakeToday, supIntake) {
        com.fitdecoded.india.ui.screens.lifestyle.buildTodayDoseList(dow, itemSchedules, meds, sups, medIntakeToday, supIntake)
    }

    val effectiveCalTarget = targets?.let { t ->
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

    // Data refreshed whenever today's workouts change.
    var weekly by remember { mutableStateOf<List<Pair<Long, Int>>>(emptyList()) }
    var weightTrend by remember { mutableStateOf<List<ChartPoint>>(emptyList()) }
    var nutritionDays by remember { mutableIntStateOf(0) }
    var tip by remember { mutableStateOf<WorkoutRecommender.Recommendation?>(null) }
    var todayStats by remember { mutableStateOf<Triple<Int, Int, Double>?>(null) }
    var recentPrs by remember { mutableIntStateOf(0) }
    var activeStreak by remember { mutableIntStateOf(0) }
    var scheduledTodayDay by remember { mutableStateOf<com.fitdecoded.india.data.db.PlanDay?>(null) }
    var readiness by remember { mutableStateOf<ReadinessEngine.Readiness?>(null) }
    LaunchedEffect(todaySessions.size, latest?.id, openSession?.id, sleep?.id, recovery?.id, activity.size, nutrition.kcal, goal?.id, targets?.calories) {
        val a = Analytics(repo)
        weekly = a.weeklySessions(6)
        weightTrend = repo.weightDao.range(today - 29, today).map { ChartPoint(it.epochDay.toDouble() + Dates.dateTime(it.timestamp).hour / 24.0, it.weightKg, Dates.fmtShort(it.epochDay)) }
        nutritionDays = repo.mealDao.dailyTotals(today - 6, today).size
        val activeDays = (repo.mealDao.dailyTotals(today - 30, today).map { it.epochDay } +
            repo.sessionDao.completedInRange(today - 30, today).map { it.epochDay }).toSet()
        activeStreak = computeActiveStreak(today, activeDays)
        val dow = Dates.date(today).dayOfWeek.value
        val activePlan = repo.planDao.active()
        scheduledTodayDay = activePlan?.let { pl ->
            repo.planDao.days(pl.id).firstOrNull {
                !it.isRestDay &&
                    com.fitdecoded.india.ui.screens.train.isScheduledToday(it.weekdays, dow) &&
                    repo.planDao.dayExercises(it.id).isNotEmpty()
            }
        }
        tip = runCatching { WorkoutRecommender(repo).recommend() }.getOrNull()
        val sets = repo.sessionDao.completedSets(today, today)
        todayStats = if (todaySessions.isEmpty()) null else Triple(todaySessions.sumOf { (it.accumulatedActiveMs / 60000).toInt() }, sets.count { !TrainingMath.isWarmupRow(it) }, TrainingMath.volume(sets))
        recentPrs = repo.sessionDao.allRecords().count { Dates.dayOf(it.achievedAt) > today - 7 }

        readiness = repo.computeReadinessToday(today)
    }

    var homeTab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("Today") }
    if (homeTab != "Today" && homeTab != "Trends") homeTab = "Today"
    var confirmSyncAction by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().verticalScrollSafe().padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Dates.fmtDow(today), style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                val first = profile?.name?.split(" ")?.firstOrNull().orEmpty()
                Text(if (first.isBlank()) "Namaste" else "Namaste, $first", style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                if (c.auth.configured) com.fitdecoded.india.ui.screens.account.SyncStatusLine(compact = true,
                    modifier = Modifier.padding(top = 2.dp).heightIn(min = 28.dp).clickable(role = Role.Button) { nav(R.ACCOUNT) })
            }
            if (activeStreak >= 2) {
                Surface(
                    onClick = { nav(R.CHALLENGES) },
                    shape = RoundedCornerShape(14.dp),
                    color = FD.AccentFill.copy(alpha = 0.25f),
                ) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocalFireDepartment, "Streak", tint = FD.Warning, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("${activeStreak}d", style = MaterialTheme.typography.labelMedium, color = FD.Text)
                    }
                }
                Spacer(Modifier.width(4.dp))
            }
            IconButton({ nav(R.FEATURES) }) { Icon(Icons.Default.Apps, "All features", tint = FD.Accent) }
            Spacer(Modifier.width(4.dp))
            ProfileAvatar(profile?.name, 46.dp, Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Open profile") { nav(R.PROFILE) })
        }

        SegmentBar(listOf("Today", "Trends"), homeTab, { it }, { homeTab = it })

        // Announcement / update hint from the owner console.
        com.fitdecoded.india.owner.OwnerNotices()

        // One-tap sync conflict / update resolution banner with confirmation guard.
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

        // Resume in-progress workout (pinned on Trends; Today already showcases it in the top Hero Banner)
        if (homeTab != "Today") openSession?.let { s ->
            FDCard(onClick = { nav(R.SESSION) }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PlayCircle, null, tint = FD.Accent, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (s.status == "paused") "Workout paused" else "Workout in progress", style = MaterialTheme.typography.titleMedium)
                        Text("${s.name} · tap to resume", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                }
            }
        }

        when (homeTab) {
            "Today" -> {
                val sdHome = scheduledTodayDay
                val heroBadge = when {
                    openSession != null -> "In Progress"
                    sdHome != null -> "Today's Workout"
                    activeStreak >= 2 -> "${activeStreak}d Streak"
                    else -> Dates.fmtDow(today)
                }
                val heroTitle = when {
                    openSession != null -> "Resume ${openSession!!.name}"
                    todaySessions.isNotEmpty() -> "Workout complete today"
                    sdHome != null -> "Ready for ${sdHome.name}"
                    else -> "Today's daily hub"
                }
                val rdScore = readiness?.score
                val heroSub = when {
                    rdScore != null -> "Readiness $rdScore% (${readiness!!.band}) · ${nutrition.kcal.fmt0()} kcal fueled"
                    hasNutrition -> "${nutrition.kcal.fmt0()} kcal and ${nutrition.protein.fmt0()}g protein logged today"
                    openSession != null -> "Active session ready · log meals, sleep & steps to track readiness"
                    else -> "Stay hydrated, hit protein, and move well today"
                }
                val heroCta = when {
                    openSession != null -> "Resume"
                    todaySessions.isEmpty() && sdHome != null -> "Start workout"
                    else -> "Log meal"
                }
                FDHeroBanner(
                    imageRes = AppR.drawable.hero_home_today,
                    title = heroTitle,
                    subtitle = heroSub,
                    badge = heroBadge,
                    ctaLabel = heroCta,
                    onCta = {
                        when {
                            openSession != null -> nav(R.SESSION)
                            todaySessions.isEmpty() && sdHome != null -> actions.run(onDone = { nav(R.SESSION) }) { repo.startSession(sdHome.name, sdHome.id) }
                            else -> nav(R.foodAdd(defaultMeal().name, today))
                        }
                    },
                    height = 200.dp,
                )
                // Calories ring + macro bars (tap opens Fuel)
                val t = targets
                val homeCalTarget = effectiveCalTarget ?: t?.calories
                val rd = readiness
                val stepGoal = settings?.stepGoal ?: 8000
                val steps = com.fitdecoded.india.health.HealthConnectSync.effectiveSteps(activity)
                FDCard(onClick = { nav(R.FUEL) }, padding = 18.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProgressRing(if (homeCalTarget != null) (nutrition.kcal / homeCalTarget).toFloat() else 0f, size = 112.dp, stroke = 11.dp) {
                            val rem = homeCalTarget?.let { (it - nutrition.kcal).toInt() }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("%,d".format(if (rem == null) nutrition.kcal.toInt() else kotlin.math.abs(rem)), style = MaterialTheme.typography.headlineSmall)
                                Text(when { rem == null -> "kcal eaten"; rem >= 0 -> "kcal left"; else -> "kcal over" },
                                    style = MaterialTheme.typography.labelSmall, color = if (rem != null && rem < 0) FD.Warning else FD.TextFaint)
                            }
                        }
                        Spacer(Modifier.width(18.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (t != null) {
                                Meter("Protein", nutrition.protein, t.proteinG.toDouble(), "g", FD.Accent2)
                                Meter("Carbs", nutrition.carbs, t.carbsG.toDouble(), "g", FD.Carbs)
                                Meter("Fat", nutrition.fat, t.fatG.toDouble(), "g", FD.Fat)
                            } else {
                                Text("Set your daily targets to track protein, carbs and fat.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                                TextButton({ nav(R.TARGETS) }, contentPadding = PaddingValues(0.dp)) { Text("Set targets", color = FD.Accent) }
                            }
                        }
                    }
                }

                // Water / steps / readiness tiles
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val wGoal = t?.waterMl ?: 3000
                    val wAdd = if (Units.isImperial(unitSys)) 237 to "+8 oz" else 250 to "+250 ml"
                    HomeTile(Icons.Default.WaterDrop, FD.Water, Units.fmtWater(water, unitSys),
                        "of ${Units.fmtWater(wGoal, unitSys)}", Modifier.weight(1f), onClick = { nav(R.WATER) },
                        action = wAdd.second to { actions.run("Logged ${wAdd.second}", guardKey = "home_water_${wAdd.first}") { repo.addWater(wAdd.first) } })
                    HomeTile(Icons.AutoMirrored.Filled.DirectionsWalk, FD.Accent, steps?.let { "%,d".format(it) } ?: "–",
                        "of %,d steps".format(stepGoal), Modifier.weight(1f), onClick = { nav(R.ACTIVITY) })
                    HomeTile(Icons.Default.Bolt, when {
                        rd?.score == null -> FD.TextFaint
                        rd.score >= 80 -> FD.Accent
                        rd.score >= 60 -> FD.Accent2
                        rd.score >= 40 -> FD.Warning
                        else -> FD.Error
                    }, rd?.score?.let { "$it%" } ?: "–", rd?.band?.let { "readiness · $it" } ?: "readiness", Modifier.weight(1f), onClick = { nav(R.RECOVERY) })
                }

                // Single clean primary actions row (avoids duplicating Header, Water, Coach, and Health tab)
                val quick = listOf(
                    Triple("Weight", Icons.Default.MonitorWeight, R.weightAdd()),
                    Triple("Snap food", Icons.Default.PhotoCamera, R.foodPhoto(defaultMeal().name, today)),
                    Triple("Add meal", Icons.Default.Restaurant, R.foodAdd(defaultMeal().name, today)),
                    Triple("Workout", Icons.Default.FitnessCenter, if (openSession != null) R.SESSION else R.COACH_WORKOUT),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    quick.forEach { (label, icon, route) -> QuickAction(label, icon, Modifier.weight(1f)) { nav(route) } }
                }

                // Daily challenge lives on the dashboard so it's seen every day, not buried in Health › Wellness.
                DailyChallengeCard()

                // Personal coach concise card
                FDCard(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, null, tint = FD.Accent)
                        Spacer(Modifier.width(8.dp))
                        Text("Your coach today", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton({ nav(R.coachChat()) }) { Text("Ask", color = FD.Accent) }
                    }
                    val t = tip
                    val sd = scheduledTodayDay
                    CoachLine(Icons.Default.FitnessCenter, "Trainer", when {
                        todaySessions.isNotEmpty() -> "Workout done today. Nice work: recover well."
                        openSession != null -> "Resume ${openSession!!.name} · in progress"
                        sd != null -> "Scheduled today: ${sd.name} · tap to start"
                        t == null -> "Build a plan made for you."
                        t.isRestDay -> "Rest or light cardio today. ${t.explanation.take(70)}"
                        else -> "Today: ${t.title}" + (t.focus.takeIf { it.isNotEmpty() }?.let { " · ${it.joinToString()}" } ?: "")
                    }) {
                        when {
                            openSession != null -> nav(R.SESSION)
                            todaySessions.isEmpty() && sd != null -> actions.run(onDone = { nav(R.SESSION) }) { repo.startSession(sd.name, sd.id) }
                            t == null && todaySessions.isEmpty() -> nav(R.PLAN_BUILDER)
                            else -> nav(R.COACH_WORKOUT)
                        }
                    }
                    val tg = targets
                    val dietCal = effectiveCalTarget ?: tg?.calories ?: 0
                    CoachLine(Icons.Default.Restaurant, "Dietitian", if (tg == null) "Set targets for daily food guidance." else {
                        val left = tg.proteinG - nutrition.protein
                        val kcalLeft = dietCal - nutrition.kcal
                        if (left > 5) "${left.toInt()} g protein and ${kcalLeft.toInt().coerceAtLeast(0)} kcal to go."
                        else "Protein reached · ${kcalLeft.toInt().coerceAtLeast(0)} kcal left."
                    }) { nav(R.FUEL) }
                    if (dueDoses.isNotEmpty() || meds.any { it.isActive }) {
                        val takenCount = dueDoses.count { it.takenAtMs != null }
                        val nextDue = dueDoses.firstOrNull { it.takenAtMs == null && !it.skipped }
                        val medLine = when {
                            dueDoses.isEmpty() -> "${meds.count { it.isActive }} active medication(s) · tap to log or add reminders"
                            nextDue == null -> "All ${dueDoses.size} scheduled doses logged today ✔"
                            else -> "$takenCount / ${dueDoses.size} doses taken · next ${com.fitdecoded.india.ui.screens.lifestyle.formatScheduleTime(nextDue.schedule.hour, nextDue.schedule.minute)} (${nextDue.title})"
                        }
                        CoachLine(Icons.Default.Vaccines, "Meds & supplements", medLine) { nav(R.MEDICATIONS) }
                    }
                    CoachLine(Icons.Default.LocalHospital, "Health & first aid", "Care guides, fever/injury triage & emergency help") { nav(R.CARE) }
                }

                if ((settings?.lastAdaptiveCheckInDay ?: 0L) + 7 <= today && nutritionDays >= 5) {
                    FDCard(onClick = { nav(R.NUTRITION_INSIGHTS) }, padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Insights, null, tint = FD.Accent2)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Weekly coaching check-in ready", style = MaterialTheme.typography.titleSmall)
                                Text("Review your 7-day trend & calorie guidance.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                            }
                            Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
                        }
                    }
                }
            }

            else -> {
                FDHeroBanner(
                    imageRes = AppR.drawable.hero_progress_transform,
                    title = "Consistency & momentum",
                    subtitle = "Weight trajectory, weekly training frequency & readiness trends",
                    badge = "Trends",
                    height = 116.dp,
                )
                FDCard(onClick = { nav(R.HEALTH_HUB) }, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MonitorHeart, null, tint = FD.Accent)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Daily health, sleep, meds & labs", style = MaterialTheme.typography.titleSmall)
                            val activeMeds = meds.count { it.isActive }
                            val sub = listOfNotNull(
                                sleep?.let { "Sleep ${((it.sleepEnd - it.sleepStart) / 3_600_000.0).fmt1()}h" },
                                recovery?.let { "Recovery ${it.overall}/5" },
                                medProfile?.bloodGroup?.takeIf { it.isNotBlank() }?.let { "Blood $it" },
                                if (activeMeds > 0) "$activeMeds med(s)" else null,
                            ).joinToString(" · ").ifBlank { "Sleep, recovery, meds, labs & breathwork" }
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
                    }
                }
                // Body transformation
                SectionTitle("Body", action = "Weight log", onAction = { nav(R.WEIGHT) })
                FDCard(onClick = { nav(R.WEIGHT) }) {
                    val p = profile
                    if (p == null || latest == null) EmptyState(Icons.Default.MonitorWeight, "No weight yet", "Record your weight to see your trend.", action = "Add weight") { nav(R.weightAdd()) }
                    else {
                        val cur = latest!!.weightKg
                        val change = cur - p.startWeightKg
                        val bmi = BodyCalculator.bmi(cur, p.heightCm)
                        val totalNeeded = p.targetWeightKg - p.startWeightKg
                        val progress = if (totalNeeded == 0.0) 1f else (change / totalNeeded).toFloat().coerceIn(0f, 1f)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ProgressRing(progress, size = 84.dp) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.titleMedium, color = FD.Accent)
                                    Text("to goal", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            val wUnit = Units.weightUnit(unitSys)
                            Column(Modifier.weight(1f)) {
                                KpiRow(4, minTile = 92.dp) {
                                    StatTile("Current", Units.fmtWeight(cur, unitSys, withUnit = false), Modifier, wUnit)
                                    StatTile("Target", Units.fmtWeight(p.targetWeightKg, unitSys, withUnit = false), Modifier, wUnit)
                                    StatTile("Change", Units.fmtSignedWeight(change, unitSys).substringBefore(' '), Modifier, wUnit)
                                    StatTile("BMI", bmi?.fmt1() ?: "–", Modifier, sub = "est.")
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Height ${Units.fmtHeight(p.heightCm, unitSys)} · last weigh-in ${Dates.relative(latest!!.epochDay).lowercase()}", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    }
                }

                // Today's workout
                todayStats?.let { ts ->
                    FDCard(onClick = { nav(R.TRAIN) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.CheckCircle, null, tint = FD.Success); Spacer(Modifier.width(8.dp)); Text("Today: ${todaySessions.joinToString { it.name }}", style = MaterialTheme.typography.titleSmall) }
                        Spacer(Modifier.height(8.dp))
                        KpiRow(3) { StatTile("Duration", "${ts.first}", Modifier, "min"); StatTile("Sets", "${ts.second}", Modifier); StatTile("Volume", Units.kgToDisplay(ts.third, unitSys).fmt0(), Modifier, Units.weightUnit(unitSys)) }
                    }
                }

                SectionTitle("30-day charts & PRs", action = "Reports", onAction = { nav(R.REPORTS) })
                FDCard {
                    Text("Workouts per week", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    BarChart(weekly.map { Bar(Dates.fmtShort(it.first), it.second.toDouble()) }, height = 90.dp, target = profile?.workoutDaysPerWeek?.toDouble())
                    Spacer(Modifier.height(12.dp))
                    Text("Weight: last 30 days", style = MaterialTheme.typography.titleSmall)
                    val chartUnit = Units.weightUnit(unitSys)
                    LineChart(
                        weightTrend.map { it.copy(y = Units.kgToDisplay(it.y, unitSys)) },
                        height = 110.dp,
                        target = profile?.targetWeightKg?.let { Units.kgToDisplay(it, unitSys) },
                        unit = chartUnit,
                        description = "Weight trend",
                    )
                    Spacer(Modifier.height(8.dp))
                    KpiRow(2) {
                        StatTile("Nutrition logged", "$nutritionDays/7", Modifier, sub = "days this week")
                        StatTile("New PRs", "$recentPrs", Modifier, sub = "last 7 days", accent = if (recentPrs > 0) FD.Accent else FD.Text)
                    }
                }
            }
        }
    }
}

fun defaultMeal(): MealType = when (java.time.LocalTime.now().hour) {
    in 4..10 -> MealType.BREAKFAST; in 11..11 -> MealType.MORNING_SNACK; in 12..15 -> MealType.LUNCH; in 16..18 -> MealType.EVENING_SNACK; else -> MealType.DINNER
}

internal fun computeActiveStreak(today: Long, activeDays: Set<Long>): Int {
    var cursor = when {
        today in activeDays -> today
        (today - 1) in activeDays -> today - 1
        else -> return 0
    }
    var count = 0
    while (cursor in activeDays) {
        count++
        cursor--
    }
    return count
}

internal fun formatRemainingMacrosSummary(pLeft: Int, cLeft: Int, fLeft: Int): String {
    fun fmt(name: String, v: Int) = if (v >= 0) "$name ${v}g left" else "$name +${-v}g"
    return listOf(fmt("P", pLeft), fmt("C", cLeft), fmt("F", fLeft)).joinToString(" · ")
}

/** Compact metric tile from the redesign: tinted icon, big number, caption, optional quick-add chip. */
@Composable
private fun HomeTile(
    icon: ImageVector, tint: androidx.compose.ui.graphics.Color, value: String, caption: String, modifier: Modifier = Modifier,
    onClick: () -> Unit, action: Pair<String, () -> Unit>? = null,
) {
    FDCard(modifier, onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.weight(1f))
            if (action != null) {
                Surface(onClick = action.second, shape = RoundedCornerShape(10.dp), color = tint.copy(alpha = 0.16f),
                    modifier = Modifier.heightIn(min = 32.dp).semantics { contentDescription = "Add ${action.first}" }) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Icon(Icons.Default.Add, null, tint = tint, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text(caption, style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, maxLines = 2)
    }
}

@Composable
private fun QuickAction(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FDCard(modifier, onClick = onClick, padding = 8.dp) {
        Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(22.dp).align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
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

@Composable
private fun CoachLine(icon: ImageVector, role: String, text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = CircleShape, color = FD.Accent.copy(alpha = 0.14f), modifier = Modifier.size(34.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(18.dp)) }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(role.uppercase(), style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint, modifier = Modifier.size(18.dp))
    }
}
