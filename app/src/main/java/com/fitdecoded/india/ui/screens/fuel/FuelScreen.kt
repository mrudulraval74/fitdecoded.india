package com.fitdecoded.india.ui.screens.fuel

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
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
import com.fitdecoded.india.data.db.DailyNutrition
import com.fitdecoded.india.data.db.Meal
import com.fitdecoded.india.data.db.MealItem
import com.fitdecoded.india.domain.MealType
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.fmt1

@Composable
fun FuelScreen(nav: (String) -> Unit) {
    val repo = LocalContext.current.container.repo
    var day by rememberSaveable { mutableLongStateOf(Dates.today()) }
    val meals by remember(day) { repo.mealDao.observeDay(day) }.collectAsStateWithLifecycle(emptyList())
    val items by remember(day) { repo.mealDao.observeDayItems(day) }.collectAsStateWithLifecycle(emptyList())
    val totals by remember(day) { repo.mealDao.observeDayTotals(day) }.collectAsStateWithLifecycle(DailyNutrition(0.0, 0.0, 0.0, 0.0, 0.0))
    val targets by repo.targets.collectAsStateWithLifecycle(null)
    var editItem by remember { mutableStateOf<MealItem?>(null) }
    var deleteMeal by remember { mutableStateOf<Meal?>(null) }
    var customMealName by remember { mutableStateOf<String?>(null) }
    var quickAddKey by remember { mutableStateOf<String?>(null) }
    val actions = rememberActions()

    Column(Modifier.fillMaxSize().verticalScrollSafe().padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("FUEL", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            IconButton({ nav(R.NUTRITION_INSIGHTS) }) { Icon(Icons.Default.Insights, "Nutrition insights", tint = FD.Accent) }
            IconButton({ nav(R.RECIPES) }) { Icon(Icons.AutoMirrored.Filled.MenuBook, "Recipes", tint = FD.Accent) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ day-- }) { Icon(Icons.Default.ChevronLeft, "Previous day") }
            Text(Dates.relative(day), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            IconButton({ if (day < Dates.today()) day++ }, enabled = day < Dates.today()) { Icon(Icons.Default.ChevronRight, "Next day") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Meal plan", { nav(R.MEAL_PLAN) }, Modifier.weight(1f), icon = Icons.Default.RestaurantMenu)
            SecondaryButton("Recipes", { nav(R.RECIPE_LIBRARY) }, Modifier.weight(1f), icon = Icons.AutoMirrored.Filled.MenuBook)
            SecondaryButton("Fasting", { nav(R.FASTING) }, Modifier.weight(1f), icon = Icons.Default.Timer)
        }
        FDCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressRing(targets?.let { (totals.kcal / it.calories).toFloat() } ?: 0f, size = 100.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(totals.kcal.fmt0(), style = MaterialTheme.typography.titleLarge)
                        Text(targets?.let { "/ ${it.calories} kcal" } ?: "kcal", style = MaterialTheme.typography.labelSmall, color = FD.TextMuted)
                    }
                }
                Spacer(Modifier.width(16.dp))
                MacroDonut(totals.protein, totals.carbs, totals.fat, size = 84.dp)
            }
            Spacer(Modifier.height(12.dp))
            Meter("Protein", totals.protein, targets?.proteinG?.toDouble(), "g", FD.Protein)
            Spacer(Modifier.height(6.dp)); Meter("Carbs", totals.carbs, targets?.carbsG?.toDouble(), "g", FD.Carbs)
            Spacer(Modifier.height(6.dp)); Meter("Fat", totals.fat, targets?.fatG?.toDouble(), "g", FD.Fat)
            Spacer(Modifier.height(6.dp)); Meter("Fibre", totals.fibre, targets?.fibreG?.toDouble(), "g", FD.Fibre)
            if (items.any { it.isEstimate }) { Spacer(Modifier.height(8.dp)); Text("Includes estimated values (AI photo analysis or approximate recipes).", style = MaterialTheme.typography.bodySmall, color = FD.Warning) }
        }

        val customMeals = meals.filter { it.mealType == MealType.CUSTOM.name }
        (MealType.entries.filter { it != MealType.CUSTOM }.map { it to "" } + customMeals.map { MealType.CUSTOM to it.customName }).forEach { (type, custom) ->
            val meal = meals.firstOrNull { it.mealType == type.name && it.customName == custom }
            val mealItems = items.filter { it.mealId == meal?.id }
            MealCard(type, custom, meal, mealItems, nav, day, onEdit = { editItem = it }, onDeleteMeal = { deleteMeal = it },
                onQuickAdd = { quickAddKey = it },
                onCopyYesterday = { actions.run { val n = repo.copyMeal(day - 1, day, type.name, custom); actions.toast(if (n > 0) "Copied $n item${if (n > 1) "s" else ""} from the day before" else "Nothing logged for this meal the day before") } })
        }
        SecondaryButton("Add custom meal", { customMealName = "" }, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
    }

    editItem?.let { item ->
        var grams by remember(item.id) { mutableStateOf(item.grams.fmt0()) }
        val g = grams.toDoubleOrNull() ?: 0.0
        val f = if (item.grams > 0) g / item.grams else 0.0
        AlertDialog({ editItem = null }, containerColor = FD.Panel, title = { Text(item.name) }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(grams, { grams = it }, "Amount", suffix = "g")
                Text("${(item.kcal * f).fmt0()} kcal · P ${(item.protein * f).fmt1()} g · C ${(item.carbs * f).fmt1()} g · F ${(item.fat * f).fmt1()} g", color = FD.TextMuted)
            }
        }, confirmButton = {
            TextButton({ actions.run(onDone = { editItem = null }) { repo.updateMealItem(item.copy(grams = g, servingLabel = "${g.fmt0()} g", kcal = item.kcal * f, protein = item.protein * f, carbs = item.carbs * f, fat = item.fat * f, fibre = item.fibre * f)) } }, enabled = g > 0) { Text("Save", color = FD.Accent) }
        }, dismissButton = {
            TextButton({ actions.run("Removed", onDone = { editItem = null }) { repo.deleteMealItem(item) } }) { Text("Remove", color = FD.Error) }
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
    deleteMeal?.let { m -> ConfirmDialog("Delete meal?", "All items in this meal will be deleted.", "Delete", { actions.run("Meal deleted") { repo.deleteMeal(m) } }, { deleteMeal = null }, destructive = true) }
    customMealName?.let { n ->
        var name by remember { mutableStateOf(n) }
        AlertDialog({ customMealName = null }, containerColor = FD.Panel, title = { Text("Custom meal") }, text = { TextInput(name, { name = it }, "Meal name, e.g. Pre-workout") },
            confirmButton = { TextButton({ customMealName = null; nav(R.foodAdd("CUSTOM:" + name.trim(), day)) }, enabled = name.isNotBlank()) { Text("Add food", color = FD.Accent) } },
            dismissButton = { TextButton({ customMealName = null }) { Text("Cancel") } })
    }
}

@Composable
private fun MealCard(type: MealType, custom: String, meal: Meal?, items: List<MealItem>, nav: (String) -> Unit, day: Long, onEdit: (MealItem) -> Unit, onDeleteMeal: (Meal) -> Unit,
                     onQuickAdd: (String) -> Unit, onCopyYesterday: () -> Unit) {
    val mealKey = if (type == MealType.CUSTOM) "CUSTOM:$custom" else type.name
    FDCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (type == MealType.CUSTOM) custom else type.label, style = MaterialTheme.typography.titleMedium)
                    if (meal?.isAiEstimated == true) { Spacer(Modifier.width(6.dp)); Badge("AI estimate", FD.Warning) }
                }
                if (items.isNotEmpty()) Text("${items.sumOf { it.kcal }.fmt0()} kcal · P ${items.sumOf { it.protein }.fmt0()} g · C ${items.sumOf { it.carbs }.fmt0()} g · F ${items.sumOf { it.fat }.fmt0()} g",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
            IconButton({ nav(R.foodPhoto(mealKey, day)) }) { Icon(Icons.Default.PhotoCamera, "Photo of ${type.label}", tint = FD.TextMuted) }
            IconButton({ nav(R.barcode(mealKey, day)) }) { Icon(Icons.Default.QrCodeScanner, "Scan barcode", tint = FD.TextMuted) }
            IconButton({ nav(R.foodAdd(mealKey, day)) }) { Icon(Icons.Default.AddCircle, "Add food to ${type.label}", tint = FD.Accent) }
        }
        items.forEach { i ->
            HorizontalDivider(color = FD.Border, modifier = Modifier.padding(vertical = 6.dp))
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(i.name, style = MaterialTheme.typography.bodyMedium)
                    Text(i.servingLabel + (if (i.isEstimate) " · estimate" else ""), style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                }
                Text("${i.kcal.fmt0()} kcal", style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
                IconButton({ onEdit(i) }) { Icon(Icons.Default.Edit, "Edit ${i.name}", tint = FD.TextFaint, modifier = Modifier.size(18.dp)) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton({ onQuickAdd(mealKey) }) { Icon(Icons.Default.Bolt, null, tint = FD.Accent, modifier = Modifier.size(16.dp)); Text(" Quick add", color = FD.Accent, style = MaterialTheme.typography.labelMedium) }
            if (items.isEmpty()) TextButton(onCopyYesterday) { Icon(Icons.Default.ContentCopy, null, tint = FD.TextMuted, modifier = Modifier.size(16.dp)); Text(" Copy previous day", color = FD.TextMuted, style = MaterialTheme.typography.labelMedium) }
            Spacer(Modifier.weight(1f))
            if (meal != null && items.isNotEmpty()) TextButton({ onDeleteMeal(meal) }) { Text("Delete", color = FD.TextFaint, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

/** "CUSTOM:Pre-workout" -> (CUSTOM, "Pre-workout"); "LUNCH" -> (LUNCH, ""). */
fun parseMealKey(key: String): Pair<String, String> =
    if (key.startsWith("CUSTOM:")) MealType.CUSTOM.name to key.removePrefix("CUSTOM:") else MealType.of(key).name to ""

fun mealLabel(key: String) = parseMealKey(key).let { (t, c) -> if (t == MealType.CUSTOM.name) c else MealType.of(t).label }
