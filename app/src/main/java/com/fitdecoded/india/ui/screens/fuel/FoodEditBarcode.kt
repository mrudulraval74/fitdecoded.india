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
fun FoodEditScreen(id: Long, barcode: String, back: () -> Unit) {
    val ctx = LocalContext.current
    val repo = ctx.container.repo
    val actions = rememberActions()
    val categories by repo.foodDao.observeCategories().collectAsStateWithLifecycle(emptyList())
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
    var cat by remember { mutableStateOf<Long?>(null) }
    var veg by remember { mutableStateOf(true) }; var vegan by remember { mutableStateOf(false) }; var egg by remember { mutableStateOf(false) }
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
            actions.toast("Nutrition label read. Verify against the packet.")
        }
    }

    LaunchedEffect(id) {
        if (id != 0L) repo.foodDao.get(id)?.let { e ->
            existing = e; name = e.name; servingName = e.servingName; servingGrams = e.servingGrams.trimmed(); kcal = e.kcalPer100.trimmed()
            p = e.proteinPer100.trimmed(); c = e.carbsPer100.trimmed(); f = e.fatPer100.trimmed(); fi = e.fibrePer100.trimmed()
            na = e.sodiumMg?.trimmed().orEmpty(); sug = e.sugarG?.trimmed().orEmpty(); sf = e.satFatG?.trimmed().orEmpty()
            ca = e.calciumMg?.trimmed().orEmpty(); fe = e.ironMg?.trimmed().orEmpty()
            cat = e.categoryId; veg = e.isVegetarian; vegan = e.isVegan; egg = e.containsEgg; code = e.barcode.orEmpty()
        }
    }
    ScreenScaffold(if (id == 0L) "Custom food" else "Edit food", back, actions = {
        IconButton({ scanDialog = true }) { Icon(Icons.Default.DocumentScanner, "Scan nutrition label", tint = FD.Accent) }
        if (existing?.isCustom == true) IconButton({ deleting = true }) { Icon(Icons.Default.DeleteOutline, "Delete food") }
    }) {
        if (existing != null && existing?.isCustom == false) Disclaimer("This is a built-in food (${existing!!.source}). Your edits will apply to future logs only; past meals keep their original values.")
        SecondaryButton("Scan nutrition label (OCR)", { scanDialog = true }, Modifier.fillMaxWidth(), icon = Icons.Default.DocumentScanner)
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

        TextButton({ showMicros = !showMicros }) {
            Text(if (showMicros) "Hide micronutrients ▲" else "Add micronutrients (sodium, sugar, iron…) ▼", color = FD.Accent)
        }
        if (showMicros) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(na, { na = it }, "Sodium", Modifier.weight(1f), "mg"); NumberField(sug, { sug = it }, "Sugar", Modifier.weight(1f), "g") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(sf, { sf = it }, "Sat. fat", Modifier.weight(1f), "g"); NumberField(ca, { ca = it }, "Calcium", Modifier.weight(1f), "mg") }
            NumberField(fe, { fe = it }, "Iron", Modifier.fillMaxWidth(), "mg")
        }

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
            fun nOpt(s: String) = s.toDoubleOrNull()?.times(k)
            actions.run("Food saved", onDone = back) {
                repo.saveFood((existing ?: FoodItem(name = "", categoryId = null, kcalPer100 = 0.0, proteinPer100 = 0.0, carbsPer100 = 0.0, fatPer100 = 0.0, fibrePer100 = 0.0, source = "User", isCustom = true)).copy(
                    name = name.trim(), categoryId = cat, kcalPer100 = n(kcal), proteinPer100 = n(p), carbsPer100 = n(c), fatPer100 = n(f), fibrePer100 = n(fi),
                    servingName = servingName.ifBlank { "${sg.trimmed()} g" }, servingGrams = sg, isVegetarian = veg && !egg, isVegan = vegan, containsEgg = egg,
                    barcode = code.ifBlank { null }, source = if (existing?.isCustom == false) "${existing!!.source}, edited" else existing?.source ?: "User",
                    sodiumMg = nOpt(na), sugarG = nOpt(sug), satFatG = nOpt(sf), calciumMg = nOpt(ca), ironMg = nOpt(fe)))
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
    var hasCameraPerm by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var liveActive by remember { mutableStateOf(hasCameraPerm) }

    val camPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
        liveActive = granted
        if (!granted) actions.toast("You can still scan from a photo or gallery below.")
    }

    val basketAdd: (com.fitdecoded.india.data.db.MealItem) -> Unit = { item ->
        val (type, custom) = parseMealKey(mealKey)
        actions.run("Added to ${mealLabel(mealKey)}", onDone = back) { repo.addToMeal(day, type, custom, listOf(item)) }
    }

    suspend fun com.fitdecoded.india.AppContainer.resolveBarcode(barcode: String, consented: Boolean) {
        val local = repo.foodDao.byBarcode(barcode)
        if (local != null) { found = local; status = "Found in your foods"; return }
        if (!consented) { askLookup = true; status = "Not in your foods yet"; return }
        val remote = service.lookupOpenFoodFacts(barcode)
        if (remote == null) status = "Product not found online. Enter values manually or scan the nutrition label."
        else { val idNew = repo.saveFood(remote); found = remote.copy(id = idNew); status = "Found on Open Food Facts: check against the label" }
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
        found?.let { f -> key(f.id) { PortionInline(f, basketAdd) } }
        if (code != null && found == null && !busy) {
            SecondaryButton("Enter / scan nutrition label", { nav(R.foodEdit(barcode = code!!)) }, Modifier.fillMaxWidth(), icon = Icons.Default.DocumentScanner)
        }
        Disclaimer("Packaged-food data from Open Food Facts is community-contributed. Always compare with the nutrition label and correct if needed.")
    }
    if (askLookup) {
        AlertDialog({ askLookup = false }, containerColor = FD.Panel, title = { Text("Look up online?") },
            text = { Text("FitDecoded can look up this barcode on Open Food Facts. Only the barcode number is sent; no personal data. Allow lookups from now on?", color = FD.TextMuted) },
            confirmButton = { TextButton({ askLookup = false; actions.run { settings.setBarcodeConsent(true) }; code?.let { lookup(it, consented = true) } }) { Text("Allow", color = FD.Accent) } },
            dismissButton = { TextButton({ askLookup = false }) { Text("Enter manually") } })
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
