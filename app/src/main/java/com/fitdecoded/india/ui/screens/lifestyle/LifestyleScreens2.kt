package com.fitdecoded.india.ui.screens.lifestyle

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.ai.AiService
import com.fitdecoded.india.container
import com.fitdecoded.india.data.db.*
import com.fitdecoded.india.domain.Analytics
import com.fitdecoded.india.domain.HabitType
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.util.Dates
import com.fitdecoded.india.util.fmt0
import com.fitdecoded.india.util.trimmed
import kotlinx.coroutines.launch

val SUPP_CATEGORIES = listOf("whey" to "Whey protein", "creatine" to "Creatine", "mass_gainer" to "Mass gainer", "vitamins" to "Vitamins", "electrolytes" to "Electrolytes", "other" to "Other")

@Composable
fun SupplementsScreen(nav: (String) -> Unit, back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    val list by repo.supplementDao.observeAll().collectAsStateWithLifecycle(emptyList())
    val stock by repo.supplementDao.observeStock().collectAsStateWithLifecycle(emptyList())
    val todayIntake by repo.supplementDao.observeIntakeOn(Dates.today()).collectAsStateWithLifecycle(emptyList())
    var adding by remember { mutableStateOf(false) }
    ScreenScaffold("Supplements", back, fab = {
        ExtendedFloatingActionButton(onClick = { adding = true }, containerColor = FD.Accent, contentColor = FD.OnAccent, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Add") })
    }) {
        Disclaimer("FitDecoded doesn't prescribe supplement doses. Record only what your clinician or the manufacturer's label directs. Supplements aren't a substitute for a balanced diet.")
        if (list.isEmpty()) EmptyState(Icons.Default.Medication, "No supplements", "Track whey, creatine, vitamins and more, with stock and expiry reminders.")
        list.forEach { s ->
            val st = stock.firstOrNull { it.supplementId == s.id }
            val remaining = st?.let { it.purchased - it.consumed }
            val takenToday = todayIntake.filter { it.supplementId == s.id }.sumOf { it.amount }
            FDCard(onClick = { nav(R.supplement(s.id)) }, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.name + if (s.brand.isNotBlank()) " · ${s.brand}" else "", style = MaterialTheme.typography.titleSmall)
                        Text(SUPP_CATEGORIES.toMap()[s.category] ?: s.category, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        Text("Remaining: " + (remaining?.let { "${it.trimmed()} ${s.servingUnit}" } ?: "add a purchase") + " · today: ${takenToday.trimmed()} ${s.servingUnit}", style = MaterialTheme.typography.bodySmall,
                            color = if (remaining != null && remaining <= s.reorderThreshold) FD.Warning else FD.TextMuted)
                    }
                    PrimaryButton("Log", { actions.run("Logged ${s.servingSize.trimmed()} ${s.servingUnit}") { repo.logIntake(SupplementIntake(supplementId = s.id, epochDay = Dates.today(), amount = s.servingSize)) } })
                }
                if (remaining != null && remaining <= s.reorderThreshold) Badge("Reorder soon", FD.Warning)
            }
        }
    }
    if (adding) SupplementDialog(null, { adding = false }) { s -> actions.run("Added", onDone = { adding = false }) { repo.saveSupplement(s) } }
}

@Composable
fun SupplementDialog(existing: Supplement?, onDismiss: () -> Unit, onSave: (Supplement) -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }; var brand by remember { mutableStateOf(existing?.brand ?: "") }
    var cat by remember { mutableStateOf(existing?.category ?: "whey") }; var serving by remember { mutableStateOf(existing?.servingSize?.trimmed() ?: "1") }
    var unit by remember { mutableStateOf(existing?.servingUnit ?: "scoop") }; var dose by remember { mutableStateOf(existing?.userDirectedDose ?: "") }
    var reorder by remember { mutableStateOf(existing?.reorderThreshold?.trimmed() ?: "5") }
    AlertDialog(onDismiss, containerColor = FD.Panel, title = { Text(if (existing == null) "Add supplement" else "Edit supplement") }, text = {
        Column(Modifier.heightIn(max = 480.dp).verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextInput(name, { name = it }, "Product name"); TextInput(brand, { brand = it }, "Brand")
            ChoiceChips(SUPP_CATEGORIES.map { it.first }, cat, { k -> SUPP_CATEGORIES.toMap()[k]!! }, { cat = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { NumberField(serving, { serving = it }, "Serving", Modifier.weight(1f)); TextInput(unit, { unit = it }, "Unit", Modifier.weight(1f)) }
            TextInput(dose, { dose = it }, "Your directed intake (from label/clinician)")
            NumberField(reorder, { reorder = it }, "Reorder when below", Modifier.fillMaxWidth(), unit)
        }
    }, confirmButton = { TextButton({ onSave((existing ?: Supplement(name = "", category = cat, servingSize = 1.0, servingUnit = unit)).copy(name = name.trim(), brand = brand.trim(), category = cat,
        servingSize = serving.toDoubleOrNull() ?: 0.0, servingUnit = unit.ifBlank { "serving" }, userDirectedDose = dose, reorderThreshold = reorder.toDoubleOrNull() ?: 0.0)) }) { Text("Save", color = FD.Accent) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupplementDetailScreen(id: Long, back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val actions = rememberActions()
    var s by remember { mutableStateOf<Supplement?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(id, refresh) { s = repo.supplementDao.get(id) }
    val purchases by repo.supplementDao.observePurchases(id).collectAsStateWithLifecycle(emptyList())
    val intake by repo.supplementDao.observeIntake(id).collectAsStateWithLifecycle(emptyList())
    var editing by remember { mutableStateOf(false) }; var buying by remember { mutableStateOf(false) }; var deleting by remember { mutableStateOf(false) }
    val sup = s ?: return
    val remaining = purchases.sumOf { it.quantity } - intake.sumOf { it.amount }
    ScreenScaffold(sup.name, back, actions = {
        IconButton({ editing = true }) { Icon(Icons.Default.Edit, "Edit") }
        IconButton({ deleting = true }) { Icon(Icons.Default.DeleteOutline, "Delete") }
    }) {
        FDCard {
            KpiRow(2) { StatTile("Remaining", remaining.trimmed(), Modifier, sup.servingUnit, accent = if (remaining <= sup.reorderThreshold) FD.Warning else FD.Text); StatTile("Serving", sup.servingSize.trimmed(), Modifier, sup.servingUnit) }
            if (sup.userDirectedDose.isNotBlank()) Text("Directed intake: ${sup.userDirectedDose}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 8.dp))
            purchases.mapNotNull { it.expiryEpochDay }.minOrNull()?.let { exp ->
                val days = exp - Dates.today()
                Text("Earliest expiry: ${Dates.fmtDay(exp)}" + if (days < 0) " (expired)" else if (days < 30) " (in $days days)" else "", color = if (days < 30) FD.Warning else FD.TextMuted, style = MaterialTheme.typography.bodySmall)
            }
            val totalCost = purchases.mapNotNull { it.cost }.sum()
            if (totalCost > 0) Text("Total spent: ₹${totalCost.fmt0()}", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Log intake", { actions.run("Logged") { repo.logIntake(SupplementIntake(supplementId = sup.id, epochDay = Dates.today(), amount = sup.servingSize)) } }, Modifier.weight(1f))
            SecondaryButton("Add purchase", { buying = true }, Modifier.weight(1f))
        }
        SectionTitle("Purchases")
        if (purchases.isEmpty()) Text("Add a purchase to track stock.", color = FD.TextFaint)
        purchases.forEach { p -> KeyValue(Dates.fmtDay(p.purchaseEpochDay), "${p.quantity.trimmed()} ${sup.servingUnit}" + (p.cost?.let { " · ₹${it.fmt0()}" } ?: "") + (p.expiryEpochDay?.let { " · exp ${Dates.fmtShort(it)}" } ?: "")) }
        SectionTitle("Recent intake")
        intake.take(20).forEach { i ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${Dates.fmtDow(i.epochDay)} ${Dates.fmtTime(i.timestamp)}", Modifier.weight(1f), color = FD.TextMuted); Text("${i.amount.trimmed()} ${sup.servingUnit}")
                IconButton({ actions.run { repo.supplementDao.deleteIntake(i) } }) { Icon(Icons.Default.Close, "Remove", tint = FD.TextFaint) }
            }
        }
    }
    if (editing) SupplementDialog(sup, { editing = false }) { u -> actions.run("Saved", onDone = { editing = false; refresh++ }) { repo.saveSupplement(u) } }
    if (deleting) ConfirmDialog("Delete supplement?", "Its purchases and intake history will also be deleted.", "Delete", { actions.run("Deleted", onDone = back) { repo.supplementDao.delete(sup) } }, { deleting = false }, destructive = true)
    if (buying) {
        var qty by remember { mutableStateOf("") }; var cost by remember { mutableStateOf("") }; var expiryMonths by remember { mutableStateOf("12") }
        AlertDialog({ buying = false }, containerColor = FD.Panel, title = { Text("Add purchase") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(qty, { qty = it }, "Quantity", Modifier.fillMaxWidth(), sup.servingUnit)
                NumberField(cost, { cost = it }, "Cost (optional)", Modifier.fillMaxWidth(), "₹")
                NumberField(expiryMonths, { expiryMonths = it }, "Expires in (months, optional)", Modifier.fillMaxWidth(), decimal = false)
            }
        }, confirmButton = { TextButton({
            val today = Dates.today()
            actions.run("Purchase added", onDone = { buying = false }) {
                repo.addPurchase(SupplementPurchase(supplementId = sup.id, purchaseEpochDay = today, cost = cost.toDoubleOrNull(), quantity = qty.toDoubleOrNull() ?: 0.0,
                    expiryEpochDay = expiryMonths.toLongOrNull()?.let { Dates.date(today).plusMonths(it).toEpochDay() }))
            }
        }) { Text("Save", color = FD.Accent) } }, dismissButton = { TextButton({ buying = false }) { Text("Cancel") } })
    }
}

@Composable
fun ChallengesScreen(back: () -> Unit) {
    val c = LocalContext.current.container
    val actions = rememberActions()
    val challenges by c.repo.habitDao.observeChallenges().collectAsStateWithLifecycle(emptyList())
    var progress by remember { mutableStateOf<Map<Long, Analytics.ChallengeProgress>>(emptyMap()) }
    var todayHabits by remember { mutableStateOf<Map<HabitType, Boolean>>(emptyMap()) }
    var refresh by remember { mutableIntStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Challenge?>(null) }
    LaunchedEffect(challenges, refresh) {
        val a = Analytics(c.repo)
        progress = challenges.associate { it.id to a.challengeProgress(it) }
        todayHabits = a.habitsForDay(Dates.today())
    }
    ScreenScaffold("Challenges & habits", back, fab = {
        ExtendedFloatingActionButton(onClick = { creating = true }, containerColor = FD.Accent, contentColor = FD.OnAccent, icon = { Icon(Icons.Default.Add, null) }, text = { Text("New challenge") })
    }) {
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
        SectionTitle("Challenges")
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
            }
        }
    }
    if (creating) {
        var name by remember { mutableStateOf("30-day challenge") }; var days by remember { mutableIntStateOf(30) }
        var habits by remember { mutableStateOf(setOf(HabitType.WORKOUT, HabitType.NUTRITION_LOGGED, HabitType.WATER_TARGET)) }
        AlertDialog({ creating = false }, containerColor = FD.Panel, title = { Text("New challenge") }, text = {
            Column(Modifier.verticalScrollSafe(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChips(listOf(30, 60, 100), days, { "$it days" }, { days = it; name = "$it-day ${if (it == 100) "transformation" else "challenge"}" })
                TextInput(name, { name = it }, "Name")
                NumberField("$days", { days = it.toIntOrNull() ?: days }, "Custom length (days)", decimal = false)
                Text("Daily habits to complete", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                MultiChips(HabitType.entries, habits, { it.label }, { h -> habits = if (h in habits) habits - h else habits + h })
            }
        }, confirmButton = { TextButton({ actions.run("Challenge started", onDone = { creating = false }) { repo.startChallenge(Challenge(name = name.trim(), durationDays = days, startEpochDay = Dates.today(), habits = habits.joinToString(",") { it.name })) } }) { Text("Start", color = FD.Accent) } },
            dismissButton = { TextButton({ creating = false }) { Text("Cancel") } })
    }
    deleting?.let { ch -> ConfirmDialog("Delete challenge?", "\"${ch.name}\" will be removed. Your logged data stays.", "Delete", { actions.run("Deleted") { repo.habitDao.deleteChallenge(ch) } }, { deleting = null }, destructive = true) }
}

data class ChatMsg(val fromUser: Boolean, val text: String, val source: String = "")

@Composable
fun CoachChatScreen(nav: (String) -> Unit, back: () -> Unit, initial: String = "") {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val msgs = remember { mutableStateListOf(ChatMsg(false, "Hi! I'm your personal coach: trainer, dietitian and health helper in one. Ask what to train, what to eat for your goal, or how to handle a cold, a sprain or a sore back. I use the data you've logged, and I'll tell you when it's time to see a doctor.")) }
    var input by remember { mutableStateOf(initial) }
    var busy by remember { mutableStateOf(false) }
    var availability by remember { mutableStateOf<AiService.Availability?>(null) }
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) { availability = c.ai.availability() }
    LaunchedEffect(msgs.size) { listState.animateScrollToItem(msgs.size) }
    fun ask(q: String) {
        if (q.isBlank() || busy) return
        msgs += ChatMsg(true, q); input = ""; busy = true
        scope.launch {
            val ans = runCatching { c.ai.ask(q) }.getOrElse { AiService.CoachAnswer("Sorry, I couldn't answer that: ${friendlyMessage(it)}", "error") }
            msgs += ChatMsg(false, ans.text, ans.source)
            runCatching { c.repo.habitDao.insertRecommendation(AiRecommendation(kind = "coach_answer", title = q.take(80), body = ans.text, explanation = "", source = ans.source)) }
            busy = false
        }
    }
    Scaffold(topBar = { FDTopBar("AI coach", back) { IconButton({ nav(R.CARE) }) { Icon(Icons.Default.LocalHospital, "Health & first aid", tint = FD.Error) }; IconButton({ nav(R.AI_SETTINGS) }) { Icon(Icons.Default.Settings, "AI settings") } } }, containerColor = FD.Clear, bottomBar = {
        Row(Modifier.fillMaxWidth().background(FD.BgSecondary).padding(12.dp).navigationBarsPadding().imePadding(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("Ask about training, food or health…") }, colors = fieldColors(), maxLines = 4)
            IconButton({ ask(input) }, enabled = input.isNotBlank() && !busy) { Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = FD.Accent) }
        }
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                val note = when (val a = availability) {
                    is AiService.Availability.Ready -> "Using ${a.provider.label}. Answers are grounded in your data."
                    is AiService.Availability.NeedsConsent -> "Cloud AI needs your consent (Settings › AI). Using the offline coach meanwhile."
                    else -> "Offline coach: answers common questions from your data. Enable AI in Settings for open-ended questions."
                }
                Disclaimer("$note Not medical advice.")
            }
            items(msgs) { m ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start) {
                    Surface(color = if (m.fromUser) FD.Accent else FD.Card, shape = RoundedCornerShape(16.dp), modifier = Modifier.widthIn(max = 320.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text(m.text, color = if (m.fromUser) FD.OnAccent else FD.Text)
                            if (!m.fromUser && m.source.isNotBlank()) Text(if (m.source == "offline") "offline coach" else m.source, style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
                        }
                    }
                }
            }
            if (busy) item { InlineLoader() }
            if (msgs.size <= 1) item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "Trainer" to listOf("What should I train today?", "Which muscle groups have I neglected?", "Compare my last four weeks of workouts."),
                        "Dietitian" to listOf("How much protein did I consume today?", "Am I meeting my calorie target?", "Suggest a high-protein meal for my diet."),
                        "Health" to listOf("I have a cold. Can I work out?", "My lower back hurts after deadlifts. What should I do?", "I have fever and body ache. What should I do?"),
                        "Progress" to listOf("Am I progressing in weight?", "Summarise my fitness progress."),
                    ).forEach { (title, qs) ->
                        Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = FD.Accent, modifier = Modifier.padding(top = 4.dp))
                        qs.forEach { q -> SecondaryButton(q, { ask(q) }, Modifier.fillMaxWidth()) }
                    }
                }
            }
        }
    }
}
