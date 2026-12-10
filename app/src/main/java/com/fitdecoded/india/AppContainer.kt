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
    val ai: AiService by lazy { AiService(appContext, settings, secure, repo) }
    val backup: BackupManager by lazy { BackupManager(appContext, db, images) }
    val auth: SupabaseAuth by lazy { SupabaseAuth(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY, secure) }
    val billing: com.fitdecoded.india.billing.Billing by lazy { com.fitdecoded.india.billing.Billing(appContext, appScope) }
    val sync: CloudSync by lazy { CloudSync(appContext, auth, backup, secure) { db } }
}
