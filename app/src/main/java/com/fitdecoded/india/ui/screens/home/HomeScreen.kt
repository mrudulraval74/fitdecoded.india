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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    LaunchedEffect(todaySessions.size, latest?.id, openSession?.id, sleep?.id, recovery?.id, activity.size, nutrition.kcal) {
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

    Column(Modifier.fillMaxSize().verticalScrollSafe().padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Dates.fmtDow(today).uppercase(), style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                Text("Hi ${profile?.name?.split(" ")?.firstOrNull().orEmpty()}", style = MaterialTheme.typography.headlineMedium)
                if (c.auth.configured) com.fitdecoded.india.ui.screens.account.SyncStatusLine(compact = true,
                    modifier = Modifier.padding(top = 2.dp).clickable { nav(R.ACCOUNT) })
            }
            if (activeStreak >= 2) {
                Surface(
                    onClick = { nav(R.CHALLENGES) },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    color = FD.Warning.copy(alpha = 0.16f),
                ) {
                    Text(
                        "🔥 ${activeStreak}d",
                        style = MaterialTheme.typography.labelSmall,
                        color = FD.Warning,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.width(4.dp))
            }
            IconButton({ nav(R.FEATURES) }) { Icon(Icons.Default.Apps, "All features", tint = FD.Accent) }
            Spacer(Modifier.width(4.dp))
            ProfileAvatar(profile?.name, 46.dp, Modifier.clickable { nav(R.PROFILE) })
        }

        SegmentBar(listOf("Today", "Lifestyle", "Trends"), homeTab, { it }, { homeTab = it })

        // One-tap sync conflict / update resolution banner when cloud and phone diverge.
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
                    PrimaryButton("Keep this phone", {
                        actions.run("Cloud updated with this phone's data") { sync.keepThisPhone() }
                    }, Modifier.weight(1f))
                    SecondaryButton("Use cloud", {
                        actions.run {
                            sync.applyCloud()
                            com.fitdecoded.india.ui.screens.account.restartApp(ctx)
                        }
                    }, Modifier.weight(1f))
                }
            }
        }

        // Resume in-progress workout (always pinned when active)
        openSession?.let { s ->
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
                // Daily Trio Hero: Nutrition + Readiness + Workout status side by side
                FDCard(padding = 14.dp) {
                    val t = targets
                    val homeCalTarget = effectiveCalTarget ?: t?.calories
                    val rd = readiness
                    val stepGoal = settings?.stepGoal ?: 8000
                    val steps = com.fitdecoded.india.health.HealthConnectSync.effectiveSteps(activity)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f).clickable { nav(R.FUEL) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            ProgressRing(if (homeCalTarget != null) (nutrition.kcal / homeCalTarget).toFloat() else 0f, size = 76.dp, stroke = 8.dp) {
                                Text(nutrition.kcal.fmt0(), style = MaterialTheme.typography.titleSmall)
                            }
                            Spacer(Modifier.height(4.dp))
                            val calCaption = homeCalTarget?.let {
                                val rem = (it - nutrition.kcal).toInt()
                                if (rem >= 0) "$rem left" else "${-rem} over"
                            } ?: "Calories"
                            Text(calCaption, style = MaterialTheme.typography.labelSmall, color = FD.TextMuted, maxLines = 1)
                        }
                        Column(Modifier.weight(1f).clickable { nav(R.RECOVERY) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            ProgressRing((rd?.score ?: 0) / 100f, size = 76.dp, stroke = 8.dp, color = when {
                                rd?.score == null -> FD.TextFaint
                                rd.score >= 80 -> FD.Accent
                                rd.score >= 60 -> FD.Accent2
                                rd.score >= 40 -> FD.Warning
                                else -> FD.Error
                            }) {
                                Text(rd?.score?.let { "$it%" } ?: "–", style = MaterialTheme.typography.titleSmall)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(rd?.band ?: "Readiness", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted, maxLines = 1)
                        }
                        Column(Modifier.weight(1f).clickable { nav(R.WATER) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            val wGoal = t?.waterMl ?: 3000
                            ProgressRing(water / wGoal.toFloat(), size = 76.dp, stroke = 8.dp, color = FD.Water) {
                                Text(Units.fmtWater(water, unitSys, withUnit = false), style = MaterialTheme.typography.titleSmall)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("${Units.waterUnit(unitSys)} water", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
                        }
                    }
                    if (t != null) {
                        Spacer(Modifier.height(10.dp))
                        Meter("Protein", nutrition.protein, t.proteinG.toDouble(), "g", FD.Protein)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            formatRemainingMacrosSummary(
                                pLeft = (t.proteinG - nutrition.protein).toInt(),
                                cLeft = (t.carbsG - nutrition.carbs).toInt(),
                                fLeft = (t.fatG - nutrition.fat).toInt(),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = FD.TextFaint,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            steps?.let { "Steps: %,d / %,d (%d%%)".format(it, stepGoal, it * 100 / stepGoal) } ?: "Hydration",
                            style = MaterialTheme.typography.bodySmall,
                            color = FD.TextMuted,
                            modifier = Modifier.weight(1f),
                        )
                        val w1 = if (Units.isImperial(unitSys)) 237 to "+8 oz" else 250 to "+250 ml"
                        val w2 = if (Units.isImperial(unitSys)) 473 to "+16 oz" else 500 to "+500 ml"
                        listOf(w1, w2).forEach { (ml, lbl) ->
                            Surface(
                                onClick = { actions.run("Logged $lbl") { repo.addWater(ml) } },
                                shape = RoundedCornerShape(10.dp),
                                color = FD.Water.copy(alpha = 0.14f),
                            ) {
                                Text(lbl, style = MaterialTheme.typography.labelSmall, color = FD.Water, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                            }
                        }
                    }
                }

                // Quick actions 4x2 grid
                val quick = listOf(
                    Triple("Add weight", Icons.Default.MonitorWeight, R.weightAdd()),
                    Triple("Snap food", Icons.Default.PhotoCamera, R.foodPhoto(defaultMeal().name, today)),
                    Triple("Add meal", Icons.Default.Restaurant, R.foodAdd(defaultMeal().name, today)),
                    Triple("Workout", Icons.Default.FitnessCenter, if (openSession != null) R.SESSION else R.COACH_WORKOUT),
                    Triple("Water", Icons.Default.WaterDrop, R.WATER),
                    Triple("Meds & ID", Icons.Default.Vaccines, R.MEDICATIONS),
                    Triple("AI coach", Icons.AutoMirrored.Filled.Chat, R.coachChat()),
                    Triple("All features", Icons.Default.Apps, R.FEATURES),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    quick.chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (label, icon, route) -> QuickAction(label, icon, Modifier.weight(1f)) { nav(route) } }
                        }
                    }
                }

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

            "Lifestyle" -> {
                readiness?.let { rd ->
                    FDCard(onClick = { nav(R.RECOVERY) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ProgressRing((rd.score ?: 0) / 100f, size = 68.dp, stroke = 8.dp, color = when {
                                rd.score == null -> FD.TextFaint
                                rd.score >= 75 -> FD.Accent
                                rd.score >= 55 -> FD.Accent2
                                else -> FD.Warning
                            }) { Text(rd.score?.let { "$it%" } ?: "–", style = MaterialTheme.typography.titleSmall) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("READINESS · ${rd.band.uppercase()}", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
                                Text(rd.advice, style = MaterialTheme.typography.bodySmall)
                                if (rd.components.isNotEmpty()) Text(rd.components.joinToString(" · ") { "${it.label} ${it.score}%" }, style = MaterialTheme.typography.labelSmall, color = FD.Accent2, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
                DailyChallengeCard()
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MiniCard(
                        "Water",
                        if (water > 0) Units.fmtWater(water, unitSys, withUnit = false) else "–",
                        Units.waterUnit(unitSys) + (targets?.let { " / ${Units.fmtWater(it.waterMl, unitSys, withUnit = false)}" } ?: ""),
                        Icons.Default.WaterDrop,
                        Modifier.weight(1f),
                    ) { nav(R.WATER) }
                    MiniCard("Sleep", sleep?.let { ((it.sleepEnd - it.sleepStart) / 3_600_000.0).fmt1() } ?: "–", if (sleep != null) "h · ${sleep!!.quality}/5" else "not recorded", Icons.Default.Bedtime, Modifier.weight(1f)) { nav(R.SLEEP) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val steps = com.fitdecoded.india.health.HealthConnectSync.effectiveSteps(activity)
                    val cardio = activity.filter { it.type != "steps" }.mapNotNull { it.durationMin }.takeIf { it.isNotEmpty() }?.sum()
                    val stepGoal = settings?.stepGoal ?: 8000
                    MiniCard("Activity", steps?.let { "%,d".format(it) } ?: cardio?.toString() ?: "–", if (steps != null) "of %,d steps (%d%%)".format(stepGoal, steps * 100 / stepGoal) else if (cardio != null) "min cardio" else "none logged", Icons.AutoMirrored.Filled.DirectionsWalk, Modifier.weight(1f)) { nav(R.ACTIVITY) }
                    MiniCard("Recovery", recovery?.let { "${it.overall}/5" } ?: "–", recovery?.let { "energy ${it.energy}/5" } ?: "check in", Icons.Default.Spa, Modifier.weight(1f)) { nav(R.RECOVERY) }
                }
                FDCard(onClick = { nav(R.HEALTH_HUB) }, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MonitorHeart, null, tint = FD.Accent)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Health, meds & lab tools", style = MaterialTheme.typography.titleSmall)
                            val activeMeds = meds.count { it.isActive }
                            val sub = if (medProfile?.bloodGroup?.isNotBlank() == true || activeMeds > 0) {
                                listOfNotNull(
                                    medProfile?.bloodGroup?.takeIf { it.isNotBlank() }?.let { "Blood $it" },
                                    if (activeMeds > 0) "$activeMeds active med(s)" else null,
                                    "Labs, supplements & first aid",
                                ).joinToString(" · ")
                            } else "Medications, Medical ID, supplements, labs & breathwork"
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        }
                        Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
                    }
                }
            }

            else -> {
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

@Composable
private fun QuickAction(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FDCard(modifier, onClick = onClick, padding = 8.dp) {
        Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(22.dp).align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 2, minLines = 2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun MiniCard(title: String, value: String, sub: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FDCard(modifier, onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
        }
        Spacer(Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, maxLines = 1)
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
