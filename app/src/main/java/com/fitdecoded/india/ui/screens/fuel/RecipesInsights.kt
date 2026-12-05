package com.fitdecoded.india.ui.screens.fuel

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.DayNutrition
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.db.Recipe
import com.fitdecoded.india.data.db.RecipeIngredient
import com.fitdecoded.india.domain.NutritionMath
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.fmt1
import com.fitdecoded.india.util.trimmed

@Composable
fun RecipesScreen(nav: (String) -> Unit, back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val recipes by repo.recipeDao.observeAll().collectAsStateWithLifecycle(emptyList())
    ScreenScaffold("Recipes", back, fab = {
        ExtendedFloatingActionButton(onClick = { nav(R.recipeEdit()) }, containerColor = FD.Accent, contentColor = FD.OnAccent, icon = { Icon(Icons.Default.Add, null) }, text = { Text("New recipe") })
    }) {
        PrimaryButton("Browse recipe library", { nav(R.RECIPE_LIBRARY) }, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Filled.MenuBook)
        if (recipes.isEmpty()) EmptyState(Icons.AutoMirrored.Filled.MenuBook, "No recipes yet", "Save your home-cooked dishes (e.g. dal, paneer sabzi, protein shake) once and log them per serving.")
        recipes.forEach { r ->
            FDCard(onClick = { nav(R.recipeEdit(r.id)) }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(r.name, style = MaterialTheme.typography.titleSmall); Text("${r.servings.trimmed()} servings", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) }
                    if (r.isFavourite) Icon(Icons.Default.Star, "Favourite", tint = FD.Accent)
                }
            }
        }
    }
}

@Composable
fun RecipeEditScreen(id: Long, back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    var recipe by remember { mutableStateOf(Recipe(name = "", servings = 2.0)) }
    var name by remember { mutableStateOf("") }
    var servings by remember { mutableStateOf("2") }
    var instructions by remember { mutableStateOf("") }
    var fav by remember { mutableStateOf(false) }
    val ingredients = remember { mutableStateListOf<RecipeIngredient>() }
    var picking by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    val search by remember(query) { repo.foodDao.search(query) }.collectAsStateWithLifecycle(emptyList())
    LaunchedEffect(id) {
        if (id != 0L) repo.recipeDao.get(id)?.let { r ->
            recipe = r; name = r.name; servings = r.servings.trimmed(); instructions = r.instructions; fav = r.isFavourite
            ingredients.clear(); ingredients += repo.recipeDao.ingredients(id)
        }
    }
    val s = servings.toDoubleOrNull() ?: 0.0
    val totals = if (s > 0 && ingredients.isNotEmpty()) repo.recipeTotals(ingredients, s) else null

    ScreenScaffold(if (id == 0L) "New recipe" else "Edit recipe", back, actions = {
        IconButton({ fav = !fav }) { Icon(if (fav) Icons.Default.Star else Icons.Default.StarBorder, "Favourite", tint = if (fav) FD.Accent else FD.Text) }
        if (id != 0L) IconButton({ deleting = true }) { Icon(Icons.Default.DeleteOutline, "Delete recipe") }
    }) {
        TextInput(name, { name = it }, "Recipe name")
        NumberField(servings, { servings = it }, "Number of servings", Modifier.fillMaxWidth())
        SectionTitle("Ingredients", action = "Add", onAction = { picking = true })
        if (ingredients.isEmpty()) Text("Add ingredients from your food list with their raw/cooked weight.", color = FD.TextFaint, style = MaterialTheme.typography.bodySmall)
        ingredients.forEachIndexed { i, ing ->
            FDCard(padding = 10.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ing.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    var g by remember(ing.id, i) { mutableStateOf(ing.grams.trimmed()) }
                    NumberField(g, { g = it; it.toDoubleOrNull()?.let { v -> ingredients[i] = ing.copy(grams = v) } }, "g", Modifier.width(96.dp))
                    IconButton({ ingredients.removeAt(i) }) { Icon(Icons.Default.Close, "Remove ${ing.name}", tint = FD.TextFaint) }
                }
            }
        }
        totals?.let { t ->
            FDCard {
                Text("Per serving (${t.gramsPerServing.fmt0()} g)", style = MaterialTheme.typography.titleSmall)
                Text("${t.perServing.kcal.fmt0()} kcal · P ${t.perServing.protein.fmt1()} g · C ${t.perServing.carbs.fmt1()} g · F ${t.perServing.fat.fmt1()} g · Fibre ${t.perServing.fibre.fmt1()} g", color = FD.Accent)
                Spacer(Modifier.height(6.dp))
                Text("Whole recipe: ${t.total.kcal.fmt0()} kcal · P ${t.total.protein.fmt1()} g · ${t.totalGrams.fmt0()} g total", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
        }
        TextInput(instructions, { instructions = it }, "Method / notes (optional)", singleLine = false, minLines = 3)
        PrimaryButton("Save recipe", {
            actions.run("Recipe saved", onDone = back) { repo.saveRecipe(recipe.copy(name = name.trim(), servings = s, instructions = instructions, isFavourite = fav), ingredients.toList()) }
        }, Modifier.fillMaxWidth(), enabled = name.isNotBlank() && s > 0 && ingredients.isNotEmpty())
    }
    if (picking) {
        AlertDialog({ picking = false }, containerColor = FD.Panel, title = { Text("Add ingredient") }, text = {
            Column(Modifier.heightIn(max = 420.dp)) {
                TextInput(query, { query = it }, "Search foods")
                Column(Modifier.verticalScrollSafe()) {
                    search.take(30).forEach { f: FoodItem ->
                        TextButton({
                            ingredients += RecipeIngredient(recipeId = 0, foodId = f.id, name = f.name, grams = f.servingGrams, kcalPer100 = f.kcalPer100,
                                proteinPer100 = f.proteinPer100, carbsPer100 = f.carbsPer100, fatPer100 = f.fatPer100, fibrePer100 = f.fibrePer100)
                            picking = false; query = ""
                        }, Modifier.fillMaxWidth()) { Text("${f.name} (${f.kcalPer100.fmt0()} kcal/100 g)", color = FD.Text, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            }
        }, confirmButton = { TextButton({ picking = false }) { Text("Close") } })
    }
    if (deleting) ConfirmDialog("Delete recipe?", "Meals you've already logged keep their values.", "Delete", { actions.run("Deleted", onDone = back) { repo.recipeDao.delete(recipe) } }, { deleting = false }, destructive = true)
}

@Composable
fun NutritionInsightsScreen(back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val targets by repo.targets.collectAsStateWithLifecycle(null)
    var range by remember { mutableIntStateOf(7) }
    var days by remember { mutableStateOf<List<DayNutrition>>(emptyList()) }
    LaunchedEffect(range) { val t = Dates.today(); days = repo.mealDao.dailyTotals(t - range + 1, t) }
    ScreenScaffold("Nutrition insights", back) {
        ChoiceChips(listOf(7, 30, 90), range, { "$it days" }, { range = it })
        if (days.isEmpty()) { EmptyState(Icons.Default.Insights, "No food logged", "Log meals for a few days to see your nutrition trends."); return@ScreenScaffold }
        val avg = NutritionMath.Macros(days.map { it.kcal }.average(), days.map { it.protein }.average(), days.map { it.carbs }.average(), days.map { it.fat }.average(), days.map { it.fibre }.average())
        val t = targets
        FDCard {
            Text("Logged on ${days.size} of $range days", style = MaterialTheme.typography.titleSmall)
            Text("Averages below use logged days only. Unlogged days are missing data, not zero.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
            Spacer(Modifier.height(10.dp))
            KpiRow(3) { StatTile("Avg calories", avg.kcal.fmt0(), Modifier, "kcal"); StatTile("Avg protein", avg.protein.fmt0(), Modifier, "g"); StatTile("Avg fibre", avg.fibre.fmt0(), Modifier, "g") }
        }
        if (t != null) FDCard {
            Text("Target achievement", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            val calOk = days.count { it.kcal >= t.caloriesMin && it.kcal <= t.caloriesMax }
            val proOk = days.count { it.protein >= t.proteinG * 0.95 }
            val fibOk = days.count { it.fibre >= t.fibreG * 0.9 }
            Meter("Calories in range", calOk.toDouble(), days.size.toDouble(), "days")
            Spacer(Modifier.height(6.dp)); Meter("Protein target hit", proOk.toDouble(), days.size.toDouble(), "days", FD.Protein)
            Spacer(Modifier.height(6.dp)); Meter("Fibre target hit", fibOk.toDouble(), days.size.toDouble(), "days", FD.Fibre)
        }
        MaintenanceCard(t?.calories)
        FDCard { Text("Average macro split", style = MaterialTheme.typography.titleSmall); Spacer(Modifier.height(8.dp)); MacroDonut(avg.protein, avg.carbs, avg.fat) }
        FDCard {
            Text("Daily calories", style = MaterialTheme.typography.titleSmall)
            BarChart(days.takeLast(14).map { Bar(Dates.fmtShort(it.epochDay).substringBefore(" "), it.kcal) }, target = t?.calories?.toDouble())
            Spacer(Modifier.height(12.dp))
            Text("Daily protein", style = MaterialTheme.typography.titleSmall)
            BarChart(days.takeLast(14).map { Bar(Dates.fmtShort(it.epochDay).substringBefore(" "), it.protein, FD.Protein) }, target = t?.proteinG?.toDouble())
        }
        FDCard {
            Text("Meal consistency", style = MaterialTheme.typography.titleSmall)
            KeyValue("Average meals logged per day", (days.map { it.meals }.average()).fmt1())
            KeyValue("Days with 3+ meals", "${days.count { it.meals >= 3 }} of ${days.size}")
        }
    }
}

/** MacroFactor-style adaptive maintenance: what you actually burn, from intake vs weight trend over 4 weeks. */
@Composable
private fun MaintenanceCard(targetKcal: Int?) {
    val repo = LocalContext.current.container.repo
    var est by remember { mutableStateOf<com.fitdecoded.india.domain.BodyTrends.Tdee?>(null) }
    var loggedDays by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        val to = Dates.today(); val from = to - 27
        val kcal = repo.mealDao.dailyTotals(from, to).associate { it.epochDay to it.kcal }
        loggedDays = kcal.count { it.value > 300 }
        val w = repo.weightDao.range(from - 14, to).map { com.fitdecoded.india.domain.BodyTrends.Point(it.epochDay, it.weightKg) }
        est = com.fitdecoded.india.domain.BodyTrends.adaptiveTdee(kcal, w, from, to)
    }
    FDCard {
        Text("YOUR REAL MAINTENANCE", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        Spacer(Modifier.height(6.dp))
        val e = est
        if (e == null) {
            Text("Calculated from what you eat and how your weight trend moves over 4 weeks: more accurate than any formula.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            Spacer(Modifier.height(6.dp))
            Meter("Food logged (last 28 days)", loggedDays.toDouble(), 10.0, "days")
            Text("Needs about 10 logged days and weigh-ins at least 10 days apart.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, modifier = Modifier.padding(top = 6.dp))
        } else {
            KpiRow(3) {
                StatTile("Maintenance", "${e.kcal}", Modifier, "kcal", accent = FD.Accent)
                StatTile("Avg intake", "${e.avgIntake}", Modifier, "kcal")
                StatTile("Trend", "%+.2f".format(e.weeklyChangeKg), Modifier, "kg/wk")
            }
            Spacer(Modifier.height(6.dp))
            val advice = targetKcal?.let { t ->
                val gap = t - e.kcal
                when {
                    gap > 150 -> "Your target is ${gap} kcal above maintenance: a surplus, so expect slow weight gain."
                    gap < -150 -> "Your target is ${-gap} kcal below maintenance: a deficit, so expect weight loss."
                    else -> "Your target is close to maintenance: expect your weight to stay about the same."
                }
            }
            Text((advice?.let { "$it " } ?: "") + "Based on ${e.loggedDays} logged days over ${e.spanDays} days. It's an estimate; missed or under-logged meals make it lower.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        }
    }
}
