package com.fitdecoded.india.ui.screens.fuel

import com.fitdecoded.india.ui.i18n.Text
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.ai.AiService
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.MealItem
import com.fitdecoded.india.data.prefs.AiProvider
import com.fitdecoded.india.domain.DietType
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.fmt1
import com.fitdecoded.india.util.trimmed

/** Editable row; editing grams rescales nutrition proportionally relative to the latest edited macros & portion. */
class EditableFood(name: String, grams: Double, val kcal0: Double, val p0: Double, val c0: Double, val f0: Double, val fi0: Double, val grams0: Double, val confidence: Double?,
    val foodId: Long? = null, portion: String = "") {
    var portion by mutableStateOf(portion)
    var name by mutableStateOf(name)
    var grams by mutableStateOf(grams.trimmed())
    var kcal by mutableStateOf(kcal0.fmt0()); var protein by mutableStateOf(p0.fmt1()); var carbs by mutableStateOf(c0.fmt1())
    var fat by mutableStateOf(f0.fmt1()); var fibre by mutableStateOf(fi0.fmt1())
    /** Shown as a compact summary row until the user taps it to edit. */
    var expanded by mutableStateOf(false)

    private var refGrams = grams0.takeIf { it > 0 } ?: 100.0
    private var refKcal = kcal0; private var refP = p0; private var refC = c0; private var refF = f0; private var refFi = fi0

    private fun syncBaseFromCurrent() {
        val g = grams.toDoubleOrNull()?.takeIf { it > 0 } ?: return
        refGrams = g
        refKcal = kcal.toDoubleOrNull() ?: refKcal
        refP = protein.toDoubleOrNull() ?: refP
        refC = carbs.toDoubleOrNull() ?: refC
        refF = fat.toDoubleOrNull() ?: refF
        refFi = fibre.toDoubleOrNull() ?: refFi
    }

    fun updateKcal(v: String) { kcal = v; syncBaseFromCurrent() }
    fun updateProtein(v: String) { protein = v; syncBaseFromCurrent() }
    fun updateCarbs(v: String) { carbs = v; syncBaseFromCurrent() }
    fun updateFat(v: String) { fat = v; syncBaseFromCurrent() }
    fun updateFibre(v: String) { fibre = v; syncBaseFromCurrent() }

    fun rescale(newGrams: String) {
        grams = newGrams
        val g = newGrams.toDoubleOrNull() ?: return
        if (g <= 0 || refGrams <= 0) return
        val k = g / refGrams
        kcal = (refKcal * k).fmt0(); protein = (refP * k).fmt1(); carbs = (refC * k).fmt1(); fat = (refF * k).fmt1(); fibre = (refFi * k).fmt1()
    }
    fun toItem() = MealItem(mealId = 0, foodId = foodId, name = name.trim(), grams = grams.toDoubleOrNull() ?: 0.0,
        servingLabel = if (portion.isNotBlank()) "$portion (${grams} g, estimated)" else "${grams} g (estimated)",
        kcal = kcal.toDoubleOrNull() ?: 0.0, protein = protein.toDoubleOrNull() ?: 0.0, carbs = carbs.toDoubleOrNull() ?: 0.0,
        fat = fat.toDoubleOrNull() ?: 0.0, fibre = fibre.toDoubleOrNull() ?: 0.0, isEstimate = true)
}

@Composable
fun FoodPhotoScreen(mealKey: String, day: Long, nav: (String) -> Unit, back: () -> Unit, openCamera: Boolean = false, onLogged: () -> Unit = back) {
    val c = LocalContext.current.container
    val actions = rememberActions()
    var selectedMealKey by remember(mealKey) { mutableStateOf(mealKey) }
    var photo by rememberSaveable { mutableStateOf<Uri?>(null) }
    var analysing by remember { mutableStateOf(false) }
    var availability by remember { mutableStateOf<AiService.Availability?>(null) }
    var askConsent by remember { mutableStateOf(false) }
    var pickingFromDb by remember { mutableStateOf(false) }
    var dbQuery by remember { mutableStateOf("") }
    val dbFoods by remember(dbQuery) { c.repo.foodDao.search(dbQuery.trim()) }.collectAsStateWithLifecycle(emptyList<com.fitdecoded.india.data.db.FoodItem>())
    val rows = remember { mutableStateListOf<EditableFood>() }
    var analysed by remember { mutableStateOf(false) }
    // The camera opens by itself only once per visit, so backing out of it leaves you on this screen.
    var autoLaunched by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { availability = c.ai.availability() }

    fun analyse(uri: Uri) {
        analysing = true; rows.clear(); analysed = false
        actions.run(guardKey = "analyse_food_photo", onFinally = { analysing = false }) {
            val diet = DietType.of(repo.profileDao.get()?.dietType).label
            val found = ai.analyseFood(uri, diet)
            rows += found.map { EditableFood(it.name, it.grams, it.kcal, it.protein, it.carbs, it.fat, it.fibre, it.grams, it.confidence, it.foodId, it.portion) }
            analysed = true
            if (found.isEmpty()) actions.toast("No food detected. Add items manually or pick from database below.")
        }
    }
    val picker = rememberImagePicker { uri -> photo = uri; if (availability is AiService.Availability.Ready) analyse(uri) }

    // One-tap flow (Snap button, widget, app shortcut): straight to the camera. Cloud AI consent is asked
    // once, right here, instead of stopping on a "consent needed" card first.
    LaunchedEffect(openCamera, availability) {
        val a = availability ?: return@LaunchedEffect
        if (!openCamera || autoLaunched || photo != null) return@LaunchedEffect
        autoLaunched = true
        if (a is AiService.Availability.NeedsConsent) askConsent = true else picker.takePhoto()
    }

    fun logMeal() {
        val items = rows.map { it.toItem() }
        if (items.any { it.name.isBlank() || it.grams <= 0 }) { actions.toast("Every item needs a name and an amount"); return }
        val (type, custom) = parseMealKey(selectedMealKey)
        actions.run("Meal logged", guardKey = "confirm_photo_meal", onDone = onLogged) {
            val path = images.importToPrivate(photo!!, "meals")
            repo.addToMeal(day, type, custom, items, path, aiEstimated = analysed)
            images.clearCaptures()
        }
    }

    ScreenScaffold("Snap a meal", back) {
        if (photo == null) {
            FDHeroBanner(
                imageRes = AppR.drawable.hero_fuel_nutrition,
                title = "Snap your plate",
                subtitle = "We list each dish with calories. Check it, then log it.",
                badge = "Meal camera", classic = true,
                height = 150.dp,
            )
        }
        when (val a = availability) {
            is AiService.Availability.Offline, is AiService.Availability.NeedsKey -> FDCard {
                Text("AI photo recognition is off", style = MaterialTheme.typography.titleMedium)
                Text("To estimate nutrition from photos, allow AI features in Settings › Privacy & data › AI features. You can still attach the photo and enter foods manually.",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Spacer(Modifier.height(8.dp)); SecondaryButton("Open AI settings", { nav(R.AI_SETTINGS) }, Modifier.fillMaxWidth())
            }
            is AiService.Availability.NeedsConsent -> FDCard {
                Text("Allow photo analysis", style = MaterialTheme.typography.titleMedium)
                Text("Food photos are sent to Google Gemini for analysis. You only need to allow this once.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Spacer(Modifier.height(8.dp)); PrimaryButton("Review & allow", { askConsent = true }, Modifier.fillMaxWidth())
            }
            else -> {}
        }
        if (photo == null) ImageSourceButtons(picker)
        photo?.let {
            Box {
                AsyncImage(it, "Meal photo", Modifier.fillMaxWidth().height(if (rows.isEmpty()) 240.dp else 160.dp).clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.Crop)
                if (!analysing) Surface(onClick = { photo = null; rows.clear(); analysed = false; picker.takePhoto() }, shape = RoundedCornerShape(14.dp),
                    color = com.fitdecoded.india.ui.theme.FDBrand.Charcoal.copy(alpha = 0.6f), modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Replay, null, tint = com.fitdecoded.india.ui.theme.FDBrand.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retake", color = com.fitdecoded.india.ui.theme.FDBrand.White, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (availability is AiService.Availability.Ready && !analysing && !analysed) PrimaryButton("Analyse photo", { analyse(it) }, Modifier.fillMaxWidth(), icon = Icons.Default.AutoAwesome)
        }
        if (analysing) { InlineLoader(); Text("Finding the dishes on your plate…", color = FD.TextMuted, style = MaterialTheme.typography.bodySmall) }

        if (photo != null && !analysing) {
            if (rows.isNotEmpty()) {
                // Total and the Log button come first: most of the time the estimate is fine and this is the only tap left.
                val items = rows.map { it.toItem() }
                FDCard(padding = 16.dp) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(items.sumOf { it.kcal }.fmt0(), style = MaterialTheme.typography.displaySmall)
                        Text(" kcal", style = MaterialTheme.typography.titleMedium, color = FD.TextMuted, modifier = Modifier.padding(bottom = 6.dp))
                        Spacer(Modifier.weight(1f))
                        if (analysed) Badge("AI estimate", FD.Warning)
                    }
                    Text("P ${items.sumOf { it.protein }.fmt0()} g · C ${items.sumOf { it.carbs }.fmt0()} g · F ${items.sumOf { it.fat }.fmt0()} g · Fibre ${items.sumOf { it.fibre }.fmt0()} g",
                        style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted)
                    if (!selectedMealKey.startsWith("CUSTOM:")) {
                        Spacer(Modifier.height(10.dp))
                        ChoiceChips(
                            com.fitdecoded.india.domain.MealType.entries.filter { it != com.fitdecoded.india.domain.MealType.CUSTOM },
                            com.fitdecoded.india.domain.MealType.of(selectedMealKey),
                            { it.label },
                            { selectedMealKey = it.name },
                            scrollable = true,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton("Log ${mealLabel(selectedMealKey).lowercase()}", { logMeal() }, Modifier.fillMaxWidth(), icon = Icons.Default.Check)
                }
                if (analysed) {
                    Text("AI-generated estimate; it may be wrong. A photo can't show oil or exact portions. Check every item and edit its name or amount before logging.",
                        style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    com.fitdecoded.india.ui.components.AiReportButton("food_photo", rows.map { it.toItem() }.joinToString("\n") { "${it.name} ${it.grams.fmt0()} g ${it.kcal.fmt0()} kcal" })
                }
            }
            rows.forEachIndexed { idx, r -> FoodEditorCard(r) { rows.removeAt(idx) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Pick from food DB", { pickingFromDb = true }, Modifier.weight(1f), icon = Icons.Default.Search)
                SecondaryButton("Add item", { rows += EditableFood("", 100.0, 0.0, 0.0, 0.0, 0.0, 0.0, 100.0, null).also { it.expanded = true } }, Modifier.weight(1f), icon = Icons.Default.Add)
            }
        }
    }
    if (pickingFromDb) {
        FDBottomSheet({ pickingFromDb = false }, title = "Pick food from database") {
            FDSearchField(dbQuery, { dbQuery = it }, "Search roti, dal, paneer…")
            Spacer(Modifier.height(8.dp))
            Column(Modifier.weight(1f, fill = false).heightIn(max = 340.dp).verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                dbFoods.take(30).forEach { f ->
                    val k = f.servingGrams / 100.0
                    FDCard(onClick = {
                        rows += EditableFood(f.name, f.servingGrams, f.kcalPer100 * k, f.proteinPer100 * k, f.carbsPer100 * k, f.fatPer100 * k, f.fibrePer100 * k, f.servingGrams, null, f.id, f.servingName)
                        pickingFromDb = false; dbQuery = ""
                    }, padding = 10.dp) {
                        Text(f.name, style = MaterialTheme.typography.titleSmall)
                        Text("${f.servingName}: ${(f.kcalPer100 * k).fmt0()} kcal · P ${(f.proteinPer100 * k).fmt1()} g", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                }
            }
        }
    }
    if (askConsent) {
        FDDialog("Send photos to Google Gemini?", { askConsent = false }, "I agree", onConfirm = {
            actions.run(onDone = { askConsent = false; if (openCamera && photo == null) picker.takePhoto() }) { settings.setCloudConsent(true); availability = ai.availability() }
        }) {
            Text("When you analyse a meal or scale photo, the image (with location data removed) is sent to Google's Gemini API, which processes it under Google's terms. " +
                "Coach answers, workout plans and AI recipes send a summary of your fitness and health data (diet, allergies, conditions, medicines, vitals and lab results) so suggestions are safe for you. Nothing is sent until you press Analyse or Ask. You can withdraw consent anytime in Settings › Privacy & data › AI features.", color = FD.TextMuted)
        }
    }
}

@Composable
fun FoodEditorCard(r: EditableFood, onRemove: () -> Unit) {
    FDCard(padding = 12.dp, onClick = if (r.expanded) null else ({ r.expanded = true })) {
        if (!r.expanded) {
            // Compact row: what was found, how much, and its calories. Tap to edit.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.name.ifBlank { "Unnamed item" }, style = MaterialTheme.typography.titleSmall)
                    val portion = if (r.portion.isNotBlank()) "${r.portion} · ${r.grams} g" else "${r.grams} g"
                    Text("$portion · P ${r.protein} · C ${r.carbs} · F ${r.fat}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    r.confidence?.takeIf { it < 0.7 }?.let { Text("Low confidence: please check", style = MaterialTheme.typography.labelSmall, color = FD.Warning) }
                }
                Text("${r.kcal} kcal", style = MaterialTheme.typography.titleSmall, color = FD.Accent)
                Icon(Icons.Default.Edit, "Edit ${r.name}", tint = FD.TextFaint, modifier = Modifier.padding(start = 8.dp).size(18.dp))
            }
        } else FoodEditorFields(r, onRemove)
    }
}

@Composable
private fun ColumnScope.FoodEditorFields(r: EditableFood, onRemove: () -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(r.name, { r.name = it }, Modifier.weight(1f), label = { Text("Food") }, singleLine = true, colors = fieldColors())
            IconButton(onRemove) { Icon(Icons.Default.DeleteOutline, "Remove item", tint = FD.Error) }
        }
        if (r.confidence != null || r.portion.isNotBlank() || r.foodId != null) {
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                r.confidence?.let { Badge("AI confidence ${(it * 100).toInt()}%", if (it >= 0.7) FD.Success else FD.Warning) }
                if (r.foodId != null && r.confidence != null) Badge("Food DB reference values", FD.Accent)
                if (r.portion.isNotBlank()) Text("≈ ${r.portion}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(r.grams, { r.rescale(it) }, "Portion", Modifier.weight(1f), "g")
            NumberField(r.kcal, { r.updateKcal(it) }, "Calories", Modifier.weight(1f), "kcal")
        }
        // Loose foods are the hardest to judge from a photo: one tap sets the weight of a handful, katori or cup.
        val quick = remember(r.name) { com.fitdecoded.india.domain.LooseFoods.quickAmounts(r.name) }
        if (quick.isNotEmpty()) Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            quick.forEach { (label, g) ->
                FDChip("$label ${g.trimmed()} g", r.grams == g.trimmed()) { r.rescale(g.trimmed()); r.portion = "1 ${label.lowercase()}" }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(r.protein, { r.updateProtein(it) }, "Protein", Modifier.weight(1f), "g")
            NumberField(r.carbs, { r.updateCarbs(it) }, "Carbs", Modifier.weight(1f), "g")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(r.fat, { r.updateFat(it) }, "Fat", Modifier.weight(1f), "g")
            NumberField(r.fibre, { r.updateFibre(it) }, "Fibre", Modifier.weight(1f), "g")
        }
        TextButton({ r.expanded = false }, Modifier.align(Alignment.End)) { Text("Done", color = FD.Accent) }
}
