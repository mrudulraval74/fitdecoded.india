package com.fitdecoded.india.ui.screens.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.DailyNutrition
import com.fitdecoded.india.domain.Analytics
import com.fitdecoded.india.domain.BodyCalculator
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.MealType
import com.fitdecoded.india.domain.TrainingMath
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
    val openSession by repo.sessionDao.observeOpen().collectAsStateWithLifecycle(null)
    val todaySessions by repo.sessionDao.observeCompletedOn(today).collectAsStateWithLifecycle(emptyList())
    val supIntake by repo.supplementDao.observeIntakeOn(today).collectAsStateWithLifecycle(emptyList())
    val hasNutrition = nutrition.kcal > 0 || nutrition.protein > 0

    // Data refreshed whenever today's workouts change.
    var weekly by remember { mutableStateOf<List<Pair<Long, Int>>>(emptyList()) }
    var weightTrend by remember { mutableStateOf<List<ChartPoint>>(emptyList()) }
    var nutritionDays by remember { mutableIntStateOf(0) }
    var tip by remember { mutableStateOf<WorkoutRecommender.Recommendation?>(null) }
    var todayStats by remember { mutableStateOf<Triple<Int, Int, Double>?>(null) }
    var recentPrs by remember { mutableIntStateOf(0) }
    LaunchedEffect(todaySessions.size, latest?.id, openSession?.id) {
        val a = Analytics(repo)
        weekly = a.weeklySessions(6)
        weightTrend = repo.weightDao.range(today - 29, today).map { ChartPoint(it.epochDay.toDouble() + Dates.dateTime(it.timestamp).hour / 24.0, it.weightKg, Dates.fmtShort(it.epochDay)) }
        nutritionDays = repo.mealDao.dailyTotals(today - 6, today).size
        tip = runCatching { WorkoutRecommender(repo).recommend() }.getOrNull()
        val sets = repo.sessionDao.completedSets(today, today)
        todayStats = if (todaySessions.isEmpty()) null else Triple(todaySessions.sumOf { (it.accumulatedActiveMs / 60000).toInt() }, sets.count { !it.isWarmup }, TrainingMath.volume(sets))
        recentPrs = repo.sessionDao.allRecords().count { Dates.dayOf(it.achievedAt) > today - 7 }
    }

    Column(Modifier.fillMaxSize().verticalScrollSafe().padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Dates.fmtDow(today).uppercase(), style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                Text("Hi ${profile?.name?.split(" ")?.firstOrNull().orEmpty()}", style = MaterialTheme.typography.headlineMedium)
            }
            BrandLogo(44.dp)
        }

        // Resume in-progress workout
        openSession?.let { s ->
            FDCard(onClick = { nav(R.SESSION) }) {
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

        // Quick actions
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val quick = listOf(
                Triple("Add weight", Icons.Default.MonitorWeight, R.weightAdd()),
                Triple("Capture food", Icons.Default.PhotoCamera, R.foodPhoto(MealType.LUNCH.name, today)),
                Triple("Add meal", Icons.Default.Restaurant, R.foodAdd(defaultMeal().name, today)),
                Triple("Start workout", Icons.Default.FitnessCenter, if (openSession != null) R.SESSION else R.COACH_WORKOUT),
                Triple("Add water", Icons.Default.WaterDrop, R.WATER),
                Triple("Record sleep", Icons.Default.Bedtime, R.SLEEP),
                Triple("Measurements", Icons.Default.Straighten, R.MEASUREMENTS),
                Triple("Ask AI coach", Icons.AutoMirrored.Filled.Chat, R.COACH_CHAT),
            )
            items(quick) { (label, icon, route) -> QuickAction(label, icon) { nav(route) } }
        }

        // Body overview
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
                    ProgressRing(progress, size = 92.dp) { Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.titleLarge, color = FD.Accent); Text("to goal", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
                    } }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row { StatTile("Current", cur.fmt1(), Modifier.weight(1f), "kg"); StatTile("Target", p.targetWeightKg.fmt1(), Modifier.weight(1f), "kg") }
                        Row { StatTile("Change", (if (change > 0) "+" else "") + change.fmt1(), Modifier.weight(1f), "kg"); StatTile("BMI", bmi?.fmt1() ?: "–", Modifier.weight(1f), sub = "est.") }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Height ${p.heightCm.fmt0()} cm · Goal: ${Goal.of(goal?.primaryGoal).label} · last weigh-in ${Dates.relative(latest!!.epochDay).lowercase()}", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
            }
        }

        // Today's workout
        SectionTitle("Today's workout", action = "Train", onAction = { nav(R.TRAIN) })
        FDCard {
            val ts = todayStats
            if (ts != null) {
                Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.CheckCircle, null, tint = FD.Success); Spacer(Modifier.width(8.dp)); Text("Completed: ${todaySessions.joinToString { it.name }}", style = MaterialTheme.typography.titleSmall) }
                Spacer(Modifier.height(10.dp))
                Row { StatTile("Duration", "${ts.first}", Modifier.weight(1f), "min"); StatTile("Sets", "${ts.second}", Modifier.weight(1f)); StatTile("Volume", ts.third.fmt0(), Modifier.weight(1f), "kg") }
            } else if (tip != null) {
                val t = tip!!
                Text(if (t.isRestDay) "Suggested: rest day" else "Suggested: ${t.title}", style = MaterialTheme.typography.titleMedium)
                if (!t.isRestDay) Text("${t.exercises.size} exercises · ${t.focus.joinToString()}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Spacer(Modifier.height(10.dp))
                PrimaryButton(if (t.isRestDay) "See why" else "View & start", { nav(R.COACH_WORKOUT) }, Modifier.fillMaxWidth(), icon = Icons.Default.FitnessCenter)
            } else Text("Loading…", color = FD.TextFaint)
        }

        // Nutrition overview
        SectionTitle("Nutrition today", action = "Fuel", onAction = { nav(R.FUEL) })
        FDCard(onClick = { nav(R.FUEL) }) {
            val t = targets
            if (!hasNutrition) EmptyState(Icons.Default.Restaurant, "Nothing logged today", "Log your first meal to track calories and protein.", action = "Add meal") { nav(R.foodAdd(defaultMeal().name, today)) }
            else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressRing(if (t != null) (nutrition.kcal / t.calories).toFloat() else 0f, size = 92.dp) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(nutrition.kcal.fmt0(), style = MaterialTheme.typography.titleLarge)
                            Text(t?.let { "of ${it.calories}" } ?: "kcal", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Meter("Protein", nutrition.protein, t?.proteinG?.toDouble(), "g", FD.Protein)
                        Meter("Carbs", nutrition.carbs, t?.carbsG?.toDouble(), "g", FD.Carbs)
                        Meter("Fat", nutrition.fat, t?.fatG?.toDouble(), "g", FD.Fat)
                        Meter("Fibre", nutrition.fibre, t?.fibreG?.toDouble(), "g", FD.Fibre)
                    }
                }
                t?.let { Text("Remaining: ${(it.calories - nutrition.kcal).coerceAtLeast(0.0).fmt0()} kcal · ${(it.proteinG - nutrition.protein).coerceAtLeast(0.0).fmt0()} g protein", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 8.dp)) }
            }
        }

        // Lifestyle
        SectionTitle("Lifestyle")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MiniCard("Water", if (water > 0) "$water" else "–", "ml" + (targets?.let { " / ${it.waterMl}" } ?: ""), Icons.Default.WaterDrop, Modifier.weight(1f)) { nav(R.WATER) }
            MiniCard("Sleep", sleep?.let { ((it.sleepEnd - it.sleepStart) / 3_600_000.0).fmt1() } ?: "–", if (sleep != null) "h · ${sleep!!.quality}/5" else "not recorded", Icons.Default.Bedtime, Modifier.weight(1f)) { nav(R.SLEEP) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val steps = com.fitdecoded.india.health.HealthConnectSync.effectiveSteps(activity)
            val cardio = activity.filter { it.type != "steps" }.mapNotNull { it.durationMin }.takeIf { it.isNotEmpty() }?.sum()
            MiniCard("Activity", steps?.toString() ?: cardio?.toString() ?: "–", if (steps != null) "steps" + (cardio?.let { " · $it min cardio" } ?: "") else if (cardio != null) "min cardio" else "none logged", Icons.AutoMirrored.Filled.DirectionsWalk, Modifier.weight(1f)) { nav(R.ACTIVITY) }
            MiniCard("Recovery", recovery?.let { "${it.overall}/5" } ?: "–", recovery?.let { "energy ${it.energy}/5" } ?: "check in", Icons.Default.Spa, Modifier.weight(1f)) { nav(R.RECOVERY) }
        }
        MiniCard("Supplements", if (supIntake.isEmpty()) "–" else "${supIntake.size}", if (supIntake.isEmpty()) "none recorded today" else "intake(s) today", Icons.Default.Medication, Modifier.fillMaxWidth()) { nav(R.SUPPLEMENTS) }

        // Progress overview
        SectionTitle("Progress", action = "Reports", onAction = { nav(R.REPORTS) })
        FDCard {
            Text("Workouts per week", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            BarChart(weekly.map { Bar(Dates.fmtShort(it.first), it.second.toDouble()) }, height = 90.dp, target = profile?.workoutDaysPerWeek?.toDouble())
            Spacer(Modifier.height(12.dp))
            Text("Weight: last 30 days", style = MaterialTheme.typography.titleSmall)
            LineChart(weightTrend, height = 110.dp, target = profile?.targetWeightKg, unit = "kg", description = "Weight trend")
            Spacer(Modifier.height(8.dp))
            Row {
                StatTile("Nutrition logged", "$nutritionDays/7", Modifier.weight(1f), sub = "days this week")
                StatTile("New PRs", "$recentPrs", Modifier.weight(1f), sub = "last 7 days", accent = if (recentPrs > 0) FD.Accent else FD.Text)
            }
        }

        // AI coach recommendation
        tip?.let { t ->
            SectionTitle("Coach")
            FDCard(onClick = { nav(R.COACH_WORKOUT) }) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Default.AutoAwesome, null, tint = FD.Accent)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(if (t.isRestDay) "Recovery first" else "Next: ${t.title}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(t.explanation, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, maxLines = 5)
                    }
                }
            }
        }
    }
}

fun defaultMeal(): MealType = when (java.time.LocalTime.now().hour) {
    in 4..10 -> MealType.BREAKFAST; in 11..11 -> MealType.MORNING_SNACK; in 12..15 -> MealType.LUNCH; in 16..18 -> MealType.EVENING_SNACK; else -> MealType.DINNER
}

@Composable
private fun QuickAction(label: String, icon: ImageVector, onClick: () -> Unit) {
    FDCard(Modifier.width(92.dp), onClick = onClick, padding = 10.dp) {
        Icon(icon, null, tint = FD.Accent, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 2, minLines = 2)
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
