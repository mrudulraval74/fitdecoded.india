package com.fitdecoded.india.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.fitdecoded.india.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume

/**
 * FITDECODED Pro subscription through Google Play Billing (Play's checkout offers Google Pay / UPI, cards and
 * carrier billing). One subscription product, [ProPlans.PRODUCT_ID], whose auto-renewing base plans the owner
 * adds, reprices and removes from the owner console. The app shows whatever plans Play offers (with Play's own
 * localized price), minus any the owner hid; in test mode it shows the console's plans and prices instead.
 *
 * Entitlement: Play is the source of truth. The last answer is cached so Pro keeps working offline, and it is
 * re-checked every time the app starts or returns to the foreground. Purchases are acknowledged right away
 * (Play refunds unacknowledged purchases after 3 days).
 */
class Billing(
    context: Context,
    private val scope: CoroutineScope,
    /** Owner console settings (payments mode, plan prices, Pro granted by the owner); null before the first sync. */
    private val remote: () -> com.fitdecoded.india.owner.OwnerSync.RemoteState? = { null },
) : PurchasesUpdatedListener {
    /** Receives purchases so the owner console can record income. */
    interface Reporter {
        fun purchase(provider: String, plan: String?, orderId: String, amountInr: Double?, purchaseToken: String?, periodEnd: Long?)
        fun testCancelled(orderId: String?)
    }
    var reporter: Reporter? = null

    data class Offer(
        val plan: ProPlans.Plan,
        val price: String,
        val priceMicros: Long,
        val currency: String,
        val trial: String?,
        internal val details: ProductDetails?,
        internal val offerToken: String?,
    )

    sealed interface Event {
        data object Purchased : Event
        data object Pending : Event
        data class Failed(val message: String) : Event
    }

    private val prefs = context.getSharedPreferences("fd_billing", Context.MODE_PRIVATE)
    /**
     * Test payments: a dummy in-app checkout stands in for Google Play and nothing is charged. Only on while the owner
     * has switched "Test payments" on in the owner console; otherwise (and before the first sync) it's real Google Play.
     */
    val testMode: Boolean get() = remote()?.paymentsMode == "test"
    private fun localPro(): Boolean = if (testMode) testProActive() else prefs.getBoolean(KEY_PRO, false)
    /** True while the owner has given this install Pro from the console. */
    val grantedByOwner: Boolean get() = remote()?.grantActive == true
    private val _isPro = MutableStateFlow(localPro() || trialActive() || debugProPref || grantedByOwner)
    /** True while the user has an active FITDECODED Pro subscription (or the debug override is on). */
    val isPro: StateFlow<Boolean> = _isPro
    private val _offers = MutableStateFlow<List<Offer>>(emptyList())
    val offers: StateFlow<List<Offer>> = _offers
    private val _events = MutableStateFlow<Event?>(null)
    val events: StateFlow<Event?> = _events
    private val _activePlan = MutableStateFlow(prefs.getString(KEY_PLAN, null)?.let { ProPlans.fromBasePlanId(it, prefs.getString(KEY_PLAN_PERIOD, null), prefs.getString(KEY_PLAN_LABEL, null)) })
    val activePlan: StateFlow<ProPlans.Plan?> = _activePlan

    private val client = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()
    private val connectLock = Mutex()

    private var debugProPref: Boolean
        get() = BuildConfig.DEBUG && prefs.getBoolean(KEY_DEBUG_PRO, false)
        set(v) { prefs.edit().putBoolean(KEY_DEBUG_PRO, v).apply() }

    /** Debug builds only: unlock Pro without Play so every screen can be tested. */
    fun setDebugPro(on: Boolean) {
        if (!BuildConfig.DEBUG) return
        debugProPref = on
        recompute()
    }

    // ---------------- Test payments ----------------
    private fun testProActive(): Boolean = prefs.getLong(KEY_TEST_EXPIRY, 0L) > System.currentTimeMillis()

    /** When the current test subscription ends (epoch ms), or null. */
    val testExpiry: Long? get() = prefs.getLong(KEY_TEST_EXPIRY, 0L).takeIf { it > System.currentTimeMillis() }

    /** Re-evaluates Pro after a purchase, cancellation or new owner settings. */
    fun recompute() { _isPro.value = localPro() || trialActive() || debugProPref || grantedByOwner }

    // ---------------- Free trial ----------------
    // Play's own free trials can't be shorter than 3 days, so the 2-day trial runs in the app: one per install,
    // no payment details asked, and nothing renews when it ends.
    private fun trialActive(): Boolean = prefs.getLong(KEY_TRIAL_UNTIL, 0L) > System.currentTimeMillis()

    /** When the free trial ends (epoch ms) while it's running, or null. */
    val trialUntil: Long? get() = prefs.getLong(KEY_TRIAL_UNTIL, 0L).takeIf { it > System.currentTimeMillis() }

    /** True until this install has started its free trial. */
    val trialAvailable: Boolean get() = !prefs.contains(KEY_TRIAL_UNTIL)

    /** Starts the [ProPlans.TRIAL_DAYS]-day free trial, once per install. */
    fun startTrial() {
        if (!trialAvailable) return
        prefs.edit().putLong(KEY_TRIAL_UNTIL, System.currentTimeMillis() + ProPlans.TRIAL_DAYS * 24L * 60 * 60 * 1000).apply()
        recompute()
    }

    /** Test mode: the console's plans and prices (the built-in four before the first sync). */
    private fun testOffers(): List<Offer> {
        val cfg = remote()?.plans.orEmpty()
        val plans = if (cfg.isEmpty()) ProPlans.defaults.map { it to it.suggestedInr.toDouble() }
        else cfg.filter { it.shown }.map { c -> ProPlans.fromBasePlanId(c.key.replace('_', '-'), c.period, c.label) to (c.priceInr ?: 0.0) }
        return plans.map { (plan, inr) ->
            val micros = (inr * 1_000_000).toLong()
            Offer(plan, ProPlans.formatMicros(micros, "INR"), micros, "INR", null, null, null)
        }.sortedBy { it.plan.months }
    }

    /** Whether the owner shows this Play base plan in the app. Before the first sync every plan is shown. */
    private fun shownByOwner(basePlanId: String): Boolean {
        val cfg = remote()?.plans.orEmpty()
        if (cfg.isEmpty()) return true
        return cfg.firstOrNull { it.key == basePlanId.replace('-', '_') }?.shown ?: false
    }

    private fun rememberPlan(plan: ProPlans.Plan?) {
        prefs.edit().putString(KEY_PLAN, plan?.basePlanId).putString(KEY_PLAN_PERIOD, plan?.period).putString(KEY_PLAN_LABEL, plan?.label).apply()
        _activePlan.value = plan
    }

    /** Dummy checkout succeeded: unlock Pro for the plan's length. No money moves. */
    fun completeTestPurchase(plan: ProPlans.Plan) {
        if (!testMode) return
        val until = ProPlans.addPeriod(System.currentTimeMillis(), plan.period)
        val orderId = "test-" + java.util.UUID.randomUUID()
        prefs.edit().putLong(KEY_TEST_EXPIRY, until).putString(KEY_TEST_ORDER, orderId).apply()
        rememberPlan(plan)
        recompute()
        _events.value = Event.Purchased
        reporter?.purchase("test", plan.key, orderId, null, null, until)
    }

    /** Dummy checkout declined, to test the failure message. */
    fun failTestPurchase() { if (testMode) _events.value = Event.Failed("Test payment declined. No money was charged.") }

    /** Ends the test subscription now, so the free experience can be tested again. */
    fun cancelTestPurchase() {
        if (!testMode) return
        val order = prefs.getString(KEY_TEST_ORDER, null)
        prefs.edit().remove(KEY_TEST_EXPIRY).remove(KEY_TEST_ORDER).apply()
        rememberPlan(null)
        recompute()
        reporter?.testCancelled(order)
    }
    val debugOverride: Boolean get() = debugProPref

    fun clearEvent() { _events.value = null }

    private suspend fun connect(): Boolean = connectLock.withLock {
        if (client.isReady) return true
        suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (cont.isActive) cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                }
                override fun onBillingServiceDisconnected() {
                    if (cont.isActive) cont.resume(false)
                }
            })
        }
    }

    /** Re-reads the active subscription and the plan prices from Play. Safe to call often. */
    fun refresh() { scope.launch { runCatching { refreshNow() } } }

    suspend fun refreshNow() {
        if (testMode) {
            _offers.value = testOffers()
            if (!testProActive()) rememberPlan(null)
            recompute()
            return
        }
        if (!connect()) return
        loadOffers()
        val purchases = suspendCancellableCoroutine<List<Purchase>?> { cont ->
            client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()) { r, list ->
                if (cont.isActive) cont.resume(if (r.responseCode == BillingClient.BillingResponseCode.OK) list else null)
            }
        } ?: return // Play unreachable: keep the cached answer.
        applyPurchases(purchases)
    }

    private suspend fun loadOffers() {
        val params = QueryProductDetailsParams.newBuilder().setProductList(listOf(
            QueryProductDetailsParams.Product.newBuilder().setProductId(ProPlans.PRODUCT_ID).setProductType(BillingClient.ProductType.SUBS).build(),
        )).build()
        val details = suspendCancellableCoroutine<List<ProductDetails>> { cont ->
            client.queryProductDetailsAsync(params) { r, result ->
                if (cont.isActive) cont.resume(if (r.responseCode == BillingClient.BillingResponseCode.OK) result.productDetailsList else emptyList())
            }
        }
        val pd = details.firstOrNull { it.productId == ProPlans.PRODUCT_ID } ?: return
        val all = pd.subscriptionOfferDetails.orEmpty()
        val labels = remote()?.plans.orEmpty().associate { it.key to it.label }
        _offers.value = all.groupBy { it.basePlanId }.mapNotNull { (basePlanId, forPlan) ->
            if (!shownByOwner(basePlanId)) return@mapNotNull null
            // Play lists only the offers this user is eligible for; prefer a free-trial / intro offer over the plain base plan.
            val best = forPlan.firstOrNull { it.offerId != null } ?: forPlan.firstOrNull() ?: return@mapNotNull null
            val phases = best.pricingPhases.pricingPhaseList
            val recurring = phases.lastOrNull() ?: return@mapNotNull null
            val free = phases.firstOrNull { it.priceAmountMicros == 0L }
            val plan = ProPlans.fromBasePlanId(basePlanId, recurring.billingPeriod, labels[basePlanId.replace('-', '_')])
            Offer(plan, recurring.formattedPrice, recurring.priceAmountMicros, recurring.priceCurrencyCode,
                free?.let { ProPlans.trialLabel(it.billingPeriod) }, pd, best.offerToken)
        }.sortedBy { it.plan.months }
    }

    /** Opens Play's checkout for [offer]. The result arrives in [events] and [isPro]. */
    fun buy(activity: Activity, offer: Offer) {
        if (testMode || offer.details == null || offer.offerToken == null) return // test mode uses the dummy checkout
        scope.launch {
            if (!connect()) { _events.value = Event.Failed("Google Play isn't available on this phone right now. Try again in a moment."); return@launch }
            val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(
                BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(offer.details).setOfferToken(offer.offerToken).build(),
            )).build()
            val r = client.launchBillingFlow(activity, params)
            if (r.responseCode != BillingClient.BillingResponseCode.OK && r.responseCode != BillingClient.BillingResponseCode.USER_CANCELED) {
                _events.value = Event.Failed(errorText(r))
            }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> scope.launch {
                val list = purchases.orEmpty()
                applyPurchases(list)
                _events.value = when {
                    list.any { it.purchaseState == Purchase.PurchaseState.PURCHASED } -> Event.Purchased
                    list.any { it.purchaseState == Purchase.PurchaseState.PENDING } -> Event.Pending
                    else -> null
                }
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> { refresh(); _events.value = Event.Purchased }
            BillingClient.BillingResponseCode.USER_CANCELED -> Unit
            else -> _events.value = Event.Failed(errorText(result))
        }
    }

    private suspend fun applyPurchases(purchases: List<Purchase>) {
        val active = purchases.filter { it.products.contains(ProPlans.PRODUCT_ID) && it.purchaseState == Purchase.PurchaseState.PURCHASED }
        active.filter { !it.isAcknowledged }.forEach { p ->
            suspendCancellableCoroutine<Unit> { cont ->
                client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { if (cont.isActive) cont.resume(Unit) }
            }
        }
        // A cancelled subscription stays PURCHASED in Play until its paid period ends, but stops auto-renewing.
        // Pro ends as soon as the user cancels, so only an auto-renewing subscription counts.
        val pro = active.any { it.isAutoRenewing }
        val known = { p: ProPlans.Plan? -> p?.let { x -> _offers.value.firstOrNull { it.plan.sameAs(x) }?.plan ?: x } }
        val plan = if (!pro) null else known(active.filter { it.isAutoRenewing }.firstNotNullOfOrNull { p -> ProPlans.planFromPurchaseJson(p.originalJson) })
        prefs.edit().putBoolean(KEY_PRO, pro).apply()
        rememberPlan(plan)
        recompute()
        // Record each Play order as income in the owner console (the server ignores orders it already has).
        active.filter { it.isAutoRenewing }.forEach { p ->
            val pPlan = known(ProPlans.planFromPurchaseJson(p.originalJson)) ?: plan
            val micros = _offers.value.firstOrNull { it.plan.sameAs(pPlan) && it.currency == "INR" }?.priceMicros
            reporter?.purchase("google_play", pPlan?.key, p.orderId ?: p.purchaseToken.take(60),
                micros?.let { it / 1_000_000.0 }, p.purchaseToken, null)
        }
    }

    private fun errorText(r: BillingResult): String = when (r.responseCode) {
        BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE, BillingClient.BillingResponseCode.SERVICE_DISCONNECTED,
        BillingClient.BillingResponseCode.NETWORK_ERROR -> "No connection to Google Play. Check your internet and try again."
        BillingClient.BillingResponseCode.BILLING_UNAVAILABLE -> "Google Play billing isn't available for this account or country."
        BillingClient.BillingResponseCode.ITEM_UNAVAILABLE -> "This plan isn't available right now."
        else -> "Payment didn't go through (${r.debugMessage.ifBlank { "code ${r.responseCode}" }})."
    }

    companion object {
        private const val KEY_PRO = "pro_active"
        private const val KEY_PLAN = "pro_plan"
        private const val KEY_PLAN_PERIOD = "pro_plan_period"
        private const val KEY_PLAN_LABEL = "pro_plan_label"
        private const val KEY_DEBUG_PRO = "debug_pro"
        private const val KEY_TEST_EXPIRY = "test_pro_until"
        private const val KEY_TEST_ORDER = "test_order_id"
        private const val KEY_TRIAL_UNTIL = "trial_until"
    }
}
