package com.fitdecoded.india.ui.screens.fuel

import com.fitdecoded.india.util.exact
import androidx.compose.ui.focus.focusRequester
import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.db.MealItem
import com.fitdecoded.india.data.db.UserProfile
import com.fitdecoded.india.data.seed.FoodSeedSupplements
import com.fitdecoded.india.data.repo.fitsDiet
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.fmt1
import com.fitdecoded.india.util.trimmed
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.flowOf

/** Chip value for the Supplements tab (kept after the older tabs so their numbers don't change). */
private const val TAB_SUPPLEMENTS = 6

@Composable
fun AddFoodScreen(mealKey: String, day: Long, nav: (String) -> Unit, back: () -> Unit, onLogged: () -> Unit = back) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    var query by remember { mutableStateOf("") }
    val supplementMeal = remember(mealKey) { FoodSeedSupplements.isSupplementMealName(mealLabel(mealKey)) }
    var tab by remember { mutableIntStateOf(if (supplementMeal) TAB_SUPPLEMENTS else 0) }
    var autoSwitched by remember { mutableStateOf(supplementMeal) }
    var category by remember { mutableStateOf<Long?>(null) }
    val profile by repo.profile.collectAsStateWithLifecycle(null)
    val categories by remember(repo) { repo.foodDao.observeCategories() }.collectAsStateWithLifecycle(emptyList())
    val supplementCat = categories.firstOrNull { it.name == FoodSeedSupplements.CATEGORY }?.id
    val recentFoods by remember { repo.foodDao.recent() }.collectAsStateWithLifecycle<List<FoodItem>?>(null)
    var allFoodsCache by remember { mutableStateOf<List<FoodItem>>(emptyList()) }
    LaunchedEffect(Unit) { allFoodsCache = repo.foodDao.allFoods() }
    LaunchedEffect(recentFoods, profile) {
        if (!autoSwitched && recentFoods != null) {
            autoSwitched = true
            if (recentFoods!!.none { it.fitsDiet(profile) }) tab = 3
        }
    }
    val tabFoods by remember(tab, category, supplementCat) {
        when {
            tab == TAB_SUPPLEMENTS -> supplementCat?.let { repo.foodDao.byCategory(it) } ?: flowOf(emptyList())
            tab == 1 -> repo.foodDao.favourites()
            tab == 2 && category != null -> repo.foodDao.byCategory(category!!)
            tab == 2 -> flowOf(emptyList())
            tab == 0 -> repo.foodDao.recent()
            else -> repo.foodDao.search("")
        }
    }.collectAsStateWithLifecycle<List<FoodItem>?>(null)
    val list = tabFoods.orEmpty() // null only until the first read is done
    val expandedQueries = remember(query) { com.fitdecoded.india.domain.MealTextParser.expandSearchQueries(query) }
    // Matching thousands of foods (with typo tolerance) is too slow for the main thread: it froze the app while
    // typing. It runs in the background, a moment after the last keystroke; the previous results stay meanwhile.
    var searchMatches by remember { mutableStateOf<List<FoodItem>>(emptyList()) }
    // The query each result list belongs to: "No foods found" waits until both searches have answered this query.
    var matchedQuery by remember { mutableStateOf("") }
    var libraryQuery by remember { mutableStateOf("") }
    LaunchedEffect(query, allFoodsCache, list) {
        if (query.isBlank()) { searchMatches = list; matchedQuery = query; return@LaunchedEffect }
        kotlinx.coroutines.delay(150)
        val q = query
        val base = allFoodsCache.ifEmpty { list }
        searchMatches = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            // Spelling groups + one-typo match (matchesSearch), then near spellings for anything still missing.
            val exact = base.filter { f -> ensureActive(); com.fitdecoded.india.domain.MealTextParser.matchesSearch(f.name, q, expandedQueries) }
            val exactSet = exact.toHashSet()
            val fuzzy = if (exact.size >= 5) emptyList() else base.filter { f ->
                ensureActive() // typing on stops this search instead of letting old ones pile up
                f !in exactSet && com.fitdecoded.india.domain.MealTextParser.fuzzyMatches(q, f.name)
            }
            exact.sortedWith(compareByDescending<FoodItem> { com.fitdecoded.india.domain.FoodSearchRank.score(it.name, q) }
                    .thenByDescending { f -> expandedQueries.any { v -> f.name.contains(v, ignoreCase = true) } }
                    .thenByDescending { it.isFavourite }
                    .thenByDescending { it.lastUsedAt ?: 0L }
                    .thenBy { it.name.length }) + fuzzy.sortedBy { it.name.length }
        }
        matchedQuery = q
    }
    val portionForState = remember { mutableStateOf<FoodItem?>(null) }
    var portionFor by portionForState
    val shown = if (query.isBlank()) list else searchMatches
    val visible = remember(shown, profile) { shown.filter { it.fitsDiet(profile) } }
    // Bundled offline library (INDB Indian recipes, Indian packaged products, USDA generic foods).
    val ctx = LocalContext.current
    val library = ctx.container.foodLibrary
    var libraryHits by remember { mutableStateOf<List<FoodItem>>(emptyList()) }
    LaunchedEffect(query) {
        // The previous hits stay until the new ones are in: emptying the list on every letter made it jump.
        if (query.trim().length < 2) libraryHits = emptyList()
        else {
            kotlinx.coroutines.delay(200) // wait for typing to pause
            libraryHits = library.search(query).map { it.toFoodItem() }
        }
        libraryQuery = query
    }
    val libraryVisible = remember(libraryHits, shown, profile) {
        val ownNames = shown.mapTo(HashSet()) { it.name.lowercase() }
        libraryHits.filter { it.fitsDiet(profile) && it.name.lowercase() !in ownNames }.distinctBy { it.barcode ?: it.name }
    }
    val searching = query.isNotBlank() && (matchedQuery != query || libraryQuery != query)
    // Online search (Open Food Facts, worldwide) only when the user taps it; sends just the search words.
    val barcodeService = remember { com.fitdecoded.india.ai.BarcodeService(ctx) }
    var onlineHits by remember(query) { mutableStateOf<List<FoodItem>?>(null) }
    var onlineBusy by remember(query) { mutableStateOf(false) }
    fun openPortion(f: FoodItem) {
        if (f.id != 0L) { portionForState.value = f; return }
        actions.run(guardKey = "adopt_food") { portionForState.value = repo.adoptFood(f) }
    }
    val basket = remember { mutableStateListOf<MealItem>() }
    fun quickLog(f: FoodItem) {
        val (type, custom) = parseMealKey(mealKey)
        // Anything already in the basket goes with it, since the screen closes once the meal is logged.
        val pending = basket.toList()
        val what = if (pending.isEmpty()) f.name else "${pending.size + 1} items"
        actions.run("Logged $what to ${mealLabel(mealKey)}", guardKey = "quick_log_${f.id}_${f.name}", onDone = { basket.clear(); onLogged() }) {
            val food = if (f.id != 0L) f else repo.adoptFood(f)
            repo.addToMeal(day, type, custom, pending + repo.itemFor(food, food.servingGrams, "1 × ${food.servingName}"))
        }
    }
    var showBasketSheet by remember { mutableStateOf(false) }
    val recipes by remember(repo) { repo.recipeDao.observeAll() }.collectAsStateWithLifecycle(emptyList())
    val matchingRecipes = remember(query, recipes) { if (query.isBlank()) emptyList() else recipes.filter { it.name.contains(query.trim(), true) } }
    val matchingLib = remember(query) {
        if (query.isBlank()) emptyList() else com.fitdecoded.india.data.seed.RecipeLibrary.all.withIndex().filter { it.value.name.contains(query.trim(), true) }.take(5)
    }
    var recipeServings by remember { mutableStateOf<com.fitdecoded.india.data.db.Recipe?>(null) }
    val savedMeals by remember(repo) { repo.savedMealDao.observeAll() }.collectAsStateWithLifecycle(emptyList())
    val matchingCombos = remember(query, savedMeals) { if (query.isBlank()) emptyList() else savedMeals.filter { it.name.contains(query.trim(), true) } }
    var saveComboDialog by remember { mutableStateOf(false) }
    // Picking a food logs it straight to the meal (one step). Anything already in the basket goes with it.
    fun logNow(item: MealItem) {
        val items = basket.toList() + item
        val (type, custom) = parseMealKey(mealKey)
        val what = if (items.size == 1) item.name else "${items.size} items"
        actions.run("Logged $what to ${mealLabel(mealKey)}", guardKey = "log_direct", onDone = { basket.clear(); onLogged() }) {
            repo.addToMeal(day, type, custom, items)
        }
    }

    Scaffold(topBar = { FDTopBar("Add to ${mealLabel(mealKey)}", back) {
        IconButton({ nav(R.foodPhoto(mealKey, day, camera = true)) }) { Icon(Icons.Default.PhotoCamera, "Snap meal or label") }
        IconButton({ nav(R.barcode(mealKey, day)) }) { Icon(Icons.Default.QrCodeScanner, "Scan barcode") }
        IconButton({ nav(R.foodEdit()) }) { Icon(Icons.Default.AddBox, "Create custom food") }
    } }, containerColor = FD.Clear, bottomBar = {
        if (basket.isNotEmpty()) Surface(color = FD.Panel, tonalElevation = 4.dp) {
            Row(Modifier.fillMaxWidth().padding(14.dp).navigationBarsPadding(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f).clickable { showBasketSheet = true }) {
                    Text("${basket.size} item(s) · ${basket.sumOf { it.kcal }.fmt0()} kcal ▾", style = MaterialTheme.typography.titleSmall, color = FD.Accent)
                    Text("Tap to review · P ${basket.sumOf { it.protein }.fmt0()}g · C ${basket.sumOf { it.carbs }.fmt0()}g · F ${basket.sumOf { it.fat }.fmt0()}g", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
                IconButton({ saveComboDialog = true }) { Icon(Icons.Default.BookmarkAdd, "Save combo", tint = FD.Accent) }
                PrimaryButton("Log ${basket.size} item(s)", {
                    val (type, custom) = parseMealKey(mealKey)
                    actions.run(guardKey = "add_basket_to_meal", onDone = back) { repo.addToMeal(day, type, custom, basket.toList()) }
                })
            }
        }
    }) { pad ->
        // Swipe sideways to move between Recent, Favourites, Categories... (only while not searching).
        val tabOrder = listOf(0, TAB_SUPPLEMENTS, 1, 2, 3, 4, 5)
        Column(Modifier.padding(pad).padding(start = 16.dp, end = 16.dp, top = 10.dp).then(if (query.isBlank()) Modifier.swipeTabs(tabOrder, tab) { tab = it; category = null } else Modifier)) {
            val foodPlaceholder = if (DietType.of(profile?.dietType) == DietType.VEGAN) "Search foods, recipes, combos (e.g. tofu, taak, batata)" else "Search foods, recipes, combos (e.g. paneer, suji, roti)"
            // Opened from a "Search food" box: put the cursor in the field so typing starts straight away.
            val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
            LaunchedEffect(Unit) { if (FoodSearchFocus.consume()) runCatching { searchFocus.requestFocus() } }
            FDSearchField(query, { query = it }, foodPlaceholder, Modifier.focusRequester(searchFocus))
            if (query.isBlank()) {
                Spacer(Modifier.height(6.dp))
                FDHeroBanner(
                    imageRes = AppR.drawable.hero_fuel_nutrition,
                    title = "Add to ${mealLabel(mealKey)}",
                    subtitle = "Search 1 lakh+ foods offline: Indian staples, everyday ingredients & global brands",
                    badge = "Search food",
                    height = 96.dp,
                )
                Spacer(Modifier.height(8.dp))
                ChoiceChips(tabOrder, tab, { listOf("Recent", "Favourites", "Categories", "All", "Recipes", "Combos", "Supplements")[it] }, { tab = it; category = null }, scrollable = true)
                if (tab == 2) { Spacer(Modifier.height(8.dp)); ChoiceChips(categories.map { it.id }, category, { id -> categories.first { it.id == id }.name }, { category = it }, scrollable = true) }
            }
            Spacer(Modifier.height(8.dp))
            if (tab == 5 && query.isBlank()) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (savedMeals.isEmpty()) item { EmptyState(Icons.Default.Bookmarks, "No saved meal combos", "Save any meal basket as a one-tap combo.", action = "Manage combos") { nav(R.SAVED_MEALS) } }
                    items(savedMeals, key = { it.id }) { m ->
                        FDCard(onClick = {
                            val (type, custom) = parseMealKey(mealKey)
                            actions.run("Logged ${m.name}", guardKey = "log_saved_${m.id}", onDone = back) { repo.logSavedMeal(m.id, day, type, custom) }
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
                    item {
                        SecondaryButton("Browse 100+ library recipes", { nav(R.RECIPE_LIBRARY) }, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Filled.MenuBook)
                    }
                    if (recipes.isEmpty()) item { EmptyState(Icons.AutoMirrored.Filled.MenuBook, "No recipes yet", "Create a recipe to log home-cooked meals per serving.", action = "Create recipe") { nav(R.recipeEdit()) } }
                    items(recipes, key = { it.id }) { r -> FDCard(onClick = { recipeServings = r }, padding = 12.dp) { Text(r.name, style = MaterialTheme.typography.titleSmall); Text("${r.servings.trimmed()} servings", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) } }
                }
            } else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (tab == TAB_SUPPLEMENTS && query.isBlank()) item {
                    FDCard(padding = 12.dp) {
                        Text("Creatine, whey, mass gainer & more", style = MaterialTheme.typography.titleSmall)
                        Text("Tap + to log one scoop now, or tap a row to change the amount. Calories and protein count toward your day. Values are typical labels: edit them to match your brand.",
                            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton("Add my own supplement", { nav(R.foodEdit(category = FoodSeedSupplements.CATEGORY)) }, Modifier.fillMaxWidth(), icon = Icons.Default.AddBox)
                    }
                }
                if (!searching && tabFoods != null && tab != TAB_SUPPLEMENTS && visible.isEmpty() && matchingRecipes.isEmpty() && matchingCombos.isEmpty() && matchingLib.isEmpty() && libraryVisible.isEmpty() && onlineHits.isNullOrEmpty()) item {
                    EmptyState(Icons.Default.SearchOff, if (query.isBlank() && tab == 0) "No recent foods" else "No foods found",
                        if (query.isBlank() && tab == 2 && category == null) "Pick a category above." else "Create a custom food, scan a barcode, or browse recipes.",
                        action = if (query.isNotBlank()) "Create '${query.trim()}'" else "Create custom food") { nav(R.foodEdit()) }
                    if (query.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SecondaryButton("Scan barcode", { nav(R.barcode(mealKey, day)) }, Modifier.weight(1f), icon = Icons.Default.QrCodeScanner)
                            SecondaryButton("Snap meal", { nav(R.foodPhoto(mealKey, day, camera = true)) }, Modifier.weight(1f), icon = Icons.Default.PhotoCamera)
                        }
                    }
                }
                // Nothing in the list: the internet search with AI is the next step, so it comes first.
                val nothingFound = !searching && visible.isEmpty() && libraryVisible.isEmpty()
                if (query.isNotBlank() && nothingFound) item(key = "ai_food_fallback") {
                    AiFoodFallbackCard(query, mealKey, day, profile, nav, onLogged = onLogged)
                }
                items(visible, key = { "food_${it.id}" }) { f ->
                    val allergenWarning = remember(f, profile) {
                        !com.fitdecoded.india.domain.MealPlanner.fitsPreferences(
                            f,
                            profile?.allergies.orEmpty(),
                            profile?.intolerances.orEmpty(),
                            profile?.foodsToAvoid.orEmpty(),
                        )
                    }
                    FoodRow(
                        f = f,
                        allergenWarning = allergenWarning,
                        onClick = { portionFor = f },
                        onFav = { actions.run { repo.foodDao.setFavourite(f.id, !f.isFavourite) } },
                        // Same as every other row: one tap logs one serving (with any basket items) and closes the
                        // search, so the user lands back where they started and can't log it twice by mistake.
                        onQuickAdd = { quickLog(f) },
                    )
                }
                if (matchingRecipes.isNotEmpty()) {
                    item { SectionTitle("Your recipes") }
                    items(matchingRecipes, key = { "rec_${it.id}" }) { r ->
                        FDCard(onClick = { recipeServings = r }, padding = 12.dp) {
                            Text(r.name, style = MaterialTheme.typography.titleSmall)
                            Text("${r.servings.trimmed()} servings · tap to log", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        }
                    }
                }
                if (matchingCombos.isNotEmpty()) {
                    item { SectionTitle("Saved combos") }
                    items(matchingCombos, key = { "combo_${it.id}" }) { m ->
                        FDCard(onClick = {
                            val (type, custom) = parseMealKey(mealKey)
                            actions.run("Logged ${m.name}", guardKey = "log_combo_${m.id}", onDone = back) { repo.logSavedMeal(m.id, day, type, custom) }
                        }, padding = 12.dp) {
                            Text(m.name, style = MaterialTheme.typography.titleSmall)
                            Text("Tap to log whole combo · ${mealLabel(m.mealType)}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        }
                    }
                }
                if (matchingLib.isNotEmpty()) {
                    item { SectionTitle("Recipe library") }
                    items(matchingLib, key = { "lib_${it.index}" }) { (idx, r) ->
                        FDCard(onClick = { nav(R.libraryRecipe(idx)) }, padding = 12.dp) {
                            Text(r.name, style = MaterialTheme.typography.titleSmall)
                            Text("${r.meal} · ${r.minutes} min · tap to view & log", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        }
                    }
                }
                if (libraryVisible.isNotEmpty()) {
                    item { SectionTitle("Food library (${libraryVisible.size}${if (libraryHits.size >= 60) "+" else ""})") }
                    items(libraryVisible, key = { "libfood_${it.barcode ?: it.name}" }) { f ->
                        FoodRow(f = f, onClick = { openPortion(f) }, onQuickAdd = { quickLog(f) })
                    }
                    item {
                        Text(com.fitdecoded.india.data.library.FoodLibrary.ATTRIBUTION, style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
                    }
                }
                if (query.trim().length >= 2) {
                    item {
                        Spacer(Modifier.height(4.dp))
                        if (onlineHits == null) {
                            SecondaryButton(if (onlineBusy) "Searching online…" else "Search online for '${query.trim()}'", {
                                if (!onlineBusy) {
                                    onlineBusy = true
                                    actions.run(onFinally = { onlineBusy = false }, guardKey = "off_search") {
                                        onlineHits = barcodeService.searchOpenFoodFacts(query)
                                    }
                                }
                            }, Modifier.fillMaxWidth(), icon = Icons.Default.TravelExplore)
                            Text("Searches Open Food Facts (millions of products worldwide). Sends only your search words.", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
                        } else if (onlineHits!!.isEmpty()) {
                            Text("Nothing found online either. Create it as a custom food, or snap the label.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        } else SectionTitle("Online · Open Food Facts (${onlineHits!!.size})")
                    }
                    items(onlineHits.orEmpty().filter { it.fitsDiet(profile) }.distinctBy { it.barcode ?: it.name }, key = { "off_${it.barcode ?: it.name}" }) { f ->
                        FoodRow(f = f, onClick = { openPortion(f) }, onQuickAdd = { quickLog(f) })
                    }
                }
                // Something was found but maybe not the right food: the AI search is still there, at the end.
                if (query.isNotBlank() && !nothingFound) item(key = "ai_food_fallback") {
                    AiFoodFallbackCard(query, mealKey, day, profile, nav, onLogged = onLogged)
                }
            }
        }
    }

    portionFor?.let { f ->
        val allergenWarning = !com.fitdecoded.india.domain.MealPlanner.fitsPreferences(
            f,
            profile?.allergies.orEmpty(),
            profile?.intolerances.orEmpty(),
            profile?.foodsToAvoid.orEmpty(),
        )
        PortionDialog(
            f = f,
            allergenWarning = allergenWarning,
            onDismiss = { portionFor = null },
            onEdit = { portionFor = null; nav(R.foodEdit(f.id)) },
            confirmLabel = if (basket.isEmpty()) "Log" else "Log ${basket.size + 1} items",
            onAddMore = { item -> basket += item; portionFor = null },
        ) { item -> portionFor = null; logNow(item) }
    }
    if (showBasketSheet) {
        FDBottomSheet({ showBasketSheet = false }, title = "Meal basket (${basket.size})") {
            basket.forEachIndexed { idx, item ->
                FDCard(padding = 10.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall)
                            Text("${item.servingLabel} · ${item.kcal.fmt0()} kcal", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        }
                        IconButton({ basket.removeAt(idx); if (basket.isEmpty()) showBasketSheet = false }) {
                            Icon(Icons.Default.DeleteOutline, "Remove from basket", tint = FD.Error)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            Spacer(Modifier.height(8.dp))
            PrimaryButton("Log ${basket.size} item(s) to ${mealLabel(mealKey)}", {
                val (type, custom) = parseMealKey(mealKey)
                actions.run(guardKey = "add_basket_sheet", onDone = { showBasketSheet = false; basket.clear(); onLogged() }) {
                    repo.addToMeal(day, type, custom, basket.toList())
                }
            }, Modifier.fillMaxWidth())
        }
    }
    if (saveComboDialog) {
        var comboName by remember { mutableStateOf("") }
        FDDialog("Save meal combo", { saveComboDialog = false }, "Save", confirmEnabled = comboName.isNotBlank(), onConfirm = {
            val (type, _) = parseMealKey(mealKey)
            actions.run("Combo saved", guardKey = "save_combo_basket", onDone = { saveComboDialog = false }) {
                repo.saveMealCombo(comboName.trim(), type, basket.toList())
            }
        }) {
            OutlinedTextField(comboName, { comboName = it }, Modifier.fillMaxWidth(), label = { Text("Combo name") }, placeholder = { Text("e.g. Post-workout shake") }, colors = fieldColors(), singleLine = true)
        }
    }
    recipeServings?.let { r ->
        var s by remember(r.id) { mutableStateOf("1") }
        FDDialog(r.name, { recipeServings = null }, "Log", confirmEnabled = (s.toDoubleOrNull() ?: 0.0) > 0, onConfirm = {
            val n = s.toDoubleOrNull() ?: 0.0
            val (type, custom) = parseMealKey(mealKey)
            actions.run("Recipe logged", guardKey = "log_recipe_${r.id}", onDone = { recipeServings = null; onLogged() }) {
                repo.logRecipe(r, n, day, type, custom)
            }
        }) {
            NumberField(s, { s = it }, "Servings eaten")
        }
    }
}

@Composable
fun FoodRow(
    f: FoodItem,
    allergenWarning: Boolean = false,
    onClick: () -> Unit,
    onFav: (() -> Unit)? = null,
    onQuickAdd: (() -> Unit)? = null,
) {
    val tier = com.fitdecoded.india.domain.MealTextParser.nutritionTier(f.source)
    FDCard(onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(f.name, style = MaterialTheme.typography.titleSmall)
                Text("${f.servingName}: ${(f.kcalPer100 * f.servingGrams / 100).fmt0()} kcal · P ${(f.proteinPer100 * f.servingGrams / 100).fmt1()} g", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    Badge(tier, if (tier == "Estimated") FD.Warning else FD.Accent)
                    DietMark(dietKind(f.isVegetarian, f.isVegan, f.containsEgg))
                    if (allergenWarning) Badge("Allergen / avoided", FD.Error)
                }
            }
            if (onFav != null) IconButton(onFav) { Icon(if (f.isFavourite) Icons.Default.Star else Icons.Default.StarBorder, if (f.isFavourite) "Remove ${f.name} from favourites" else "Add ${f.name} to favourites", tint = if (f.isFavourite) FD.Accent else FD.TextFaint) }
            if (onQuickAdd != null) IconButton(onQuickAdd) { Icon(Icons.Default.AddCircle, "Log ${f.name}, ${f.servingName}", tint = FD.Accent) }
        }
    }
}

/** Choose a portion by servings (household unit) or grams; shows live nutrition and optional edit link. */
@Composable
fun PortionDialog(
    f: FoodItem,
    allergenWarning: Boolean = false,
    onDismiss: () -> Unit,
    onEdit: (() -> Unit)? = null,
    confirmLabel: String = "Add",
    onAddMore: ((MealItem) -> Unit)? = null,
    onAdd: (MealItem) -> Unit,
) {
    val repo = LocalContext.current.container.repo
    var byGrams by remember { mutableStateOf(false) }
    var servings by remember { mutableStateOf("1") }
    var grams by remember { mutableStateOf(f.servingGrams.exact()) }
    // Loose foods (mamra, chana, sev, nuts): amounts in handfuls, katoris and cups, each with its real weight.
    val quick = remember(f.name) { com.fitdecoded.india.domain.LooseFoods.quickAmounts(f.name, f.servingName) }
    val picked = quick.firstOrNull { byGrams && it.second.exact() == grams }
    val g = if (byGrams) grams.toDoubleOrNull() ?: 0.0 else (servings.toDoubleOrNull() ?: 0.0) * f.servingGrams
    val item = repo.itemFor(f, g, if (picked != null) "1 ${picked.first.lowercase()} (${g.trimmed()} g)" else if (byGrams) "${g.trimmed()} g" else "${servings} × ${f.servingName}")
    FDDialog(f.name, onDismiss, confirmLabel, confirmEnabled = g > 0, onConfirm = { onAdd(item) }) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (allergenWarning) {
                FDBanner("Matches avoided ingredient", "This food matches your allergies, intolerances, or foods to avoid.", FDBannerTone.WARNING)
            }
            SegmentBar(listOf(false, true), byGrams, { if (it) "Grams" else "Servings" }, { byGrams = it })
            if (byGrams) {
                NumberField(grams, { grams = it }, "Amount", suffix = "g")
                if (quick.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("50", "100", "150", "200", "250").forEach { v -> FDChip("${v}g", grams == v) { grams = v } } }
            } else {
                NumberField(servings, { servings = it }, "Servings", suffix = "× ${f.servingName}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("0.5", "1", "1.5", "2", "3").forEach { v -> FDChip(v, servings == v) { servings = v } } }
            }
            if (quick.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                quick.forEach { q -> FDChip("${q.first} ${q.second.trimmed()} g", picked == q) { byGrams = true; grams = q.second.exact() } }
            }
            FDCard(padding = 12.dp) {
                Text("${item.kcal.fmt0()} kcal for ${g.trimmed()} g", style = MaterialTheme.typography.titleMedium, color = FD.Accent)
                Text("Protein ${item.protein.fmt1()} g · Carbs ${item.carbs.fmt1()} g · Fat ${item.fat.fmt1()} g · Fibre ${item.fibre.fmt1()} g", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
            NutritionDetails(f, g)
            Row(verticalAlignment = Alignment.CenterVertically) {
                DietMark(dietKind(f.isVegetarian, f.isVegan, f.containsEgg))
                Spacer(Modifier.width(8.dp))
                Text("${com.fitdecoded.india.domain.MealTextParser.nutritionTier(f.source)}: ${f.source}", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.weight(1f))
                if (onEdit != null) {
                    TextButton(onEdit) { Text("Edit", color = FD.Accent) }
                }
            }
            if (onAddMore != null) {
                TextButton({ onAddMore(item) }, enabled = g > 0, modifier = Modifier.fillMaxWidth()) {
                    Text("+ Add and pick more foods", color = if (g > 0) FD.Accent else FD.TextFaint)
                }
            }
        }
    }
}

/** Every nutrient recorded for [f], scaled to [grams]; hidden behind a toggle. Missing values are left out, never shown as 0. */
@Composable
fun NutritionDetails(f: FoodItem, grams: Double) {
    val k = grams / 100.0
    val rows = listOfNotNull(
        f.sugarG?.let { "Sugar" to "${(it * k).fmt1()} g" },
        f.satFatG?.let { "Saturated fat" to "${(it * k).fmt1()} g" },
        f.cholesterolMg?.let { "Cholesterol" to "${(it * k).fmt0()} mg" },
        f.sodiumMg?.let { "Sodium" to "${(it * k).fmt0()} mg" },
        f.potassiumMg?.let { "Potassium" to "${(it * k).fmt0()} mg" },
        f.calciumMg?.let { "Calcium" to "${(it * k).fmt0()} mg" },
        f.ironMg?.let { "Iron" to "${(it * k).fmt1()} mg" },
        f.magnesiumMg?.let { "Magnesium" to "${(it * k).fmt0()} mg" },
        f.phosphorusMg?.let { "Phosphorus" to "${(it * k).fmt0()} mg" },
        f.zincMg?.let { "Zinc" to "${(it * k).fmt1()} mg" },
        f.vitAMcg?.let { "Vitamin A" to "${(it * k).fmt0()} mcg" },
        f.vitCMg?.let { "Vitamin C" to "${(it * k).fmt1()} mg" },
        f.vitDIu?.let { "Vitamin D" to "${(it * k).fmt0()} IU" },
        f.vitB12Mcg?.let { "Vitamin B12" to "${(it * k).fmt1()} mcg" },
        f.folateMcg?.let { "Folate" to "${(it * k).fmt0()} mcg" },
    )
    if (rows.isEmpty() && f.brand.isNullOrBlank()) return
    var open by remember(f.id, f.name) { mutableStateOf(false) }
    // Label basics (sugar, sat fat, cholesterol, sodium) are free; vitamins & minerals are Pro.
    val guard = com.fitdecoded.india.ui.screens.pro.rememberProGuard()
    val basicLabels = setOf("Sugar", "Saturated fat", "Cholesterol", "Sodium")
    val lockedCount = if (guard.isPro) 0 else rows.count { it.first !in basicLabels }
    val shown = if (guard.isPro) rows else rows.filter { it.first in basicLabels }
    Column {
        TextButton({ open = !open }, contentPadding = PaddingValues(0.dp)) {
            Text(if (open) "Hide nutrition details ▴" else "Nutrition details (${rows.size}) ▾", color = FD.Accent)
        }
        if (open) {
            f.brand?.takeIf { it.isNotBlank() }?.let { Text("Brand: $it", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted) }
            if (lockedCount > 0) Row(
                Modifier.fillMaxWidth().clickable { guard.run(com.fitdecoded.india.billing.ProPlans.Feature.BODY) {} }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Vitamins & minerals ($lockedCount)", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.weight(1f))
                com.fitdecoded.india.ui.screens.pro.ProBadge()
            }
            shown.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
                    Text(label, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.weight(1f))
                    Text(value, style = MaterialTheme.typography.bodySmall)
                }
            }
            Text("Per ${grams.trimmed()} g. Values not recorded for this food are left out.", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
        }
    }
}

/** Set just before opening food search from a "Search food" box, so the search field gets the cursor. */
object FoodSearchFocus {
    @Volatile private var pending = false
    fun request() { pending = true }
    fun consume(): Boolean = pending.also { pending = false }
}
