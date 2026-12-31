package com.fitdecoded.india.ui.screens.lifestyle

import com.fitdecoded.india.util.exact
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.ai.AiService
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.*
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.domain.Analytics
import com.fitdecoded.india.domain.HabitType
import com.fitdecoded.india.domain.MealTextParser
import com.fitdecoded.india.domain.SupplementSupply
import com.fitdecoded.india.domain.Transformation
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.screens.train.horizontalScrollSafe
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.trimmed
import kotlinx.coroutines.launch

val SUPP_CATEGORIES = listOf("whey" to "Whey protein", "creatine" to "Creatine", "mass_gainer" to "Mass gainer", "vitamins" to "Vitamins", "electrolytes" to "Electrolytes", "other" to "Other")

/** Doses a week from the supplement's switched-on reminders. */
private fun dosesPerWeek(schedules: List<ItemSchedule>, supplementId: Long): Int =
    schedules.filter { it.itemType == "supplement" && it.itemId == supplementId && it.enabled }
        .sumOf { com.fitdecoded.india.notify.MedReminders.parseDaysMask(it.daysMask).size }

@Composable
fun SupplementsScreen(nav: (String) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val repo = ctx.container.repo
    val actions = rememberActions()
    val list by repo.supplementDao.observeAll().collectAsStateWithLifecycle(emptyList())
    val stock by repo.supplementDao.observeStock().collectAsStateWithLifecycle(emptyList())
    val todayIntake by repo.supplementDao.observeIntakeOn(Dates.today()).collectAsStateWithLifecycle(emptyList())
    val schedules by repo.itemSchedules.collectAsStateWithLifecycle(emptyList())
    var adding by rememberSaveable { mutableStateOf(false) }
    ScreenScaffold("Supplement tracker", back, actions = {
        TextButton({ nav(R.MEDICATIONS) }) { Text("Schedule", color = FD.Accent) }
    }) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_health_wellness,
            title = if (list.isEmpty()) "No supplements yet" else "${list.size} in your stack",
            subtitle = "Doses, stock and reminders in one place",
            badge = "Supplement tracker",
            height = 100.dp,
        )
        PrimaryButton("Add supplement", { adding = true }, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
        Disclaimer("FitDecoded doesn't prescribe supplement doses. Record only what your clinician or the manufacturer's label directs. Supplements aren't a substitute for a balanced diet.")
        if (list.isEmpty()) EmptyState(Icons.Default.Medication, "No supplements", "Track whey, creatine, vitamins and more, with stock and expiry reminders.")
        list.forEach { s ->
            val left = stock.firstOrNull { it.supplementId == s.id }?.left
            val level = left?.let { SupplementSupply.level(it, s.reorderThreshold) } ?: SupplementSupply.Level.OK
            val takenToday = todayIntake.filter { it.supplementId == s.id }.sumOf { it.amount }
            val remTimes = schedules.filter { it.itemType == "supplement" && it.itemId == s.id && it.enabled }
                .joinToString(", ") { formatScheduleTime(it.hour, it.minute) }
            FDCard(onClick = { nav(R.supplement(s.id)) }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.name + if (s.brand.isNotBlank()) " · ${s.brand}" else "", style = MaterialTheme.typography.titleSmall)
                        Text(SUPP_CATEGORIES.toMap()[s.category] ?: s.category, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        Text(left?.let { SupplementSupply.summary(it, s.servingSize, s.servingUnit, dosesPerWeek(schedules, s.id), Double::exact) } ?: "Tap to enter how much you have", style = MaterialTheme.typography.bodySmall,
                            color = if (level != SupplementSupply.Level.OK) FD.Warning else FD.TextMuted)
                        Text("Today: ${takenToday.exact()} ${s.servingUnit}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        Text(if (remTimes.isNotBlank()) "Reminders: $remTimes" else "No dose reminders · tap to schedule", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                    }
                    PrimaryButton("Log", { actions.run("Logged ${s.servingSize.exact()} ${s.servingUnit}") { repo.logIntake(SupplementIntake(supplementId = s.id, epochDay = Dates.today(), amount = s.servingSize)) } })
                }
                if (level != SupplementSupply.Level.OK && s.isActive) Badge(if (level == SupplementSupply.Level.OUT) "Finished · reorder" else "Reorder soon", FD.Warning)
            }
        }
    }
    if (adding) SupplementDialog(null, { adding = false }) { s, have -> actions.run("Added", onDone = { adding = false }) { repo.saveSupplement(s, have) } }
}

@Composable
fun SupplementDialog(existing: Supplement?, onDismiss: () -> Unit, onSave: (Supplement, haveNow: Double?) -> Unit) {
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }; var brand by rememberSaveable { mutableStateOf(existing?.brand ?: "") }
    var cat by rememberSaveable { mutableStateOf(existing?.category ?: "whey") }; var serving by rememberSaveable { mutableStateOf(existing?.servingSize?.exact() ?: "1") }
    var unit by rememberSaveable { mutableStateOf(existing?.servingUnit ?: "scoop") }; var dose by rememberSaveable { mutableStateOf(existing?.userDirectedDose ?: "") }
    var have by rememberSaveable { mutableStateOf("") }
    // Null until the user types a reorder level of their own; until then it follows the serving and the amount entered.
    var reorderTyped by rememberSaveable { mutableStateOf(existing?.reorderThreshold?.exact()) }
    val reorder = reorderTyped ?: SupplementSupply.suggestedReorder(serving.toDoubleOrNull() ?: 0.0, have.toDoubleOrNull()).exact()
    var isActive by rememberSaveable { mutableStateOf(existing?.isActive ?: true) }
    val ctx = LocalContext.current
    val actions = rememberActions()
    var scanning by remember { mutableStateOf(false) }
    var scannedNote by remember { mutableStateOf<String?>(null) }
    FDBottomSheet(onDismiss, title = if (existing == null) "Add supplement" else "Edit supplement") {
        Column(Modifier.weight(1f, fill = false).heightIn(max = 460.dp).verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (existing == null) {
                ScanFromPhotoButtons("Fill from label photo", scanning, { uri ->
                    scanning = true; scannedNote = null
                    actions.run(guardKey = "scan_supplement", onFinally = { scanning = false }) {
                        val r = com.fitdecoded.india.ai.DocumentScan.readSupplementLabel(ctx.container.ai, uri)
                        name = r.name; if (r.brand.isNotBlank()) brand = r.brand; cat = r.category
                        r.servingSize?.let { serving = it.exact() }; unit = r.servingUnit
                        if (r.directions.isNotBlank()) dose = "Label: " + r.directions
                        r.packQuantity?.let { have = it.exact() }
                        scannedNote = (if (r.onDevice) "Read on your phone without AI" else "Filled from the label") + (r.packQuantity?.let { " · a full pack has about ${it.exact()} ${r.servingUnit}; if yours is already open, enter what's left" } ?: "") + ". Check each field."
                    }
                }, busyLabel = "Reading label…")
                scannedNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.Accent) }
            }
            TextInput(name, { name = it }, "Product name"); TextInput(brand, { brand = it }, "Brand")
            ChoiceChips(SUPP_CATEGORIES.map { it.first }, cat, { k -> SUPP_CATEGORIES.toMap()[k]!! }, { cat = it }, scrollable = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(serving, { serving = it }, "Serving", Modifier.weight(1f)); TextInput(unit, { unit = it }, "Unit", Modifier.weight(1f)) }
            TextInput(dose, { dose = it }, "Your directed intake (from label/clinician)")
            if (existing == null) {
                val doses = SupplementSupply.dosesLeft(have.toDoubleOrNull() ?: 0.0, serving.toDoubleOrNull() ?: 0.0)
                NumberField(have, { have = it }, "How much do you have now?", Modifier.fillMaxWidth(), unit,
                    supportingText = if (doses > 0) "Enough for $doses doses. Each dose you log is subtracted." else "New pack: the full amount. Already open: what's left. Each dose you log is subtracted.")
            }
            NumberField(reorder, { reorderTyped = it }, "Remind me to reorder at", Modifier.fillMaxWidth(), unit)
            if (existing != null) FDSwitchRow("Currently taking (active)", isActive, { isActive = it })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Cancel", onDismiss, Modifier.weight(1f))
            PrimaryButton("Save", {
                onSave((existing ?: Supplement(name = "", category = cat, servingSize = 1.0, servingUnit = unit)).copy(
                    name = name.trim(), brand = brand.trim(), category = cat,
                    servingSize = serving.toDoubleOrNull() ?: 0.0, servingUnit = unit.ifBlank { "serving" },
                    userDirectedDose = dose, reorderThreshold = reorder.toDoubleOrNull() ?: 0.0, isActive = isActive), have.toDoubleOrNull())
            }, Modifier.weight(1f), enabled = name.isNotBlank())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupplementDetailScreen(id: Long, back: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val repo = c.repo
    val actions = rememberActions()
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val currency = if (com.fitdecoded.india.domain.Units.isImperial(settings?.unitSystem)) "$" else "₹"
    var s by remember { mutableStateOf<Supplement?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var missing by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id, refresh) { s = repo.supplementDao.get(id); missing = s == null }
    val purchases by repo.supplementDao.observePurchases(id).collectAsStateWithLifecycle(emptyList())
    val intake by repo.supplementDao.observeIntake(id).collectAsStateWithLifecycle(emptyList())
    var editing by remember { mutableStateOf(false) }; var buying by remember { mutableStateOf(false) }; var counting by remember { mutableStateOf(false) }; var deleting by remember { mutableStateOf(false) }
    val sup = s ?: run { if (missing) MissingItemScreen("Supplement", back); return }
    val stock by repo.supplementDao.observeStock().collectAsStateWithLifecycle(null)
    val schedules by repo.itemSchedules.collectAsStateWithLifecycle(emptyList())
    val left = stock?.firstOrNull { it.supplementId == id }?.left
    val level = left?.let { SupplementSupply.level(it, sup.reorderThreshold) } ?: SupplementSupply.Level.OK
    ScreenScaffold(sup.name, back, actions = {
        IconButton({ editing = true }) { Icon(Icons.Default.Edit, "Edit") }
        IconButton({ deleting = true }) { Icon(Icons.Default.DeleteOutline, "Delete") }
    }) {
        FDCard {
            KpiRow(2) { StatTile("Left", left?.coerceAtLeast(0.0)?.exact() ?: "–", Modifier, sup.servingUnit, accent = if (level != SupplementSupply.Level.OK) FD.Warning else FD.Text); StatTile("Serving", sup.servingSize.exact(), Modifier, sup.servingUnit) }
            if (stock != null) Text(
                if (left == null) "Enter how much you have, and each dose you log is subtracted."
                else SupplementSupply.summary(left, sup.servingSize, sup.servingUnit, dosesPerWeek(schedules, sup.id), Double::exact) + " · reorder at ${sup.reorderThreshold.exact()} ${sup.servingUnit}",
                style = MaterialTheme.typography.bodySmall, color = if (level != SupplementSupply.Level.OK) FD.Warning else FD.TextMuted, modifier = Modifier.padding(top = 8.dp))
            if (!sup.isActive) Badge("Paused", FD.TextMuted)
            else if (level != SupplementSupply.Level.OK) Badge(if (level == SupplementSupply.Level.OUT) "Finished · reorder" else "Reorder soon", FD.Warning)
            if (sup.userDirectedDose.isNotBlank()) Text("Directed intake: ${sup.userDirectedDose}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 8.dp))
            purchases.mapNotNull { it.expiryEpochDay }.minOrNull()?.let { exp ->
                val days = exp - Dates.today()
                Text("Earliest expiry: ${Dates.fmtDay(exp)}" + if (days < 0) " (expired)" else if (days < 30) " (in $days days)" else "", color = if (days < 30) FD.Warning else FD.TextMuted, style = MaterialTheme.typography.bodySmall)
            }
            val totalCost = purchases.mapNotNull { it.cost }.sum()
            if (totalCost > 0) Text("Total spent: $currency${totalCost.fmt0()}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Log intake", { actions.run("Logged", guardKey = "log_supp_${sup.id}") { repo.logIntake(SupplementIntake(supplementId = sup.id, epochDay = Dates.today(), amount = sup.servingSize)) } }, Modifier.weight(1f))
            SecondaryButton("New pack", { buying = true }, Modifier.weight(1f))
        }
        SecondaryButton(if (left == null) "Enter how much I have" else "Correct amount left", { counting = true }, Modifier.fillMaxWidth())
        ItemSchedulesSection(
            itemType = "supplement",
            itemId = sup.id,
            emptyHint = "Add morning, post-workout, or dinner reminder times for ${sup.name}.",
        )
        SectionTitle("Stock added")
        if (purchases.isEmpty()) Text("Nothing added yet.", color = FD.TextFaint)
        purchases.forEach { p ->
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Dates.fmtDay(p.purchaseEpochDay), style = MaterialTheme.typography.bodyMedium)
                    Text((if (p.quantity < 0) "Corrected: " else "") + "${p.quantity.exact()} ${sup.servingUnit}" + (p.cost?.let { " · $currency${it.fmt0()}" } ?: "") + (p.expiryEpochDay?.let { " · exp ${Dates.fmtShort(it)}" } ?: ""), style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
                ConfirmDeleteButton("this stock entry", { actions.run("Stock entry removed") { repo.supplementDao.deletePurchase(p) } }, icon = Icons.Default.Close)
            }
        }
        SectionTitle("Recent intake")
        intake.take(20).forEach { i ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${Dates.fmtDow(i.epochDay)} ${Dates.fmtTime(i.timestamp)}", Modifier.weight(1f), color = FD.TextMuted); Text("${i.amount.exact()} ${sup.servingUnit}")
                ConfirmDeleteButton("this dose", { actions.run { repo.deleteIntake(i) }; actions.undoable("Dose removed") { repo.logIntake(i.copy(id = 0), again = true) } }, icon = Icons.Default.Close)
            }
        }
    }
    if (editing) SupplementDialog(sup, { editing = false }) { u, _ -> actions.run("Saved", onDone = { editing = false; refresh++ }) { repo.saveSupplement(u) } }
    if (deleting) ConfirmDialog("Delete supplement?", "Its stock, intake history, and reminders will also be deleted.", "Delete", {
        actions.run("Deleted", onDone = back) {
            repo.medicalDao.enabledSchedules().filter { it.itemType == "supplement" && it.itemId == sup.id }
                .forEach { com.fitdecoded.india.notify.MedReminders.cancel(ctx, it.id) }
            repo.deleteSupplement(sup)
        }
    }, { deleting = false }, destructive = true)
    if (counting) {
        var now by remember { mutableStateOf(left?.coerceAtLeast(0.0)?.exact() ?: "") }
        FDDialog("How much is left?", { counting = false }, "Save", confirmEnabled = now.toDoubleOrNull() != null, onConfirm = {
            actions.run("Amount saved", guardKey = "count_supp_${sup.id}", onDone = { counting = false }) { repo.setSupplementLeft(sup.id, now.toDoubleOrNull() ?: 0.0) }
        }) {
            NumberField(now, { now = it }, "Amount left now", Modifier.fillMaxWidth(), sup.servingUnit, supportingText = "Doses you log after this are subtracted.")
        }
    }
    if (buying) {
        // The same size as the last pack, which is what most people reorder.
        var qty by remember { mutableStateOf(purchases.filter { it.quantity > 0 }.maxByOrNull { it.id }?.quantity?.exact() ?: "") }; var cost by remember { mutableStateOf("") }
        var expiryDay by remember { mutableStateOf<Long?>(Dates.date(Dates.today()).plusMonths(12).toEpochDay()) }
        var pickingExpiry by remember { mutableStateOf(false) }
        FDDialog("Add new pack", { buying = false }, "Save", confirmEnabled = (qty.toDoubleOrNull() ?: 0.0) > 0, onConfirm = {
            actions.run("New pack added", guardKey = "add_purchase_${sup.id}", onDone = { buying = false }) {
                repo.addPurchase(SupplementPurchase(supplementId = sup.id, purchaseEpochDay = Dates.today(), cost = cost.toDoubleOrNull(), quantity = qty.toDoubleOrNull() ?: 0.0, expiryEpochDay = expiryDay))
            }
        }) {
            NumberField(qty, { qty = it }, "Amount in the pack", Modifier.fillMaxWidth(), sup.servingUnit, supportingText = "Added to what you have left.")
            NumberField(cost, { cost = it }, "Cost (optional)", Modifier.fillMaxWidth(), currency)
            Row(Modifier.horizontalScrollSafe(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val t = Dates.today()
                FDChip("No expiry", expiryDay == null) { expiryDay = null }
                FDChip("6m", expiryDay == Dates.date(t).plusMonths(6).toEpochDay()) { expiryDay = Dates.date(t).plusMonths(6).toEpochDay() }
                FDChip("12m", expiryDay == Dates.date(t).plusMonths(12).toEpochDay()) { expiryDay = Dates.date(t).plusMonths(12).toEpochDay() }
                FDChip(expiryDay?.let { Dates.fmtShort(it) } ?: "Pick date", false) { pickingExpiry = true }
            }
        }
        if (pickingExpiry) FDDatePickerDialog(expiryDay ?: Dates.date(Dates.today()).plusMonths(12).toEpochDay(), allowFuture = true, onSelect = { expiryDay = it; pickingExpiry = false }, onDismiss = { pickingExpiry = false })
    }
}

@Composable
fun ChallengesScreen(nav: (String) -> Unit, back: () -> Unit) {
    val c = LocalContext.current.container
    val actions = rememberActions()
    val challenges by c.repo.habitDao.observeChallenges().collectAsStateWithLifecycle(emptyList())
    var progress by remember { mutableStateOf<Map<Long, Analytics.ChallengeProgress>>(emptyMap()) }
    var todayHabits by remember { mutableStateOf<Map<HabitType, Boolean>>(emptyMap()) }
    var refresh by remember { mutableIntStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Challenge?>(null) }
    val settings by c.settings.settings.collectAsStateWithLifecycle(null)
    val isPro = com.fitdecoded.india.ui.screens.pro.rememberIsPro()
    LaunchedEffect(challenges, refresh) {
        val a = Analytics(c.repo)
        progress = challenges.associate { it.id to a.challengeProgress(it) }
        todayHabits = a.habitsForDay(Dates.today())
    }
    ScreenScaffold("Challenges & habits", back) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_fasting_habits,
            title = if (challenges.isEmpty()) "Start a challenge" else "${challenges.size} challenge" + (if (challenges.size == 1) "" else "s") + " on",
            subtitle = "30, 60 or 100 days. Most habits tick themselves",
            badge = "Challenges",
            height = 100.dp,
        )
        PrimaryButton("New challenge", { creating = true }, Modifier.fillMaxWidth(), icon = Icons.Default.Add)
        if (challenges.isEmpty()) EmptyState(Icons.Default.EmojiEvents, "No challenges", "Start a 30, 60 or 100-day transformation challenge.")
        challenges.forEach { ch ->
            val p = progress[ch.id]
            FDCard(padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(ch.name, style = MaterialTheme.typography.titleMedium)
                        Text(ch.habits.split(",").mapNotNull { HabitType.of(it) }.joinToString { it.label }, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                    IconButton({ deleting = ch }) { Icon(Icons.Default.DeleteOutline, "Delete challenge", tint = FD.TextFaint) }
                }
                if (p != null) {
                    KpiRow(4, Modifier.padding(vertical = 8.dp)) {
                        StatTile("Day", "${p.dayNumber}/${ch.durationDays}", Modifier); StatTile("Completed", "${p.completedDays}", Modifier, "days")
                        StatTile("Streak", "${p.currentStreak}", Modifier, accent = FD.Accent); StatTile("Best", "${p.bestStreak}", Modifier)
                    }
                    // Consistency grid: green = all habits done, red = missed, grey = upcoming.
                    p.grid.chunked(15).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(vertical = 1.5.dp)) {
                            row.forEach { d -> Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(when (d) { true -> FD.Accent; false -> FD.Error.copy(alpha = 0.5f); null -> FD.Border })) }
                        }
                    }
                }
                val s = settings
                if (s != null && ch.isActive) {
                    val linked = s.transformation?.challengeId == ch.id
                    val daysLeft = Transformation.daysLeft(ch.startEpochDay, ch.durationDays, Dates.today())
                    if (linked || daysLeft >= Transformation.MIN_DAYS) {
                        Spacer(Modifier.height(10.dp))
                        if (linked) SecondaryButton("Workout & meal plan", { nav(R.TRANSFORMATION) }, Modifier.fillMaxWidth(), icon = Icons.Default.AutoAwesome)
                        else SecondaryButton("Make workout & meal plan with AI" + if (isPro) "" else " · PRO", { nav(R.challengePlans(ch.id)) }, Modifier.fillMaxWidth(), icon = Icons.Default.AutoAwesome)
                    }
                }
            }
        }
        com.fitdecoded.india.ui.screens.home.rememberRewards(listOf(refresh, progress))?.let { com.fitdecoded.india.ui.screens.home.RewardsCard(it) }
        com.fitdecoded.india.ui.screens.home.DailyChallengeCard()
        SectionTitle("Today's habits")
        FDCard {
            HabitType.entries.forEach { h ->
                val done = todayHabits[h] == true
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, null, tint = if (done) FD.Accent else FD.TextFaint)
                    Spacer(Modifier.width(10.dp)); Text(h.label, Modifier.weight(1f))
                    if (h == HabitType.WORKOUT || h == HabitType.MEASUREMENT) TextButton({ actions.run(onDone = { refresh++ }) { repo.setHabit(Dates.today(), h.name, !done) } }) { Text(if (done) "Undo" else "Mark", color = FD.Accent) }
                    else Text("auto", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
                }
            }
            Text("Most habits tick automatically from what you log. Missed days never erase past progress.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
        }
    }
    if (creating) {
        var name by remember { mutableStateOf("30-day challenge") }; var daysStr by remember { mutableStateOf("30") }
        // On by default for Pro. Off for free users, who can still run any challenge with their own plans.
        var withAi by remember { mutableStateOf(isPro) }
        // An AI plan has rest days, so a daily workout habit would mark them as missed.
        var habits by remember { mutableStateOf(setOf(HabitType.NUTRITION_LOGGED, HabitType.WATER_TARGET) + if (isPro) emptySet() else setOf(HabitType.WORKOUT)) }
        val daysVal = daysStr.toIntOrNull() ?: 0
        FDDialog("New challenge", { creating = false }, if (withAi) "Next" else "Start",
            confirmEnabled = name.isNotBlank() && daysVal in (if (withAi) Transformation.MIN_DAYS else 1)..365 && habits.isNotEmpty(), onConfirm = {
            if (withAi) {
                creating = false
                nav(R.newChallengePlans(daysVal, name.trim(), habits.joinToString(",") { it.name }))
            } else actions.run("Challenge started", guardKey = "start_challenge", onDone = { creating = false }) {
                repo.startChallenge(Challenge(name = name.trim(), durationDays = daysVal, startEpochDay = Dates.today(), habits = habits.joinToString(",") { it.name }))
            }
        }) {
            ChoiceChips(listOf(30, 60, 100), daysVal.takeIf { it in listOf(30, 60, 100) }, { "$it days" }, {
                daysStr = "$it"; name = "$it-day ${if (it == 100) "transformation" else "challenge"}"
            })
            TextInput(name, { name = it }, "Name")
            NumberField(daysStr, { daysStr = it }, "Custom length (${if (withAi) Transformation.MIN_DAYS else 1}–365 days)", decimal = false)
            FDSwitchRow("Workout & meal plan made with AI" + if (isPro) "" else " · PRO", withAi, { on ->
                withAi = on
                habits = if (on) habits - HabitType.WORKOUT else habits + HabitType.WORKOUT
            }, subtitle = if (withAi) "Next, choose your goal and training days" else "Off: the challenge only tracks your habits")
            Text("Daily habits to complete", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
            MultiChips(HabitType.entries, habits, { it.label }, { h -> habits = if (h in habits) habits - h else habits + h })
        }
    }
    deleting?.let { ch -> ConfirmDialog("Delete challenge?", "\"${ch.name}\" will be removed. Your logged data stays.", "Delete", { actions.run("Deleted") { repo.habitDao.deleteChallenge(ch) } }, { deleting = null }, destructive = true) }
}

@Composable
fun CoachChatScreen(nav: (String) -> Unit, back: () -> Unit, initial: String = "") {
    val c = LocalContext.current.container
    val actions = rememberActions()
    val scope = rememberCoroutineScope()
    val savedMsgs by c.repo.habitDao.observeCoachMessages().collectAsStateWithLifecycle(emptyList())
    var input by remember { mutableStateOf(initial) }
    var busy by remember { mutableStateOf(false) }
    var availability by remember { mutableStateOf<AiService.Availability?>(null) }
    var askAiConsent by remember { mutableStateOf(false) }
    if (askAiConsent) AiConsentDialog({ askAiConsent = false }) { scope.launch { availability = c.ai.availability() } }
    var confirmingClear by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) { availability = c.ai.availability() }
    LaunchedEffect(savedMsgs.size) {
        if (savedMsgs.isNotEmpty()) listState.animateScrollToItem(savedMsgs.size)
    }

    fun ask(q: String) {
        if (q.isBlank() || busy) return
        val trimmed = q.trim()
        input = ""
        busy = true
        scope.launch {
            val history = c.repo.habitDao.recentCoachMessages(8).reversed()
            c.repo.habitDao.insertCoachMessage(CoachMessage(isUser = true, text = trimmed))
            val ans = runCatching { c.ai.ask(trimmed, history) }
                .getOrElse { AiService.CoachAnswer("Sorry, I couldn't answer that: ${friendlyMessage(it)}", "error") }
            c.repo.habitDao.insertCoachMessage(
                CoachMessage(
                    isUser = false,
                    text = ans.text,
                    source = ans.source,
                    actionJson = ans.action?.encode(),
                ),
            )
            c.repo.habitDao.insertRecommendation(
                AiRecommendation(kind = "coach_answer", title = trimmed.take(80), body = ans.text, explanation = "", source = ans.source),
            )
            busy = false
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) input = spoken
        }
    }

    Scaffold(
        topBar = {
            FDTopBar("AI coach", back) {
                if (savedMsgs.isNotEmpty()) {
                    IconButton({ confirmingClear = true }) { Icon(Icons.Default.DeleteSweep, "Clear chat") }
                }
                IconButton({ nav(R.CARE) }) { Icon(Icons.Default.LocalHospital, "Health & first aid") }
                IconButton({ nav(R.AI_SETTINGS) }) { Icon(Icons.Default.Settings, "AI settings") }
            }
        },
        containerColor = FD.Clear,
        bottomBar = {
            Row(Modifier.fillMaxWidth().background(FD.BgSecondary).padding(12.dp).navigationBarsPadding().imePadding(), verticalAlignment = Alignment.CenterVertically) {
                IconButton({
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask your coach…")
                    }
                    runCatching { voiceLauncher.launch(intent) }.onFailure { actions.toast("Voice input not available on this phone") }
                }) { Icon(Icons.Default.Mic, "Voice question", tint = FD.Accent) }
                OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("Ask about training, food or say 'log 500ml water'…") }, colors = fieldColors(), maxLines = 4)
                IconButton({ ask(input) }, enabled = input.isNotBlank() && !busy) { Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = FD.Accent) }
            }
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                FDHeroBanner(
                    imageRes = AppR.drawable.hero_coach_ai,
                    title = "Ask your trainer & dietitian",
                    subtitle = "Answers use your own workouts, meals and sleep",
                    badge = "AI coach",
                    height = 104.dp,
                )
            }
            item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { com.fitdecoded.india.ui.screens.pro.AiCreditChip(nav) } }
            item {
                val note = when (val a = availability) {
                    is AiService.Availability.Ready -> "Using ${a.provider.label}. Answers are grounded in your data and recent chat."
                    is AiService.Availability.NeedsConsent -> "AI answers are off, so the offline coach is answering for now."
                    else -> "Offline coach: answers questions from your data and lets you confirm quick logs."
                }
                Disclaimer("$note AI-generated answers may be wrong or incomplete. Check important advice with a qualified professional. This app does not replace a doctor, registered dietitian or qualified fitness trainer.")
                if (availability is AiService.Availability.NeedsConsent) PrimaryButton("Turn on AI answers", { askAiConsent = true }, Modifier.fillMaxWidth(), icon = Icons.Default.AutoAwesome)
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                    Surface(color = FD.Card, shape = RoundedCornerShape(16.dp), modifier = Modifier.widthIn(max = 320.dp)) {
                        Text(
                            "Hi! I'm your personal coach: trainer, dietitian and health helper in one. Ask what to train, what to eat, or say e.g. \"log 500ml water\" and confirm to save.",
                            color = FD.Text,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }
            items(savedMsgs, key = { it.id }) { m ->
                val action = remember(m.actionJson) { AiService.CoachAction.decode(m.actionJson) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.isUser) Arrangement.End else Arrangement.Start) {
                    Surface(color = if (m.isUser) FD.Accent else FD.Card, shape = RoundedCornerShape(16.dp), modifier = Modifier.widthIn(max = 320.dp)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (m.isUser || m.source == "offline") Text(m.text, color = if (m.isUser) FD.OnAccent else FD.Text)
                            else androidx.compose.material3.Text(remember(m.text) { aiStyled(m.text) }, color = FD.Text)
                            if (!m.isUser && action != null) {
                                if (m.actionApplied) {
                                    Badge("Applied: ${action.label}", FD.Success)
                                } else {
                                    PrimaryButton("Confirm · ${action.label}", {
                                        actions.run(action.label) {
                                            when (action.kind) {
                                                "water" -> repo.addWater(action.amount.toInt())
                                                "weight" -> {
                                                    val res = repo.addWeight(WeightEntry(weightKg = action.amount, epochDay = Dates.today(), timestamp = System.currentTimeMillis(), source = "manual", notes = "Via AI Coach"))
                                                    if (res is FitRepository.SaveResult.BigChange) {
                                                        actions.toast("That's a big change from your last weigh-in. Add it in the Weight log to confirm it")
                                                        return@run
                                                    }
                                                    if (res is FitRepository.SaveResult.PossibleDuplicate) {
                                                        actions.toast("Close weigh-in already exists today; update it in Weight log")
                                                        return@run
                                                    }
                                                }
                                                "food" -> {
                                                    val foods = repo.foodDao.allFoods()
                                                    val parsed = MealTextParser.parse(action.query, foods)
                                                    if (parsed.matched.isEmpty()) {
                                                        actions.toast("No food match found; add it from the Food page")
                                                        return@run
                                                    }
                                                    val items = parsed.matched.map { repo.itemFor(it.food, it.grams, it.servingLabel) }
                                                    repo.addToMeal(Dates.today(), com.fitdecoded.india.ui.screens.home.defaultMeal().name, "", items)
                                                }
                                                "nav" -> {
                                                    repo.habitDao.markCoachActionApplied(m.id)
                                                    when (action.query) {
                                                        "breathwork" -> if (!com.fitdecoded.india.LaunchFeatures.hides(R.BREATHWORK)) nav(R.BREATHWORK)
                                                        "biomarkers" -> nav(R.BIOMARKERS)
                                                    }
                                                    return@run
                                                }
                                            }
                                            repo.habitDao.markCoachActionApplied(m.id)
                                        }
                                    }, Modifier.fillMaxWidth())
                                }
                            }
                            if (!m.isUser && m.source.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (m.source == "offline") "offline coach" else "AI-generated · ${m.source} · may be wrong", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
                                // AI answers can be reported (Google Play AI-generated content policy).
                                if (m.source != "offline") com.fitdecoded.india.ui.components.AiReportButton("coach", m.text)
                            }
                        }
                    }
                }
            }
            if (busy) item { InlineLoader() }
            if (savedMsgs.isEmpty()) item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "Trainer" to listOf("What should I train today?", "Which muscle groups have I neglected?", "Compare my last four weeks of workouts."),
                        "Dietitian" to listOf("How much protein did I consume today?", "Am I meeting my calorie target?", "Suggest a high-protein meal for my diet."),
                        "Health & Quick Log" to listOf("I have a cold. Can I work out?", "Log 500 ml water", if (com.fitdecoded.india.LaunchFeatures.later()) "Start guided breathwork" else "How well did I sleep this week?"),
                        "Progress" to listOf("Am I progressing in weight?", "Summarise my fitness progress."),
                    ).forEach { (title, qs) ->
                        Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = FD.Accent, modifier = Modifier.padding(top = 4.dp))
                        qs.forEach { q -> SecondaryButton(q, { ask(q) }, Modifier.fillMaxWidth()) }
                    }
                }
            }
        }
    }
    if (confirmingClear) {
        ConfirmDialog("Clear conversation?", "Removes saved coach chat messages on this device.", "Clear",
            { actions.run("Chat cleared", onDone = { confirmingClear = false }) { repo.habitDao.clearCoachMessages() } },
            { confirmingClear = false }, destructive = true)
    }
}

/** An AI answer without Markdown marks, with its bold parts in bold. */
private fun aiStyled(raw: String): androidx.compose.ui.text.AnnotatedString {
    val s = com.fitdecoded.india.domain.AiText.parse(raw)
    return androidx.compose.ui.text.AnnotatedString(s.text, s.bold.map { androidx.compose.ui.text.AnnotatedString.Range(androidx.compose.ui.text.SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), it.first, it.last + 1) })
}
