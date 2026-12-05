package com.fitdecoded.india.ui.screens.fuel

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.ai.BarcodeService
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.trimmed

/** Create or edit a custom food. Values can be entered per 100 g or per serving. */
@Composable
fun FoodEditScreen(id: Long, barcode: String, back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val categories by repo.foodDao.observeCategories().collectAsStateWithLifecycle(emptyList())
    var existing by remember { mutableStateOf<FoodItem?>(null) }
    var name by remember { mutableStateOf("") }
    var perServing by remember { mutableStateOf(false) }
    var servingName by remember { mutableStateOf("1 serving") }
    var servingGrams by remember { mutableStateOf("100") }
    var kcal by remember { mutableStateOf("") }; var p by remember { mutableStateOf("") }; var c by remember { mutableStateOf("") }
    var f by remember { mutableStateOf("") }; var fi by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf<Long?>(null) }
    var veg by remember { mutableStateOf(true) }; var vegan by remember { mutableStateOf(false) }; var egg by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf(barcode) }
    var deleting by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        if (id != 0L) repo.foodDao.get(id)?.let { e ->
            existing = e; name = e.name; servingName = e.servingName; servingGrams = e.servingGrams.trimmed(); kcal = e.kcalPer100.trimmed()
            p = e.proteinPer100.trimmed(); c = e.carbsPer100.trimmed(); f = e.fatPer100.trimmed(); fi = e.fibrePer100.trimmed()
            cat = e.categoryId; veg = e.isVegetarian; vegan = e.isVegan; egg = e.containsEgg; code = e.barcode.orEmpty()
        }
    }
    ScreenScaffold(if (id == 0L) "Custom food" else "Edit food", back, actions = {
        if (existing?.isCustom == true) IconButton({ deleting = true }) { Icon(Icons.Default.DeleteOutline, "Delete food") }
    }) {
        if (existing != null && existing?.isCustom == false) Disclaimer("This is a built-in food (${existing!!.source}). Your edits will apply to future logs only; past meals keep their original values.")
        TextInput(name, { name = it }, "Food name")
        ChoiceChips(listOf(false, true), perServing, { if (it) "Values per serving" else "Values per 100 g" }, { perServing = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextInput(servingName, { servingName = it }, "Serving name", Modifier.weight(1.4f))
            NumberField(servingGrams, { servingGrams = it }, "Serving size", Modifier.weight(1f), "g")
        }
        val unitLabel = if (perServing) "per serving" else "per 100 g"
        NumberField(kcal, { kcal = it }, "Calories $unitLabel", Modifier.fillMaxWidth(), "kcal")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(p, { p = it }, "Protein", Modifier.weight(1f), "g"); NumberField(c, { c = it }, "Carbs", Modifier.weight(1f), "g") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(f, { f = it }, "Fat", Modifier.weight(1f), "g"); NumberField(fi, { fi = it }, "Fibre", Modifier.weight(1f), "g") }
        Text("Category", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        ChoiceChips(listOf<Long?>(null) + categories.map { it.id }, cat, { id -> categories.firstOrNull { it.id == id }?.name ?: "None" }, { cat = it })
        Text("Diet", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FDChip("Vegetarian", veg) { veg = !veg; if (!veg) vegan = false }
            FDChip("Vegan", vegan) { vegan = !vegan; if (vegan) { veg = true; egg = false } }
            FDChip("Contains egg", egg) { egg = !egg; if (egg) vegan = false }
        }
        NumberField(code, { code = it }, "Barcode (optional)", Modifier.fillMaxWidth(), decimal = false)
        PrimaryButton("Save food", {
            val sg = servingGrams.toDoubleOrNull() ?: 0.0
            val k = if (perServing && sg > 0) 100.0 / sg else 1.0
            fun n(s: String) = (s.toDoubleOrNull() ?: 0.0) * k
            actions.run("Food saved", onDone = back) {
                repo.saveFood((existing ?: FoodItem(name = "", categoryId = null, kcalPer100 = 0.0, proteinPer100 = 0.0, carbsPer100 = 0.0, fatPer100 = 0.0, fibrePer100 = 0.0, source = "User", isCustom = true)).copy(
                    name = name.trim(), categoryId = cat, kcalPer100 = n(kcal), proteinPer100 = n(p), carbsPer100 = n(c), fatPer100 = n(f), fibrePer100 = n(fi),
                    servingName = servingName.ifBlank { "${sg.trimmed()} g" }, servingGrams = sg, isVegetarian = veg && !egg, isVegan = vegan, containsEgg = egg,
                    barcode = code.ifBlank { null }, source = if (existing?.isCustom == false) "${existing!!.source}, edited" else existing?.source ?: "User"))
            }
        }, Modifier.fillMaxWidth(), enabled = name.isNotBlank() && kcal.isNotBlank())
    }
    if (deleting) ConfirmDialog("Delete food?", "\"$name\" will be removed from your food list. Meals you've already logged keep their values.", "Delete",
        { actions.run("Deleted", onDone = back) { existing?.let { repo.foodDao.deleteFood(it) } } }, { deleting = false }, destructive = true)
}

@Composable
fun BarcodeScreen(mealKey: String, day: Long, nav: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val actions = rememberActions()
    val service = remember { BarcodeService(ctx) }
    var status by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<FoodItem?>(null) }
    var code by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val prefs by c.settings.settings.collectAsStateWithLifecycle(null)
    var askLookup by remember { mutableStateOf(false) }
    val basketAdd: (com.fitdecoded.india.data.db.MealItem) -> Unit = { item ->
        val (type, custom) = parseMealKey(mealKey)
        actions.run("Added to ${mealLabel(mealKey)}", onDone = back) { repo.addToMeal(day, type, custom, listOf(item)) }
    }

    fun lookup(barcode: String, consented: Boolean = prefs?.barcodeLookupConsent == true) {
        busy = true
        actions.run(onDone = { busy = false }) {
            try {
                val local = repo.foodDao.byBarcode(barcode)
                if (local != null) { found = local; status = "Found in your foods"; return@run }
                if (!consented) { askLookup = true; status = "Not in your foods yet"; return@run }
                val remote = service.lookupOpenFoodFacts(barcode)
                if (remote == null) status = "Product not found online. Enter the label values manually."
                else { val idNew = repo.saveFood(remote); found = remote.copy(id = idNew); status = "Found on Open Food Facts: check against the label" }
            } finally { busy = false }
        }
    }
    val picker = rememberImagePicker { uri ->
        busy = true; found = null; status = null
        actions.run(onDone = { busy = false }) {
            try {
                val v = service.scan(uri)
                code = v
                if (v == null) status = "No barcode detected. Hold the camera closer with good light." else lookup(v)
            } finally { busy = false }
        }
    }

    ScreenScaffold("Scan barcode", back) {
        Text("Photograph the barcode on a packaged food. Reading happens on your device.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        ImageSourceButtons(picker)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = FD.Accent)
        code?.let { KeyValue("Barcode", it) }
        status?.let { Text(it, color = FD.TextMuted) }
        found?.let { f -> FoodRow(f, onClick = {}) ; PortionInline(f, basketAdd) }
        if (code != null && found == null && !busy) SecondaryButton("Enter label values manually", { nav(R.foodEdit(barcode = code!!)) }, Modifier.fillMaxWidth(), icon = Icons.Default.Edit)
        Disclaimer("Packaged-food data from Open Food Facts is community-contributed. Always compare with the nutrition label and correct if needed.")
    }
    if (askLookup) {
        AlertDialog({ askLookup = false }, containerColor = FD.Panel, title = { Text("Look up online?") },
            text = { Text("FitDecoded can look up this barcode on Open Food Facts. Only the barcode number is sent; no personal data. Allow lookups from now on?", color = FD.TextMuted) },
            confirmButton = { TextButton({ askLookup = false; actions.run { settings.setBarcodeConsent(true) }; code?.let { lookup(it, consented = true) } }) { Text("Allow", color = FD.Accent) } },
            dismissButton = { TextButton({ askLookup = false }) { Text("Enter manually") } })
    }
}

@Composable
private fun PortionInline(f: FoodItem, onAdd: (com.fitdecoded.india.data.db.MealItem) -> Unit) {
    var show by remember { mutableStateOf(true) }
    if (show) PortionDialog(f, onDismiss = { show = false }) { onAdd(it); show = false }
    else SecondaryButton("Choose portion", { show = true }, Modifier.fillMaxWidth())
}
