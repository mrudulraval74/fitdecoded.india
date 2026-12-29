package com.fitdecoded.india

import android.content.Context
import com.fitdecoded.india.ai.AiService
import com.fitdecoded.india.auth.CloudSync
import com.fitdecoded.india.auth.SupabaseAuth
import com.fitdecoded.india.backup.BackupManager
import com.fitdecoded.india.data.db.AppDatabase
import com.fitdecoded.india.data.prefs.SecureStore
import com.fitdecoded.india.data.prefs.SettingsStore
import com.fitdecoded.india.data.repo.FitRepository
import com.fitdecoded.india.util.ImageStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/** Manual dependency container: one instance per process, created in [FitDecodedApp]. */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    /**
     * Background work for the whole app (start-up, consent sync, billing and owner updates). A failure in one of
     * these jobs is logged and that job stops; it never closes the app.
     */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + com.fitdecoded.india.util.CrashReporter.backgroundHandler)
    private val databases = ConcurrentHashMap<String, AppDatabase>()
    private val settingsStores = ConcurrentHashMap<String, SettingsStore>()
    private val imageStores = ConcurrentHashMap<String, ImageStore>()
    private val repositories = ConcurrentHashMap<String, FitRepository>()
    private val aiServices = ConcurrentHashMap<String, AiService>()
    private val backups = ConcurrentHashMap<String, BackupManager>()
    private val cloudSyncs = ConcurrentHashMap<String, CloudSync>()
    private val accountSecureStores = ConcurrentHashMap<String, SecureStore>()

    val secure = SecureStore(appContext)
    val auth: SupabaseAuth by lazy { SupabaseAuth(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY, secure) }

    /** The first account keeps using the original files. Every later account gets a stable, private namespace. */
    val localStorageNamespace: String
        get() {
            val userId = auth.session.value?.userId ?: return "legacy"
            if (auth.dataOwner() == userId) return "legacy"
            val digest = MessageDigest.getInstance("SHA-256").digest(userId.toByteArray())
                .take(12).joinToString("") { "%02x".format(it.toInt() and 0xff) }
            return "user_$digest"
        }
    private val storageId: String get() = localStorageNamespace
    private fun accountSecureFor(id: String): SecureStore = accountSecureStores.computeIfAbsent(id) {
        SecureStore(appContext, if (it == "legacy") "" else "$it:")
    }
    private fun dbNameFor(id: String) = if (id == "legacy") AppDatabase.NAME else "fitdecoded_$id.db"
    private fun dbFor(id: String): AppDatabase = databases.computeIfAbsent(id) { AppDatabase.build(appContext, dbNameFor(it)) }
    private fun settingsFor(id: String): SettingsStore = settingsStores.computeIfAbsent(id) {
        SettingsStore(appContext, if (it == "legacy") "fd_settings" else "fd_settings_$it")
    }
    private fun imagesFor(id: String): ImageStore = imageStores.computeIfAbsent(id) {
        ImageStore(appContext, if (it == "legacy") "images" else "$it/images")
    }
    private fun repoFor(id: String): FitRepository = repositories.computeIfAbsent(id) { ns ->
        FitRepository(dbFor(ns), imagesFor(ns)).also { r ->
            r.onSupplementStock = { id ->
                appScope.launch {
                    kotlinx.coroutines.delay(1_500) // lets the dose finish saving, and a quick Undo come first
                    com.fitdecoded.india.notify.StockAlerts.check(appContext, r, id, ns)
                }
            }
        }
    }
    private fun backupFor(id: String): BackupManager = backups.computeIfAbsent(id) {
        BackupManager(appContext, dbFor(it), imagesFor(it), dbNameFor(it))
    }
    val db: AppDatabase get() = dbFor(storageId)
    val settings: SettingsStore get() = settingsFor(storageId)
    val images: ImageStore get() = imagesFor(storageId)
    val repo: FitRepository get() = repoFor(storageId)
    /** Bundled offline food library (INDB + USDA + Open Food Facts India); read-only, separate from the user's data. */
    val foodLibrary: com.fitdecoded.india.data.library.FoodLibrary by lazy { com.fitdecoded.india.data.library.FoodLibrary(appContext) }
    /** Owner console link: anonymous install ID, remote settings, gym referral, income and AI usage reports. */
    val owner: com.fitdecoded.india.owner.OwnerSync by lazy {
        com.fitdecoded.india.owner.OwnerSync(appContext, BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY, auth, appScope)
    }
    val ai: AiService get() = aiServices.computeIfAbsent(storageId) { AiService(appContext, settingsFor(it), accountSecureFor(it), repoFor(it), owner) }
    val backup: BackupManager get() = backupFor(storageId)
    /** Keystore-encrypted settings that belong to the signed-in account (e.g. the Google Drive backup password). */
    val accountSecure: com.fitdecoded.india.data.prefs.SecureStore get() = accountSecureFor(storageId)
    val billing: com.fitdecoded.india.billing.Billing by lazy {
        com.fitdecoded.india.billing.Billing(appContext, appScope) { owner.state.value.takeIf { it.syncedAt > 0 } }.also { b ->
            b.reporter = object : com.fitdecoded.india.billing.Billing.Reporter {
                override fun purchase(provider: String, plan: String?, orderId: String, amountInr: Double?, purchaseToken: String?, periodEnd: Long?) =
                    owner.reportPurchase(provider, plan, orderId, amountInr, purchaseToken, periodEnd)
                override fun testCancelled(orderId: String?) = owner.reportTestCancel(orderId)
            }
        }
    }

    /** Syncs with the owner console (throttled) and applies what comes back. Call on app open / foreground. */
    fun ownerSync() {
        if (!owner.configured) return
        owner.flushQueue()
        appScope.launch { com.fitdecoded.india.owner.UsageReport.flush(appContext) }
        owner.helloSoon(
            proUntil = { billing.testExpiry.takeIf { billing.testMode } },
            plan = { com.fitdecoded.india.owner.OwnerSync.planKey(billing.activePlan.value?.basePlanId) },
        )
    }
    val sync: CloudSync get() = cloudSyncs.computeIfAbsent(storageId) {
        CloudSync(appContext, auth, backupFor(it), secure, it) { dbFor(it) }
    }

    /**
     * Sends consent changes (privacy policy, health data, cloud AI, barcode lookup) to the server's consent ledger,
     * whichever screen changed them. Only the yes/no and policy version are sent, never health data.
     */
    fun watchConsents() {
        if (!owner.configured) return
        appScope.launch {
            settings.settings
                .map { com.fitdecoded.india.data.prefs.Policy.consents(it) }
                .distinctUntilChanged()
                .collect { c -> if (c != null) owner.recordConsents(c, com.fitdecoded.india.data.prefs.Policy.VERSION) }
        }
    }
}
