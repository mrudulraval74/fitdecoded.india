package com.fitdecoded.india.ui.screens.train

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.data.repo.saveGeneratedPlan
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.GoalMix
import com.fitdecoded.india.domain.MUSCLE_GROUPS
import com.fitdecoded.india.domain.PlanBuilder
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.screens.onboarding.EQUIPMENT
import com.fitdecoded.india.ui.theme.FD

/**
 * AI workout plan builder. Choices start from the user's profile and goals; the user can change any of
 * them for this plan. The AI (or the offline engine) builds a preview that can be regenerated or saved.
 */
@Composable
fun PlanBuilderScreen(nav: (String) -> Unit, back: () -> Unit) {
    val replacePlan = rememberReplacePlanGuard()
    val c = LocalContext.current.container
    val actions = rememberActions()
    val profile by c.repo.profile.collectAsStateWithLifecycle(null)
    val goalRow by c.repo.goal.collectAsStateWithLifecycle(null)

    var goals by remember { mutableStateOf(setOf<Goal>()) }
    var experience by remember { mutableStateOf("beginner") }
    var days by remember { mutableIntStateOf(4) }
    var minutes by remember { mutableIntStateOf(60) }
    var location by remember { mutableStateOf("gym") }
    var equipment by remember { mutableStateOf(setOf<String>()) }
    var focus by remember { mutableStateOf(setOf<String>()) }
    var limits by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var mesoWeeks by remember { mutableIntStateOf(4) }
    var prefilled by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<PlanBuilder.Draft?>(null) }
    var aiReady by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { aiReady = c.ai.availability() is com.fitdecoded.india.ai.AiService.Availability.Ready }
    val health by produceState<com.fitdecoded.india.domain.HealthScreening.Result?>(null) {
        value = runCatching { com.fitdecoded.india.domain.HealthScreening.load(c.repo) }.getOrNull()
    }
    // Start from the profile once it's loaded.
    LaunchedEffect(profile, goalRow) {
        val p = profile ?: return@LaunchedEffect
        if (prefilled) return@LaunchedEffect
        goals = goalRow?.let { GoalMix.selected(it.primaryGoal, it.secondaryGoal) } ?: setOf(Goal.GENERAL_FITNESS)
        experience = p.experience.ifBlank { "beginner" }
        days = p.workoutDaysPerWeek.coerceIn(2, 6)
        minutes = p.preferredWorkoutMinutes.coerceIn(20, 120)
        location = if (p.trainingLocation == "home") "home" else "gym"
        equipment = p.equipment.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        notes = p.trainingPreferences
        prefilled = true
    }
    val choices = PlanBuilder.Choices(goals, experience, days, minutes, location, equipment, focus, limits, notes, mesoWeeks,
        healthAvoid = health?.exerciseAvoid.orEmpty())

    fun build() {
        actions.run { draft = ai.buildPlan(choices, repo.exerciseDao.all()) }
    }

    ScreenScaffold("AI plan builder", back) {
        val d = draft
        if (d == null) {
            FDHeroCoverCard(
                imageRes = AppR.drawable.hero_onboarding_setup,
                title = "Your plan, built around you",
                subtitle = if (aiReady) "Built by your AI coach using exercises from your catalog" else "Built offline using recovery & equipment logic",
                badge = "Plan builder",
                coverHeight = 108.dp,
            ) {
                Text("We've filled this in from your profile. Adjust preferences below, then tap Build.",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
            SectionTitle("Goals")
            MultiChips(Goal.entries.toList(), goals, { it.label }, { g -> goals = if (g in goals) goals - g else goals + g })
            SectionTitle("Experience")
            ChoiceChips(listOf("beginner", "intermediate", "advanced"), experience, { it.replaceFirstChar(Char::uppercase) }, { experience = it })
            SectionTitle("Days per week")
            ChoiceChips((2..6).toList(), days, { "$it days" }, { days = it })
            SectionTitle("Mesocycle length (with deload)")
            ChoiceChips(listOf(4, 6, 8), mesoWeeks, { "$it weeks" }, { mesoWeeks = it })
            SectionTitle("Session length")
            ChoiceChips(listOf(30, 45, 60, 75, 90), minutes, { "$it min" }, { minutes = it })
            SectionTitle("Where do you train?")
            ChoiceChips(listOf("gym", "home"), location, { if (it == "gym") "Gym" else "Home" }, {
                location = it
                if (it == "home") equipment = equipment - "Full gym"
            })
            if (location == "home") {
                SectionTitle("Equipment you have")
                MultiChips(EQUIPMENT.filter { it != "Full gym" }, equipment, { it }, { e -> equipment = if (e in equipment) equipment - e else equipment + e })
            }
            SectionTitle("Muscles to focus on (optional)")
            MultiChips(MUSCLE_GROUPS.filter { it != "Cardio" && it != "Full body" }, focus, { it }, { m -> focus = if (m in focus) focus - m else focus + m })
            health?.takeIf { it.cautions.isNotEmpty() || it.stopToday.isNotEmpty() }?.let { h ->
                FDCard {
                    Text("HEALTH CHECK", style = MaterialTheme.typography.labelMedium, color = if (h.stopToday.isNotEmpty() || h.needsDoctorClearance) FD.Warning else FD.Accent)
                    (h.stopToday + h.cautions).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
                    Text("The plan leaves out movements that don't suit these.", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.padding(top = 6.dp))
                }
            }
            SectionTitle("Injuries or limits (optional)")
            TextInput(limits, { limits = it }, "e.g. bad knee, lower back pain")
            TextInput(notes, { notes = it }, "Preferences, e.g. no running, likes supersets", singleLine = false)
            PrimaryButton("Build my plan", { build() }, Modifier.fillMaxWidth(), enabled = goals.isNotEmpty(), icon = Icons.Default.AutoAwesome)
            Disclaimer("General fitness guidance, not medical advice. If you have an injury or a health condition, check with a doctor or physiotherapist first.")
        } else {
            FDCard {
                Text(d.name, style = MaterialTheme.typography.titleLarge)
                Text("${d.days.size} days a week · ${d.source}", style = MaterialTheme.typography.bodySmall, color = FD.Accent, modifier = Modifier.padding(top = 2.dp))
                Spacer(Modifier.height(8.dp))
                d.rationale.forEach { r ->
                    Row(Modifier.padding(vertical = 2.dp)) {
                        Icon(Icons.Default.CheckCircle, null, tint = FD.Accent, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(r, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                }
            }
            d.days.forEachIndexed { i, day ->
                FDCard(padding = 14.dp) {
                    Text("DAY ${i + 1}", style = MaterialTheme.typography.labelSmall, color = FD.Accent)
                    Text(day.name, style = MaterialTheme.typography.titleMedium)
                    day.items.forEach { it ->
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            MuscleIcon(it.exercise.primaryMuscle)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(it.exercise.name, style = MaterialTheme.typography.bodyMedium)
                                val unit = if (it.exercise.trackingType == "duration") " s" else " reps"
                                Text("${it.sets} × ${it.repMin}–${it.repMax}$unit · rest ${it.restSeconds}s", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                            }
                        }
                    }
                }
            }
            if (!d.source.startsWith("Smart rules", ignoreCase = true)) {
                Disclaimer("AI-generated workout plan; exercises, loads or progression may be wrong. Review the plan and stop if you feel pain. This app does not replace a qualified fitness trainer, physiotherapist or doctor.")
                com.fitdecoded.india.ui.components.AiReportButton("workout_plan", d.name + "\n" + d.rationale.joinToString("\n") + "\n" +
                    d.days.joinToString("\n") { day -> day.name + ": " + day.items.joinToString { "${it.exercise.name} ${it.sets}x${it.repMin}-${it.repMax}" } })
            }
            PrimaryButton("Save & make it my plan", {
                replacePlan {
                    actions.run("Plan saved as your plan", guardKey = "save_gen_plan") {
                        val id = repo.saveGeneratedPlan(d)
                        c.settings.setPlanMesocycleWeeks(id, mesoWeeks)
                        c.settings.moveProgramTo(id)
                        draft = null
                        nav(R.plan(id))
                    }
                }
            }, Modifier.fillMaxWidth(), icon = Icons.Default.Check)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Rebuild", { build() }, Modifier.weight(1f), icon = Icons.Default.Refresh)
                SecondaryButton("Change choices", { draft = null }, Modifier.weight(1f), icon = Icons.Default.Tune)
            }
            if (d.source.startsWith("Smart rules", ignoreCase = true)) Disclaimer("You can edit any exercise, set or day after saving. Stop if you feel sharp pain.")
        }
    }
}
