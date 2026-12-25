package com.fitdecoded.india.ui.screens.pro

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.container
import com.fitdecoded.india.owner.OwnerSync
import com.fitdecoded.india.ui.components.FDCard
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
    // Every AI feature is Pro, so a free user's allowance is nothing they can spend: don't show it.
    if (!pro) return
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
    fun inr(v: Double) = if (v == Math.floor(v)) "₹${v.toLong()}" else "₹" + String.format(java.util.Locale.US, "%.2f", v)
    return "AI is included: ${inr(a.getValue("paid"))} of AI each month on every plan (${inr(a.getValue("weekly"))} a week on Weekly). " +
        "If it runs out, AI keeps working on a lighter model until it refills."
}
