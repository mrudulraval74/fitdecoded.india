package com.fitdecoded.india.ui.screens.profile

import com.fitdecoded.india.ui.i18n.Text
import androidx.biometric.BiometricManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.BuildConfig
import com.fitdecoded.india.container
import kotlinx.coroutines.launch
import com.fitdecoded.india.data.db.NutritionTargets
import com.fitdecoded.india.domain.BodyCalculator
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.domain.Goal
import com.fitdecoded.india.domain.GoalMix
import com.fitdecoded.india.data.repo.goals
import com.fitdecoded.india.ui.screens.onboarding.GoalPicker
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.screens.onboarding.FitnessStep
import com.fitdecoded.india.ui.screens.onboarding.NutritionStep
import com.fitdecoded.india.ui.screens.onboarding.PersonalStep
import com.fitdecoded.india.ui.screens.onboarding.ProfileForm
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.fmt1

@Composable
fun EditProfileScreen(back: () -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val actions = rememberActions()
    val p by repo.profile.collectAsStateWithLifecycle(null)
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val session by c.auth.session.collectAsStateWithLifecycle()
    val existing = p ?: return
    val initialUnits = settings?.unitSystem ?: existing.units
    val form = remember(existing.id, initialUnits) { ProfileForm(existing, initialUnits) }
    ScreenScaffold("Edit profile", back) {
        PersonalStep(form, showWeight = false, showUnits = false, email = session?.email)
        Text("Your starting weight (${com.fitdecoded.india.domain.Units.fmtWeight(existing.startWeightKg, form.units)}) is kept for progress tracking. Record new weights in the Weight log.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        FitnessStep(form, showGoal = false)
        NutritionStep(form)
        PrimaryButton("Save profile", { actions.run("Profile saved", onDone = back) { repo.updateProfile(form.toProfile(existing)) } }, Modifier.fillMaxWidth())
    }
}

@Composable
fun GoalsScreen(back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val current by repo.goal.collectAsStateWithLifecycle(null)
    var history by remember { mutableStateOf(emptyList<com.fitdecoded.india.data.db.FitnessGoal>()) }
    val saved = current?.goals ?: emptySet()
    var goals by remember(current?.id) { mutableStateOf(saved.ifEmpty { setOf(Goal.GENERAL_FITNESS) }) }
    LaunchedEffect(current?.id) { history = repo.profileDao.goalHistory() }
    ScreenScaffold("Fitness goals", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_progress_transform,
            title = saved.joinToString(" + ") { it.label }.ifEmpty { "Pick your goal" },
            subtitle = "Changing it updates your calories and macros",
            badge = "Goal",
            height = 100.dp,
        )
        Text("Your goals (pick one or more)", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        GoalPicker(goals) { goals = it }
        Disclaimer("Changing goal recalculates your calorie and macro targets (unless you've set custom targets). Previous goals are kept in history.")
        PrimaryButton("Save goal", { actions.run("Goal updated") { repo.changeGoal(goals) } }, Modifier.fillMaxWidth(), enabled = goals != saved)
        SectionTitle("Goal history")
        history.forEach { g -> KeyValue(Dates.fmtDay(g.startEpochDay), GoalMix.label(g.goals) + if (g.active) " (current)" else "") }
    }
}

@Composable
fun TargetsScreen(back: () -> Unit) {
    val container = LocalContext.current.container
    val repo = container.repo
    val actions = rememberActions()
    val t by repo.targets.collectAsStateWithLifecycle(null)
    val settings by container.settings.settings.collectAsStateWithLifecycle(null)
    val unitSys = settings?.unitSystem
    val waterUnit = com.fitdecoded.india.domain.Units.waterUnit(unitSys)
    val cur = t ?: return
    var kcal by remember(cur.updatedAt) { mutableStateOf("${cur.calories}") }; var p by remember(cur.updatedAt) { mutableStateOf("${cur.proteinG}") }
    var c by remember(cur.updatedAt) { mutableStateOf("${cur.carbsG}") }; var f by remember(cur.updatedAt) { mutableStateOf("${cur.fatG}") }
    var fi by remember(cur.updatedAt) { mutableStateOf("${cur.fibreG}") }
    var w by remember(cur.updatedAt, unitSys) { mutableStateOf(com.fitdecoded.india.domain.Units.fmtWater(cur.waterMl, unitSys, withUnit = false).replace(",", "")) }
    var explanation by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(cur.updatedAt) { repo.profileDao.get()?.let { explanation = repo.computeTargets(it).explanation } }
    ScreenScaffold("Nutrition targets", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_fuel_nutrition,
            title = "%,d kcal a day".format(cur.calories),
            subtitle = "${cur.proteinG} g protein · " + (if (cur.isCustom) "your own numbers" else "set from your goal"),
            badge = "Targets",
            height = 100.dp,
        )
        FDCard {
            KeyValue("Estimated maintenance", "%,d kcal".format(cur.maintenanceCalories))
            KeyValue("Target type", if (cur.isCustom) "Custom (set by you)" else "Calculated")
            explanation?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 6.dp)) }
        }
        NumberField(kcal, { kcal = it }, "Daily calories", Modifier.fillMaxWidth(), "kcal", decimal = false)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(p, { p = it }, "Protein", Modifier.weight(1f), "g", decimal = false); NumberField(c, { c = it }, "Carbs", Modifier.weight(1f), "g", decimal = false) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(f, { f = it }, "Fat", Modifier.weight(1f), "g", decimal = false); NumberField(fi, { fi = it }, "Fibre", Modifier.weight(1f), "g", decimal = false) }
        NumberField(w, { w = it }, "Water", Modifier.fillMaxWidth(), waterUnit, decimal = com.fitdecoded.india.domain.Units.isImperial(unitSys))
        val macroKcal = (p.toIntOrNull() ?: 0) * 4 + (c.toIntOrNull() ?: 0) * 4 + (f.toIntOrNull() ?: 0) * 9
        Text("Macros add up to %,d kcal".format(macroKcal) + (kcal.toIntOrNull()?.let { if (kotlin.math.abs(it - macroKcal) > 100) " (differs from your calorie target by ${kotlin.math.abs(it - macroKcal)} kcal)" else "" } ?: ""),
            style = MaterialTheme.typography.bodySmall, color = if (kcal.toIntOrNull()?.let { kotlin.math.abs(it - macroKcal) > 100 } == true) FD.Warning else FD.TextMuted)
        PrimaryButton("Save custom targets", {
            val k = kcal.toIntOrNull() ?: 0
            val waterMl = w.toDoubleOrNull()?.let { kotlin.math.round(com.fitdecoded.india.domain.Units.displayToMl(it, unitSys)).toInt() } ?: 0
            actions.run("Targets saved") { repo.saveCustomTargets(cur.copy(calories = k, caloriesMin = (k * 0.95).toInt(), caloriesMax = (k * 1.05).toInt(), proteinG = p.toIntOrNull() ?: 0, carbsG = c.toIntOrNull() ?: 0, fatG = f.toIntOrNull() ?: 0, fibreG = fi.toIntOrNull() ?: 0, waterMl = waterMl)) }
        }, Modifier.fillMaxWidth())
        SecondaryButton("Reset to calculated targets", { actions.run("Targets recalculated") { repo.recalculateTargets(force = true) } }, Modifier.fillMaxWidth())
        SectionTitle("Calorie cycling & activity credit")
        FDCard {
            val cyclingOn = settings?.calorieCyclingEnabled == true
            val bonusKcal = settings?.calorieCyclingBonusKcal ?: 250
            val creditPct = settings?.activeCalorieCreditPct ?: 0
            FDSwitchRow(
                title = "Training-day calorie boost",
                checked = cyclingOn,
                onCheckedChange = { on -> actions.run { container.settings.setCalorieCycling(on, bonusKcal) } },
                subtitle = "Adds extra workout carbs/fuel on days you log a strength or cardio session.",
            )
            if (cyclingOn) {
                Spacer(Modifier.height(8.dp))
                Text("Boost on training days", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                ChoiceChips(listOf(150, 250, 350, 500), bonusKcal, { "+$it kcal" }, { v -> actions.run { container.settings.setCalorieCycling(true, v) } })
            }
            HorizontalDivider(color = FD.Border, modifier = Modifier.padding(vertical = 10.dp))
            Text("Eat back Health Connect active calories", style = MaterialTheme.typography.titleSmall)
            Text("Keep 0% for steadier deficits, or add 50–100% of active burn on high-activity days.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            Spacer(Modifier.height(6.dp))
            ChoiceChips(listOf(0, 50, 100), creditPct, { if (it == 0) "Off (0%)" else "$it%" }, { v -> actions.run { container.settings.setActiveCalorieCreditPct(v) } })
        }
        Disclaimer("Targets are estimates. Avoid very low calories or rapid weight change; aim for gradual, sustainable progress. Consult a professional if you have a medical condition.")
    }
}

@Composable
fun AboutScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    ScreenScaffold("About FitDecoded", back) {
        Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BrandLogo(150.dp)
            Wordmark(fontSize = 30)
            Text(Brand.TAGLINE, style = MaterialTheme.typography.labelLarge, color = FD.TextMuted, textAlign = TextAlign.Center)
            Text("Personal Fitness & Body Transformation OS", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        }
        SectionTitle("Developer")
        FDCard(onClick = { openUrl(ctx, Brand.DEVELOPER_URL) }) {
            Text("Developed by", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Brand.DEVELOPER, style = MaterialTheme.typography.titleLarge, color = FD.Accent, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open developer website", tint = FD.TextMuted)
            }
            Text(Brand.DEVELOPER_URL, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        }
        SectionTitle("Connect with FitDecoded")
        SocialLinks()
        SectionTitle("App information")
        FDCard {
            KeyValue("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            KeyValue("Package", BuildConfig.APPLICATION_ID)
            KeyValue("Data storage", "On-device DB (optional sync)")
        }
        Disclaimer("FitDecoded provides general fitness information, AI-generated suggestions and estimates that may be wrong or incomplete. It does not replace a doctor, registered dietitian/nutritionist or qualified gym/fitness trainer, and does not provide medical diagnosis or treatment. For health conditions, pregnancy, concerning symptoms or abnormal test results, follow advice from your clinician.")
    }
}

@Composable
fun SocialLinks() {
    val ctx = LocalContext.current
    FDCard(onClick = { openUrl(ctx, Brand.INSTAGRAM) }, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.PhotoCamera, null, tint = FD.Accent); Spacer(Modifier.width(12.dp)); Text("Follow us on Instagram", Modifier.weight(1f)); Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = FD.TextFaint) }
    }
    FDCard(onClick = { openUrl(ctx, Brand.FACEBOOK) }, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.ThumbUp, null, tint = FD.Accent); Spacer(Modifier.width(12.dp)); Text("Follow us on Facebook", Modifier.weight(1f)); Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = FD.TextFaint) }
    }
}
