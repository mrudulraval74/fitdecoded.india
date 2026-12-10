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

/** Manual dependency container: one instance per process, created in [FitDecodedApp]. */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db: AppDatabase by lazy { AppDatabase.build(appContext) }
    val settings = SettingsStore(appContext)
    val secure = SecureStore(appContext)
    val images = ImageStore(appContext)
    val repo: FitRepository by lazy { FitRepository(db, images) }
    /** Bundled offline food library (INDB + USDA + Open Food Facts India); read-only, separate from the user's data. */
    val foodLibrary: com.fitdecoded.india.data.library.FoodLibrary by lazy { com.fitdecoded.india.data.library.FoodLibrary(appContext) }
    /** Owner console link: anonymous install ID, remote settings, gym referral, income and AI usage reports. */
    val owner: com.fitdecoded.india.owner.OwnerSync by lazy {
        com.fitdecoded.india.owner.OwnerSync(appContext, BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY, auth, appScope)
    }
    val ai: AiService by lazy { AiService(appContext, settings, secure, repo, owner) }
    val backup: BackupManager by lazy { BackupManager(appContext, db, images) }
    val auth: SupabaseAuth by lazy { SupabaseAuth(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY, secure) }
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
        owner.helloSoon(
            proUntil = { billing.testExpiry.takeIf { billing.testMode } },
            plan = { com.fitdecoded.india.owner.OwnerSync.planKey(billing.activePlan.value?.basePlanId) },
        )
    }
    val sync: CloudSync by lazy { CloudSync(appContext, auth, backup, secure) { db } }
}
