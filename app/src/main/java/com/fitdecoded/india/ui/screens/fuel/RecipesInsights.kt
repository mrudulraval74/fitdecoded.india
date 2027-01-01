package com.fitdecoded.india.ui.screens.fuel

import com.fitdecoded.india.util.exact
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
import com.fitdecoded.india.R as AppR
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
    val actions = rememberActions()
    val recipes by remember(repo) { repo.recipeDao.observeAll() }.collectAsStateWithLifecycle(emptyList())
    var logRecipe by remember { mutableStateOf<Recipe?>(null) }
    ScreenScaffold("Recipes", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_fuel_nutrition,
            title = if (recipes.isEmpty()) "No recipes yet" else "${recipes.size} saved ${if (recipes.size == 1) "recipe" else "recipes"}",
            subtitle = "Save home-cooked dishes once, then log them per serving",
            badge = "Your kitchen",
            height = 104.dp,
        )
        PrimaryButton("New recipe", { nav(R.recipeEdit()) }, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
        SecondaryButton("Browse recipe library", { nav(R.RECIPE_LIBRARY) }, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Filled.MenuBook)
        if (recipes.isEmpty()) EmptyState(Icons.AutoMirrored.Filled.MenuBook, "No recipes yet", "Save your home-cooked dishes (e.g. dal, paneer sabzi, protein shake) once and log them per serving.")
        recipes.forEach { r ->
            FDCard(onClick = { nav(R.recipeEdit(r.id)) }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(r.name, style = MaterialTheme.typography.titleSmall); Text("${r.servings.trimmed()} servings", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) }
                    if (r.isFavourite) Icon(Icons.Default.Star, "Favourite", tint = FD.Accent, modifier = Modifier.padding(end = 4.dp))
                    TextButton({ logRecipe = r }) { Text("Log", color = FD.Accent) }
                }
            }
        }
    }
    logRecipe?.let { r ->
        var s by remember(r.id) { mutableStateOf("1") }
        var slot by remember(r.id) { mutableStateOf(com.fitdecoded.india.domain.MealType.LUNCH) }
        FDDialog("Log ${r.name}", { logRecipe = null }, "Log", confirmEnabled = (s.toDoubleOrNull() ?: 0.0) > 0, onConfirm = {
            val n = s.toDoubleOrNull() ?: 1.0
            actions.run("Logged to ${slot.label}", guardKey = "log_user_recipe_${r.id}", onDone = { logRecipe = null }) {
                repo.logRecipe(r, n, Dates.today(), slot.name)
            }
        }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(s, { s = it }, "Servings")
                ChoiceChips(com.fitdecoded.india.domain.MealType.entries.filter { it != com.fitdecoded.india.domain.MealType.CUSTOM }, slot, { it.label }, { slot = it }, scrollable = true)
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
        IconButton({ fav = !fav }) { Icon(if (fav) Icons.Default.Star else Icons.Default.StarBorder, "Favourite", tint = if (fav) FD.Accent else FD.OnHeader) }
        if (id != 0L) IconButton({ deleting = true }) { Icon(Icons.Default.DeleteOutline, "Delete recipe") }
    }) {
        TextInput(name, { name = it }, "Recipe name")
        NumberField(servings, { servings = it }, "Number of servings", Modifier.fillMaxWidth())
        SectionTitle("Ingredients", action = "Add", onAction = { picking = true })
        if (ingredients.isEmpty()) Text("Add ingredients from your food list with their raw/cooked weight.", color = FD.TextFaint, style = MaterialTheme.typography.bodySmall)
        ingredients.forEachIndexed { i, ing ->
            key(ing.foodId, ing.name, i) {
                FDCard(padding = 10.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(ing.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        var g by remember(ing.foodId, ing.name) { mutableStateOf(ing.grams.exact()) }
                        NumberField(g, { g = it; it.toDoubleOrNull()?.let { v -> ingredients[i] = ing.copy(grams = v) } }, "g", Modifier.width(96.dp))
                        IconButton({ ingredients.removeAt(i) }) { Icon(Icons.Default.Close, "Remove ${ing.name}", tint = FD.TextFaint) }
                    }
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
        FDBottomSheet({ picking = false }, title = "Add ingredient") {
            FDSearchField(query, { query = it }, "Search foods")
            Spacer(Modifier.height(8.dp))
            Column(Modifier.weight(1f, fill = false).heightIn(max = 360.dp).verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                search.take(30).forEach { f: FoodItem ->
                    TextButton({
                        ingredients += RecipeIngredient(recipeId = 0, foodId = f.id, name = f.name, grams = f.servingGrams, kcalPer100 = f.kcalPer100,
                            proteinPer100 = f.proteinPer100, carbsPer100 = f.carbsPer100, fatPer100 = f.fatPer100, fibrePer100 = f.fibrePer100)
                        picking = false; query = ""
                    }, Modifier.fillMaxWidth()) { Text("${f.name} (${f.kcalPer100.fmt0()} kcal/100 g)", color = FD.Text, modifier = Modifier.fillMaxWidth()) }
                }
            }
        }
    }
    if (deleting) ConfirmDialog("Delete recipe?", "Meals you've already logged keep their values.", "Delete", { actions.run("Deleted", onDone = back) { repo.recipeDao.delete(recipe) } }, { deleting = false }, destructive = true)
}

@Composable
fun NutritionInsightsScreen(back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val targets by repo.targets.collectAsStateWithLifecycle(null)
    var range by remember { mutableIntStateOf(7) }
    var days by remember { mutableStateOf<List<DayNutrition>>(emptyList()) }
    var itemsInRange by remember { mutableStateOf<List<com.fitdecoded.india.data.db.MealItem>>(emptyList()) }
    LaunchedEffect(range) {
        val t = Dates.today()
        days = repo.mealDao.dailyTotals(t - range + 1, t)
        itemsInRange = repo.mealDao.itemsInRange(t - range + 1, t)
    }
    ScreenScaffold("Nutrition insights", back, actions = {
        ShareButton("Share my nutrition") {
            if (days.isEmpty()) null else {
                val t = targets
                com.fitdecoded.india.backup.ShareCard(
                    com.fitdecoded.india.backup.ShareCard.Kind.STATS, "Nutrition", "My nutrition", days.map { it.protein }.average().fmt0(), "g", "protein a day, last $range days",
                    stats = buildList {
                        add(com.fitdecoded.india.backup.ShareCard.Stat(com.fitdecoded.india.backup.ShareCardFactory.number(days.map { it.kcal }.average()), "kcal a day"))
                        add(com.fitdecoded.india.backup.ShareCard.Stat("${days.map { it.fibre }.average().fmt0()} g", "Fibre a day"))
                        if (t != null) add(com.fitdecoded.india.backup.ShareCard.Stat("${days.count { it.protein >= t.proteinG * 0.95 }} of ${days.size}", "Days on target"))
                        else add(com.fitdecoded.india.backup.ShareCard.Stat("${itemsInRange.map { it.name }.distinct().size}", "Different foods"))
                    },
                    picture = com.fitdecoded.india.R.drawable.hero_fuel_nutrition, quotes = com.fitdecoded.india.backup.ShareQuotes.Theme.FOOD,
                    caption = "My last $range days of eating: ${days.map { it.protein }.average().fmt0()} g protein a day on average.", filePrefix = "fitdecoded_nutrition",
                )
            }
        }
    }, contentModifier = Modifier.swipeTabs(listOf(7, 30, 90), range) { range = it }) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_coach_ai,
            title = "Your last $range days",
            subtitle = "Average calories, protein and what we noticed",
            badge = "Insights",
            height = 104.dp,
        )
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
        MaintenanceCard(t)
        FDCard {
            Text("Key micronutrients (daily avg across logged days)", style = MaterialTheme.typography.titleSmall)
            Text("Values reflect foods that carry micronutrient estimates; items without data are excluded rather than treated as zero.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
            Spacer(Modifier.height(8.dp))
            val micros = com.fitdecoded.india.domain.Micronutrients.summarize(itemsInRange, days.size)
            micros.forEach { m ->
                val v = m.total
                if (v == null) {
                    KeyValue(m.label, "Not tracked yet")
                } else {
                    val col = when {
                        m.isUpperLimit && v > m.dailyRef -> FD.Warning
                        !m.isUpperLimit && v >= m.dailyRef * 0.8 -> FD.Accent
                        else -> FD.Accent2
                    }
                    Meter("${m.label} (${m.trackedItemsCount}/${m.totalItemsCount} items)", v, m.dailyRef, m.unit, col, Modifier.padding(top = 6.dp))
                }
            }
        }
        FDCard { Text("Average macro split", style = MaterialTheme.typography.titleSmall); Spacer(Modifier.height(8.dp)); MacroDonut(avg.protein, avg.carbs, avg.fat) }
        val chartDays = days.takeLast(if (range <= 14) 14 else 30)
        FDCard {
            Text("Daily calories (last ${chartDays.size} logged days)", style = MaterialTheme.typography.titleSmall)
            BarChart(chartDays.map { Bar(Dates.fmtShort(it.epochDay).substringBefore(" "), it.kcal) }, target = t?.calories?.toDouble())
            Spacer(Modifier.height(12.dp))
            Text("Daily protein (last ${chartDays.size} logged days)", style = MaterialTheme.typography.titleSmall)
            BarChart(chartDays.map { Bar(Dates.fmtShort(it.epochDay).substringBefore(" "), it.protein, FD.Protein) }, target = t?.proteinG?.toDouble())
        }
        FDCard {
            Text("Meal consistency", style = MaterialTheme.typography.titleSmall)
            KeyValue("Average meals logged per day", (days.map { it.meals }.average()).fmt1())
            KeyValue("Days with 3+ meals", "${days.count { it.meals >= 3 }} of ${days.size}")
        }
    }
}

/** MacroFactor-style adaptive maintenance + weekly coaching check-in. */
@Composable
private fun MaintenanceCard(targets: com.fitdecoded.india.data.db.NutritionTargets?) {
    val c = LocalContext.current.container
    val repo = c.repo
    val actions = rememberActions()
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    var est by remember { mutableStateOf<com.fitdecoded.india.domain.BodyTrends.Tdee?>(null) }
    var checkIn by remember { mutableStateOf<com.fitdecoded.india.domain.AdaptiveCoach.CheckIn?>(null) }
    var loggedDays by remember { mutableIntStateOf(0) }
    LaunchedEffect(targets?.updatedAt, settings?.lastAdaptiveCheckInDay) {
        val to = Dates.today(); val from = to - 27
        val kcal = repo.mealDao.dailyTotals(from, to).associate { it.epochDay to it.kcal }
        loggedDays = kcal.count { it.value > 300 }
        val w = repo.weightDao.range(from - 14, to).map { com.fitdecoded.india.domain.BodyTrends.Point(it.epochDay, it.weightKg) }
        val tdee = com.fitdecoded.india.domain.BodyTrends.adaptiveTdee(kcal, w, from, to)
        est = tdee
        val p = repo.profileDao.get()
        val g = com.fitdecoded.india.domain.Goal.of(repo.profileDao.currentGoal()?.primaryGoal)
        val curW = repo.weightDao.latest()?.weightKg ?: p?.startWeightKg ?: 70.0
        if (targets != null) {
            checkIn = com.fitdecoded.india.domain.AdaptiveCoach.evaluate(
                g, p?.gender, curW, targets, tdee, to, settings?.lastAdaptiveCheckInDay ?: 0L,
                noDeficit = com.fitdecoded.india.domain.HealthScreening.load(repo).intake.noDeficit,
            )
        }
    }
    FDCard {
        Text("YOUR REAL MAINTENANCE & WEEKLY CHECK-IN", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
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
            checkIn?.let { ci ->
                Spacer(Modifier.height(8.dp))
                Text(ci.headline, style = MaterialTheme.typography.titleSmall, color = if (ci.canCheckIn) FD.Accent else FD.Text)
                Text(ci.rationale, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 2.dp))
                if (ci.canCheckIn) {
                    Spacer(Modifier.height(10.dp))
                    Text("Suggested: ${ci.suggestedCalories} kcal · P ${ci.proteinG} g · C ${ci.carbsG} g · F ${ci.fatG} g",
                        style = MaterialTheme.typography.bodyMedium, color = FD.Accent)
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton("Apply weekly target update", {
                        actions.run("Targets updated to ${ci.suggestedCalories} kcal") {
                            repo.applyAdaptiveTargets(ci.suggestedCalories, ci.proteinG, ci.carbsG, ci.fatG, e.kcal)
                            c.settings.setLastAdaptiveCheckInDay(Dates.today())
                        }
                    }, Modifier.fillMaxWidth(), icon = Icons.Default.AutoAwesome)
                }
            }
        }
    }
}
