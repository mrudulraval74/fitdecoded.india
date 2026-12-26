package com.fitdecoded.india.ui.screens.pro

import com.fitdecoded.india.ui.i18n.Text
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.BuildConfig
import com.fitdecoded.india.billing.Billing
import com.fitdecoded.india.billing.ProPlans
import com.fitdecoded.india.container
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.theme.FD
import kotlinx.coroutines.launch

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** What a free user can do instead of a locked screen, offered on its paywall. */
class FreeAlternative(val title: String, val text: String, val button: String, val onClick: () -> Unit)

/** Shows [content] when the user has Pro; otherwise the paywall, explaining which [feature] is locked. */
@Composable
fun ProGate(feature: ProPlans.Feature?, onBack: () -> Unit, lockedName: String? = null, free: FreeAlternative? = null, content: @Composable () -> Unit) {
    if (feature == null) { content(); return }
    val billing = LocalContext.current.container.billing
    val pro by billing.isPro.collectAsStateWithLifecycle()
    if (pro) content() else PaywallScreen(onBack, lockedFeature = feature, lockedName = lockedName, free = free)
}

/** FITDECODED Pro plans: weekly ₹30, monthly ₹100, 3 months, 6 months and yearly, bought through Google Play. */
@Composable
fun PaywallScreen(onBack: () -> Unit, lockedFeature: ProPlans.Feature? = null, title: String? = null, lockedName: String? = null, free: FreeAlternative? = null, header: (@Composable ColumnScope.() -> Unit)? = null) {
    val ctx = LocalContext.current
    val billing = ctx.container.billing
    val pro by billing.isPro.collectAsStateWithLifecycle()
    val offers by billing.offers.collectAsStateWithLifecycle()
    val event by billing.events.collectAsStateWithLifecycle()
    val activePlan by billing.activePlan.collectAsStateWithLifecycle()
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    // Test payments and the plan list come from the owner console. Read its state here so the page redraws the
    // moment the settings arrive, and ask for them now if this install has never received them.
    val ownerState by ctx.container.owner.state.collectAsStateWithLifecycle()
    val neverSynced = ctx.container.owner.configured && ownerState.syncedAt == 0L
    fun reload() { ctx.container.ownerSync(); billing.refresh() }
    LaunchedEffect(Unit) { reload() }
    LaunchedEffect(event) {
        when (val e = event) {
            Billing.Event.Purchased -> snackbar.showSnackbar("Welcome to FitDecoded Pro!")
            Billing.Event.Pending -> snackbar.showSnackbar("Payment pending. Pro unlocks as soon as Google Play confirms it.")
            is Billing.Event.Failed -> snackbar.showSnackbar(e.message)
            null -> return@LaunchedEffect
        }
        billing.clearEvent()
    }
    // The plans to list: Play's (or the console's in test mode), or the built-in five while they load.
    val plans = offers.map { it.plan }.ifEmpty { if (billing.testMode) emptyList() else ProPlans.defaults }
    // Savings compare with the monthly plan, or the shortest plan's per-month price if there's no monthly one.
    val monthlyMicros = offers.firstOrNull { it.plan.period == "P1M" }?.priceMicros
        ?: offers.filter { it.plan.months >= 1.0 }.minByOrNull { it.plan.months }?.let { ProPlans.perMonthMicros(it.priceMicros, it.plan) } ?: 0L
    val longest = plans.maxByOrNull { it.months }
    var selectedId by remember { mutableStateOf<String?>(null) }
    val selected = plans.firstOrNull { it.basePlanId == selectedId } ?: longest
    var testCheckout by remember { mutableStateOf<Billing.Offer?>(null) }
    // The in-app free trial. Read on every redraw; isPro changing (trial started) redraws the page.
    val trialUntil = billing.trialUntil
    val trialAvailable = !pro && billing.trialAvailable
    val onTrial = pro && trialUntil != null && activePlan == null && !billing.grantedByOwner

    ScreenScaffold(title ?: if (pro) "FitDecoded Pro" else "Go Pro", onBack, bottomPadding = 32.dp) {
        header?.invoke(this)
        if (billing.testMode) {
            FDBanner("Test payments", "Checkout is simulated for testing. No money is charged and no payment details are collected.", FDBannerTone.WARNING)
        }
        FDCard(padding = 18.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (lockedFeature != null && !pro) Icons.Default.Lock else Icons.Default.WorkspacePremium, null, tint = FD.Accent, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            pro -> "You're on Pro"
                            lockedFeature != null -> "${lockedName ?: lockedFeature.title} is a Pro feature"
                            else -> "Unlock everything FitDecoded does"
                        },
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (onTrial) "Free trial until ${java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(trialUntil!!))}. Pick a plan below to keep Pro after that."
                        else if (trialAvailable) "Try every Pro feature free for ${ProPlans.TRIAL_DAYS} days. No payment details needed, and nothing renews when it ends."
                        else if (pro) activePlan?.let { "Plan: ${it.label}. Thanks for supporting an ad-free, private app." } ?: "Thanks for supporting an ad-free, private app."
                        else offers.minByOrNull { it.priceMicros }?.let { "Plans from ${it.price}. No ads, ever." } ?: "Plans from ${ProPlans.suggestedPrice(ProPlans.Plan.MONTHLY)} a month. No ads, ever.",
                        style = MaterialTheme.typography.bodySmall, color = FD.TextMuted,
                    )
                }
            }
        }

        if (free != null && !pro) FDCard(padding = 14.dp) {
            Text(free.title, style = MaterialTheme.typography.titleSmall)
            Text(free.text, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            Spacer(Modifier.height(8.dp))
            SecondaryButton(free.button, free.onClick, Modifier.fillMaxWidth())
        }

        // How much AI this account has left (Pro, trial and free all have an allowance; the server keeps it).
        if (pro) AiAllowanceCard() // not while selling Pro: credit beside a locked feature reads as if it could be spent there

        SectionTitle("What you get with Pro")
        FDCard(padding = 14.dp) {
            ProPlans.Feature.entries.forEach { f ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Default.CheckCircle, null, tint = if (f == lockedFeature) FD.Accent else FD.Success, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(f.title, style = MaterialTheme.typography.titleSmall, fontWeight = if (f == lockedFeature) FontWeight.Bold else null)
                        Text(f.blurb, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                }
            }
        }
        Text(allowancePerk(ownerState.config),
            style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        Text("Always free: workout, food (including supplements), weight, water, sleep and fasting logs, weight trend and goal date, personal records, daily challenges and habits, first aid, medical ID, medication reminders and local backups.",
            style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)

        if (trialAvailable) {
            var startingTrial by remember { mutableStateOf(false) }
            PrimaryButton(if (startingTrial) "Starting your free trial…" else "Start ${ProPlans.TRIAL_DAYS}-day free trial", {
                startingTrial = true
                scope.launch {
                    // The server allows one trial per phone and account, so it needs a connection.
                    runCatching { ctx.container.owner.startTrial() }
                        .onSuccess { billing.applyTrial(it); snackbar.showSnackbar("Pro is on for ${ProPlans.TRIAL_DAYS} days. Enjoy!") }
                        .onFailure { billing.recompute(); snackbar.showSnackbar(it.message ?: "Couldn't start the free trial. Try again.") }
                    startingTrial = false
                }
            }, Modifier.fillMaxWidth(), enabled = !startingTrial, icon = Icons.Default.WorkspacePremium)
            Text("One free trial per phone. No card or UPI needed.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }

        // On the free trial there's no subscription to cancel, so the plans show to keep Pro afterwards.
        if (pro && !onTrial && billing.testMode) {
            billing.testExpiry?.let { until ->
                Text("Test plan active until ${java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(until))}.",
                    style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            }
            SecondaryButton("Cancel test subscription", { billing.cancelTestPurchase() }, Modifier.fillMaxWidth(), color = FD.Error)
        } else if (pro && !onTrial) {
            SecondaryButton("Cancel subscription", { openUrl(ctx, ProPlans.manageUrl(ctx.packageName)) }, Modifier.fillMaxWidth(), color = FD.Error)
            Text("Opens your subscription in Google Play. After you cancel, Pro stays on until the end of the period you've paid for, then it doesn't renew. Cancelling doesn't refund the current period.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        } else {
            SectionTitle("Choose a plan")
            plans.forEach { plan ->
                val offer = offers.firstOrNull { it.plan.sameAs(plan) }
                val save = offer?.let { ProPlans.savingPercent(it.priceMicros, plan, monthlyMicros) }
                    ?: if (plan.suggestedInr > 0) ProPlans.savingPercent(plan.suggestedInr * 1_000_000L, plan, ProPlans.Plan.MONTHLY.suggestedInr * 1_000_000L) else 0
                PlanRow(
                    plan = plan,
                    price = offer?.price ?: ProPlans.suggestedPrice(plan),
                    perMonth = if (plan.months > 1.0) (offer?.let { ProPlans.formatMicros(ProPlans.perMonthMicros(it.priceMicros, plan), it.currency) }
                        ?: ProPlans.formatMicros(ProPlans.perMonthMicros(plan.suggestedInr * 1_000_000L, plan), "INR")) + "/month" else null,
                    saving = save,
                    selected = plan.sameAs(selected),
                    best = plans.size > 1 && plan.sameAs(longest),
                ) { selectedId = plan.basePlanId }
            }
            if (plans.isEmpty()) Text("No plans are on sale right now. Check back soon.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
            val chosen = offers.firstOrNull { it.plan.sameAs(selected) }
            PrimaryButton(
                when {
                    chosen != null -> "Continue with ${chosen.plan.label} · ${chosen.price}"
                    else -> "Loading plans from Google Play…"
                },
                {
                    if (billing.testMode) testCheckout = chosen
                    else ctx.findActivity()?.let { a -> chosen?.let { billing.buy(a, it) } }
                },
                Modifier.fillMaxWidth(), enabled = chosen != null,
            )
            if (offers.isEmpty()) {
                if (neverSynced) Text("Couldn't reach the FitDecoded server to load plans. Check your internet, then tap retry.",
                    style = MaterialTheme.typography.bodySmall, color = FD.Warning, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                TextButton({ reload() }, Modifier.fillMaxWidth()) { Text("Couldn't load plans? Tap to retry", color = FD.Accent) }
            }
            TextButton({ billing.refresh() }, Modifier.fillMaxWidth()) { Text("Restore purchase", color = FD.TextMuted) }
            if (!billing.testMode) Text(
                "Paid through Google Play (Google Pay, UPI, cards). Your plan renews automatically at the same price until you cancel. " +
                    "Cancel any time in Google Play › Payments & subscriptions, at least 24 hours before renewal. Pro stays on until the paid period ends; there's no refund for the days left. Prices include taxes where applicable.",
                style = MaterialTheme.typography.bodySmall, color = FD.TextFaint, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        }

        if (BuildConfig.DEBUG) {
            var dbg by remember { mutableStateOf(billing.debugOverride) }
            FDCard(padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Developer: unlock Pro", style = MaterialTheme.typography.titleSmall)
                        Text("Debug builds only, for testing locked screens.", style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
                    }
                    Switch(dbg, { dbg = it; billing.setDebugPro(it) })
                }
            }
        }
    }
    testCheckout?.let { o ->
        TestCheckoutDialog(o,
            onPay = { testCheckout = null; billing.completeTestPurchase(o.plan) },
            onDecline = { testCheckout = null; billing.failTestPurchase() },
            onDismiss = { testCheckout = null })
    }
}

/** Simulated checkout for test payments: looks like a payment step, charges nothing, collects no details. */
@Composable
private fun TestCheckoutDialog(offer: Billing.Offer, onPay: () -> Unit, onDecline: () -> Unit, onDismiss: () -> Unit) {
    val methods = listOf("UPI", "Google Pay", "Card")
    var method by remember { mutableStateOf(methods.first()) }
    var paying by remember { mutableStateOf(false) }
    LaunchedEffect(paying) { if (paying) { kotlinx.coroutines.delay(1200); onPay() } }
    AlertDialog(
        onDismissRequest = { if (!paying) onDismiss() },
        containerColor = FD.Panel,
        title = { Text("Test checkout") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("FitDecoded Pro · ${offer.plan.label}", style = MaterialTheme.typography.titleSmall)
                Text(offer.price, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = FD.Accent)
                Text("Pay with", style = MaterialTheme.typography.labelMedium, color = FD.TextMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { methods.forEach { m -> FDChip(m, method == m) { method = m } } }
                Text("Simulated payment: nothing is charged.", style = MaterialTheme.typography.bodySmall, color = FD.TextFaint)
                if (paying) Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = FD.Accent)
                    Spacer(Modifier.width(8.dp)); Text("Processing $method payment…", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton({ paying = true }, enabled = !paying) { Text("Pay ${offer.price}", color = FD.Accent) } },
        dismissButton = { TextButton(onDecline, enabled = !paying) { Text("Simulate failure", color = FD.Error) } },
    )
}

@Composable
private fun PlanRow(plan: ProPlans.Plan, price: String, perMonth: String?, saving: Int, selected: Boolean, best: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (selected) FD.Accent.copy(alpha = 0.12f) else FD.CardRaised)
            .border(BorderStroke(if (selected) 2.dp else 1.dp, if (selected) FD.Accent else FD.Border), shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = FD.Accent))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(plan.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (best) { Spacer(Modifier.width(8.dp)); Badge("Best value") }
                if (saving > 0) { Spacer(Modifier.width(6.dp)); Badge("Save $saving%", FD.Success) }
            }
            if (perMonth != null) Text(perMonth, style = MaterialTheme.typography.bodySmall, color = FD.TextMuted)
        }
        Text(price, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

/** Small "Go Pro" / "Pro" card for Profile. */
@Composable
fun ProStatusCard(onOpen: () -> Unit) {
    val billing = LocalContext.current.container.billing
    val pro by billing.isPro.collectAsStateWithLifecycle()
    val activePlan by billing.activePlan.collectAsStateWithLifecycle()
    FDSettingRow(
        Icons.Default.WorkspacePremium,
        when {
            pro && billing.trialUntil != null && activePlan == null -> "FitDecoded Pro · free trial"
            pro -> "FitDecoded Pro · active"
            billing.trialAvailable -> "Try Pro free for ${ProPlans.TRIAL_DAYS} days"
            else -> "Go Pro · from ${ProPlans.suggestedPrice(ProPlans.Plan.MONTHLY)}/month"
        },
        if (pro) "Manage your plan" else "AI coach, snap a meal, plans, watch sync & more",
        onClick = onOpen,
    )
}
