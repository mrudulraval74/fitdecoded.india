package com.fitdecoded.india.ui.screens.lifestyle

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.domain.ReadinessEngine
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.screens.care.EmergencyBar
import com.fitdecoded.india.util.Dates

/**
 * Health, under You: readiness, sleep, today's doses, water and recovery as cards, every health tool as an icon,
 * then emergency numbers and your Medical ID.
 */
@Composable
fun HealthHubScreen(
    nav: (String) -> Unit, picture: @Composable () -> Unit, headerActions: @Composable RowScope.() -> Unit, sectionSwitch: @Composable () -> Unit,
) {
    val c = LocalContext.current.container
    val repo = c.repo
    val actions = rememberActions()
    val today = rememberToday()
    val dow = remember(today) { Dates.date(today).dayOfWeek.value }

    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val targets by repo.targets.collectAsStateWithLifecycle(null)
    val water by repo.lifestyleDao.observeWaterTotal(today).collectAsStateWithLifecycle(0)
    val sleep by repo.lifestyleDao.observeSleepOn(today).collectAsStateWithLifecycle(null)
    val recovery by repo.lifestyleDao.observeRecoveryOn(today).collectAsStateWithLifecycle(null)
    val activity by repo.lifestyleDao.observeActivityOn(today).collectAsStateWithLifecycle(emptyList())
    val todayHealth by repo.healthDao.observeRange(today, today).collectAsStateWithLifecycle(emptyList())
    val userProfile by repo.profile.collectAsStateWithLifecycle(null)
    val medProfile by repo.medicalProfile.collectAsStateWithLifecycle(null)
    val meds by repo.medications.collectAsStateWithLifecycle(emptyList())
    val sups by repo.supplementDao.observeAll().collectAsStateWithLifecycle(emptyList())
    val schedules by repo.itemSchedules.collectAsStateWithLifecycle(emptyList())
    val medIntakeToday by repo.medicalDao.observeIntakeOn(today).collectAsStateWithLifecycle(emptyList())
    val supIntakeToday by repo.supplementDao.observeIntakeOn(today).collectAsStateWithLifecycle(emptyList())

    val dueDoses = remember(dow, schedules, meds, sups, medIntakeToday, supIntakeToday) {
        buildTodayDoseList(dow, schedules, meds, sups, medIntakeToday, supIntakeToday)
    }

    val readinessGuard = com.fitdecoded.india.ui.screens.pro.rememberProGuard()
    var readiness by remember { mutableStateOf<ReadinessEngine.Readiness?>(null) }
    LaunchedEffect(sleep?.id, recovery?.id, activity.size, todayHealth.size) {
        readiness = repo.computeReadinessToday(today)
    }

    val later = com.fitdecoded.india.LaunchFeatures.later()
    Column(Modifier.fillMaxSize().verticalScrollSafe().padding(bottom = 16.dp)) {
        FDHeroHeader(
            imageRes = AppR.drawable.hero_health_wellness,
            title = "Your health",
            subtitle = if (later) "Sleep, recovery and medicines in one place" else "Sleep, water and medicines in one place",
            leading = picture,
            actions = {
                headerActions()
                com.fitdecoded.india.ui.components.MoreMenu(listOf(
                    com.fitdecoded.india.ui.components.MenuEntry("First aid & emergency", Icons.Default.LocalHospital) { nav(R.CARE) },
                    com.fitdecoded.india.ui.components.MenuEntry("Medical ID", Icons.Default.Badge) { nav(R.MEDICAL_PROFILE) },
                ), onHero = true)
            },
        )
    Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(BentoGap)) {
        sectionSwitch()
        val isPro = readinessGuard.isPro
        fun pro(route: String) = !isPro && com.fitdecoded.india.billing.ProPlans.featureForPath(route) != null
        BentoTop(
            big = { m ->
                val rd = readiness?.takeIf { isPro }
                when {
                    // The recovery score is hidden for now, so last night's sleep leads the page.
                    !later -> BigTile(Icons.Default.Bedtime, "Sleep", sleep?.let { "${Dates.fmtDuration(it.sleepEnd - it.sleepStart)} last night · quality ${it.quality}/5" } ?: "Log last night's sleep", m) { nav(R.SLEEP) }
                    // Free users can still do the check-in on the same page; the score there shows as Pro.
                    !isPro -> BigTile(Icons.Default.Bolt, "Recovery & readiness", recovery?.let { "Checked in · ${it.overall}/5" } ?: "Check in; the daily score is Pro", m, pro = true) { nav(R.RECOVERY) }
                    rd?.score != null -> BigTile(Icons.Default.Bolt, "Readiness ${rd.score}", "${rd.band} · ${rd.advice.substringBefore(". ").removeSuffix(".")}", m) { nav(R.RECOVERY) }
                    // Short line: the engine's advice ("Log sleep, do a recovery check-in, or sync Health Connect…") was cut off with large text.
                    else -> BigTile(Icons.Default.Bolt, "Check in", "Log sleep or a check-in to get today's score", m) { nav(R.RECOVERY) }
                }
            },
            top = { m ->
                if (!later) StepsTile(activity, m, nav)
                else SmallTile(Icons.Default.Bedtime, "Sleep", sleep?.let { Dates.fmtDuration(it.sleepEnd - it.sleepStart) + " last night" } ?: "Not recorded", m,
                    pill = sleep?.let { TilePill("${it.quality}/5") }) { nav(R.SLEEP) }
            },
            bottom = { m ->
                val taken = dueDoses.count { it.takenAtMs != null }
                val next = dueDoses.firstOrNull { it.takenAtMs == null && !it.skipped }
                when {
                    next != null -> {
                        // A dose whose time has passed is "due", not "next".
                        val nowMin = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
                        val late = next.schedule.hour * 60 + next.schedule.minute <= nowMin
                        SmallTile(Icons.Default.Vaccines, next.title,
                            "$taken/${dueDoses.size} · ${if (late) "due since" else "next"} ${formatScheduleTime(next.schedule.hour, next.schedule.minute)}", m,
                            pill = TilePill("Take", onClick = {
                                actions.run("Logged ${next.title}", guardKey = "health_dose_${next.schedule.id}") { takeDose(repo, next, sups, today) }
                            }, description = "Take ${next.title}"), strong = true) { nav(R.MEDICATIONS) }
                    }
                    dueDoses.isNotEmpty() -> SmallTile(Icons.Default.Vaccines, "Doses done", if (dueDoses.size == 1) "Today's dose is logged" else "All ${dueDoses.size} for today logged", m,
                        pill = TilePill("$taken/${dueDoses.size}"), strong = true) { nav(R.MEDICATIONS) }
                    else -> {
                        val n = meds.count { it.isActive } + sups.count { it.isActive }
                        SmallTile(Icons.Default.Vaccines, if (n == 0) "Add medicines" else "Dose reminders", if (n == 0) "Doses and refill alerts" else "$n active · set times", m, strong = true) { nav(R.MEDICATIONS) }
                    }
                }
            },
        )
        BentoRow(
            left = { m ->
                val add = if (Units.isImperial(unitSys)) 237 to "+8 oz" else 250 to "+250 ml"
                SmallTile(Icons.Default.WaterDrop, "Water", Units.fmtWater(water, unitSys) + (targets?.let { " of ${Units.fmtWater(it.waterMl, unitSys)}" } ?: ""), m,
                    pill = TilePill(add.second, onClick = { actions.run("Logged ${add.second}", guardKey = "health_water_${add.first}") { repo.addWater(add.first, units = unitSys) } },
                        description = "Add ${add.second}")) { nav(R.WATER) }
            },
            // Recovery used to have its own tile here too; it is the readiness tile above now (A12), so this is Steps.
            right = { m ->
                if (later) StepsTile(activity, m, nav)
                else SmallTile(Icons.Default.MonitorHeart, "Vitals & labs", "BP, sugar and blood tests", m, pro = pro(R.BIOMARKERS)) { nav(R.BIOMARKERS) }
            },
        )
        SectionTitle("More health tools", action = "See all", onAction = { nav(R.features("HEALTH")) })
        IconGrid(listOfNotNull(
            GridItem(Icons.Default.Medication, "Supplement tracker", pro = pro(R.SUPPLEMENTS)) { nav(R.SUPPLEMENTS) },
            GridItem(Icons.Default.Vaccines, "Medicines") { nav(R.MEDICATIONS) },
            if (!later) null else GridItem(Icons.Default.MonitorHeart, "Vitals & labs", pro = pro(R.BIOMARKERS)) { nav(R.BIOMARKERS) },
            GridItem(Icons.Default.Badge, "Medical ID") { nav(R.MEDICAL_PROFILE) },
            if (!later) null else GridItem(Icons.Default.Timer, "Fasting", pro = pro(R.FASTING)) { nav(R.FASTING) },
            if (!later) null else GridItem(Icons.Default.SelfImprovement, "Breathing", pro = pro(R.BREATHWORK)) { nav(R.BREATHWORK) },
            if (!later) null else GridItem(Icons.Default.CalendarMonth, "Cycle", pro = pro(R.CYCLE)) { nav(R.CYCLE) },
            GridItem(Icons.Default.Watch, "Watch sync", pro = pro(R.HEALTH)) { nav(R.HEALTH) },
            GridItem(Icons.Default.LocalHospital, "First aid") { nav(R.CARE) },
            if (!later) null else GridItem(Icons.Default.CheckCircle, "Challenges", pro = pro(R.CHALLENGES)) { nav(R.CHALLENGES) },
            GridItem(Icons.AutoMirrored.Filled.Chat, "AI coach", pro = pro(R.coachChat())) { nav(R.coachChat()) },
        ))
        EmergencyBar()
        MedicalIdSummaryCard(medProfile, userProfile?.allergies.orEmpty(), onEdit = { nav(R.MEDICAL_PROFILE) }, compactActionLabel = "Set up Medical ID & ICE")
    }
    }
}

@Composable
private fun StepsTile(activity: List<com.fitdecoded.india.data.db.ActivityEntry>, modifier: Modifier, nav: (String) -> Unit) {
    val steps = com.fitdecoded.india.health.HealthConnectSync.effectiveSteps(activity)
    SmallTile(Icons.AutoMirrored.Filled.DirectionsWalk, "Steps", steps?.let { "%,d today".format(it) } ?: "None yet today", modifier) { nav(R.ACTIVITY) }
}
