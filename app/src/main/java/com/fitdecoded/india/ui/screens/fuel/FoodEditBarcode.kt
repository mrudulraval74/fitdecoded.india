package com.fitdecoded.india.ui.screens.fuel

import com.fitdecoded.india.ui.i18n.Text
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.ai.BarcodeService
import com.fitdecoded.india.ai.NutritionLabelParser
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.FoodItem
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.trimmed
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

/** Create or edit a custom food. Supports on-device Nutrition Facts label OCR and optional micronutrients. */
@Composable
fun FoodEditScreen(id: Long, barcode: String, back: () -> Unit, category: String = "") {
    val ctx = LocalContext.current
    val repo = ctx.container.repo
    val actions = rememberActions()
    val guard = com.fitdecoded.india.ui.screens.pro.rememberProGuard()
    var blockedByLimit by remember { mutableStateOf(false) }
    val categories by remember(repo) { repo.foodDao.observeCategories() }.collectAsStateWithLifecycle(emptyList())
    var existing by remember { mutableStateOf<FoodItem?>(null) }
    var name by remember { mutableStateOf("") }
    var perServing by remember { mutableStateOf(false) }
    var servingName by remember { mutableStateOf("1 serving") }
    var servingGrams by remember { mutableStateOf("100") }
    var kcal by remember { mutableStateOf("") }; var p by remember { mutableStateOf("") }; var c by remember { mutableStateOf("") }
    var f by remember { mutableStateOf("") }; var fi by remember { mutableStateOf("") }
    var showMicros by remember { mutableStateOf(false) }
    var na by remember { mutableStateOf("") }; var sug by remember { mutableStateOf("") }; var sf by remember { mutableStateOf("") }
    var ca by remember { mutableStateOf("") }; var fe by remember { mutableStateOf("") }
    var b12 by remember { mutableStateOf("") }; var vitD by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf<Long?>(null) }
    var dietKey by remember { mutableStateOf("Vegetarian") }
    var code by remember { mutableStateOf(barcode) }
    var deleting by remember { mutableStateOf(false) }
    var scanDialog by remember { mutableStateOf(false) }

    val labelPicker = rememberImagePicker { uri ->
        scanDialog = false
        actions.run {
            val parsed = NutritionLabelParser.readFromImage(ctx, uri)
            if (!parsed.hasAnyValue) {
                actions.toast("Couldn't read nutrition values. Try closer light or enter manually.")
                return@run
            }
            perServing = parsed.perServing
            parsed.servingGrams?.let { servingGrams = it.trimmed(); servingName = "1 serving (${it.trimmed()} g)" }
            parsed.kcal?.let { kcal = it.trimmed() }
            parsed.protein?.let { p = it.trimmed() }
            parsed.carbs?.let { c = it.trimmed() }
            parsed.fat?.let { f = it.trimmed() }
            parsed.fibre?.let { fi = it.trimmed() }
            parsed.sodiumMg?.let { na = it.trimmed(); showMicros = true }
            parsed.sugar?.let { sug = it.trimmed(); showMicros = true }
            parsed.satFat?.let { sf = it.trimmed(); showMicros = true }
            parsed.calciumMg?.let { ca = it.trimmed(); showMicros = true }
            parsed.ironMg?.let { fe = it.trimmed(); showMicros = true }
            parsed.vitB12Mcg?.let { b12 = it.trimmed(); showMicros = true }
            parsed.vitDIu?.let { vitD = it.trimmed(); showMicros = true }
            actions.toast("Nutrition label read. Verify against the packet.")
        }
    }

    // A new food opened from a category (e.g. "Add my own supplement") starts in that category.
    LaunchedEffect(categories, category) {
        if (id == 0L && cat == null && category.isNotBlank()) {
            cat = categories.firstOrNull { it.name.equals(category, true) }?.id
            // Supplement labels list nutrition per scoop, so start there.
            if (cat != null && category.equals(com.fitdecoded.india.data.seed.FoodSeedSupplements.CATEGORY, true)) {
                perServing = true; servingName = "1 scoop"; servingGrams = "30"
            }
        }
    }
    LaunchedEffect(id) {
        if (id != 0L) repo.foodDao.get(id)?.let { e ->
            existing = e; name = e.name; servingName = e.servingName; servingGrams = e.servingGrams.trimmed(); kcal = e.kcalPer100.trimmed()
            p = e.proteinPer100.trimmed(); c = e.carbsPer100.trimmed(); f = e.fatPer100.trimmed(); fi = e.fibrePer100.trimmed()
            na = e.sodiumMg?.trimmed().orEmpty(); sug = e.sugarG?.trimmed().orEmpty(); sf = e.satFatG?.trimmed().orEmpty()
            ca = e.calciumMg?.trimmed().orEmpty(); fe = e.ironMg?.trimmed().orEmpty()
            b12 = e.vitB12Mcg?.trimmed().orEmpty(); vitD = e.vitDIu?.trimmed().orEmpty()
            cat = e.categoryId
            dietKey = when {
                e.isVegan -> "Vegan"
                e.isVegetarian && !e.containsEgg -> "Vegetarian"
                e.containsEgg -> "Eggetarian"
                else -> "Non-veg"
            }
            code = e.barcode.orEmpty()
        }
    }
    ScreenScaffold(if (id == 0L) "Custom food" else "Edit food", back, actions = {
        IconButton({ scanDialog = true }) { Icon(Icons.Default.DocumentScanner, "Scan nutrition label") }
        if (existing?.isCustom == true) IconButton({ deleting = true }) { Icon(Icons.Default.DeleteOutline, "Delete food") }
    }) {
        if (existing != null && existing?.isCustom == false) Disclaimer("This is a built-in food (${existing!!.source}). Your edits will apply to future logs only; past meals keep their original values.")
        SecondaryButton("Scan nutrition label (OCR)", { scanDialog = true }, Modifier.fillMaxWidth(), icon = Icons.Default.DocumentScanner)
        TextInput(name, { name = it }, "Food name")
        SegmentBar(listOf(false, true), perServing, { if (it) "Per serving" else "Per 100 g" }, { perServing = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextInput(servingName, { servingName = it }, "Serving name", Modifier.weight(1.4f))
            NumberField(servingGrams, { servingGrams = it }, "Serving size", Modifier.weight(1f), "g")
        }
        val unitLabel = if (perServing) "per serving" else "per 100 g"
        val pv = p.toDoubleOrNull() ?: 0.0; val cv = c.toDoubleOrNull() ?: 0.0; val fv = f.toDoubleOrNull() ?: 0.0
        val macroKcal = pv * 4 + cv * 4 + fv * 9
        NumberField(kcal, { kcal = it }, "Calories $unitLabel", Modifier.fillMaxWidth(), "kcal",
            supportingText = if (kcal.isBlank() && macroKcal > 0) "Tap 'Fill from macros' below or enter label kcal" else null)
        if (macroKcal > 0) {
            TextButton({ kcal = kotlin.math.round(macroKcal).toInt().toString() }) {
                Text("Use macro estimate (${kotlin.math.round(macroKcal).toInt()} kcal)", color = FD.Accent)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(p, { p = it }, "Protein", Modifier.weight(1f), "g"); NumberField(c, { c = it }, "Carbs", Modifier.weight(1f), "g") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(f, { f = it }, "Fat", Modifier.weight(1f), "g"); NumberField(fi, { fi = it }, "Fibre", Modifier.weight(1f), "g") }

        TextButton({ showMicros = !showMicros }) {
            Text(if (showMicros) "Hide micronutrients ▲" else "Add micronutrients (sodium, iron, B12, D…) ▼", color = FD.Accent)
        }
        if (showMicros) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(na, { na = it }, "Sodium", Modifier.weight(1f), "mg"); NumberField(sug, { sug = it }, "Sugar", Modifier.weight(1f), "g") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(sf, { sf = it }, "Sat. fat", Modifier.weight(1f), "g"); NumberField(ca, { ca = it }, "Calcium", Modifier.weight(1f), "mg") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(fe, { fe = it }, "Iron", Modifier.weight(1f), "mg"); NumberField(b12, { b12 = it }, "Vitamin B12", Modifier.weight(1f), "mcg") }
            NumberField(vitD, { vitD = it }, "Vitamin D", Modifier.fillMaxWidth(), "IU")
        }

        Text("Category", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        ChoiceChips(listOf<Long?>(null) + categories.map { it.id }, cat, { id -> categories.firstOrNull { it.id == id }?.name ?: "None" }, { cat = it }, scrollable = true)
        Text("Diet", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
        SegmentBar(listOf("Vegan", "Vegetarian", "Eggetarian", "Non-veg"), dietKey, { it }, { dietKey = it })
        NumberField(code, { code = it }, "Barcode (optional)", Modifier.fillMaxWidth(), decimal = false)
        PrimaryButton("Save food", {
            val sg = servingGrams.toDoubleOrNull() ?: 0.0
            val k = if (perServing && sg > 0) 100.0 / sg else 1.0
            fun n(s: String) = (s.toDoubleOrNull() ?: 0.0) * k
            fun nOpt(s: String) = s.toDoubleOrNull()?.times(k)
            val isVegan = dietKey == "Vegan"
            val isVeg = dietKey == "Vegan" || dietKey == "Vegetarian"
            val hasEgg = dietKey == "Eggetarian"
            val src = when {
                existing?.isCustom == false && !existing!!.source.contains("edited", true) -> "${existing!!.source}, edited"
                else -> existing?.source ?: "User"
            }
            val limit = com.fitdecoded.india.billing.ProPlans.FREE_CUSTOM_FOODS
            actions.run(guardKey = "save_food", onDone = { if (blockedByLimit) guard.run(com.fitdecoded.india.billing.ProPlans.Feature.CUSTOM) {} else back() }) {
                // Free plan: up to [limit] foods of your own. Editing an existing food is always allowed.
                blockedByLimit = existing == null && !guard.isPro && repo.foodDao.customFoodCount() >= limit
                if (blockedByLimit) return@run
                repo.saveFood((existing ?: FoodItem(name = "", categoryId = null, kcalPer100 = 0.0, proteinPer100 = 0.0, carbsPer100 = 0.0, fatPer100 = 0.0, fibrePer100 = 0.0, source = "User", isCustom = true)).copy(
                    name = name.trim(), categoryId = cat, kcalPer100 = n(kcal), proteinPer100 = n(p), carbsPer100 = n(c), fatPer100 = n(f), fibrePer100 = n(fi),
                    servingName = servingName.ifBlank { "${sg.trimmed()} g" }, servingGrams = sg, isVegetarian = isVeg, isVegan = isVegan, containsEgg = hasEgg,
                    barcode = code.ifBlank { null }, source = src,
                    sodiumMg = nOpt(na), sugarG = nOpt(sug), satFatG = nOpt(sf), calciumMg = nOpt(ca), ironMg = nOpt(fe),
                    vitB12Mcg = nOpt(b12), vitDIu = nOpt(vitD)))
                actions.toast("Food saved")
            }
        }, Modifier.fillMaxWidth(), enabled = name.isNotBlank() && kcal.isNotBlank() && (servingGrams.toDoubleOrNull() ?: 0.0) > 0)
    }
    if (scanDialog) {
        AlertDialog({ scanDialog = false }, containerColor = FD.Panel, title = { Text("Scan nutrition label") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Take a clear, flat photo of the Nutrition Information table on the back of the packet. Runs on-device.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                ImageSourceButtons(labelPicker)
            }
        }, confirmButton = { TextButton({ scanDialog = false }) { Text("Close") } })
    }
    if (deleting) ConfirmDialog("Delete food?", "\"$name\" will be removed from your food list. Meals you've already logged keep their values.", "Delete",
        { actions.run("Deleted", onDone = back) { existing?.let { repo.foodDao.deleteFood(it) } } }, { deleting = false }, destructive = true)
}

@Composable
fun BarcodeScreen(mealKey: String, day: Long, nav: (String) -> Unit, back: () -> Unit, onLogged: () -> Unit = back) {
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
    var hasCameraPerm by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var liveActive by remember { mutableStateOf(hasCameraPerm) }

    val camPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
        liveActive = granted
        if (!granted) actions.toast("You can still scan from a photo or gallery below.")
    }

    var dietTag by remember { mutableStateOf("Vegetarian") }

    suspend fun com.fitdecoded.india.AppContainer.resolveBarcode(barcode: String, consented: Boolean) {
        val local = repo.foodDao.byBarcode(barcode)
        if (local != null) { found = local; status = "Found in your foods"; return }
        val offline = foodLibrary.byBarcode(barcode)
        if (offline != null) { found = offline.toFoodItem(); status = "Found in the offline food library: confirm diet tag & label values before adding"; return }
        if (!consented) { askLookup = true; status = "Not in your foods yet"; return }
        val remote = service.lookupOpenFoodFacts(barcode)
        if (remote == null) status = "Product not found online. Enter values manually or scan the nutrition label."
        else { found = remote; status = "Found on Open Food Facts: confirm diet tag & label values before adding" }
    }

    fun lookup(barcode: String, consented: Boolean = prefs?.barcodeLookupConsent == true) {
        if (busy) return
        busy = true
        liveActive = false
        actions.run(onFinally = { busy = false }) { resolveBarcode(barcode, consented) }
    }
    val picker = rememberImagePicker { uri ->
        busy = true; found = null; status = null; liveActive = false
        actions.run(onFinally = { busy = false }) {
            val v = service.scan(uri)
            code = v
            if (v == null) status = "No barcode detected. Hold the camera closer with good light."
            else resolveBarcode(v, prefs?.barcodeLookupConsent == true)
        }
    }

    ScreenScaffold("Scan barcode", back) {
        if (!liveActive && found == null) {
            FDHeroBanner(
                imageRes = AppR.drawable.hero_fuel_nutrition,
                title = "Scan packaged foods",
                subtitle = "On-device barcode lookup & verified diet confirmation",
                badge = "Barcode Scanner", classic = true,
                height = 104.dp,
            )
        }
        if (liveActive && hasCameraPerm && found == null) {
            Text("Point camera at the barcode (runs on-device)", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            LiveBarcodeViewfinder(
                onDetected = { scanned ->
                    if (code != scanned && !busy) {
                        code = scanned
                        lookup(scanned)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(18.dp)),
            )
            SecondaryButton("Pause live camera", { liveActive = false }, Modifier.fillMaxWidth())
        } else {
            if (hasCameraPerm && found == null) {
                PrimaryButton("Open live scanner", { code = null; found = null; status = null; liveActive = true }, Modifier.fillMaxWidth(), icon = Icons.Default.QrCodeScanner)
            } else if (!hasCameraPerm) {
                PrimaryButton("Enable live barcode scanner", { camPermLauncher.launch(Manifest.permission.CAMERA) }, Modifier.fillMaxWidth(), icon = Icons.Default.QrCodeScanner)
            }
        }
        Text("Or scan from a photo / gallery image:", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        ImageSourceButtons(picker)
        if (busy) InlineLoader()
        code?.let { KeyValue("Barcode", it) }
        status?.let { Text(it, color = FD.TextMuted) }
        found?.let { f ->
            if (f.id == 0L) {
                Text("Confirm diet classification before saving", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                SegmentBar(listOf("Vegan", "Vegetarian", "Eggetarian", "Non-veg"), dietTag, { it }, { dietTag = it })
            }
            val taggedFood = if (f.id == 0L) {
                f.copy(
                    isVegan = dietTag == "Vegan",
                    isVegetarian = dietTag == "Vegan" || dietTag == "Vegetarian",
                    containsEgg = dietTag == "Eggetarian",
                )
            } else f
            key(taggedFood.id, dietTag) {
                PortionInline(taggedFood) { item ->
                    val (type, custom) = parseMealKey(mealKey)
                    actions.run("Added to ${mealLabel(mealKey)}", guardKey = "add_barcode_food", onDone = onLogged) {
                        val persisted = if (taggedFood.id == 0L) {
                            val newId = repo.saveFood(taggedFood)
                            taggedFood.copy(id = newId)
                        } else taggedFood
                        repo.addToMeal(day, type, custom, listOf(item.copy(foodId = persisted.id)))
                    }
                }
            }
        }
        if (code != null && found == null && !busy) {
            SecondaryButton("Enter / scan nutrition label", { nav(R.foodEdit(barcode = code!!)) }, Modifier.fillMaxWidth(), icon = Icons.Default.DocumentScanner)
        }
        Disclaimer("Packaged-food data from Open Food Facts is community-contributed. Always compare with the nutrition label and correct if needed.")
    }
    if (askLookup) {
        FDDialog("Look up online?", { askLookup = false }, "Allow", onConfirm = {
            askLookup = false
            actions.run { settings.setBarcodeConsent(true) }
            code?.let { lookup(it, consented = true) }
        }, dismissLabel = "Enter manually") {
            Text("FitDecoded can look up this barcode on Open Food Facts. Only the barcode number is sent; no personal data. Allow lookups from now on?", color = FD.TextMuted)
        }
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
private fun LiveBarcodeViewfinder(onDetected: (String) -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val currentOnDetected by rememberUpdatedState(onDetected)
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
                .build(),
        )
    }
    val controller = remember {
        LifecycleCameraController(ctx).apply {
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            setImageAnalysisAnalyzer(executor) { proxy ->
                val media = proxy.image
                if (media == null) {
                    proxy.close()
                    return@setImageAnalysisAnalyzer
                }
                val img = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                scanner.process(img)
                    .addOnSuccessListener { list ->
                        val raw = list.firstNotNullOfOrNull { it.rawValue?.filter(Char::isDigit)?.takeIf { v -> v.length in 8..14 } }
                        if (raw != null) currentOnDetected(raw)
                    }
                    .addOnCompleteListener { proxy.close() }
            }
        }
    }
    LaunchedEffect(owner) {
        runCatching { controller.bindToLifecycle(owner) }
    }
    DisposableEffect(Unit) {
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.unbind() // Pausing or finding a code removes only this view, so without this the camera stayed on.
            executor.shutdown()
            scanner.close()
        }
    }
    AndroidView(
        modifier = modifier,
        factory = { viewCtx ->
            PreviewView(viewCtx).apply {
                this.controller = controller
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
        },
    )
}

@Composable
private fun PortionInline(f: FoodItem, onAdd: (com.fitdecoded.india.data.db.MealItem) -> Unit) {
    var show by remember { mutableStateOf(true) }
    if (show) PortionDialog(f, onDismiss = { show = false }) { onAdd(it); show = false }
    else SecondaryButton("Choose portion", { show = true }, Modifier.fillMaxWidth())
}
