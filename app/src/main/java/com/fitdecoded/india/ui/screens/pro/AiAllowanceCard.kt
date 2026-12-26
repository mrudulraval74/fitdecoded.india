package com.fitdecoded.india.ui.screens.pro

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    val pro by c.billing.isPro.collectAsStateWithLifecycle()
    val a = allowance?.forPro(pro)?.takeIf(::showsCredit) ?: return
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
        aiUseNote(a)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted, modifier = Modifier.padding(top = 4.dp)) }
        usageLine(a)?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        }
    }
}

/** "Used so far: ₹1.24 · 12 AI answers · 18,400 tokens", or null before the server has sent the totals. */
internal fun usageLine(a: OwnerSync.AiAllowance): String? {
    val spent = a.spentInr ?: return null
    val cost = "₹" + String.format(java.util.Locale.US, "%.2f", spent)
    val parts = mutableListOf("Used so far: $cost")
    a.requests?.let { parts += if (it == 1) "1 AI answer" else "$it AI answers" }
    a.tokens?.let { parts += java.text.NumberFormat.getIntegerInstance(java.util.Locale("en", "IN")).format(it) + " tokens" }
    return parts.joinToString(" · ")
}


/**
 * Small "₹32.50 left ▾" button that opens a small pop-up with what's used, what's left and when it refills, for free,
 * trial and Pro accounts alike. Hidden while the owner has AI switched off, until the server has said, and while the
 * server's answer is for a plan the app no longer has (see [OwnerSync.AiAllowance.forPro]).
 */
@Composable
fun AiCreditChip(nav: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalContext.current.container
    val owner = c.owner
    val pro by c.billing.isPro.collectAsStateWithLifecycle()
    val allowance by owner.aiAllowance.collectAsStateWithLifecycle()
    val remote by owner.state.collectAsStateWithLifecycle()
    if (!owner.configured || !remote.aiEnabled || remote.blocked) return
    allowance?.forPro(pro)?.takeIf(::showsCredit)?.let { AiCreditMenu(it, onPlans = { nav(R.PAYWALL) }, modifier = modifier) }
}

/** AI credit, answers and tokens are shown during the free trial and on Pro, not once the trial is over (free). */
internal fun showsCredit(a: OwnerSync.AiAllowance): Boolean = a.tier != "free"

@Composable
internal fun AiCreditMenu(a: OwnerSync.AiAllowance, onPlans: () -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val tone = if (a.fractionLeft > 0.2f) FD.Accent else FD.Warning
    val small = MaterialTheme.typography.labelMedium
    Box(modifier) {
        Row(
            Modifier.clip(CircleShape).background(FD.BgSecondary)
                .clickable(role = Role.Button, onClickLabel = "Show AI credit") { open = true }
                .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
                .heightIn(min = 32.dp).padding(start = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.AutoAwesome, "AI credit", tint = FD.Accent, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text("${rupees(a.leftInr)} left", style = small, fontWeight = FontWeight.Bold, color = tone)
            Icon(Icons.Default.ExpandMore, null, tint = FD.TextMuted, modifier = Modifier.size(16.dp))
        }
        DropdownMenu(open, { open = false }, containerColor = FD.Panel, shape = RoundedCornerShape(14.dp)) {
            Column(Modifier.width(190.dp).padding(horizontal = 12.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("AI credit · ${planName(a)}", style = small, fontWeight = FontWeight.Bold, color = FD.Text)
                LinearProgressIndicator(progress = { a.fractionLeft }, modifier = Modifier.fillMaxWidth().height(4.dp), color = tone, trackColor = FD.Border)
                Text("${rupees(a.usedInr)} used of ${rupees(a.limitInr)}", style = small, color = FD.TextMuted)
                tokenLine(a)?.let { Text(it, style = small, color = FD.TextMuted) }
                Text(creditNote(a), style = small, color = FD.TextMuted)
                if (a.tier == "free" || a.tier == "trial") Text("See Pro plans", style = small, fontWeight = FontWeight.Bold, color = FD.Accent,
                    modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { open = false; onPlans() }.padding(vertical = 8.dp))
            }
        }
    }
}

/** "12 answers · 18,400 tokens" for the pop-up, once the server has sent the totals. */
internal fun tokenLine(a: OwnerSync.AiAllowance): String? {
    val t = a.tokens ?: return null
    val n = a.requests?.let { if (it == 1) "1 answer · " else "$it answers · " }.orEmpty()
    return n + java.text.NumberFormat.getIntegerInstance(java.util.Locale("en", "IN")).format(t) + " tokens"
}

/** One short line for the pop-up: when the credit refills, or what happens now it's used up. */
internal fun creditNote(a: OwnerSync.AiAllowance): String {
    val on = refillDay(a)
    return when {
        a.cheapMode -> "On a lighter model" + (on?.let { " until $it" } ?: "")
        a.leftInr <= 0 && a.tier == "trial" -> "Used up. Pick a plan"
        a.leftInr <= 0 -> "Used up. Back " + (on?.let { "on $it" } ?: "next month")
        a.tier == "trial" -> "For your whole trial"
        else -> "Refills " + (on?.let { "on $it" } ?: "every ${a.period}")
    }
}

private fun refillDay(a: OwnerSync.AiAllowance): String? =
    a.resetsAt?.let { java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(java.util.Date(it)) }

internal fun planName(a: OwnerSync.AiAllowance): String = when (a.tier) { "trial" -> "Free trial"; "weekly" -> "Pro (weekly)"; "paid" -> "Pro"; else -> "Free" }

/** What a free account can spend its credit on: most AI needs Pro, but these two don't. */
internal fun aiUseNote(a: OwnerSync.AiAllowance): String? =
    if (a.tier == "free") "On Free, use it to estimate a food that isn't in search, or to fill in a medicine from a photo." else null

private fun rupees(v: Double) = if (v == Math.floor(v)) "₹${v.toLong()}" else "₹" + String.format(java.util.Locale.US, "%.2f", v)

/** The line under the bar: what happens when it runs out, and when it refills. */
internal fun allowanceNote(a: OwnerSync.AiAllowance): String {
    val resets = refillDay(a)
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
