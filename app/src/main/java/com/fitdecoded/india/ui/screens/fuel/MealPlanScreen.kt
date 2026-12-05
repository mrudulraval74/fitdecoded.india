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
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.domain.MealPlanner
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.trimmed

/** A ready-made day of Indian meals sized to the calorie target; each meal can be logged with one tap. */
@Composable
fun MealPlanScreen(back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    val targets by repo.targets.collectAsStateWithLifecycle(null)
    var foods by remember { mutableStateOf<Map<String, FoodItem>>(emptyMap()) }
    LaunchedEffect(Unit) { foods = repo.foodDao.allFoods().associateBy { it.name.lowercase() } }
    val today = Dates.today()
    var seed by rememberSaveable { mutableIntStateOf(today.toInt()) }
    val logged by remember { repo.mealDao.observeDay(today) }.collectAsStateWithLifecycle(emptyList())

    ScreenScaffold("Meal plan", back, actions = {
        IconButton({ seed++ }) { Icon(Icons.Default.Shuffle, "Shuffle meal plan", tint = FD.Accent) }
    }) {
        val t = targets
        if (t == null || foods.isEmpty()) { EmptyState(Icons.Default.RestaurantMenu, "Preparing your plan", "Set your nutrition targets in Profile to get a meal plan."); return@ScreenScaffold }
        val plan = remember(foods, seed, t.calories, profile?.dietType) { MealPlanner.plan(foods, { it.fitsDiet(profile) }, t.calories, seed) }
        val kcal = plan.sumOf { it.kcal }; val protein = plan.sumOf { it.protein }
        FDCard {
            Text("TODAY'S PLAN", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            Spacer(Modifier.height(6.dp))
            KpiRow(2) {
                StatTile("Calories", kcal.fmt0(), Modifier, "kcal", sub = "target ${t.calories}", accent = FD.Accent)
                StatTile("Protein", protein.fmt0(), Modifier, "g", sub = "target ${t.proteinG} g", accent = if (protein >= t.proteinG * 0.85) FD.Accent else FD.Warning)
            }
            if (protein < t.proteinG * 0.85) Text("Short on protein: add a protein shake, extra paneer, tofu, curd or dal, or tap shuffle.", style = MaterialTheme.typography.bodySmall, color = FD.Warning, modifier = Modifier.padding(top = 6.dp))
            Text("Home-style Indian meals that fit your diet, sized to your target. Tap shuffle for a different day.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, modifier = Modifier.padding(top = 6.dp))
        }
        plan.forEach { m ->
            val done = logged.any { it.mealType == m.type.name }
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
