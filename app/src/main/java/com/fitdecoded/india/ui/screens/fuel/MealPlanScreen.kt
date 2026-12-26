package com.fitdecoded.india.ui.screens.fuel

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.ai.AiService
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.repo.aiMealPlan
import com.fitdecoded.india.data.repo.fitsDiet
import com.fitdecoded.india.domain.MealPlanner
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.trimmed

/** The user's 7-day meal plan. It starts empty: only the AI fills it, and only when the user asks. Any meal logs in one tap. */
@Composable
fun MealPlanScreen(nav: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current.container
    val repo = c.repo
    val actions = rememberActions()
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    val targets by repo.targets.collectAsStateWithLifecycle(null)
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    var foods by remember { mutableStateOf<Map<String, FoodItem>>(emptyMap()) }
    LaunchedEffect(Unit) { foods = repo.foodDao.allFoods().associateBy { it.name.lowercase() } }
    // Conditions, medicines and vitals from this phone shape the plan (see HealthScreening).
    val health by produceState<com.fitdecoded.india.domain.HealthScreening.Result?>(null, profile) {
        value = runCatching { com.fitdecoded.india.domain.HealthScreening.load(repo) }.getOrNull()
    }
    val needsConsent by produceState(false, settings?.cloudAiConsent) { value = c.ai.availability() is AiService.Availability.NeedsConsent }
    val today = Dates.today()
    val saved = remember(settings?.mealPlan) { MealPlanner.SavedPlan.decode(settings?.mealPlan) }
    var dayIdx by rememberSaveable(saved?.createdDay, today) { mutableIntStateOf(saved?.dayIndex(today) ?: 0) }
    var request by rememberSaveable { mutableStateOf("") }
    var replacing by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    var confirmReplace by rememberSaveable { mutableStateOf(false) }
    var logAgain by remember { mutableStateOf<MealPlanner.PlanMeal?>(null) }
    val logged by remember { repo.mealDao.observeDay(today) }.collectAsStateWithLifecycle(emptyList())

    fun fits(f: FoodItem): Boolean = f.fitsDiet(profile) &&
        MealPlanner.fitsPreferences(f, profile?.allergies.orEmpty(), profile?.intolerances.orEmpty(), profile?.foodsToAvoid.orEmpty()) &&
        health?.foodOk(f) != false

    fun generate() {
        if (targets == null) return
        actions.run("Your meal plan is ready", guardKey = "gen_meal_plan", onDone = { replacing = false }) {
            this.settings.setMealPlan(aiMealPlan(request).encode())
        }
    }

    ScreenScaffold("Meal plan", back) {
        val t = targets
        if (settings == null || foods.isEmpty()) return@ScreenScaffold
        if (t == null) {
            EmptyState(Icons.Default.RestaurantMenu, "Set your targets first", "A meal plan is sized to your calories and protein.", action = "Set targets") { nav(R.TARGETS) }
            return@ScreenScaffold
        }
        if (saved == null || replacing) {
            if (saved == null) FDCard {
                EmptyState(Icons.Default.RestaurantMenu, "No meal plan yet", "Generate one with AI, or add your own food.")
            }
            else SectionTitle("New meal plan")
            FDCard {
                Text("7 days of meals for ${t.calories} kcal and ${t.proteinG} g protein a day, using your diet, allergies and health details.",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Spacer(Modifier.height(10.dp))
                TextInput(request, { request = it }, "Anything you'd like? e.g. Gujarati food, quick breakfasts", singleLine = false)
                Spacer(Modifier.height(10.dp))
                if (needsConsent) {
                    Text("Allow AI features first. Your food and health details are sent to the AI to make the plan.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton("Allow AI features", { nav(R.AI_SETTINGS) }, Modifier.fillMaxWidth(), icon = Icons.Default.AutoAwesome)
                } else PrimaryButton("Generate with AI", { if (saved != null) confirmReplace = true else generate() }, Modifier.fillMaxWidth(), icon = Icons.Default.AutoAwesome)
            }
            if (saved == null) SecondaryButton("Add your own food", { nav(R.foodAdd(com.fitdecoded.india.ui.screens.home.defaultMeal().name, today)) }, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
            else SecondaryButton("Keep my current plan", { replacing = false }, Modifier.fillMaxWidth(), icon = Icons.Default.Close)
            return@ScreenScaffold
        }
        FDHeroBanner(
            imageRes = AppR.drawable.hero_fuel_nutrition,
            title = "${t.calories} kcal · ${t.proteinG} g protein",
            subtitle = "Your 7-day plan, made with AI",
            badge = "Meal plan",
            height = 104.dp,
        )
        health?.let { h ->
            if (h.mealNotes.isNotEmpty()) FDCard {
                Text("FOR YOUR HEALTH", style = MaterialTheme.typography.labelMedium, color = FD.Accent)
                h.mealNotes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
                Text("From the conditions, medicines and lab results in You › Health.", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.padding(top = 6.dp))
            }
        }
        val todayIdx = saved.dayIndex(today)
        val last = saved.days.lastIndex
        val shown = dayIdx.coerceIn(0, last)
        ChoiceChips((0..last).toList(), shown, { if (it == todayIdx) "Today" else "Day ${it + 1}" }, { dayIdx = it }, scrollable = true)
        val day = MealPlanner.resolve(saved.days[shown], foods, ::fits)
        val kcal = day.meals.sumOf { it.kcal }; val protein = day.meals.sumOf { it.protein }
        // Swipe the day's plan sideways for the previous / next day.
        FDCard(Modifier.swipeSideways({ if (shown > 0) dayIdx = shown - 1 }, { if (shown < last) dayIdx = shown + 1 })) {
            Text(if (shown == todayIdx) "TODAY'S PLAN" else "DAY ${shown + 1} PLAN", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            Spacer(Modifier.height(6.dp))
            KpiRow(2) {
                StatTile("Calories", kcal.fmt0(), Modifier, "kcal", sub = "target ${t.calories}", accent = FD.Accent)
                StatTile("Protein", protein.fmt0(), Modifier, "g", sub = "target ${t.proteinG} g", accent = if (protein >= t.proteinG * 0.85) FD.Accent else FD.Warning)
            }
            if (day.removed.isNotEmpty()) Text("Left out because they don't fit your food or health details now: ${day.removed.joinToString()}. Generate a new plan to replace them.",
                style = MaterialTheme.typography.bodySmall, color = FD.Warning, modifier = Modifier.padding(top = 6.dp))
        }
        day.meals.forEach { m ->
            val done = shown == todayIdx && logged.any { it.mealType == m.type.name }
            FDCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.type.label, style = MaterialTheme.typography.titleMedium)
                        Text("${m.kcal.fmt0()} kcal · ${m.protein.fmt0()} g protein", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                    if (done) Badge("Logged")
                }
                m.items.forEach { i ->
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Text("• ${i.food.name}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("${i.grams.trimmed()} g", style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
                    }
                }
                Spacer(Modifier.height(8.dp))
                SecondaryButton(if (done) "Log again" else "Log this ${m.type.label.lowercase()}", {
                    if (done) { logAgain = m; return@SecondaryButton }
                    actions.run("Added to ${m.type.label}") { repo.addToMeal(today, m.type.name, "", m.items.map { repo.itemFor(it.food, it.grams, "${it.grams.trimmed()} g") }) }
                }, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("New plan", { request = saved.request; replacing = true }, Modifier.weight(1f), icon = Icons.Default.AutoAwesome)
            SecondaryButton("Remove plan", { removing = true }, Modifier.weight(1f), icon = Icons.Default.Delete)
        }
        AiReportButton("recipes", "Meal plan day ${shown + 1}\n" + day.meals.joinToString("\n") { m -> m.type.label + ": " + m.items.joinToString { "${it.food.name} ${it.grams.trimmed()} g" } })
        Disclaimer("Made with AI, so it can be wrong. It is not medical nutrition therapy. Check ingredients against your allergies; portions are estimates.")
    }
    if (removing) ConfirmDialog("Remove this meal plan?", "The page goes back to empty. Food you already logged stays in your diary.", "Remove",
        onConfirm = { actions.run("Meal plan removed") { this.settings.setMealPlan(null) } }, onDismiss = { removing = false }, destructive = true)
    if (confirmReplace) ConfirmDialog("Replace your meal plan?",
        "You can have one meal plan at a time. The new plan overwrites your current 7 days. Food you already logged stays in your diary.",
        "Replace plan", onConfirm = { confirmReplace = false; generate() }, onDismiss = { confirmReplace = false }, destructive = true)
    logAgain?.let { m ->
        ConfirmDialog("Log ${m.type.label.lowercase()} again?",
            "This ${m.type.label.lowercase()} is already in today's diary. Logging it again adds the same food a second time.",
            "Log again", onConfirm = {
                logAgain = null
                actions.run("Added to ${m.type.label}") { repo.addToMeal(today, m.type.name, "", m.items.map { repo.itemFor(it.food, it.grams, "${it.grams.trimmed()} g") }) }
            }, onDismiss = { logAgain = null })
    }
}
