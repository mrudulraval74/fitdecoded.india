package com.fitdecoded.india.ui.screens.lifestyle

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.SupplementIntake
import com.fitdecoded.india.domain.ReadinessEngine
import com.fitdecoded.india.domain.Units
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.i18n.Text
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.screens.care.EmergencyBar
import com.fitdecoded.india.ui.screens.home.FeatureTile
import com.fitdecoded.india.ui.screens.home.MiniCard
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt1

/**
 * Dedicated top-level Health menu tab combining daily health habits, Medications & Dose Schedule,
 * Medical ID / ICE, Supplements, Vitals & Labs, First Aid, and Wellness tools into short focused tabs.
 */
@Composable
fun HealthHubScreen(nav: (String) -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val actions = rememberActions()
    val today = remember { Dates.today() }
    val dow = remember(today) { Dates.date(today).dayOfWeek.value }

    var tab by rememberSaveable { mutableStateOf("Today") }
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

    Column(Modifier.fillMaxSize().swipeTabs(listOf("Today", "Meds & ID", "Wellness"), tab) { tab = it }.verticalScrollSafe().padding(bottom = 16.dp)) {
        val (hRes, hBadge, hTitle, hSub) = when (tab) {
            "Today" -> listOf(AppR.drawable.hero_health_wellness, "Daily wellness", "Readiness, hydration & recovery", "Track water, sleep, steps & scheduled daily doses")
            "Meds & ID" -> listOf(AppR.drawable.hero_health_wellness, "Medical vault", "Medical ID, ICE & medications", "Keep emergency contacts, prescriptions & stock ready offline")
            else -> listOf(AppR.drawable.hero_fasting_habits, "Vitality", "Labs, breathwork & daily habits", "Biomarkers, guided breathing, fasting & Watch sync")
        }
        FDHeroHeader(
            imageRes = hRes as Int,
            title = "Your health",
            height = 260.dp,
            actions = {
                HeroIconButton(Icons.Default.LocalHospital, "First aid & emergency") { nav(R.CARE) }
                com.fitdecoded.india.ui.components.MoreMenu(listOf(
                    com.fitdecoded.india.ui.components.MenuEntry("Medical ID", Icons.Default.Badge) { nav(R.MEDICAL_PROFILE) },
                ), onHero = true)
            },
        ) {
            val rdNow = readiness?.takeIf { readinessGuard.isPro }
            if (tab == "Today" && rdNow?.score != null) {
                val sc = rdNow.score
                val col = when { sc >= 75 -> FD.Accent2; sc >= 55 -> FD.Accent; else -> FD.Warning }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$sc", style = MaterialTheme.typography.displaySmall, fontSize = 58.sp, lineHeight = 58.sp, color = col)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.padding(bottom = 6.dp)) {
                        HeroEyebrow("Readiness · ${rdNow.band}", col)
                        Text("Tap Recovery below for what's driving it", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                }
            } else {
                HeroEyebrow(hBadge as String)
                Text(hTitle as String, style = MaterialTheme.typography.headlineMedium)
                Text(hSub as String, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
        }
    Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SegmentBar(listOf("Today", "Meds & ID", "Wellness"), tab, { it }, { tab = it })

        when (tab) {
            "Today" -> {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MiniCard(
                        "Water",
                        Units.fmtWater(water, unitSys, withUnit = false),
                        targets?.let { "of ${Units.fmtWater(it.waterMl, unitSys)}" } ?: Units.waterUnit(unitSys),
                        Icons.Default.WaterDrop,
                        Modifier.weight(1f),
                    ) { nav(R.WATER) }
                    MiniCard(
                        "Sleep",
                        sleep?.let { Dates.fmtDuration(it.sleepEnd - it.sleepStart) } ?: "–",
                        if (sleep != null) "quality ${sleep!!.quality}/5" else "not recorded",
                        Icons.Default.Bedtime,
                        Modifier.weight(1f),
                    ) { nav(R.SLEEP) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val steps = com.fitdecoded.india.health.HealthConnectSync.effectiveSteps(activity)
                    val cardio = activity.filter { it.type != "steps" }.mapNotNull { it.durationMin }.takeIf { it.isNotEmpty() }?.sum()
                    val stepGoal = settings?.stepGoal ?: 8000
                    MiniCard(
                        "Activity",
                        steps?.let { "%,d".format(it) } ?: cardio?.toString() ?: "–",
                        if (steps != null) "of %,d steps (%d%%)".format(stepGoal, steps * 100 / stepGoal) else if (cardio != null) "min cardio" else "none logged",
                        Icons.AutoMirrored.Filled.DirectionsWalk,
                        Modifier.weight(1f),
                    ) { nav(R.ACTIVITY) }
                    MiniCard(
                        "Recovery",
                        recovery?.let { "${it.overall}/5" } ?: "–",
                        recovery?.let { "energy ${it.energy}/5" } ?: "check in",
                        Icons.Default.Spa,
                        Modifier.weight(1f),
                    ) { nav(R.RECOVERY) }
                }

                if (!readinessGuard.isPro) com.fitdecoded.india.ui.screens.pro.ProLockedCard(com.fitdecoded.india.billing.ProPlans.Feature.HABITS, readinessGuard,
                    title = "Daily readiness score", text = "One score from your sleep, soreness, stress and training load, with advice for today.")
                readiness?.takeIf { readinessGuard.isPro }?.let { rd ->
                    FDCard(onClick = { nav(R.RECOVERY) }, padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ProgressRing((rd.score ?: 0) / 100f, size = 62.dp, stroke = 7.dp, color = when {
                                rd.score == null -> FD.TextFaint
                                rd.score >= 75 -> FD.Accent
                                rd.score >= 55 -> FD.Accent2
                                else -> FD.Warning
                            }) { Text(rd.score?.let { "$it%" } ?: "–", style = MaterialTheme.typography.titleSmall) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("READINESS · ${rd.band.uppercase()}", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
                                Text(rd.advice, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                FDCard(onClick = { nav(R.MEDICATIONS) }, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Vaccines, null, tint = FD.Accent)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Today's meds & supplements", style = MaterialTheme.typography.titleSmall)
                            val taken = dueDoses.count { it.takenAtMs != null }
                            val next = dueDoses.firstOrNull { it.takenAtMs == null && !it.skipped }
                            Text(
                                when {
                                    dueDoses.isEmpty() -> run {
                                        val m = meds.count { it.isActive }; val sp = sups.count { it.isActive }
                                        if (m + sp == 0) "No medicines or supplements yet · tap to add" else "$m ${if (m == 1) "medicine" else "medicines"}, $sp ${if (sp == 1) "supplement" else "supplements"} · tap to add dose reminders"
                                    }
                                    next == null -> if (dueDoses.size == 1) "Today's dose is logged ✔" else "All ${dueDoses.size} doses for today logged ✔"
                                    else -> {
                                        // A dose whose time has passed is "due", not "next".
                                        val nowMin = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
                                        val late = next.schedule.hour * 60 + next.schedule.minute <= nowMin
                                        "$taken / ${dueDoses.size} taken · ${if (late) "due since" else "next"} ${formatScheduleTime(next.schedule.hour, next.schedule.minute)} (${next.title})"
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = FD.TextMuted,
                            )
                        }
                        if (dueDoses.any { it.takenAtMs == null && !it.skipped }) {
                            val next = dueDoses.first { it.takenAtMs == null && !it.skipped }
                            PrimaryButton("Take", {
                                actions.run("Logged ${next.title}") {
                                    if (next.itemType == "medication") repo.logMedicationIntake(next.itemId, "taken", next.schedule.id, today)
                                    else sups.firstOrNull { it.id == next.itemId }?.let { s ->
                                        repo.logIntake(SupplementIntake(supplementId = s.id, epochDay = today, amount = s.servingSize))
                                    }
                                }
                            })
                        } else {
                            Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
                        }
                    }
                }
            }

            "Meds & ID" -> {
                MedicalIdSummaryCard(medProfile, userProfile?.allergies.orEmpty(), onEdit = { nav(R.MEDICAL_PROFILE) }, compactActionLabel = "Set up Medical ID & ICE")
                EmergencyBar()
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FeatureTile(
                        "Medications",
                        if (dueDoses.isNotEmpty()) "${dueDoses.count { it.takenAtMs != null }}/${dueDoses.size} today" else "${meds.count { it.isActive }} active · schedule",
                        Icons.Default.Vaccines,
                        Modifier.weight(1f),
                    ) { nav(R.MEDICATIONS) }
                    FeatureTile(
                        "Supplement tracker",
                        if (supIntakeToday.isEmpty()) "Stock & reminders" else "${supIntakeToday.size} taken today",
                        Icons.Default.Medication,
                        Modifier.weight(1f),
                    ) { nav(R.SUPPLEMENTS) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FeatureTile("Vitals & labs", "BP, glucose, HbA1c, D/B12", Icons.Default.MonitorHeart, Modifier.weight(1f)) { nav(R.BIOMARKERS) }
                    FeatureTile("First aid & care", "Symptom guides & triage", Icons.Default.LocalHospital, Modifier.weight(1f)) { nav(R.CARE) }
                }
            }

            else -> {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FeatureTile("Watch & sync", "Health Connect 2-way", Icons.Default.Watch, Modifier.weight(1f)) { nav(R.HEALTH) }
                    FeatureTile("Breathwork", "Box, 4-7-8, stretch", Icons.Default.SelfImprovement, Modifier.weight(1f)) { nav(R.BREATHWORK) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FeatureTile("Fasting", "Timer, stages & streaks", Icons.Default.Timer, Modifier.weight(1f)) { nav(R.FASTING) }
                    FeatureTile("Cycle tracker", "Opt-in phase & tips", Icons.Default.CalendarMonth, Modifier.weight(1f)) { nav(R.CYCLE) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FeatureTile("Challenges", "30/60/100-day habits", Icons.Default.EmojiEvents, Modifier.weight(1f)) { nav(R.CHALLENGES) }
                    FeatureTile("AI coach", "Ask trainer, diet & care", Icons.AutoMirrored.Filled.Chat, Modifier.weight(1f)) { nav(R.coachChat()) }
                }
                TextButton({ nav(R.features("HEALTH")) }, Modifier.align(Alignment.End)) {
                    Text("All health tools", color = FD.Accent)
                    Icon(Icons.Default.ChevronRight, null, tint = FD.Accent, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
    }
}
