package com.fitdecoded.india.ui.screens.fuel

import com.fitdecoded.india.ui.i18n.Text
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
    val foodId: Long? = null, val portion: String = "") {
    var name by mutableStateOf(name)
    var grams by mutableStateOf(grams.trimmed())
    var kcal by mutableStateOf(kcal0.fmt0()); var protein by mutableStateOf(p0.fmt1()); var carbs by mutableStateOf(c0.fmt1())
    var fat by mutableStateOf(f0.fmt1()); var fibre by mutableStateOf(fi0.fmt1())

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
fun FoodPhotoScreen(mealKey: String, day: Long, nav: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current.container
    val actions = rememberActions()
    var selectedMealKey by remember(mealKey) { mutableStateOf(mealKey) }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var analysing by remember { mutableStateOf(false) }
    var availability by remember { mutableStateOf<AiService.Availability?>(null) }
    var askConsent by remember { mutableStateOf(false) }
    var pickingFromDb by remember { mutableStateOf(false) }
    var dbQuery by remember { mutableStateOf("") }
    val dbFoods by remember(dbQuery) { c.repo.foodDao.search(dbQuery.trim()) }.collectAsStateWithLifecycle(emptyList<com.fitdecoded.india.data.db.FoodItem>())
    val rows = remember { mutableStateListOf<EditableFood>() }
    var analysed by remember { mutableStateOf(false) }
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

    ScreenScaffold("Meal photo · ${mealLabel(selectedMealKey)}", back) {
        if (photo == null) {
            FDHeroBanner(
                imageRes = AppR.drawable.hero_fuel_nutrition,
                title = "Snap your meal",
                subtitle = "Log foods cleanly from a photo or pick verified DB items below",
                badge = "Meal Camera",
                height = 108.dp,
            )
        }
        if (!selectedMealKey.startsWith("CUSTOM:")) {
            ChoiceChips(
                com.fitdecoded.india.domain.MealType.entries.filter { it != com.fitdecoded.india.domain.MealType.CUSTOM },
                com.fitdecoded.india.domain.MealType.of(selectedMealKey),
                { it.label },
                { selectedMealKey = it.name },
                scrollable = true,
            )
        }
        when (val a = availability) {
            is AiService.Availability.Offline, is AiService.Availability.NeedsKey -> FDCard {
                Text("AI photo recognition is off", style = MaterialTheme.typography.titleMedium)
                Text("To estimate nutrition from photos, choose an AI provider in Settings › AI: Gemini (cloud, needs your consent) or Ollama (your own local server). You can still attach the photo and enter foods manually.",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Spacer(Modifier.height(8.dp)); SecondaryButton("Open AI settings", { nav(R.AI_SETTINGS) }, Modifier.fillMaxWidth())
            }
            is AiService.Availability.NeedsConsent -> FDCard {
                Text("Consent needed", style = MaterialTheme.typography.titleMedium)
                Text("Food photos would be sent to Google Gemini for analysis. Review and allow this in Settings › AI.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                Spacer(Modifier.height(8.dp)); PrimaryButton("Review & allow", { askConsent = true }, Modifier.fillMaxWidth())
            }
            is AiService.Availability.Ready -> if (a.provider == AiProvider.GEMINI) Disclaimer("This photo will be sent to Google Gemini for analysis (you consented in Settings › AI). Photo location data is stripped first.")
            null -> {}
        }
        ImageSourceButtons(picker)
        photo?.let {
            AsyncImage(it, "Meal photo", Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
            if (availability is AiService.Availability.Ready && !analysing && !analysed) PrimaryButton("Analyse photo", { analyse(it) }, Modifier.fillMaxWidth(), icon = Icons.Default.AutoAwesome)
        }
        if (analysing) { InlineLoader(); Text("Analysing… this can take a few seconds.", color = FD.TextMuted, style = MaterialTheme.typography.bodySmall) }

        if (photo != null && !analysing) {
            if (analysed && rows.isNotEmpty()) Disclaimer("AI estimates only. A photo can't reveal exact ingredients, oil or portion sizes. Check every item, correct names, portions and values, then confirm.")
            rows.forEachIndexed { idx, r -> FoodEditorCard(r) { rows.removeAt(idx) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Pick from food DB", { pickingFromDb = true }, Modifier.weight(1f), icon = Icons.Default.Search)
                SecondaryButton("Add custom row", { rows += EditableFood("", 100.0, 0.0, 0.0, 0.0, 0.0, 0.0, 100.0, null) }, Modifier.weight(1f), icon = Icons.Default.Add)
            }
            if (rows.isNotEmpty()) {
                FDCard(padding = 12.dp) {
                    val items = rows.map { it.toItem() }
                    Text("Meal total (estimated): ${items.sumOf { it.kcal }.fmt0()} kcal", style = MaterialTheme.typography.titleMedium, color = FD.Accent)
                    Text("P ${items.sumOf { it.protein }.fmt1()} g · C ${items.sumOf { it.carbs }.fmt1()} g · F ${items.sumOf { it.fat }.fmt1()} g · Fibre ${items.sumOf { it.fibre }.fmt1()} g", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
                PrimaryButton("Confirm meal", {
                    val items = rows.map { it.toItem() }
                    if (items.any { it.name.isBlank() || it.grams <= 0 }) { actions.toast("Every item needs a name and an amount"); return@PrimaryButton }
                    val (type, custom) = parseMealKey(selectedMealKey)
                    actions.run("Meal saved", guardKey = "confirm_photo_meal", onDone = back) {
                        val path = images.importToPrivate(photo!!, "meals")
                        repo.addToMeal(day, type, custom, items, path, aiEstimated = analysed)
                        images.clearCaptures()
                    }
                }, Modifier.fillMaxWidth())
            }
        }
    }
    if (pickingFromDb) {
        FDBottomSheet({ pickingFromDb = false }, title = "Pick food from database") {
            FDSearchField(dbQuery, { dbQuery = it }, "Search roti, dal, paneer…")
            Spacer(Modifier.height(8.dp))
            Column(Modifier.heightIn(max = 340.dp).verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
            actions.run(onDone = { askConsent = false }) { settings.setCloudConsent(true); availability = ai.availability() }
        }) {
            Text("When you analyse a meal or scale photo, the image (with location data removed) is sent to Google's Gemini API, which processes it under Google's terms. " +
                "Coach answers, workout plans and AI recipes send a summary of your fitness and health data (diet, allergies, conditions, medicines, vitals and lab results) so suggestions are safe for you. Nothing is sent until you press Analyse or Ask. You can withdraw consent anytime in Profile › Settings › AI.", color = FD.TextMuted)
        }
    }
}

@Composable
fun FoodEditorCard(r: EditableFood, onRemove: () -> Unit) {
    FDCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(r.name, { r.name = it }, Modifier.weight(1f), label = { Text("Food") }, singleLine = true, colors = fieldColors())
            IconButton(onRemove) { Icon(Icons.Default.DeleteOutline, "Remove item", tint = FD.Error) }
        }
        if (r.confidence != null || r.portion.isNotBlank() || r.foodId != null) {
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                r.confidence?.let { Badge("AI confidence ${(it * 100).toInt()}%", if (it >= 0.7) FD.Success else FD.Warning) }
                if (r.foodId != null && r.confidence != null) Badge("Values from food DB", FD.Accent)
                if (r.portion.isNotBlank()) Text("≈ ${r.portion}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(r.grams, { r.rescale(it) }, "Portion", Modifier.weight(1f), "g")
            NumberField(r.kcal, { r.updateKcal(it) }, "Calories", Modifier.weight(1f), "kcal")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(r.protein, { r.updateProtein(it) }, "Protein", Modifier.weight(1f), "g")
            NumberField(r.carbs, { r.updateCarbs(it) }, "Carbs", Modifier.weight(1f), "g")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(r.fat, { r.updateFat(it) }, "Fat", Modifier.weight(1f), "g")
            NumberField(r.fibre, { r.updateFibre(it) }, "Fibre", Modifier.weight(1f), "g")
        }
    }
}
