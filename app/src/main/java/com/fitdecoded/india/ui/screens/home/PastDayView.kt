package com.fitdecoded.india.ui.screens.home

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.DailyNutrition
import com.fitdecoded.india.domain.AdaptiveCoach
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.health.HealthConnectSync
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.screens.fuel.FuelDiaryDay
import com.fitdecoded.india.util.Dates

/**
 * What was logged on an earlier [day], shown on Today in place of today's cards after a tap in the week strip.
 * It only shows that day: things to do now (next dose, start a workout, quick water) belong to today. Food is
 * added or changed in that day's diary, one tap away.
 */
@Composable
internal fun PastDayView(day: Long, nav: (String) -> Unit, onBackToToday: () -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val nutrition by remember(repo, day) { repo.mealDao.observeDayTotals(day) }.collectAsStateWithLifecycle(DailyNutrition(0.0, 0.0, 0.0, 0.0, 0.0))
    val sessions by remember(repo, day) { repo.sessionDao.observeCompletedOn(day) }.collectAsStateWithLifecycle(emptyList())
    val water by remember(repo, day) { repo.lifestyleDao.observeWaterTotal(day) }.collectAsStateWithLifecycle(0)
    val activity by remember(repo, day) { repo.lifestyleDao.observeActivityOn(day) }.collectAsStateWithLifecycle(emptyList())
    val sleep by remember(repo, day) { repo.lifestyleDao.observeSleepOn(day) }.collectAsStateWithLifecycle(null)
    val health by remember(repo, day) { repo.healthDao.observeRange(day, day) }.collectAsStateWithLifecycle(emptyList())
    val targets by repo.targets.collectAsStateWithLifecycle(null)
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val units = settings?.unitSystem

    val target = targets?.let { t ->
        AdaptiveCoach.effectiveDailyCalories(
            baseKcal = t.calories,
            trainedToday = sessions.isNotEmpty(),
            cyclingEnabled = settings?.calorieCyclingEnabled == true,
            cyclingBonusKcal = settings?.calorieCyclingBonusKcal ?: 250,
            activeKcal = health.firstOrNull { it.type == "active_kcal" }?.value,
            activeCreditPct = settings?.activeCalorieCreditPct ?: 0,
        )
    }
    val eaten = kotlin.math.round(nutrition.kcal).toInt()
    val steps = HealthConnectSync.effectiveSteps(activity)
    fun openDiary() { FuelDiaryDay.requested.value = day; nav(R.FUEL) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BentoGap)) {
        SectionTitle(Dates.relative(day), action = "Back to today", onAction = onBackToToday)
        SmallTile(Icons.Default.LocalFireDepartment, "%,d kcal eaten".format(eaten), target?.let { "of %,d".format(it) } ?: "Open food diary",
            Modifier.fillMaxWidth(), pill = target?.takeIf { it > 0 }?.let { TilePill("${eaten * 100 / it}%") }, strong = true) { openDiary() }
        MacroStrip(listOf(
            Triple("Protein", nutrition.protein, targets?.proteinG?.toDouble()), Triple("Carbs", nutrition.carbs, targets?.carbsG?.toDouble()),
            Triple("Fat", nutrition.fat, targets?.fatG?.toDouble()), Triple("Fibre", nutrition.fibre, targets?.fibreG?.toDouble()),
        )) { openDiary() }
        ListCard(buildList {
            if (sessions.isEmpty()) add { ListRow(Icons.Default.FitnessCenter, "Workout", "Nothing logged", trailing = {}) }
            sessions.forEach { s -> add { ListRow(Icons.Default.FitnessCenter, s.name, "Workout done") { nav(R.sessionDetail(s.id)) } } }
            add { ListRow(Icons.Default.WaterDrop, "Water", "${Units.fmtWater(water, units)} of ${Units.fmtWater(targets?.waterMl ?: 3000, units)}", trailing = {}) }
            add { ListRow(Icons.AutoMirrored.Filled.DirectionsWalk, "Steps", steps?.let { "%,d of %,d".format(it, settings?.stepGoal ?: 8000) } ?: "Nothing logged", trailing = {}) }
            sleep?.let { s -> add { ListRow(Icons.Default.Bedtime, "Sleep", Dates.fmtDuration(s.sleepEnd - s.sleepStart), trailing = {}) } }
        })
        SecondaryButton("Add or edit food", { openDiary() }, Modifier.fillMaxWidth(), icon = Icons.Default.Restaurant)
    }
}
