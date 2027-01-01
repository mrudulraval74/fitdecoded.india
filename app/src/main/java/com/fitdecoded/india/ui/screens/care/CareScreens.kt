package com.fitdecoded.india.ui.screens.care

import com.fitdecoded.india.ui.i18n.Text
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.R as AppR
import com.fitdecoded.india.container
import com.fitdecoded.india.domain.CareGuide
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.screens.lifestyle.MedicalIdSummaryCard
import com.fitdecoded.india.ui.theme.FD

/** Opens the dialer with the number filled in (the user presses call; no permission needed). */
fun dial(ctx: android.content.Context, number: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun groupIcon(g: CareGuide.Group): ImageVector = when (g) {
    CareGuide.Group.EMERGENCY -> Icons.Default.LocalHospital
    CareGuide.Group.INJURY -> Icons.Default.Healing
    CareGuide.Group.ILLNESS -> Icons.Default.Thermostat
    CareGuide.Group.TRAINING -> Icons.Default.FitnessCenter
}

@Composable
fun EmergencyBar() {
    val ctx = LocalContext.current
    FDCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Emergency, null, tint = FD.Error)
            Spacer(Modifier.width(10.dp))
            Text("In an emergency, call first", style = MaterialTheme.typography.titleSmall, color = FD.Error)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CareGuide.HELPLINES.forEach { h ->
                Button({ dial(ctx, h.number) }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 2.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (h.number == "14416") FD.BgSecondary else FD.ErrorFill, contentColor = if (h.number == "14416") FD.Text else FD.OnErrorFill)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(h.number, style = MaterialTheme.typography.titleMedium)
                        com.fitdecoded.india.ui.i18n.FitText(h.name, 12.sp, style = MaterialTheme.typography.labelSmall, minSize = 9.5f)
                    }
                }
            }
        }
    }
}

/** Health & first-aid hub: emergency numbers, search by symptom, and guides grouped by type. */
@Composable
fun CareScreen(nav: (String) -> Unit, back: () -> Unit) {
    val repo = LocalContext.current.container.repo
    val medProfile by repo.medicalProfile.collectAsStateWithLifecycle(null)
    val userProfile by repo.profile.collectAsStateWithLifecycle(null)
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<CareGuide.Group?>(null) }
    ScreenScaffold("Health & first aid", back, contentModifier = Modifier.swipeTabs(listOf<CareGuide.Group?>(null) + CareGuide.Group.entries, group) { group = it }) {
        FDHeroBanner(
            imageRes = AppR.drawable.hero_health_wellness,
            title = "Help when it matters",
            subtitle = "First aid, helplines and your Medical ID, even offline",
            badge = "First aid",
            height = 104.dp,
        )
        EmergencyBar()
        MedicalIdSummaryCard(medProfile, userProfile?.allergies.orEmpty(), onEdit = { nav(R.MEDICAL_PROFILE) }, compactActionLabel = "Set up Medical ID & ICE")
        FDCard(onClick = { nav(R.MEDICATIONS) }, padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Vaccines, null, tint = FD.Accent)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Medications & dose schedule", style = MaterialTheme.typography.titleSmall)
                    Text("View prescriptions, stock & timed medication reminders.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
                Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
            }
        }
        FDCard(onClick = { nav(R.coachChat("")) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.Chat, null, tint = FD.Accent)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Ask your AI coach about a symptom", style = MaterialTheme.typography.titleSmall)
                    Text("Describe how you feel; it suggests safe self-care and when to see a doctor.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                }
                Icon(Icons.Default.ChevronRight, null, tint = FD.TextFaint)
            }
        }
        TextInput(query, { query = it }, "Search a symptom, e.g. fever, cut, cramp")
        ChoiceChips(listOf<CareGuide.Group?>(null) + CareGuide.Group.entries, group, { it?.label ?: "All" }, { group = it })
        val list = CareGuide.search(query).filter { group == null || it.group == group }
        if (list.isEmpty()) EmptyState(Icons.Default.SearchOff, "Nothing found", "Try another word, or ask the AI coach.")
        val grouped = if (query.isBlank()) list.groupBy { it.group } else mapOf<CareGuide.Group?, List<CareGuide.Topic>>(null to list)
        grouped.forEach { (g, topics) ->
            if (g != null) SectionTitle(g.label)
            topics.forEach { t ->
                FDCard(onClick = { nav(R.careTopic(t.id)) }, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(groupIcon(t.group), null, tint = if (t.emergency) FD.Error else FD.Accent)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.title, style = MaterialTheme.typography.titleSmall)
                            Text(t.summary, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                        }
                    }
                }
            }
        }
        Disclaimer("General first-aid and self-care information, not a diagnosis or a substitute for a doctor. If you're unsure or it's getting worse, see a doctor.")
    }
}

@Composable
fun CareTopicScreen(id: String, nav: (String) -> Unit, back: () -> Unit) {
    val t = CareGuide.byId(id)
    var english by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    fun shown(s: String) = if (english) com.fitdecoded.india.ui.i18n.Phrases.keep(s) else s
    ScreenScaffold(t?.title ?: "Health", back) {
        if (t == null) { EmptyState(Icons.Default.SearchOff, "Guide not found", ""); return@ScreenScaffold }
        if (t.emergency) EmergencyBar()
        FDCard { Text(t.summary, style = MaterialTheme.typography.bodyLarge) }
        SectionTitle(if (t.emergency) "Do this now" else "What to do")
        FDCard { t.steps.forEachIndexed { i, s -> Row(Modifier.padding(vertical = 4.dp)) { Text("${i + 1}.", color = FD.Accent, modifier = Modifier.width(24.dp)); Text(shown(s)) } } }
        if (com.fitdecoded.india.ui.i18n.Translator.lang != com.fitdecoded.india.ui.i18n.Translator.Lang.EN) {
            // The phone translates these steps by itself and nobody has read every sentence, so the original is one tap away.
            Disclaimer("These steps are translated automatically. If a step isn't clear, read it in English or call 112.")
            SecondaryButton(if (english) "Show the translation" else "Read in English", { english = !english }, Modifier.fillMaxWidth(), icon = Icons.Default.Translate)
        }
        if (t.avoid.isNotEmpty()) {
            SectionTitle("Avoid")
            FDCard { t.avoid.forEach { s -> Row(Modifier.padding(vertical = 4.dp)) { Icon(Icons.Default.Block, null, tint = FD.Warning, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(shown(s)) } } }
        }
        SectionTitle("See a doctor if")
        FDCard { t.doctor.forEach { s -> Row(Modifier.padding(vertical = 4.dp)) { Icon(Icons.Default.LocalHospital, null, tint = FD.Error, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(shown(s)) } } }
        if (!t.emergency) EmergencyBar()
        SecondaryButton("Ask the AI coach about this", { nav(R.coachChat("${t.title}: ")) }, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Filled.Chat)
        Disclaimer("General first-aid information, not medical advice. Medicines: follow the label or a doctor's or pharmacist's advice, and check allergies and other conditions first.")
    }
}
