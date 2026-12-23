package com.fitdecoded.india.ui.screens.fuel

import com.fitdecoded.india.ui.i18n.Text
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.DailyNutrition
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.data.db.Meal
import com.fitdecoded.india.data.db.MealItem
import com.fitdecoded.india.domain.AdaptiveCoach
import com.fitdecoded.india.domain.MealTextParser
import com.fitdecoded.india.domain.MealType
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.trimmed
import com.fitdecoded.india.util.fmt1
import com.fitdecoded.india.util.trimmed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FuelScreen(nav: (String) -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val repo = c.repo
    var day by rememberSaveable { mutableLongStateOf(Dates.today()) }
    // Past midnight, a diary left open on "today" moves to the new day (a day picked on purpose stays put).
    val today = rememberToday()
    var lastToday by rememberSaveable { mutableLongStateOf(today) }
    LaunchedEffect(today) { if (today != lastToday) { if (day == lastToday) day = today; lastToday = today } }
    val meals by remember(day) { repo.mealDao.observeDay(day) }.collectAsStateWithLifecycle(emptyList())
    val items by remember(day) { repo.mealDao.observeDayItems(day) }.collectAsStateWithLifecycle(emptyList())
    val totals by remember(day) { repo.mealDao.observeDayTotals(day) }.collectAsStateWithLifecycle(DailyNutrition(0.0, 0.0, 0.0, 0.0, 0.0))
    val targets by repo.targets.collectAsStateWithLifecycle(null)
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val todaySessions by remember(day) { repo.sessionDao.observeCompletedOn(day) }.collectAsStateWithLifecycle(emptyList())
    val dayHealth by remember(day) { repo.healthDao.observeRange(day, day) }.collectAsStateWithLifecycle(emptyList())

    var editItem by remember { mutableStateOf<MealItem?>(null) }
    var removingItem by remember { mutableStateOf<MealItem?>(null) }
    var deleteMeal by remember { mutableStateOf<Meal?>(null) }
    var customMealName by remember { mutableStateOf<String?>(null) }
    var quickAddKey by remember { mutableStateOf<String?>(null) }
    var saveComboMeal by remember { mutableStateOf<Pair<MealType, List<MealItem>>?>(null) }
    var copyFromMealKey by remember { mutableStateOf<String?>(null) }
    var copyFullDay by remember { mutableStateOf(false) }
    var copyDayMenu by remember { mutableStateOf(false) }
    var showQuickNl by remember { mutableStateOf(false) }

    // Natural-language / voice logging state
    var nlText by remember { mutableStateOf("") }
    var nlPreview by remember { mutableStateOf<MealTextParser.Result?>(null) }
    var nlMealSlot by remember { mutableStateOf(com.fitdecoded.india.ui.screens.home.defaultMeal()) }
    var allFoods by remember { mutableStateOf<List<FoodItem>>(emptyList()) }
    LaunchedEffect(Unit) { allFoods = repo.foodDao.allFoods() }
    // Reading the meal text checks every food in the database, so it waits for a pause in typing and runs in the
    // background. nlParsed is the text the preview belongs to; logging waits until it matches what's typed.
    var nlParsed by remember { mutableStateOf("") }
    LaunchedEffect(nlText, allFoods) {
        if (nlText.isBlank()) { nlPreview = null; nlParsed = nlText; return@LaunchedEffect }
        kotlinx.coroutines.delay(200)
        val text = nlText
        nlPreview = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { MealTextParser.parse(text, allFoods) }
        nlParsed = text
    }

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) nlText = spoken
        }
    }
    val actions = rememberActions()

    val effectiveCalTarget = targets?.let { t ->
        val activeKcal = dayHealth.firstOrNull { it.type == "active_kcal" }?.value
        AdaptiveCoach.effectiveDailyCalories(
            baseKcal = t.calories,
            trainedToday = todaySessions.isNotEmpty(),
            cyclingEnabled = settings?.calorieCyclingEnabled == true,
            cyclingBonusKcal = settings?.calorieCyclingBonusKcal ?: 250,
            activeKcal = activeKcal,
            activeCreditPct = settings?.activeCalorieCreditPct ?: 0,
        )
    }

    val ringTarget = effectiveCalTarget ?: targets?.calories
    val ringTargetNote = if (day == Dates.today()) targets?.let { t ->
        AdaptiveCoach.targetBreakdown(
            baseKcal = t.calories,
            trainedToday = todaySessions.isNotEmpty(),
            cyclingEnabled = settings?.calorieCyclingEnabled == true,
            cyclingBonusKcal = settings?.calorieCyclingBonusKcal ?: 250,
            activeKcal = dayHealth.firstOrNull { it.type == "active_kcal" }?.value,
            activeCreditPct = settings?.activeCalorieCreditPct ?: 0,
        )
    } else null
    // A day picked elsewhere (e.g. tapping a day in Today's week strip) opens here.
    val askedDay by FuelDiaryDay.requested
    LaunchedEffect(askedDay) { askedDay?.let { day = it.coerceAtMost(Dates.today()); FuelDiaryDay.requested.value = null } }
    // Swipe right for the day before, left for the next day (never past today), like flipping diary pages.
    val daySwipe = Modifier.swipeSideways(onPrevious = { day-- }, onNext = { if (day < Dates.today()) day++ })
    Column(Modifier.fillMaxSize().then(daySwipe).verticalScrollSafe().padding(bottom = 96.dp)) {
        var sharingFood by remember { mutableStateOf(false) }
        if (sharingFood) com.fitdecoded.india.ui.components.ShareSheet("Share my food day", onDismiss = { sharingFood = false }) {
                    if (totals.kcal <= 0) null else com.fitdecoded.india.backup.ShareCardExporter.StatCard(
                        badge = "WHAT I ATE", headline = Dates.relative(day) + " · ${totals.kcal.toInt()} kcal", subline = Dates.fmtDow(day),
                        rows = buildList {
                            add("Protein" to (targets?.let { "${totals.protein.toInt()} of ${it.proteinG} g" } ?: "${totals.protein.toInt()} g"))
                            add("Carbs · Fat · Fibre" to "${totals.carbs.toInt()} g · ${totals.fat.toInt()} g · ${totals.fibre.toInt()} g")
                            add("Meals" to "${meals.size} meals, ${items.size} foods")
                            items.sortedByDescending { it.kcal }.take(3).map { it.name.substringBefore(" (") }.distinct().takeIf { it.isNotEmpty() }
                                ?.let { add("On the plate" to it.joinToString(", ")) }
                        },
                        footer = "Indian food, tracked with FitDecoded India",
                        caption = "${Dates.relative(day)}: ${totals.kcal.toInt()} kcal and ${totals.protein.toInt()} g protein from Indian food",
                        filePrefix = "fitdecoded_food",
                    )
        }
        FDHeroHeader(
            imageRes = AppR.drawable.hero_fuel_nutrition,
            title = "Food",
            height = 270.dp,
            actions = {
                com.fitdecoded.india.ui.screens.log.JumpButton(nav, onPhoto = true)
                com.fitdecoded.india.ui.components.MoreMenu(listOf(
                    com.fitdecoded.india.ui.components.MenuEntry("Nutrition insights", Icons.Default.Insights) { nav(R.NUTRITION_INSIGHTS) },
                    com.fitdecoded.india.ui.components.MenuEntry("Recipes", Icons.AutoMirrored.Filled.MenuBook) { nav(R.RECIPES) },
                    com.fitdecoded.india.ui.components.MenuEntry("Share my food day", Icons.Default.Share) { sharingFood = true },
                ), onHero = true)
            },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ day-- }) { Icon(Icons.Default.ChevronLeft, "Previous day") }
                Text(Dates.relative(day), style = MaterialTheme.typography.titleMedium)
                IconButton({ if (day < Dates.today()) day++ }, enabled = day < Dates.today()) { Icon(Icons.Default.ChevronRight, "Next day") }
            }
            val rem = ringTarget?.let { (it - totals.kcal).toInt() }
            Text("%,d".format(if (rem == null) totals.kcal.toInt() else kotlin.math.abs(rem)), style = MaterialTheme.typography.displaySmall, fontSize = 42.sp)
            Text(when {
                rem == null -> "kcal logged"
                rem >= 0 -> "kcal left of %,d".format(ringTarget)
                else -> "kcal over your %,d target".format(ringTarget)
            }, style = MaterialTheme.typography.bodySmall, color = if (rem != null && rem < 0) FD.Warning else FD.TextMuted)
            ringTargetNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.TextFaint) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                MacroPill("P ${totals.protein.fmt0()}g", FD.Accent2)
                MacroPill("C ${totals.carbs.fmt0()}g", FD.Carbs)
                MacroPill("F ${totals.fat.fmt0()}g", FD.Fat)
            }
        }
    Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Log bar: describe/voice, barcode, snap photo
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // A real search box: tap opens food search; the mic inside opens "describe or speak your meal".
            Surface(
                onClick = { FoodSearchFocus.request(); nav(R.foodAdd(com.fitdecoded.india.ui.screens.home.defaultMeal().name, day)) },
                shape = RoundedCornerShape(16.dp), color = FD.Card, border = androidx.compose.foundation.BorderStroke(1.dp, FD.Border),
                modifier = Modifier.weight(1f).height(52.dp),
            ) {
                Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Search, null, tint = FD.TextFaint, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Search food", color = FD.TextFaint, style = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.weight(1f))
                    IconButton({ showQuickNl = !showQuickNl }) {
                        Icon(Icons.Default.Mic, if (showQuickNl) "Hide describe your meal" else "Describe or speak your meal", tint = FD.Accent)
                    }
                }
            }
            val proUser = com.fitdecoded.india.ui.screens.pro.rememberIsPro()
            Box {
                Surface(onClick = { nav(R.barcode(com.fitdecoded.india.ui.screens.home.defaultMeal().name, day)) }, shape = RoundedCornerShape(16.dp),
                    color = FD.Card, border = androidx.compose.foundation.BorderStroke(1.dp, FD.Border), modifier = Modifier.size(52.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.QrCodeScanner, "Scan barcode", tint = FD.Accent) }
                }
                if (!proUser) com.fitdecoded.india.ui.screens.pro.ProBadge(Modifier.align(Alignment.TopEnd))
            }
            Box {
                Surface(onClick = { nav(R.foodPhoto(com.fitdecoded.india.ui.screens.home.defaultMeal().name, day, camera = true)) }, shape = RoundedCornerShape(16.dp),
                    color = FD.AccentFill, modifier = Modifier.size(52.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.PhotoCamera, "Snap meal photo", tint = FD.OnAccentFill) }
                }
                if (!proUser) com.fitdecoded.india.ui.screens.pro.ProBadge(Modifier.align(Alignment.TopEnd))
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Daily actions first; everything else (recipes, insights, targets…) is one tap away in More.
            val proUser = com.fitdecoded.india.ui.screens.pro.rememberIsPro()
            FDChip("Copy a day", false) { copyDayMenu = true }
            FDChip(if (proUser) "Combos" else "Combos · PRO", false) { nav(R.SAVED_MEALS) }
            FDChip(if (proUser) "Meal plan" else "Meal plan · PRO", false) { nav(R.MEAL_PLAN) }
            FDChip("More", false) { nav(R.features("FOOD")) }
        }

        // The hero already shows calories left and P/C/F, so this card only adds progress against each target.
        FDCard(padding = 16.dp) {
            if (ringTarget != null && targets != null && ringTarget != targets!!.calories) {
                Text("Adjusted target: $ringTarget kcal (base ${targets!!.calories} kcal · cycling/activity)", style = MaterialTheme.typography.bodySmall, color = FD.Accent, modifier = Modifier.padding(bottom = 10.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Meter("Protein", totals.protein, targets?.proteinG?.toDouble(), "g", FD.Accent2, Modifier.weight(1f))
                Meter("Carbs", totals.carbs, targets?.carbsG?.toDouble(), "g", FD.Carbs, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Meter("Fat", totals.fat, targets?.fatG?.toDouble(), "g", FD.Fat, Modifier.weight(1f))
                Meter("Fibre", totals.fibre, targets?.fibreG?.toDouble(), "g", FD.Fibre, Modifier.weight(1f))
            }
            if (items.any { it.isEstimate }) { Spacer(Modifier.height(8.dp)); Text("Includes estimated values (AI photo analysis or approximate recipes).", style = MaterialTheme.typography.bodySmall, color = FD.Warning) }
        }

        // Quick Describe / Voice Meal Logger (expanded on demand to keep meal cards visible without scrolling)
        if (showQuickNl || nlText.isNotBlank()) FDCard(padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, null, tint = FD.Accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Quick describe or speak your meal", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                IconButton({
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Say what you ate, e.g. 2 roti and 1 katori dal")
                    }
                    runCatching { voiceLauncher.launch(intent) }.onFailure { actions.toast("Voice input not available on this phone") }
                }) { Icon(Icons.Default.Mic, "Speak meal", tint = FD.Accent) }
            }
            OutlinedTextField(
                nlText,
                { nlText = it },
                Modifier.fillMaxWidth(),
                placeholder = { Text("e.g. 2 roti, 1 katori dal tadka, 100g curd") },
                colors = fieldColors(),
                maxLines = 2,
            )
            nlPreview?.let { res ->
                Spacer(Modifier.height(8.dp))
                if (res.matched.isEmpty()) {
                    Text("No database match yet. Try simpler words like '2 roti, 100g paneer'.", style = MaterialTheme.typography.bodySmall, color = FD.Warning)
                } else {
                    ChoiceChips(MealType.entries.filter { it != MealType.CUSTOM }, nlMealSlot, { it.label }, { nlMealSlot = it })
                    Spacer(Modifier.height(6.dp))
                    res.matched.forEach { m ->
                        val item = repo.itemFor(m.food, m.grams, m.servingLabel)
                        Text("• ${m.food.name} (${m.servingLabel}) · ${item.kcal.fmt0()} kcal · P ${item.protein.fmt0()}g",
                            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                    if (res.unmatched.isNotEmpty()) {
                        Text("Not matched: ${res.unmatched.joinToString()}", style = MaterialTheme.typography.labelSmall, color = FD.Warning, modifier = Modifier.padding(top = 4.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    PrimaryButton("Log ${res.matched.size} item(s) to ${nlMealSlot.label}", {
                        val mealItems = res.matched.map { repo.itemFor(it.food, it.grams, it.servingLabel) }
                        actions.run("Logged to ${nlMealSlot.label}", onDone = { nlText = ""; nlPreview = null; showQuickNl = false }) {
                            repo.addToMeal(day, nlMealSlot.name, "", mealItems)
                        }
                    }, Modifier.fillMaxWidth(), enabled = nlParsed == nlText)
                }
            }
        }

        var viewMealPhoto by remember { mutableStateOf<String?>(null) }
        val customMeals = remember(meals) { meals.filter { it.mealType == MealType.CUSTOM.name } }
        val itemsByMeal = rememberGroups(items) { it.mealId }
        (MealType.entries.filter { it != MealType.CUSTOM }.map { it to "" } + customMeals.map { MealType.CUSTOM to it.customName }).forEach { (type, custom) ->
            val meal = meals.firstOrNull { it.mealType == type.name && it.customName == custom }
            val mealItems = meal?.let { itemsByMeal[it.id] }.orEmpty()
        val firstWithFood = meals.firstOrNull { !itemsByMeal[it.id].isNullOrEmpty() }?.id
        MealCard(type, custom, meal, mealItems, nav, day, onEdit = { editItem = it }, onDeleteMeal = { deleteMeal = it },
                showSwipeHint = meal != null && meal.id == firstWithFood,
                onViewPhoto = { viewMealPhoto = it },
                onQuickAdd = { quickAddKey = it },
                onSaveCombo = { saveComboMeal = type to mealItems },
                onCopyDate = { copyFromMealKey = it },
                onCopyYesterday = { actions.run { val n = repo.copyMeal(day - 1, day, type.name, custom); actions.toast(if (n > 0) "Copied $n item${if (n > 1) "s" else ""} from the day before" else "Nothing logged for this meal the day before") } })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Add custom meal", { customMealName = "" }, Modifier.weight(1f), icon = Icons.Default.Add)
            SecondaryButton("Log supplements", { nav(R.foodAdd("CUSTOM:" + SUPPLEMENTS_MEAL, day)) }, Modifier.weight(1f), icon = Icons.Default.Medication)
        }
        viewMealPhoto?.let { path ->
            FDDialog("Meal photo", { viewMealPhoto = null }, "Close", onConfirm = { viewMealPhoto = null }, dismissLabel = null) {
                coil.compose.AsyncImage(
                    model = java.io.File(path),
                    contentDescription = "Logged meal photo",
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                )
            }
        }
    }
    }

    editItem?.let { item ->
        val isQuickAdd = item.servingLabel == "Quick add"
        var qName by remember(item.id) { mutableStateOf(item.name) }
        var grams by remember(item.id) { mutableStateOf(item.grams.trimmed()) }
        var qKcal by remember(item.id) { mutableStateOf(item.kcal.trimmed()) }
        var qPro by remember(item.id) { mutableStateOf(item.protein.trimmed()) }
        var qCarb by remember(item.id) { mutableStateOf(item.carbs.trimmed()) }
        var qFat by remember(item.id) { mutableStateOf(item.fat.trimmed()) }
        // The food's own unit (1 roti, 1 katori, 1 scoop…) so the amount can be changed as a count, not only grams.
        val food by produceState<com.fitdecoded.india.data.db.FoodItem?>(null, item.foodId) { value = item.foodId?.let { repo.foodDao.get(it) } }
        val unit = remember(item, food) { servingUnitFor(item, food) }
        val g = grams.toDoubleOrNull() ?: 0.0
        val f = if (item.grams > 0) g / item.grams else 0.0
        val count = if (unit.grams > 0) g / unit.grams else 0.0
        val kVal = qKcal.toDoubleOrNull() ?: 0.0
        val canSave = if (isQuickAdd) kVal > 0 else g > 0
        AlertDialog({ editItem = null }, containerColor = FD.Panel, title = { Text(item.name) }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isQuickAdd) {
                    TextInput(qName, { qName = it }, "Food name")
                    NumberField(qKcal, { qKcal = it }, "Calories", suffix = "kcal")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NumberField(qPro, { qPro = it }, "Protein", Modifier.weight(1f), suffix = "g")
                        NumberField(qCarb, { qCarb = it }, "Carbs", Modifier.weight(1f), suffix = "g")
                        NumberField(qFat, { qFat = it }, "Fat", Modifier.weight(1f), suffix = "g")
                    }
                } else {
                    // How many: − 2 + in whole units of the food (1 roti → 2 → 3); ½ is a chip.
                    Text("Servings · ${unit.label} each", style = MaterialTheme.typography.labelLarge, color = FD.TextMuted)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton({ grams = (stepServings(count, -1) * unit.grams).trimmed() },
                            enabled = count > 0.5) { Icon(Icons.Default.Remove, "One less") }
                        Text(if (count > 0) count.trimmed() else "–", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f).semantics { contentDescription = "${count.trimmed()} ${unit.label}" })
                        FilledTonalIconButton({ grams = (stepServings(count, +1) * unit.grams).trimmed() }) {
                            Icon(Icons.Default.Add, "One more")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.5, 1.0, 2.0, 3.0, 4.0).forEach { n -> FDChip(if (n == 0.5) "½" else n.trimmed(), kotlin.math.abs(count - n) < 0.01) { grams = (n * unit.grams).trimmed() } }
                    }
                    NumberField(grams, { grams = it }, "Or exact amount", suffix = "g")
                    Text("${(item.kcal * f).fmt0()} kcal · P ${(item.protein * f).fmt1()} g · C ${(item.carbs * f).fmt1()} g · F ${(item.fat * f).fmt1()} g", color = FD.TextMuted)
                }
            }
        }, confirmButton = {
            TextButton({
                actions.run(onDone = { editItem = null }) {
                    if (isQuickAdd) {
                        repo.updateMealItem(item.copy(
                            name = qName.trim().ifBlank { "Quick add" },
                            kcal = kVal,
                            protein = qPro.toDoubleOrNull() ?: 0.0,
                            carbs = qCarb.toDoubleOrNull() ?: 0.0,
                            fat = qFat.toDoubleOrNull() ?: 0.0,
                        ))
                    } else {
                        repo.updateMealItem(item.copy(
                            grams = g, servingLabel = servingLabelFor(g, unit), kcal = item.kcal * f, protein = item.protein * f, carbs = item.carbs * f,
                            fat = item.fat * f, fibre = item.fibre * f,
                            sodiumMg = item.sodiumMg?.times(f), sugarG = item.sugarG?.times(f), satFatG = item.satFatG?.times(f),
                            calciumMg = item.calciumMg?.times(f), ironMg = item.ironMg?.times(f),
                            vitB12Mcg = item.vitB12Mcg?.times(f), vitDIu = item.vitDIu?.times(f),
                        ))
                    }
                }
            }, enabled = canSave) { Text("Save", color = FD.Accent) }
        }, dismissButton = {
            TextButton({ removingItem = item }) { Text("Remove", color = FD.Error) }
        })
    }
    quickAddKey?.let { key ->
        var name by remember { mutableStateOf("") }
        var kcal by remember { mutableStateOf("") }
        var p by remember { mutableStateOf("") }
        var cb by remember { mutableStateOf("") }
        var f by remember { mutableStateOf("") }
        val pv = p.toDoubleOrNull() ?: 0.0; val cv = cb.toDoubleOrNull() ?: 0.0; val fv = f.toDoubleOrNull() ?: 0.0
        val fromMacros = pv * 4 + cv * 4 + fv * 9
        AlertDialog({ quickAddKey = null }, containerColor = FD.Panel, title = { Text("Quick add · ${mealLabel(key)}") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("For restaurant meals or packaged food: type the numbers from the menu or label.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                TextInput(name, { name = it }, "What was it? (optional)")
                NumberField(kcal, { kcal = it }, "Calories", suffix = "kcal")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NumberField(p, { p = it }, "Protein", Modifier.weight(1f), suffix = "g")
                    NumberField(cb, { cb = it }, "Carbs", Modifier.weight(1f), suffix = "g")
                    NumberField(f, { f = it }, "Fat", Modifier.weight(1f), suffix = "g")
                }
                if (kcal.isBlank() && fromMacros > 0) Text("≈ ${fromMacros.fmt0()} kcal from macros", style = MaterialTheme.typography.bodySmall, color = FD.Accent)
            }
        }, confirmButton = {
            TextButton({ actions.run("Added", onDone = { quickAddKey = null }) { val (t, c) = parseMealKey(key); repo.quickAdd(day, t, c, name, kcal.toDoubleOrNull(), pv, cv, fv) } },
                enabled = (kcal.toDoubleOrNull() ?: 0.0) > 0 || fromMacros > 0) { Text("Add", color = FD.Accent) }
        }, dismissButton = { TextButton({ quickAddKey = null }) { Text("Cancel") } })
    }
    saveComboMeal?.let { (type, list) ->
        var comboName by remember { mutableStateOf("${type.label} combo") }
        AlertDialog({ saveComboMeal = null }, containerColor = FD.Panel, title = { Text("Save meal combo") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Save these ${list.size} item(s) to log together any time in one tap.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                TextInput(comboName, { comboName = it }, "Combo name")
            }
        }, confirmButton = {
            TextButton({ actions.run("Combo saved", onDone = { saveComboMeal = null }) { repo.saveMealCombo(comboName, type.name, list) } },
                enabled = comboName.isNotBlank()) { Text("Save", color = FD.Accent) }
        }, dismissButton = { TextButton({ saveComboMeal = null }) { Text("Cancel") } })
    }
    copyFromMealKey?.let { key ->
        FDDatePickerDialog(
            initialDay = day - 1,
            allowFuture = false,
            onSelect = { fromDay ->
                val (t, custom) = parseMealKey(key)
                actions.run(onDone = { copyFromMealKey = null }) {
                    val n = repo.copyMeal(fromDay, day, t, custom)
                    actions.toast(if (n > 0) "Copied $n item(s) from ${Dates.fmtShort(fromDay)}" else "Nothing logged for that meal on ${Dates.fmtShort(fromDay)}")
                }
            },
            onDismiss = { copyFromMealKey = null },
        )
    }
    if (copyDayMenu) {
        FDDialog("Copy a day", { copyDayMenu = false }, "Pick a date", onConfirm = { copyDayMenu = false; copyFullDay = true }) {
            Text("Copy every meal from another day into the day you are viewing.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            Spacer(Modifier.height(10.dp))
            PrimaryButton("Copy the day before", {
                copyDayMenu = false
                actions.run {
                    val n = repo.copyDay(day - 1, day)
                    actions.toast(if (n > 0) "Copied $n item(s) from the day before" else "Nothing logged the day before")
                }
            }, Modifier.fillMaxWidth(), icon = Icons.Default.ContentCopy)
        }
    }
    if (copyFullDay) {
        FDDatePickerDialog(
            initialDay = day - 1,
            allowFuture = false,
            onSelect = { fromDay ->
                actions.run(onDone = { copyFullDay = false }) {
                    val n = repo.copyDay(fromDay, day)
                    actions.toast(if (n > 0) "Copied $n item(s) from ${Dates.fmtShort(fromDay)}" else "Nothing logged on ${Dates.fmtShort(fromDay)}")
                }
            },
            onDismiss = { copyFullDay = false },
        )
    }
    removingItem?.let { item -> DeleteConfirm(item.name, { actions.run("Removed", onDone = { editItem = null }) { repo.deleteMealItem(item) } }) { removingItem = null } }
    deleteMeal?.let { m -> ConfirmDialog("Delete meal?", "All items in this meal will be deleted.", "Delete", { actions.run("Meal deleted") { repo.deleteMeal(m) } }, { deleteMeal = null }, destructive = true) }
    customMealName?.let { n ->
        var name by remember { mutableStateOf(n) }
        AlertDialog({ customMealName = null }, containerColor = FD.Panel, title = { Text("Custom meal") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput(name, { name = it }, "Meal name, e.g. Pre-workout")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Pre-workout", "Post-workout", SUPPLEMENTS_MEAL).forEach { v -> FDChip(v, name == v) { name = v } }
                }
            }
        },
            confirmButton = { TextButton({ customMealName = null; nav(R.foodAdd("CUSTOM:" + name.trim(), day)) }, enabled = name.isNotBlank()) { Text("Add food", color = FD.Accent) } },
            dismissButton = { TextButton({ customMealName = null }) { Text("Cancel") } })
    }
}

@Composable
private fun MealCard(type: MealType, custom: String, meal: Meal?, items: List<MealItem>, nav: (String) -> Unit, day: Long, onEdit: (MealItem) -> Unit, onDeleteMeal: (Meal) -> Unit,
                     onViewPhoto: (String) -> Unit, onQuickAdd: (String) -> Unit, onSaveCombo: () -> Unit, onCopyDate: (String) -> Unit, onCopyYesterday: () -> Unit,
                     showSwipeHint: Boolean = false) {
    val mealKey = if (type == MealType.CUSTOM) "CUSTOM:$custom" else type.name
    var expanded by remember(mealKey, day, items.isNotEmpty()) { mutableStateOf(items.isNotEmpty()) }
    FDCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            meal?.photoPath?.let { path ->
                Surface(
                    onClick = { onViewPhoto(path) },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                    modifier = Modifier.size(44.dp),
                ) {
                    coil.compose.AsyncImage(
                        model = java.io.File(path),
                        contentDescription = "Meal photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    )
                }
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f).clickable(onClickLabel = if (expanded) "Hide options" else "Show options") { expanded = !expanded }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (type == MealType.CUSTOM) custom else type.label, style = MaterialTheme.typography.titleMedium)
                    if (meal?.isAiEstimated == true) { Spacer(Modifier.width(6.dp)); Badge("AI estimate", FD.Warning) }
                }
                if (items.isNotEmpty()) Text("${items.sumOf { it.kcal }.fmt0()} kcal · P ${items.sumOf { it.protein }.fmt0()} g · C ${items.sumOf { it.carbs }.fmt0()} g · F ${items.sumOf { it.fat }.fmt0()} g",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                else Text("Nothing logged yet · tap + to add", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
            }
            IconButton({ nav(R.foodAdd(mealKey, day)) }) { Icon(Icons.Default.AddCircle, "Add food to ${type.label}", tint = FD.Accent) }
            // Everything else for this meal sits in one ⋯ menu instead of a row of buttons on every card.
            val mealName = if (type == MealType.CUSTOM) custom else type.label
            com.fitdecoded.india.ui.components.MoreMenu(buildList {
                add(com.fitdecoded.india.ui.components.MenuEntry("Snap a photo", Icons.Default.PhotoCamera) { nav(R.foodPhoto(mealKey, day, camera = true)) })
                add(com.fitdecoded.india.ui.components.MenuEntry("Scan a barcode", Icons.Default.QrCodeScanner) { nav(R.barcode(mealKey, day)) })
                add(com.fitdecoded.india.ui.components.MenuEntry("Quick add calories", Icons.Default.Bolt) { onQuickAdd(mealKey) })
                if (items.isEmpty()) {
                    add(com.fitdecoded.india.ui.components.MenuEntry("Copy from yesterday", Icons.Default.ContentCopy, onCopyYesterday))
                    add(com.fitdecoded.india.ui.components.MenuEntry("Copy from a date", Icons.Default.CalendarMonth) { onCopyDate(mealKey) })
                } else {
                    add(com.fitdecoded.india.ui.components.MenuEntry("Save as combo", Icons.Default.BookmarkAdd, onSaveCombo))
                    if (meal != null) add(com.fitdecoded.india.ui.components.MenuEntry("Delete $mealName", Icons.Default.DeleteOutline) { onDeleteMeal(meal) })
                }
            }, reportOption = false)
        }
        if (expanded) {
            val itemActions = rememberActions()
            val repo = androidx.compose.ui.platform.LocalContext.current.container.repo
            if (items.isNotEmpty() && showSwipeHint) Text("Tip: swipe a food left to delete it", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, modifier = Modifier.padding(top = 4.dp))
            items.forEach { i -> key(i.id) {
                HorizontalDivider(color = FD.Border, modifier = Modifier.padding(vertical = 6.dp))
                // Swipe left, confirm, and it's deleted; Undo puts the same food back in this meal.
                SwipeToDelete({
                    itemActions.run { repo.deleteMealItem(i) }
                    val (t, c) = parseMealKey(mealKey)
                    itemActions.undoable("Deleted ${i.name}") { repo.addToMeal(day, t, c, listOf(i)) }
                }, what = i.name) {
                Row(Modifier.fillMaxWidth().background(FD.Card).heightIn(min = 44.dp).clickable { onEdit(i) }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(i.name, style = MaterialTheme.typography.bodyMedium)
                        Text(i.servingLabel.removePrefix("1 × ") + (if (i.isEstimate) " · estimate" else ""), style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    }
                    Text("${i.kcal.fmt0()} kcal", style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
                    IconButton({ onEdit(i) }) { Icon(Icons.Default.Edit, "Edit ${i.name}", tint = FD.TextFaint, modifier = Modifier.size(18.dp)) }
                }
                }
            } }
        }
    }
}

/** Lets other screens open the Fuel diary on a given day (the Fuel tab keeps its own day otherwise). */
object FuelDiaryDay {
    val requested = mutableStateOf<Long?>(null)
}

/** Custom meal name used by "Log supplements"; its Add screen opens on the Supplements tab. */
const val SUPPLEMENTS_MEAL = "Supplements"

/** "CUSTOM:Pre-workout" -> (CUSTOM, "Pre-workout"); "LUNCH" -> (LUNCH, ""). */
fun parseMealKey(key: String): Pair<String, String> =
    if (key.startsWith("CUSTOM:")) MealType.CUSTOM.name to key.removePrefix("CUSTOM:") else MealType.of(key).name to ""

fun mealLabel(key: String) = parseMealKey(key).let { (t, c) -> if (t == MealType.CUSTOM.name) c else MealType.of(t).label }

/** Tinted macro chip shown over the Fuel hero ("P 82g"). */
@Composable
private fun MacroPill(text: String, color: androidx.compose.ui.graphics.Color) {
    Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp), color = color.copy(alpha = 0.18f)) {
        Text(text, color = color, style = MaterialTheme.typography.labelMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

/** One unit of a logged food: "1 roti (40 g)" and its grams. */
internal data class ServingUnit(val label: String, val grams: Double)

/**
 * The unit to count a logged food in: from its label ("2 × 1 roti (40 g)" -> "1 roti (40 g)", 40 g each), else the
 * food's own serving, else the logged amount as one portion.
 */
internal fun servingUnitFor(item: MealItem, food: com.fitdecoded.india.data.db.FoodItem?): ServingUnit {
    Regex("""^([\d.]+) × (.+)$""").find(item.servingLabel)?.let { m ->
        val n = m.groupValues[1].toDoubleOrNull()
        if (n != null && n > 0 && item.grams > 0) return ServingUnit(m.groupValues[2], item.grams / n)
    }
    if (food != null && food.servingGrams > 0 && food.servingName != "100 g") return ServingUnit(food.servingName, food.servingGrams)
    return ServingUnit(if (item.grams > 0) "portion (${item.grams.trimmed()} g)" else "portion", item.grams)
}

/** "2 × 1 roti (40 g)" when the amount is whole or half units, else the grams ("130 g"). */
internal fun servingLabelFor(grams: Double, unit: ServingUnit): String {
    if (unit.grams <= 0) return "${grams.trimmed()} g"
    val n = grams / unit.grams
    val half = kotlin.math.round(n * 2) / 2.0
    return if (half > 0 && kotlin.math.abs(n - half) < 0.01) "${half.trimmed()} × ${unit.label}" else "${grams.trimmed()} g"
}

/** − and + on a serving count: whole steps (1.5 + 1 → 2, 2 − 1 → 1), never below ½. */
internal fun stepServings(count: Double, dir: Int): Double =
    if (dir > 0) (kotlin.math.floor(count + 1e-9) + 1).coerceAtLeast(1.0)
    else (kotlin.math.ceil(count - 1e-9) - 1).coerceAtLeast(0.5)
