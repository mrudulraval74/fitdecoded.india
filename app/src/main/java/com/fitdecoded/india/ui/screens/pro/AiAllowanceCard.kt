package com.fitdecoded.india.ui.screens.pro

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.owner.OwnerSync
import com.fitdecoded.india.ui.components.FDCard
import com.fitdecoded.india.ui.components.KeyValue
import com.fitdecoded.india.ui.components.SecondaryButton
import com.fitdecoded.india.ui.components.glass
import com.fitdecoded.india.ui.nav.R
import com.fitdecoded.india.ui.theme.FD

/**
 * "₹X AI left this month" with a bar, from the account's AI allowance on the server. Shows nothing until the server
 * has said (offline, or before the first sync), so it never shows a made-up number.
 */
@Composable
fun AiAllowanceCard(modifier: Modifier = Modifier) {
    val c = LocalContext.current.container
    val allowance by c.owner.aiAllowance.collectAsStateWithLifecycle()
    val a = allowance ?: return
    FDCard(padding = 14.dp, modifier = modifier) {
        Text(a.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { a.fractionLeft },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = if (a.fractionLeft > 0.2f) FD.Accent else FD.Warning,
            trackColor = FD.Border,
        )
        Spacer(Modifier.height(6.dp))
        Text(allowanceNote(a), style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
    }
}

/**
 * "AI credit · ₹32.50 left ▾": one slim row that opens to show what's left, what's used and when it refills, for free,
 * trial and Pro accounts alike. Free accounts have their own allowance, for the AI outside Pro (see [aiUseNote]).
 * Hidden while the owner has AI switched off.
 */
@Composable
fun AiCreditDropdown(nav: (String) -> Unit, modifier: Modifier = Modifier) {
    val owner = LocalContext.current.container.owner
    val allowance by owner.aiAllowance.collectAsStateWithLifecycle()
    val remote by owner.state.collectAsStateWithLifecycle()
    if (!owner.configured || !remote.aiEnabled || remote.blocked) return
    AiCreditPanel(allowance, onPlans = { nav(R.PAYWALL) }, modifier = modifier)
}

@Composable
internal fun AiCreditPanel(a: OwnerSync.AiAllowance?, onPlans: () -> Unit, modifier: Modifier = Modifier, startOpen: Boolean = false) {
    var open by rememberSaveable { mutableStateOf(startOpen) }
    val tone = if (a == null || a.fractionLeft > 0.2f) FD.Accent else FD.Warning
    Column(modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).animateContentSize()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = if (open) "Hide AI credit" else "Show AI credit") { open = !open }
                .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.AutoAwesome, null, tint = FD.Accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text("AI credit", style = MaterialTheme.typography.titleSmall, color = FD.Text, modifier = Modifier.weight(1f))
            if (a != null) Text("${rupees(a.leftInr)} left", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = tone)
            Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = FD.TextMuted, modifier = Modifier.padding(start = 4.dp).size(22.dp))
        }
        if (open) Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
            if (a == null) {
                Text("Your AI credit shows here once the app has connected to the internet.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                return@Column
            }
            LinearProgressIndicator(progress = { a.fractionLeft }, modifier = Modifier.fillMaxWidth().height(8.dp), color = tone, trackColor = FD.Border)
            Spacer(Modifier.height(8.dp))
            KeyValue("Plan", planName(a))
            KeyValue("Total credit", rupees(a.limitInr) + when (a.period) { "week" -> " a week"; "trial" -> " for the trial"; else -> " a month" })
            KeyValue("Used so far", rupees(a.usedInr))
            KeyValue("Left", rupees(a.leftInr))
            Spacer(Modifier.height(6.dp))
            Text(allowanceNote(a), style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            aiUseNote(a)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 4.dp)) }
            if (a.tier == "free" || a.tier == "trial") {
                Spacer(Modifier.height(10.dp))
                SecondaryButton("See Pro plans", onPlans, Modifier.fillMaxWidth())
            }
        }
    }
}

internal fun planName(a: OwnerSync.AiAllowance): String = when (a.tier) { "trial" -> "Free trial"; "weekly" -> "Pro (weekly)"; "paid" -> "Pro"; else -> "Free" }

/** What a free account can spend its credit on: most AI needs Pro, but these two don't. */
internal fun aiUseNote(a: OwnerSync.AiAllowance): String? =
    if (a.tier == "free") "On Free, use it to estimate a food that isn't in search, or to fill in a medicine from a photo." else null

private fun rupees(v: Double) = if (v == Math.floor(v)) "₹${v.toLong()}" else "₹" + String.format(java.util.Locale.US, "%.2f", v)

/** The line under the bar: what happens when it runs out, and when it refills. */
internal fun allowanceNote(a: OwnerSync.AiAllowance): String {
    val resets = a.resetsAt?.let { java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(java.util.Date(it)) }
    val paid = a.tier == "paid" || a.tier == "weekly"
    return when {
        a.cheapMode -> "Used up, so AI is on a lighter model" + (resets?.let { " until it refills on $it." } ?: ".")
        a.leftInr <= 0 && a.tier == "trial" -> "Your trial's AI is used up. Pick a plan to keep using AI."
        a.leftInr <= 0 -> "Used up. AI comes back" + (resets?.let { " on $it." } ?: " next month.")
        paid -> "Refills" + (resets?.let { " on $it" } ?: "") + ". If it runs out, AI keeps working on a lighter model."
        a.tier == "trial" -> "For your whole trial. Each AI answer uses a little."
        else -> "Free AI for this month" + (resets?.let { ", refills on $it." } ?: ".") + " Pro gives you more."
    }
}

/** The owner's allowance amounts (console › AI › allowance), with the built-in defaults. */
internal fun allowanceAmounts(config: kotlinx.serialization.json.JsonObject): Map<String, Double> {
    val o = config["ai.allowance_inr"] as? kotlinx.serialization.json.JsonObject
    val defaults = mapOf("trial" to 3.0, "free" to 5.0, "weekly" to 10.0, "paid" to 40.0)
    return defaults.mapValues { (k, d) -> (o?.get(k) as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.takeIf { it >= 0 } ?: d }
}

/** The paywall's line about AI: "₹40 of AI each month on every plan (₹10 a week on Weekly)…". */
internal fun allowancePerk(config: kotlinx.serialization.json.JsonObject): String {
    val a = allowanceAmounts(config)
    return "AI is included: ${rupees(a.getValue("paid"))} of AI each month on every plan (${rupees(a.getValue("weekly"))} a week on Weekly). " +
        "If it runs out, AI keeps working on a lighter model until it refills."
}
