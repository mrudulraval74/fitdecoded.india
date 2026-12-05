package com.fitdecoded.india

import android.content.Context
import com.fitdecoded.india.ai.AiService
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
    val ai: AiService by lazy { AiService(appContext, settings, secure, repo) }
    val backup: BackupManager by lazy { BackupManager(appContext, db, images) }
}
