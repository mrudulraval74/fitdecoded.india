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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.GroceryItem
import com.fitdecoded.india.data.db.SavedMeal
import com.fitdecoded.india.domain.MealType
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.fmt1
import com.fitdecoded.india.util.trimmed

@Composable
fun SavedMealsScreen(back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val meals by repo.savedMealDao.observeAll().collectAsStateWithLifecycle(emptyList())
    val allItems by repo.savedMealDao.observeAllItems().collectAsStateWithLifecycle(emptyList())
    var logTarget by remember { mutableStateOf<SavedMeal?>(null) }
    var renaming by remember { mutableStateOf<SavedMeal?>(null) }
    var deleting by remember { mutableStateOf<SavedMeal?>(null) }
    var creating by remember { mutableStateOf(false) }

    ScreenScaffold("Saved meal combos", back, fab = {
        FDFab("New combo", Icons.Default.Add, { creating = true })
    }) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_fuel_nutrition,
            title = "1-tap meal combos",
            subtitle = "Save recurring meal stacks for instant daily logging",
            badge = "${meals.size} Combos",
            height = 100.dp,
        )
        Disclaimer("Save any logged meal or build a multi-food combo (e.g. breakfast stack, shake) to log in one tap.")
        if (meals.isEmpty()) {
            EmptyState(Icons.Default.Bookmark, "No saved combos yet", "Tap New combo below or use Save combo on any meal in FUEL.")
        }
        meals.forEach { m ->
            val items = allItems.filter { it.savedMealId == m.id }
            val kcal = items.sumOf { it.kcal }
            val p = items.sumOf { it.protein }
            FDCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.name, style = MaterialTheme.typography.titleMedium)
                        Text("${mealLabel(m.mealType)} · ${kcal.fmt0()} kcal · P ${p.fmt0()} g · ${items.size} items", style = MaterialTheme.typography.bodySmall, color = FD.Accent)
                    }
                    IconButton({ renaming = m }) { Icon(Icons.Default.Edit, "Rename combo", tint = FD.TextMuted) }
                    IconButton({ deleting = m }) { Icon(Icons.Default.DeleteOutline, "Delete combo", tint = FD.TextFaint) }
                }
                items.forEach { i ->
                    Text("• ${i.name} (${i.servingLabel})", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
                Spacer(Modifier.height(8.dp))
                PrimaryButton("Log today", { logTarget = m }, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
            }
        }
    }

    if (creating) {
        var cName by remember { mutableStateOf("") }
        var cSlot by remember { mutableStateOf(MealType.BREAKFAST) }
        var q by remember { mutableStateOf("") }
        val foods by remember(q) { repo.foodDao.search(q.trim()) }.collectAsStateWithLifecycle(emptyList())
        val basket = remember { mutableStateListOf<com.fitdecoded.india.data.db.MealItem>() }
        FDBottomSheet({ creating = false }, title = "New meal combo") {
            TextInput(cName, { cName = it }, "Combo name, e.g. Morning Oats")
            Spacer(Modifier.height(6.dp))
            ChoiceChips(MealType.entries.filter { it != MealType.CUSTOM }, cSlot, { it.label }, { cSlot = it }, scrollable = true)
            Spacer(Modifier.height(8.dp))
            if (basket.isNotEmpty()) {
                Text("${basket.size} selected · ${basket.sumOf { it.kcal }.fmt0()} kcal", style = MaterialTheme.typography.labelMedium, color = FD.Accent)
                basket.forEachIndexed { idx, it ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("• ${it.name} (${it.servingLabel})", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        IconButton({ basket.removeAt(idx) }, Modifier.size(28.dp)) { Icon(Icons.Default.Close, "Remove", Modifier.size(16.dp)) }
                    }
                }
            }
            FDSearchField(q, { q = it }, "Search foods to add")
            Spacer(Modifier.height(6.dp))
            Column(Modifier.heightIn(max = 180.dp).verticalScrollSafe()) {
                foods.take(25).forEach { f ->
                    TextButton({ basket += repo.itemFor(f, f.servingGrams, "1 × ${f.servingName}") }, Modifier.fillMaxWidth()) {
                        Text("+ ${f.name} (${f.servingName})", color = FD.Text, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            PrimaryButton("Save combo", {
                actions.run("Combo saved", guardKey = "create_combo", onDone = { creating = false }) {
                    repo.saveMealCombo(cName.trim(), cSlot.name, basket.toList())
                }
            }, Modifier.fillMaxWidth(), enabled = cName.isNotBlank() && basket.isNotEmpty())
        }
    }

    renaming?.let { sm ->
        var newName by remember(sm.id) { mutableStateOf(sm.name) }
        FDDialog("Rename combo", { renaming = null }, "Save", confirmEnabled = newName.isNotBlank(), onConfirm = {
            actions.run("Renamed", guardKey = "rename_combo_${sm.id}", onDone = { renaming = null }) {
                repo.savedMealDao.updateMeal(sm.copy(name = newName.trim()))
            }
        }) {
            TextInput(newName, { newName = it }, "Combo name")
        }
    }

    logTarget?.let { sm ->
        var slot by remember(sm.id) { mutableStateOf(MealType.of(sm.mealType)) }
        AlertDialog({ logTarget = null }, containerColor = FD.Panel, title = { Text("Log ${sm.name}") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Which meal today?", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                ChoiceChips(MealType.entries.filter { it != MealType.CUSTOM }, slot, { it.label }, { slot = it })
            }
        }, confirmButton = {
            TextButton({
                actions.run("Logged to ${slot.label}", onDone = { logTarget = null }) {
                    repo.logSavedMeal(sm.id, Dates.today(), slot.name)
                }
            }) { Text("Log", color = FD.Accent) }
        }, dismissButton = { TextButton({ logTarget = null }) { Text("Cancel") } })
    }

    deleting?.let { sm ->
        ConfirmDialog("Delete combo?", "\"${sm.name}\" will be removed. Already logged meals stay intact.", "Delete",
            { actions.run("Deleted") { repo.savedMealDao.deleteMeal(sm) } }, { deleting = null }, destructive = true)
    }
}

@Composable
fun GroceryScreen(back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val items by repo.groceryDao.observeAll().collectAsStateWithLifecycle(emptyList())
    val profile by repo.profileDao.observe().collectAsStateWithLifecycle(null)
    var adding by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }

    ScreenScaffold("Grocery list", back, actions = {
        if (items.any { it.checked }) IconButton({ actions.run("Cleared checked") { repo.groceryDao.clearChecked() } }) {
            Icon(Icons.Default.CleaningServices, "Clear checked", tint = FD.Accent)
        }
        if (items.isNotEmpty()) IconButton({ confirmClearAll = true }) {
            Icon(Icons.Default.DeleteSweep, "Clear all", tint = FD.TextMuted)
        }
    }, fab = {
        FDFab("Add item", Icons.Default.Add, { adding = true }, Modifier.semantics(mergeDescendants = true) { contentDescription = "Add item" })
    }) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_fuel_nutrition,
            title = "Smart grocery checklist",
            subtitle = "Auto-built from weekly meal plans & Indian fitness recipes",
            badge = "${items.count { !it.checked }} Left",
            height = 100.dp,
        )
        if (items.isEmpty()) {
            EmptyState(Icons.Default.ShoppingCart, "Your grocery list is empty", "Generate items from Meal Plan or Recipe Library, or tap Add item below.")
        }
        val remaining = items.count { !it.checked }
        if (items.isNotEmpty()) {
            Text("$remaining item${if (remaining == 1) "" else "s"} left to buy", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        }
        items.forEach { g ->
            FDCard(onClick = { actions.run { repo.groceryDao.update(g.copy(checked = !g.checked)) } }, padding = 10.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(g.checked, { v -> actions.run { repo.groceryDao.update(g.copy(checked = v)) } },
                        colors = CheckboxDefaults.colors(checkedColor = FD.Accent))
                    Column(Modifier.weight(1f)) {
                        Text(g.name, style = MaterialTheme.typography.bodyMedium,
                            color = if (g.checked) FD.TextFaint else FD.Text,
                            textDecoration = if (g.checked) TextDecoration.LineThrough else TextDecoration.None)
                        Text("${g.grams.trimmed()} g · ${g.category}", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    }
                    IconButton({ actions.run { repo.groceryDao.delete(g) } }) { Icon(Icons.Default.Close, "Remove", tint = FD.TextFaint) }
                }
            }
        }
    }

    if (adding) {
        var name by remember { mutableStateOf("") }
        var grams by remember { mutableStateOf("250") }
        AlertDialog({ adding = false }, containerColor = FD.Panel, title = { Text("Add grocery item") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val sampleItem = if (profile?.dietType == "vegan") "Tofu" else "Paneer"
                TextInput(name, { name = it }, "Item name, e.g. $sampleItem")
                NumberField(grams, { grams = it }, "Amount", suffix = "g")
            }
        }, confirmButton = {
            val g = grams.toDoubleOrNull() ?: 0.0
            TextButton({
                if (name.isNotBlank() && g > 0) actions.run("Added", onDone = { adding = false }) {
                    repo.addGroceryItems(listOf(name.trim() to g), category = "Manual", source = "manual")
                }
            }, enabled = name.isNotBlank() && g > 0) { Text("Add", color = FD.Accent) }
        }, dismissButton = { TextButton({ adding = false }) { Text("Cancel") } })
    }
    if (confirmClearAll) ConfirmDialog("Clear grocery list?", "All items will be removed from your grocery list.", "Clear all",
        { actions.run("Cleared all") { repo.groceryDao.clearAll() } }, { confirmClearAll = false }, destructive = true)
}
