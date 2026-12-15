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
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.domain.MealPlanner
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.trimmed

/** A ready-made 1-day or 7-day Indian meal plan filtered by diet & allergies; supports 1-tap logging & grocery export. */
@Composable
fun MealPlanScreen(nav: (String) -> Unit, back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    val targets by repo.targets.collectAsStateWithLifecycle(null)
    var foods by remember { mutableStateOf<Map<String, FoodItem>>(emptyMap()) }
    LaunchedEffect(Unit) { foods = repo.foodDao.allFoods().associateBy { it.name.lowercase() } }
    // Conditions, medicines and vitals from this phone shape the plan (see HealthScreening).
    val health by produceState<com.fitdecoded.india.domain.HealthScreening.Result?>(null, profile) {
        value = runCatching { com.fitdecoded.india.domain.HealthScreening.load(repo) }.getOrNull()
    }
    val today = Dates.today()
    var seed by rememberSaveable { mutableIntStateOf(today.toInt()) }
    var weekly by rememberSaveable { mutableStateOf(false) }
    var dayIdx by rememberSaveable { mutableIntStateOf(0) }
    val logged by remember { repo.mealDao.observeDay(today) }.collectAsStateWithLifecycle(emptyList())

    ScreenScaffold("Meal plan", back, actions = {
        IconButton({ nav(R.GROCERY) }) { Icon(Icons.Default.ShoppingCart, "Grocery list", tint = FD.Accent) }
        IconButton({ seed++ }) { Icon(Icons.Default.Shuffle, "Shuffle meal plan", tint = FD.Accent) }
    }) {
        val t = targets
        if (t == null || foods.isEmpty()) { EmptyState(Icons.Default.RestaurantMenu, "Preparing your plan", "Set your nutrition targets in Profile to get a meal plan."); return@ScreenScaffold }
        val fits: (FoodItem) -> Boolean = { f ->
            f.fitsDiet(profile) && MealPlanner.fitsPreferences(f, profile?.allergies.orEmpty(), profile?.intolerances.orEmpty(), profile?.foodsToAvoid.orEmpty()) &&
                health?.foodOk(f) != false
        }
        val weekPlans = remember(foods, seed, t.calories, t.proteinG, profile?.dietType, profile?.allergies, profile?.intolerances, profile?.foodsToAvoid, health) {
            val h = health
            MealPlanner.planWeek(foods, fits, t.calories, seed, if (h?.noProteinBoost == true) null else t.proteinG, h?.foodSwaps.orEmpty())
        }
        FDHeroBanner(
            imageRes = AppR.drawable.hero_fuel_nutrition,
            title = if (weekly) "Weekly meal plan" else "Today's meal plan",
            subtitle = "Home-style Indian meals sized to ${t.calories} kcal & ${t.proteinG}g protein",
            badge = if (weekly) "7 Days" else "1 Day",
            height = 104.dp,
        )
        health?.let { h ->
            if (h.mealNotes.isNotEmpty()) FDCard {
                Text("ADJUSTED FOR YOUR HEALTH", style = MaterialTheme.typography.labelMedium, color = FD.Accent)
                h.mealNotes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
                Text("From the conditions, medicines and lab results in You › Health › Meds & ID.", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.padding(top = 6.dp))
            }
        }
        ChoiceChips(listOf(false, true), weekly, { if (it) "7-day plan" else "Today's plan" }, { weekly = it; if (!it) dayIdx = 0 })
        if (weekly) {
            ChoiceChips((0..6).toList(), dayIdx, { "Day ${it + 1}" }, { dayIdx = it })
        }
        val plan = weekPlans[dayIdx.coerceIn(0, 6)]
        val kcal = plan.sumOf { it.kcal }; val protein = plan.sumOf { it.protein }
        FDCard {
            Text(if (weekly) "DAY ${dayIdx + 1} PLAN" else "TODAY'S PLAN", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            Spacer(Modifier.height(6.dp))
            KpiRow(2) {
                StatTile("Calories", kcal.fmt0(), Modifier, "kcal", sub = "target ${t.calories}", accent = FD.Accent)
                StatTile("Protein", protein.fmt0(), Modifier, "g", sub = "target ${t.proteinG} g", accent = if (protein >= t.proteinG * 0.85) FD.Accent else FD.Warning)
            }
            val proteinTip = when (com.fitdecoded.india.domain.DietType.of(profile?.dietType)) {
                com.fitdecoded.india.domain.DietType.VEGAN -> "Short on protein: add extra tofu, tempeh, soya chunks, edamame or a plant protein shake, or tap shuffle."
                com.fitdecoded.india.domain.DietType.VEGETARIAN -> "Short on protein: add extra paneer, tofu, Greek curd, soya chunks or a shake, or tap shuffle."
                else -> "Short on protein: add extra paneer, tofu, curd, eggs or a shake, or tap shuffle."
            }
            if (protein < t.proteinG * 0.85) Text(proteinTip, style = MaterialTheme.typography.bodySmall, color = FD.Warning, modifier = Modifier.padding(top = 6.dp))
            Text("Home-style Indian meals filtered by your diet, avoided foods and health conditions, sized to your target.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(10.dp))
            SecondaryButton(if (weekly) "Add 7-day groceries to list" else "Add today's groceries to list", {
                val gList = MealPlanner.groceryList(if (weekly) weekPlans else listOf(plan))
                actions.run("Added ${gList.size} ingredients to grocery list", onDone = { nav(R.GROCERY) }) {
                    repo.addGroceryItems(gList.map { it.name to it.grams }, category = "Meal plan", source = "meal_plan")
                }
            }, Modifier.fillMaxWidth(), icon = Icons.Default.ShoppingCart)
        }
        plan.forEach { m ->
            val done = !weekly && logged.any { it.mealType == m.type.name }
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
                    actions.run("Added to ${m.type.label}") { repo.addToMeal(today, m.type.name, "", m.items.map { repo.itemFor(it.food, it.grams, "${it.grams.trimmed()} g") }) }
                }, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
            }
        }
        Disclaimer("A general healthy-eating plan, not medical nutrition therapy. Portions are estimates. Adjust oil, ghee and sugar to taste.")
    }
}
