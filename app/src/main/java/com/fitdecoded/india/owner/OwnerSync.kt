package com.fitdecoded.india.owner

import android.content.Context
import android.os.Build
import com.fitdecoded.india.BuildConfig
import com.fitdecoded.india.auth.SupabaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Talks to the owner backend (Supabase edge function app-sync). It sends an anonymous random install ID, the app
 * and phone version, and (if signed in) the account email, and receives the owner's remote settings, any Pro the
 * owner granted, and the linked gym, and records the consents the user gave or withdrew (not the data they cover).
 * No health data is ever sent.
 *
 * Everything is best-effort: offline or before the backend is deployed, the app keeps its last answer (or the
 * built-in defaults) and works as before.
 */
class OwnerSync(
    context: Context,
    private val baseUrl: String,
    private val apiKey: String,
    private val auth: SupabaseAuth,
    private val scope: CoroutineScope,
) {
    data class Gym(val name: String, val code: String)

    /**
     * The account's AI allowance in rupees, from the server: [tier] is trial, free, weekly or paid; [period] is trial,
     * week or month. [cheapMode] means a paid account used it all up and now gets the cheap model.
     */
    data class AiAllowance(
        val tier: String, val period: String, val limitInr: Double, val leftInr: Double, val resetsAt: Long?, val cheapMode: Boolean,
        /** Real AI cost (₹) and the answers and tokens behind it in this window; null from an older server. */
        val spentInr: Double? = null, val requests: Int? = null, val tokens: Long? = null,
    ) {
        /** Share left, 0..1, for a progress bar. */
        val fractionLeft: Float get() = if (limitInr <= 0) 0f else (leftInr / limitInr).toFloat().coerceIn(0f, 1f)

        /**
         * This allowance if it matches what the app has unlocked, else null. The server's answer can be for Pro or a
         * trial that has ended here (not synced yet, or Pro is on another install of the account), and Pro credit must
         * not show next to locked Pro features.
         */
        fun forPro(isPro: Boolean): AiAllowance? = takeIf { isPro || tier == "free" }

        /** What this period's AI has cost so far. */
        val usedInr: Double get() = spentInr ?: (limitInr - leftInr).coerceAtLeast(0.0)

        /** "₹3.40 AI left this month", "₹8 AI left this week", "₹2 AI left in your trial". */
        val label: String get() {
            val amount = if (leftInr == Math.floor(leftInr)) "₹${leftInr.toLong()}" else "₹" + String.format(java.util.Locale.US, "%.2f", leftInr)
            return "$amount AI left " + when (period) { "week" -> "this week"; "trial" -> "in your trial"; else -> "this month" }
        }

        companion object {
            fun from(o: JsonObject?): AiAllowance? {
                if (o == null) return null
                fun d(k: String) = (o[k] as? JsonPrimitive)?.doubleOrNull
                fun str(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
                return AiAllowance(
                    tier = str("tier") ?: return null,
                    period = str("period") ?: "month",
                    limitInr = d("limit_inr") ?: return null,
                    leftInr = d("left_inr") ?: return null,
                    resetsAt = str("resets_at")?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() },
                    cheapMode = (o["cheap_mode"] as? JsonPrimitive)?.booleanOrNull == true,
                    spentInr = d("spent_inr"),
                    requests = d("requests")?.toInt(),
                    tokens = if (o["input_tokens"] == null && o["output_tokens"] == null) null
                        else ((d("input_tokens") ?: 0.0) + (d("output_tokens") ?: 0.0)).toLong(),
                )
            }
        }
    }

    data class RemoteState(
        val config: JsonObject = JsonObject(emptyMap()),
        val grantedProUntil: Long? = null,
        val gym: Gym? = null,
        val blocked: Boolean = false,
        /** The owner marked this install as a payment tester: only then does "Test payments" apply here. */
        val paymentsTester: Boolean = false,
        /** Last moment a gym code can still be entered (server rule: N days after first install); null = no limit or already linked. */
        val referralOpenUntil: Long? = null,
        /** Whether this phone and account can still start the free trial; null before the server has said. */
        val trialAvailable: Boolean? = null,
        /** When the free trial running for this phone or account ends, or null. */
        val trialUntil: Long? = null,
        /** The account's AI allowance; null before the server has said (or on an older server). */
        val aiAllowance: AiAllowance? = null,
        val syncedAt: Long = 0,
    ) {
        private fun prim(key: String) = (config[key] as? JsonPrimitive)
        fun bool(key: String, default: Boolean) = prim(key)?.booleanOrNull ?: default
        fun int(key: String, default: Int) = prim(key)?.intOrNull ?: default
        fun string(key: String): String? = prim(key)?.takeIf { it.isString }?.contentOrNull
        fun obj(key: String): JsonObject? = config[key] as? JsonObject

        val aiEnabled: Boolean get() = bool("ai.enabled", true)
        fun aiFeatureEnabled(feature: String): Boolean =
            (obj("ai.features")?.get(feature) as? JsonPrimitive)?.booleanOrNull ?: true
        /** "test" or "play", or null when the owner hasn't said. */
        val paymentsMode: String? get() = string("payments.mode")
        /** Whether the owner's grant still runs at [now] (pass a TrustedClock time, not the phone's clock). */
        fun grantActiveAt(now: Long): Boolean = (grantedProUntil ?: 0) > now
        val referralsEnabled: Boolean get() = bool("referrals.enabled", true)
        val minVersionCode: Int get() = int("app.min_version_code", 0)
        val latestVersionCode: Int get() = int("app.latest_version_code", 0)

        /** A plan as the owner set it up in the console: key is the base plan ID with "-" as "_". */
        data class PlanConfig(val key: String, val label: String?, val period: String, val priceInr: Double?, val shown: Boolean)

        /** Every plan in the console (shown or hidden); empty before the first sync or if the owner set none. */
        val plans: List<PlanConfig> get() = obj("plans")?.mapNotNull { (key, v) ->
            val o = v as? JsonObject ?: return@mapNotNull null
            val months = (o["months"] as? JsonPrimitive)?.doubleOrNull
            PlanConfig(
                key = key,
                label = (o["label"] as? JsonPrimitive)?.contentOrNull,
                period = (o["period"] as? JsonPrimitive)?.contentOrNull ?: "P${(months ?: 1.0).toInt().coerceAtLeast(1)}M",
                priceInr = (o["price_inr"] as? JsonPrimitive)?.doubleOrNull,
                shown = (o["enabled"] as? JsonPrimitive)?.booleanOrNull ?: true,
            )
        }.orEmpty()

        fun planConfig(key: String): PlanConfig? = plans.firstOrNull { it.key == key }

        data class Announcement(val title: String, val message: String, val url: String?)
        val announcement: Announcement? get() {
            val o = obj("announcement") ?: return null
            if ((o["enabled"] as? JsonPrimitive)?.booleanOrNull != true) return null
            val t = (o["title"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val m = (o["message"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            if (t.isBlank() && m.isBlank()) return null
            val u = (o["url"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.startsWith("https://") }
            return Announcement(t, m, u)
        }
    }

    val configured: Boolean get() = baseUrl.startsWith("https://") && apiKey.isNotBlank()

    private val prefs = context.getSharedPreferences("fd_owner", Context.MODE_PRIVATE)
    private val clock = com.fitdecoded.india.util.TrustedClock.get(context)
    // The cached answer (owner grants, test payments, trial) is saved signed, so editing it can't unlock Pro.
    private val sealed = com.fitdecoded.india.util.SealedPrefs(prefs).also { prefs.edit().remove(OLD_KEY_STATE).apply() }
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()
    // Photos on a slow mobile connection can take a while to upload, and plans take a while to write.
    private val aiHttp = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS).callTimeout(180, TimeUnit.SECONDS).retryOnConnectionFailure(true).build()
    private val jsonType = "application/json".toMediaType()
    private val helloLock = Mutex()

    /** Random, anonymous UUID for this install. Reinstalling the app makes a new one. */
    val deviceId: String = loadDeviceId()

    /**
     * One-way hash of Android's app-specific device ID (it survives reinstalls and clearing app data), so the server
     * can allow only one free trial per phone. The ID itself never leaves the phone.
     */
    val deviceHash: String = hashDevice(context)

    @android.annotation.SuppressLint("HardwareIds")
    private fun hashDevice(context: Context): String {
        val androidId = runCatching { android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID) }
            .getOrNull()?.takeIf { it.isNotBlank() && it != "9774d56d682e549c" } ?: deviceId // that value is a known emulator/bug ID
        return java.security.MessageDigest.getInstance("SHA-256").digest("fitdecoded-trial:$androidId".toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    /** Older builds saved short non-UUID install IDs; replace those before sending requests to UUID-backed tables. */
    private fun loadDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE, null)
        val valid = existing?.let { runCatching { UUID.fromString(it).toString() == it.lowercase(java.util.Locale.ROOT) }.getOrDefault(false) } == true
        if (valid) return existing!!
        return UUID.randomUUID().toString().also { prefs.edit().putString(KEY_DEVICE, it).apply() }
    }

    private val _state = MutableStateFlow(loadCached())
    val state: StateFlow<RemoteState> = _state

    private fun loadCached(): RemoteState = sealed.getString(KEY_STATE)?.let { runCatching { parse(json.parseToJsonElement(it).jsonObject, prefs.getLong(KEY_SYNCED, 0)) }.getOrNull() } ?: RemoteState()

    private fun parse(o: JsonObject, syncedAt: Long): RemoteState {
        val ent = o["entitlement"] as? JsonObject
        val granted = (ent?.get("granted") as? JsonPrimitive)?.booleanOrNull == true
        val until = (ent?.get("pro_until") as? JsonPrimitive)?.contentOrNull?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }
        val trial = o["trial"] as? JsonObject
        val gym = (o["gym"] as? JsonObject)?.let { g ->
            val n = g["name"]?.jsonPrimitive?.contentOrNull; val c = g["code"]?.jsonPrimitive?.contentOrNull
            if (n != null && c != null) Gym(n, c) else null
        }
        return RemoteState(
            config = o["config"] as? JsonObject ?: JsonObject(emptyMap()),
            grantedProUntil = if (granted) until else null,
            gym = gym,
            blocked = (o["blocked"] as? JsonPrimitive)?.booleanOrNull == true,
            paymentsTester = (o["payments_tester"] as? JsonPrimitive)?.booleanOrNull == true,
            referralOpenUntil = (o["referral_open_until"] as? JsonPrimitive)?.contentOrNull?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() },
            trialAvailable = (trial?.get("available") as? JsonPrimitive)?.booleanOrNull,
            trialUntil = (trial?.get("until") as? JsonPrimitive)?.contentOrNull?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() },
            aiAllowance = AiAllowance.from(o["allowance"] as? JsonObject),
            syncedAt = syncedAt,
        )
    }

    /** Called when the app opens or returns to the foreground; at most once every few minutes. */
    fun helloSoon(proUntil: () -> Long?, plan: () -> String?) {
        if (!configured) return
        if (System.currentTimeMillis() - prefs.getLong(KEY_SYNCED, 0) < MIN_INTERVAL_MS) return
        scope.launch { runCatching { hello(proUntil(), plan()) } }
    }

    suspend fun hello(proUntil: Long?, plan: String?) {
        if (!configured || !helloLock.tryLock()) return
        try {
            val body = buildJsonObject {
                put("action", "hello"); put("device_id", deviceId); put("device_hash", deviceHash)
                put("app_version", BuildConfig.VERSION_NAME); put("version_code", BuildConfig.VERSION_CODE)
                put("android_sdk", Build.VERSION.SDK_INT); put("device_model", "${Build.MANUFACTURER} ${Build.MODEL}".take(80))
                put("locale", java.util.Locale.getDefault().toLanguageTag())
                if (plan != null) put("plan", plan)
                if (proUntil != null) put("pro_until", java.time.Instant.ofEpochMilli(proUntil).toString())
            }
            val (code, text) = post("app-sync", body, withUser = true)
            if (code !in 200..299) return
            val now = System.currentTimeMillis()
            val o = json.parseToJsonElement(text).jsonObject
            (o["server_time"] as? JsonPrimitive)?.contentOrNull?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }
                ?.let(clock::sawServerTime)
            sealed.putString(prefs.edit(), KEY_STATE, text).putLong(KEY_SYNCED, now).apply()
            _state.value = parse(o, now)
            _state.value.aiAllowance?.let { _aiAllowance.value = it }
        } finally { helloLock.unlock() }
    }

    /**
     * Links this install, and the signed-in account, to a gym. Returns the gym name, or throws with a message for the
     * user (invalid code, already linked to another gym, or past the code window).
     */
    suspend fun claimReferral(code: String): String {
        if (!configured) throw IllegalStateException("Referral codes need an internet connection to the FitDecoded server.")
        val (status, text) = try { post("app-sync", buildJsonObject { put("action", "referral"); put("device_id", deviceId); put("code", code) }, withUser = true) }
            catch (e: java.io.IOException) { throw IllegalStateException("No internet connection. Try again.") }
        val o = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
        if (status !in 200..299) {
            if (status == 404 && o?.get("error") == null) throw IllegalStateException("Referral codes aren't available yet.")
            throw IllegalStateException(o?.get("error")?.jsonPrimitive?.contentOrNull ?: "Couldn't apply the code (error $status).")
        }
        val gym = (o?.get("gym") as? JsonObject)?.let { Gym(it["name"]!!.jsonPrimitive.content, it["code"]!!.jsonPrimitive.content) }
            ?: throw IllegalStateException("Couldn't apply the code.")
        _state.value = _state.value.copy(gym = gym, referralOpenUntil = null)
        prefs.edit().putLong(KEY_SYNCED, 0).apply() // refresh full state next time
        return gym.name
    }

    /**
     * Starts the free trial on the server: one per phone and per account, no payment details. Returns when it ends
     * (a trial still running for this phone, e.g. after a reinstall, is carried over). Throws with a message for the user.
     */
    suspend fun startTrial(): Long {
        if (!configured) throw IllegalStateException("The free trial needs a connection to the FitDecoded server.")
        val (status, text) = try {
            post("app-sync", buildJsonObject { put("action", "trial_start"); put("device_id", deviceId); put("device_hash", deviceHash) }, withUser = true)
        } catch (e: java.io.IOException) { throw IllegalStateException("Connect to the internet to start your free trial.") }
        val o = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
        val until = o?.get("until")?.jsonPrimitive?.contentOrNull?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }
        if (status in 200..299 && until != null) {
            _state.value = _state.value.copy(trialAvailable = false, trialUntil = until)
            prefs.edit().putLong(KEY_SYNCED, 0).apply() // refresh full state next time
            return until
        }
        if (o?.get("code")?.jsonPrimitive?.contentOrNull == "trial_used") {
            _state.value = _state.value.copy(trialAvailable = false)
            throw IllegalStateException("This phone or account has already used its free trial.")
        }
        throw IllegalStateException("Couldn't start the free trial right now. Try again in a moment.")
    }

    /**
     * Records consents in the owner database's consent ledger (privacy policy, on-phone health data, cloud AI,
     * barcode lookup). [current] is the state on this phone; only changes since the last successful send are queued,
     * so calling this on every app start is cheap. Queued in prefs and retried while offline. No health data is sent.
     */
    fun recordConsents(current: Map<String, Boolean>, policyVersion: String) {
        if (!configured) return
        val last = prefs.getString(KEY_CONSENT_STATE, null)?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }
        val changed = current.filter { (k, v) ->
            val prev = last?.get(k)?.jsonPrimitive?.contentOrNull
            prev != "$v|$policyVersion"
        }
        if (changed.isNotEmpty()) {
            val at = java.time.Instant.now().toString()
            val queued = prefs.getStringSet(KEY_CONSENT_QUEUE, emptySet()).orEmpty() + changed.map { (k, v) ->
                buildJsonObject { put("type", k); put("granted", v); put("policy_version", policyVersion); put("at", at) }.toString()
            }
            val state = buildJsonObject {
                last?.forEach { (k, v) -> put(k, v) }
                changed.forEach { (k, v) -> put(k, "$v|$policyVersion") }
            }
            prefs.edit().putStringSet(KEY_CONSENT_QUEUE, queued).putString(KEY_CONSENT_STATE, state.toString()).apply()
        }
        flushConsents()
    }

    private val consentLock = Mutex()

    private fun flushConsents() {
        if (!configured) return
        scope.launch {
            if (!consentLock.tryLock()) return@launch
            try {
                val queued = prefs.getStringSet(KEY_CONSENT_QUEUE, emptySet()).orEmpty()
                if (queued.isEmpty()) return@launch
                val items = queued.mapNotNull { runCatching { json.parseToJsonElement(it) }.getOrNull() }
                val body = buildJsonObject {
                    put("action", "consent"); put("device_id", deviceId)
                    put("app_version", BuildConfig.VERSION_NAME); put("locale", java.util.Locale.getDefault().toLanguageTag())
                    put("consents", kotlinx.serialization.json.JsonArray(items))
                }
                val ok = runCatching { post("app-sync", body, withUser = true).first in 200..299 }.getOrDefault(false)
                if (ok) prefs.edit().putStringSet(KEY_CONSENT_QUEUE, prefs.getStringSet(KEY_CONSENT_QUEUE, emptySet()).orEmpty() - queued).apply()
            } finally { consentLock.unlock() }
        }
    }

    /**
     * Records a purchase as income. Queued in prefs and retried later if the phone is offline, so the owner
     * console doesn't miss payments.
     */
    fun reportPurchase(provider: String, plan: String?, orderId: String, amountInr: Double?, purchaseToken: String?, periodEnd: Long?) {
        if (!configured) return
        val body = buildJsonObject {
            put("action", "purchase"); put("device_id", deviceId); put("provider", provider); put("order_id", orderId)
            if (plan != null) put("plan", plan)
            if (amountInr != null) put("amount_inr", amountInr)
            if (purchaseToken != null) put("purchase_token", purchaseToken)
            if (periodEnd != null) put("period_end", java.time.Instant.ofEpochMilli(periodEnd).toString())
        }
        val sent = prefs.getStringSet(KEY_SENT_ORDERS, emptySet()).orEmpty()
        if (orderId in sent) return
        val queue = prefs.getStringSet(KEY_QUEUE, emptySet()).orEmpty() + body.toString()
        prefs.edit().putStringSet(KEY_QUEUE, queue).apply()
        flushQueue()
    }

    fun reportTestCancel(orderId: String?) {
        if (!configured) return
        scope.launch {
            runCatching { post("app-sync", buildJsonObject { put("action", "cancel"); put("device_id", deviceId); if (orderId != null) put("order_id", orderId) }) }
        }
    }

    /** Sends any purchases that couldn't be sent earlier. */
    fun flushQueue() {
        if (!configured) return
        flushConsents()
        scope.launch {
            val queue = prefs.getStringSet(KEY_QUEUE, emptySet()).orEmpty()
            for (item in queue) {
                val o = runCatching { json.parseToJsonElement(item).jsonObject }.getOrNull()
                val ok = o != null && runCatching { post("app-sync", o).first in 200..299 }.getOrDefault(false)
                if (ok || o == null) {
                    val order = o?.get("order_id")?.jsonPrimitive?.contentOrNull
                    prefs.edit()
                        .putStringSet(KEY_QUEUE, prefs.getStringSet(KEY_QUEUE, emptySet()).orEmpty() - item)
                        .putStringSet(KEY_SENT_ORDERS, (prefs.getStringSet(KEY_SENT_ORDERS, emptySet()).orEmpty() + listOfNotNull(order)).toList().takeLast(200).toSet())
                        .apply()
                }
            }
        }
    }

    /**
     * Sends a report about an AI answer the user flagged (offensive, unsafe, wrong). The user sees that the answer
     * text is included before sending. Throws with a message for the user.
     */
    suspend fun reportAi(feature: String, reason: String, note: String, aiText: String) {
        if (!configured) throw IllegalStateException("Reports need an internet connection to the FitDecoded server.")
        val body = buildJsonObject {
            put("action", "ai_report"); put("device_id", deviceId); put("feature", feature); put("reason", reason)
            put("note", note.take(1000)); put("ai_text", aiText.take(6000)); put("app_version", BuildConfig.VERSION_NAME)
        }
        val (status, _) = try { post("app-sync", body) } catch (e: java.io.IOException) { throw IllegalStateException("No internet connection. Try again.") }
        if (status !in 200..299) throw IllegalStateException("Couldn't send the report (error $status). Try again later.")
    }

    /** Sends a crash report the user agreed to share. True if the server stored it. */
    suspend fun sendCrash(report: String): Boolean {
        if (!configured) return false
        val body = buildJsonObject {
            put("action", "crash"); put("device_id", deviceId); put("report", report.take(20_000))
            put("app_version", BuildConfig.VERSION_NAME); put("version_code", BuildConfig.VERSION_CODE)
            put("android_sdk", Build.VERSION.SDK_INT); put("device_model", "${Build.MANUFACTURER} ${Build.MODEL}".take(80))
        }
        return runCatching { post("app-sync", body).first in 200..299 }.getOrDefault(false)
    }

    /** Sends a user-submitted issue with the current page and technical context, never health records or photos. */
    suspend fun sendIssue(
        category: String,
        page: String,
        title: String,
        description: String,
        expected: String,
        steps: String,
    ) {
        if (!configured) throw IllegalStateException("Issue reports need an internet connection to the FitDecoded server.")
        val body = buildJsonObject {
            put("action", "issue_report"); put("device_id", deviceId)
            put("category", category); put("page", page.take(160))
            put("title", title.trim().take(160)); put("description", description.trim().take(5000))
            put("expected_behavior", expected.trim().take(2000)); put("reproduction_steps", steps.trim().take(3000))
            put("app_version", BuildConfig.VERSION_NAME); put("version_code", BuildConfig.VERSION_CODE)
            put("android_sdk", Build.VERSION.SDK_INT); put("device_model", "${Build.MANUFACTURER} ${Build.MODEL}".take(80))
            put("locale", java.util.Locale.getDefault().toLanguageTag())
        }
        val (status, text) = try { post("app-sync", body) }
        catch (_: java.io.IOException) { throw IllegalStateException("No internet connection. Your report is still here; try sending it again.") }
        if (status !in 200..299) {
            val message = runCatching { json.parseToJsonElement(text).jsonObject["error"]?.jsonPrimitive?.contentOrNull }.getOrNull()
            throw IllegalStateException(message ?: "Couldn't send the report (error $status). Try again later.")
        }
        val stored = runCatching {
            json.parseToJsonElement(text).jsonObject["stored"]?.jsonPrimitive?.booleanOrNull
        }.getOrNull()
        if (stored != true) throw IllegalStateException("The server didn't confirm that your report was saved. Please try again.")
    }

    /** Raw call to an edge function. Returns HTTP status and body. */
    internal suspend fun post(function: String, body: JsonElement, withUser: Boolean = false, client: OkHttpClient = http): Pair<Int, String> = withContext(Dispatchers.IO) {
        val token = if (withUser && auth.session.value != null) runCatching { auth.accessToken() }.getOrNull() else null
        val req = Request.Builder().url("${baseUrl.trimEnd('/')}/functions/v1/$function")
            .header("apikey", apiKey)
            .apply { if (token != null) header("x-user-token", token) }
            .post(body.toString().toRequestBody(jsonType)).build()
        client.newCall(req).execute().use { it.code to (it.body?.string().orEmpty()) }
    }

    internal suspend fun postAi(body: JsonElement): Pair<Int, String> = post("ai-proxy", body, client = aiHttp)

    // Kept apart from [state]: a change there re-checks Google Play, which an AI answer shouldn't cause.
    private val _aiAllowance = MutableStateFlow(_state.value.aiAllowance)
    /** The account's AI allowance ("₹X AI left this month"), updated on every sync and every AI answer. */
    val aiAllowance: StateFlow<AiAllowance?> = _aiAllowance

    /** Every AI answer (and every "allowance used up" reply) carries the latest allowance; keep the screen current. */
    internal fun updateAllowance(o: JsonObject?, usage: JsonObject? = null) {
        val next = AiAllowance.from(o) ?: return
        _aiAllowance.value = withCallUsage(_aiAllowance.value, next, usage)
    }

    companion object {
        /**
         * An AI answer's allowance carries the cost but not the window's answer and token totals (only a sync has them),
         * so keep the last totals and add this answer's [usage]. A new window (it refilled) starts again from this answer.
         */
        internal fun withCallUsage(prev: AiAllowance?, next: AiAllowance, usage: JsonObject?): AiAllowance {
            if (next.tokens != null) return next
            val callTokens = usage?.let { u ->
                fun n(k: String) = (u[k] as? JsonPrimitive)?.doubleOrNull ?: 0.0
                (n("input_tokens") + n("output_tokens")).toLong()
            }
            val sameWindow = prev != null && prev.period == next.period && prev.resetsAt == next.resetsAt && prev.tokens != null
            val baseTokens = if (sameWindow) prev!!.tokens!! else 0L
            val baseRequests = if (sameWindow) prev!!.requests ?: 0 else 0
            if (!sameWindow && callTokens == null) return next
            return next.copy(
                tokens = baseTokens + (callTokens ?: 0L),
                requests = baseRequests + (if (callTokens != null) 1 else 0),
            )
        }

        private const val KEY_DEVICE = "device_id"
        private const val KEY_STATE = "state_json_v2" // signed (see SealedPrefs)
        private const val OLD_KEY_STATE = "state_json"
        private const val KEY_SYNCED = "synced_at"
        private const val KEY_QUEUE = "purchase_queue"
        private const val KEY_CONSENT_QUEUE = "consent_queue"
        private const val KEY_CONSENT_STATE = "consent_sent"
        private const val KEY_SENT_ORDERS = "sent_orders"
        private const val MIN_INTERVAL_MS = 5 * 60_000L

        /** App base plan ID ("half-yearly") to the console's plan key ("half_yearly"). */
        fun planKey(basePlanId: String?): String? = basePlanId?.replace('-', '_')
    }
}
