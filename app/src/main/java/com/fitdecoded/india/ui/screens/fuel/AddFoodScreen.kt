package com.fitdecoded.india.ui.screens.fuel

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.db.MealItem
import com.fitdecoded.india.data.db.UserProfile
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.fmt1
import com.fitdecoded.india.util.trimmed
import kotlinx.coroutines.flow.flowOf

/** True if this food fits the user's diet (strict vegetarian never sees meat/fish/egg). */
fun FoodItem.fitsDiet(p: UserProfile?): Boolean = when (DietType.of(p?.dietType)) {
    DietType.VEGAN -> isVegan
    DietType.VEGETARIAN -> isVegetarian && !containsEgg
    DietType.EGGETARIAN -> isVegetarian || containsEgg
    else -> true
}

@Composable
fun AddFoodScreen(mealKey: String, day: Long, nav: (String) -> Unit, back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(0) }
    var autoSwitched by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf<Long?>(null) }
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    val categories by repo.foodDao.observeCategories().collectAsStateWithLifecycle(emptyList())
    val recentFoods by remember { repo.foodDao.recent() }.collectAsStateWithLifecycle<List<FoodItem>?>(null)
    LaunchedEffect(recentFoods, profile) {
        if (!autoSwitched && recentFoods != null) {
            autoSwitched = true
            if (recentFoods!!.none { it.fitsDiet(profile) }) tab = 3
        }
    }
    val list by remember(query, tab, category) {
        when {
            query.isNotBlank() -> repo.foodDao.search(query.trim())
            tab == 1 -> repo.foodDao.favourites()
            tab == 2 && category != null -> repo.foodDao.byCategory(category!!)
            tab == 2 -> flowOf(emptyList())
            tab == 0 -> repo.foodDao.recent()
            else -> repo.foodDao.search("")
        }
    }.collectAsStateWithLifecycle(emptyList())
    val visible = list.filter { it.fitsDiet(profile) }
    val basket = remember { mutableStateListOf<MealItem>() }
    var portionFor by remember { mutableStateOf<FoodItem?>(null) }
    val recipes by repo.recipeDao.observeAll().collectAsStateWithLifecycle(emptyList())
    var recipeServings by remember { mutableStateOf<com.fitdecoded.india.data.db.Recipe?>(null) }
    val savedMeals by repo.savedMealDao.observeAll().collectAsStateWithLifecycle(emptyList())
    var saveComboDialog by remember { mutableStateOf(false) }

    Scaffold(topBar = { FDTopBar("Add to ${mealLabel(mealKey)}", back) {
        IconButton({ nav(R.foodPhoto(mealKey, day)) }) { Icon(Icons.Default.PhotoCamera, "Snap meal or label", tint = FD.Accent) }
        IconButton({ nav(R.barcode(mealKey, day)) }) { Icon(Icons.Default.QrCodeScanner, "Scan barcode", tint = FD.Accent) }
        IconButton({ nav(R.SAVED_MEALS) }) { Icon(Icons.Default.Bookmarks, "Saved combos", tint = FD.Accent) }
        IconButton({ nav(R.foodEdit()) }) { Icon(Icons.Default.AddBox, "Create custom food", tint = FD.Accent) }
    } }, containerColor = FD.Clear, bottomBar = {
        if (basket.isNotEmpty()) Surface(color = FD.Panel) {
            Row(Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("${basket.size} item(s) · ${basket.sumOf { it.kcal }.fmt0()} kcal", style = MaterialTheme.typography.titleSmall)
                    Text("P ${basket.sumOf { it.protein }.fmt0()} g · C ${basket.sumOf { it.carbs }.fmt0()} g · F ${basket.sumOf { it.fat }.fmt0()} g", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
                IconButton({ saveComboDialog = true }) { Icon(Icons.Default.BookmarkAdd, "Save combo", tint = FD.Accent) }
                PrimaryButton("Add to meal", {
                    val (type, custom) = parseMealKey(mealKey)
                    actions.run(onDone = back) { repo.addToMeal(day, type, custom, basket.toList()) }
                })
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp)) {
            val foodPlaceholder = if (DietType.of(profile?.dietType) == DietType.VEGAN) "Search foods, e.g. tofu, roti" else "Search foods, e.g. paneer, roti"
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text(foodPlaceholder) },
                leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true, colors = fieldColors(),
                trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Default.Close, "Clear") } })
            if (query.isBlank()) {
                Spacer(Modifier.height(8.dp))
                ChoiceChips(listOf(0, 1, 2, 3, 4, 5), tab, { listOf("Recent", "Favourites", "Categories", "All", "Recipes", "Combos")[it] }, { tab = it; category = null }, scrollable = true)
                if (tab == 2) { Spacer(Modifier.height(8.dp)); ChoiceChips(categories.map { it.id }, category, { id -> categories.first { it.id == id }.name }, { category = it }, scrollable = true) }
            }
            Spacer(Modifier.height(8.dp))
            if (tab == 5 && query.isBlank()) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (savedMeals.isEmpty()) item { EmptyState(Icons.Default.Bookmarks, "No saved meal combos", "Save any meal basket as a one-tap combo.", action = "Manage combos") { nav(R.SAVED_MEALS) } }
                    items(savedMeals, key = { it.id }) { m ->
                        FDCard(onClick = {
                            val (type, _) = parseMealKey(mealKey)
                            actions.run("Logged ${m.name}", onDone = back) { repo.logSavedMeal(m.id, day, type) }
                        }, padding = 12.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(m.name, style = MaterialTheme.typography.titleSmall)
                                    Text("Tap to log whole combo · ${mealLabel(m.mealType)}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                                }
                                Icon(Icons.Default.Bolt, null, tint = FD.Accent)
                            }
                        }
                    }
                }
            } else if (tab == 4 && query.isBlank()) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (recipes.isEmpty()) item { EmptyState(Icons.Default.MenuBook, "No recipes yet", "Create a recipe to log home-cooked meals per serving.", action = "Create recipe") { nav(R.recipeEdit()) } }
                    items(recipes, key = { it.id }) { r -> FDCard(onClick = { recipeServings = r }, padding = 12.dp) { Text(r.name, style = MaterialTheme.typography.titleSmall); Text("${r.servings.trimmed()} servings", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) } }
                }
            } else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (visible.isEmpty()) item {
                    EmptyState(Icons.Default.SearchOff, if (query.isBlank() && tab == 0) "No recent foods" else "No foods found",
                        if (query.isBlank() && tab == 2 && category == null) "Pick a category above." else "Try another search or create a custom food.",
                        action = "Create custom food") { nav(R.foodEdit()) }
                }
                items(visible, key = { it.id }) { f ->
                    FoodRow(
                        f = f,
                        onClick = { portionFor = f },
                        onFav = { actions.run { repo.foodDao.setFavourite(f.id, !f.isFavourite) } },
                        onQuickAdd = {
                            basket += repo.itemFor(f, f.servingGrams, "1 × ${f.servingName}")
                            actions.toast("Added ${f.name} to basket")
                        },
                    )
                }
            }
        }
    }

    portionFor?.let { f -> PortionDialog(f, onDismiss = { portionFor = null }) { item -> basket += item; portionFor = null } }
    if (saveComboDialog) {
        var comboName by remember { mutableStateOf("") }
        AlertDialog({ saveComboDialog = false }, containerColor = FD.Panel, title = { Text("Save meal combo") },
            text = { OutlinedTextField(comboName, { comboName = it }, Modifier.fillMaxWidth(), label = { Text("Combo name") }, placeholder = { Text("e.g. Post-workout shake") }, colors = fieldColors(), singleLine = true) },
            confirmButton = {
                TextButton({
                    val (type, _) = parseMealKey(mealKey)
                    actions.run("Combo saved", onDone = { saveComboDialog = false }) { repo.saveMealCombo(comboName.trim(), type, basket.toList()) }
                }, enabled = comboName.isNotBlank()) { Text("Save", color = FD.Accent) }
            },
            dismissButton = { TextButton({ saveComboDialog = false }) { Text("Cancel") } })
    }
    recipeServings?.let { r ->
        var s by remember(r.id) { mutableStateOf("1") }
        AlertDialog({ recipeServings = null }, containerColor = FD.Panel, title = { Text(r.name) }, text = { NumberField(s, { s = it }, "Servings eaten") },
            confirmButton = { TextButton({ val n = s.toDoubleOrNull() ?: 0.0; val (type, _) = parseMealKey(mealKey); actions.run("Recipe logged", onDone = { recipeServings = null; back() }) { repo.logRecipe(r, n, day, type) } }) { Text("Log", color = FD.Accent) } },
            dismissButton = { TextButton({ recipeServings = null }) { Text("Cancel") } })
    }
}

@Composable
fun FoodRow(f: FoodItem, onClick: () -> Unit, onFav: (() -> Unit)? = null, onQuickAdd: (() -> Unit)? = null) {
    FDCard(onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(f.name, style = MaterialTheme.typography.titleSmall)
                Text("${f.servingName}: ${(f.kcalPer100 * f.servingGrams / 100).fmt0()} kcal · P ${(f.proteinPer100 * f.servingGrams / 100).fmt1()} g", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Text(f.source, style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
            }
            if (onFav != null) IconButton(onFav) { Icon(if (f.isFavourite) Icons.Default.Star else Icons.Default.StarBorder, if (f.isFavourite) "Remove favourite" else "Add favourite", tint = if (f.isFavourite) FD.Accent else FD.TextFaint) }
            if (onQuickAdd != null) IconButton(onQuickAdd) { Icon(Icons.Default.AddCircle, "Quick add ${f.servingName}", tint = FD.Accent) }
        }
    }
}

/** Choose a portion by servings (household unit) or grams; shows live nutrition. */
@Composable
fun PortionDialog(f: FoodItem, onDismiss: () -> Unit, onAdd: (MealItem) -> Unit) {
    val repo = LocalContext.current.container.repo
    var byGrams by remember { mutableStateOf(false) }
    var servings by remember { mutableStateOf("1") }
    var grams by remember { mutableStateOf(f.servingGrams.trimmed()) }
    val g = if (byGrams) grams.toDoubleOrNull() ?: 0.0 else (servings.toDoubleOrNull() ?: 0.0) * f.servingGrams
    val item = repo.itemFor(f, g, if (byGrams) "${g.trimmed()} g" else "${servings} × ${f.servingName}")
    AlertDialog(onDismiss, containerColor = FD.Panel, title = { Text(f.name) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ChoiceChips(listOf(false, true), byGrams, { if (it) "Grams" else "Servings" }, { byGrams = it })
            if (byGrams) {
                NumberField(grams, { grams = it }, "Amount", suffix = "g")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("50", "100", "150", "200", "250").forEach { v -> FDChip("${v}g", grams == v) { grams = v } } }
            } else {
                NumberField(servings, { servings = it }, "Servings", suffix = "× ${f.servingName}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("0.5", "1", "1.5", "2", "3").forEach { v -> FDChip(v, servings == v) { servings = v } } }
            }
            FDCard(padding = 12.dp) {
                Text("${item.kcal.fmt0()} kcal for ${g.trimmed()} g", style = MaterialTheme.typography.titleMedium, color = FD.Accent)
                Text("Protein ${item.protein.fmt1()} g · Carbs ${item.carbs.fmt1()} g · Fat ${item.fat.fmt1()} g · Fibre ${item.fibre.fmt1()} g", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
            Text("Source: ${f.source}", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
        }
    }, confirmButton = { TextButton({ onAdd(item) }, enabled = g > 0) { Text("Add", color = FD.Accent) } }, dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}
