package com.fitdecoded.india.ui.screens.fuel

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
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.db.Recipe
import com.fitdecoded.india.data.db.RecipeIngredient
import com.fitdecoded.india.data.seed.RecipeLibrary
import com.fitdecoded.india.data.seed.RecipeLibrary.LibRecipe
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.domain.MealType
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.trimmed

/** A library recipe resolved against the food database: real foods, nutrition and diet. */
data class ResolvedRecipe(val index: Int, val recipe: LibRecipe, val items: List<Pair<FoodItem, Double>>, val nutrition: RecipeLibrary.Nutrition, val diet: RecipeLibrary.Diet)

@Composable
private fun rememberResolvedRecipes(): List<ResolvedRecipe>? {
    val repo = LocalContext.current.container.repo
    var list by remember { mutableStateOf<List<ResolvedRecipe>?>(null) }
    LaunchedEffect(Unit) {
        val foods = repo.foodDao.allFoods().associateBy { it.name.lowercase() }
        list = RecipeLibrary.all.mapIndexedNotNull { i, r ->
            val items = r.ingredients.mapNotNull { (n, g) -> foods[n.lowercase()]?.let { it to g } }
            if (items.isEmpty()) return@mapIndexedNotNull null
            fun sum(f: (FoodItem) -> Double) = items.sumOf { (food, g) -> f(food) * g / 100 }
            ResolvedRecipe(i, r, items,
                RecipeLibrary.Nutrition(sum { it.kcalPer100 }, sum { it.proteinPer100 }, sum { it.carbsPer100 }, sum { it.fatPer100 }, sum { it.fibrePer100 }),
                RecipeLibrary.dietOf(items.map { (f, _) -> Triple(f.isVegetarian, f.isVegan, f.containsEgg) }))
        }
    }
    return list
}

/** Recipes that fit the user's diet: a vegan never sees dairy, egg or meat; a vegetarian never sees egg or meat. */
@Composable
fun RecipeLibraryScreen(nav: (String) -> Unit, back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    val all = rememberResolvedRecipes()
    val userDiet = DietType.of(profile?.dietType)
    var meal by remember { mutableStateOf<String?>(null) }
    var highProtein by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    ScreenScaffold("Recipe library", back, contentModifier = Modifier.swipeTabs(listOf<String?>(null) + RecipeLibrary.MEALS, meal) { meal = it }) {
        if (all == null) { InlineLoader("Loading recipes"); return@ScreenScaffold }
        FDHeroBanner(
            imageRes = AppR.drawable.hero_fuel_nutrition,
            title = "Indian fitness recipes",
            subtitle = "Every recipe here is safe for your diet and allergies",
            badge = "Recipes · ${userDiet.label}",
            height = 108.dp,
        )
        val dietSafe = all.filter { RecipeLibrary.fits(it.diet, userDiet) }
        val allergies = profile?.allergies.orEmpty()
        val intolerances = profile?.intolerances.orEmpty()
        val avoid = profile?.foodsToAvoid.orEmpty()
        val hasPrefs = listOf(allergies, intolerances, avoid).any { it.isNotBlank() }
        val forMe = if (!hasPrefs) dietSafe else dietSafe.filter { r ->
            r.items.all { (f, _) -> com.fitdecoded.india.domain.MealPlanner.fitsPreferences(f, allergies, intolerances, avoid) }
        }
        FDCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Eco, null, tint = FD.Accent)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Showing ${userDiet.label.lowercase()} recipes", style = MaterialTheme.typography.titleSmall)
                    Text(if (userDiet == DietType.VEGAN || userDiet == DietType.VEGETARIAN || userDiet == DietType.EGGETARIAN || hasPrefs)
                        "Recipes matching your diet and avoided foods / allergies." else "All recipes are shown. Diet labels are on each card.",
                        style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
            }
        }
        FDCard(onClick = { nav(R.RECIPE_AI) }, padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, null, tint = FD.Accent)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Create a new recipe with AI", style = MaterialTheme.typography.titleSmall)
                    Text("Tell it what you feel like eating; it sticks to your diet.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
                Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
            }
        }
        FDSearchField(query, { query = it }, "Search recipes")
        ChoiceChips(listOf<String?>(null) + RecipeLibrary.MEALS, meal, { it ?: "All" }, { meal = it }, scrollable = true)
        FilterChip(highProtein, { highProtein = !highProtein }, label = { Text("High protein (20 g+)") },
            leadingIcon = { if (highProtein) Icon(Icons.Default.Check, null, Modifier.size(16.dp)) })
        val shown = forMe.filter { r ->
            (meal == null || r.recipe.meal == meal) && (!highProtein || r.nutrition.protein >= 20) &&
                (query.isBlank() || r.recipe.name.contains(query.trim(), true) || r.recipe.tags.any { it.contains(query.trim(), true) })
        }
        if (shown.isEmpty()) EmptyState(Icons.Default.RestaurantMenu, "No matching recipes", "Try another meal type or clear the search.")
        shown.forEach { r ->
            FDCard(onClick = { nav(R.libraryRecipe(r.index)) }, padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.recipe.name, style = MaterialTheme.typography.titleMedium)
                        Text("${r.recipe.meal} · ${r.recipe.minutes} min · ${r.nutrition.kcal.fmt0()} kcal · ${r.nutrition.protein.fmt0()} g protein",
                            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                    DietBadge(r.diet)
                }
            }
        }
        Text("${shown.size} of ${forMe.size} recipes", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
    }
}

@Composable
private fun DietBadge(d: RecipeLibrary.Diet) {
    val color = when (d) { RecipeLibrary.Diet.VEGAN, RecipeLibrary.Diet.VEGETARIAN -> FD.Accent; RecipeLibrary.Diet.EGG -> FD.Warning; RecipeLibrary.Diet.NON_VEG -> FD.Error }
    Surface(color = color.copy(alpha = 0.15f), shape = MaterialTheme.shapes.small) {
        Text(d.label, style = MaterialTheme.typography.labelSmall, color = color, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

@Composable
fun LibraryRecipeScreen(index: Int, nav: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val repo = ctx.container.repo
    val actions = rememberActions()
    val all = rememberResolvedRecipes()
    val r = all?.firstOrNull { it.index == index }
    var meal by remember(r) { mutableStateOf(when (r?.recipe?.meal) { "Breakfast" -> MealType.BREAKFAST; "Lunch" -> MealType.LUNCH; "Dinner" -> MealType.DINNER; else -> MealType.EVENING_SNACK }) }
    var servings by remember { mutableDoubleStateOf(1.0) }

    ScreenScaffold(r?.recipe?.name ?: "Recipe", back, actions = {
        if (r != null) ShareButton("Share this recipe") {
            val n = r.nutrition
            com.fitdecoded.india.backup.ShareCardExporter.StatCard(
                badge = "HIGH-PROTEIN INDIAN RECIPE", headline = r.recipe.name, subline = "${r.recipe.meal} · ${r.recipe.minutes} min · ${r.diet.label}",
                rows = listOf(
                    "Per serving" to "${n.kcal.fmt0()} kcal · ${n.protein.fmt0()} g protein",
                    "Carbs · Fat · Fibre" to "${n.carbs.fmt0()} g · ${n.fat.fmt0()} g · ${n.fibre.fmt0()} g",
                    "Watch how to make it" to "Search \"${r.recipe.name}\" on YouTube",
                ),
                footer = "Recipe from FitDecoded India",
                caption = "${r.recipe.name}: ${n.protein.fmt0()} g protein, ${n.kcal.fmt0()} kcal a serving. Recipe video: ${RecipeLibrary.youtubeUrl(r.recipe)}",
                filePrefix = "fitdecoded_recipe",
            )
        }
    }) {
        if (r == null) { InlineLoader(); return@ScreenScaffold }
        val n = r.nutrition
        FDHeroBanner(
            imageRes = AppR.drawable.hero_fuel_nutrition,
            title = r.recipe.name,
            subtitle = "${r.recipe.meal} · ${r.recipe.minutes} min · ${r.diet.label}",
            badge = "${n.protein.fmt0()}g Protein / Serve",
            height = 112.dp,
        )
        FDCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${r.recipe.meal} · ${r.recipe.minutes} min", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted, modifier = Modifier.weight(1f))
                DietBadge(r.diet)
            }
            Spacer(Modifier.height(8.dp))
            KpiRow(2) {
                StatTile("Calories", (n.kcal * servings).fmt0(), Modifier, "kcal", accent = FD.Accent)
                StatTile("Protein", (n.protein * servings).fmt0(), Modifier, "g", accent = FD.Accent)
            }
            Spacer(Modifier.height(8.dp))
            KpiRow(3) {
                StatTile("Carbs", (n.carbs * servings).fmt0(), Modifier, "g")
                StatTile("Fat", (n.fat * servings).fmt0(), Modifier, "g")
                StatTile("Fibre", (n.fibre * servings).fmt0(), Modifier, "g")
            }
            if (r.recipe.tags.isNotEmpty()) Text(r.recipe.tags.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, modifier = Modifier.padding(top = 8.dp))
        }
        SecondaryButton("Watch recipe video on YouTube", { openUrl(ctx, RecipeLibrary.youtubeUrl(r.recipe)) }, Modifier.fillMaxWidth(), icon = Icons.Default.PlayCircle)
        SectionTitle("Ingredients (${servings.trimmed()} serving${if (servings == 1.0) "" else "s"})")
        FDCard {
            r.items.forEach { (f, g) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text("• ${f.name}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text("${(g * servings).trimmed()} g", style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
                }
            }
        }
        SectionTitle("Method")
        FDCard { r.recipe.steps.forEachIndexed { i, s -> Row(Modifier.padding(vertical = 3.dp)) { Text("${i + 1}.", color = FD.Accent, modifier = Modifier.width(24.dp)); Text(s) } } }
        if (r.recipe.tip.isNotBlank()) Disclaimer("Tip: ${r.recipe.tip}")
        SectionTitle("Log it")
        ChoiceChips(listOf(0.5, 1.0, 1.5, 2.0), servings, { "${it.trimmed()} serving${if (it == 1.0) "" else "s"}" }, { servings = it })
        ChoiceChips(MealType.entries.filter { it != MealType.CUSTOM }, meal, { it.label }, { meal = it }, scrollable = true)
        PrimaryButton("Add to today's ${meal.label.lowercase()}", {
            actions.run("Added to ${meal.label}", guardKey = "log_lib_recipe") {
                repo.addToMeal(Dates.today(), meal.name, "", r.items.map { (f, g) -> repo.itemFor(f, g * servings, "${(g * servings).trimmed()} g") })
            }
        }, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
        SecondaryButton("Save to my recipes", {
            actions.run("Saved to your recipes. Edit it any time") {
                repo.saveRecipe(Recipe(name = r.recipe.name, servings = 1.0, instructions = r.recipe.steps.joinToString("\n")),
                    r.items.map { (f, g) -> RecipeIngredient(recipeId = 0, foodId = f.id, name = f.name, grams = g, kcalPer100 = f.kcalPer100,
                        proteinPer100 = f.proteinPer100, carbsPer100 = f.carbsPer100, fatPer100 = f.fatPer100, fibrePer100 = f.fibrePer100) })
            }
        }, Modifier.fillMaxWidth(), icon = Icons.Default.BookmarkAdd)
        Disclaimer("Nutrition is estimated from the food database for the amounts listed; oil, ghee and portion sizes change it.")
    }
}
