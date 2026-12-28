package com.fitdecoded.india

import android.app.Application
import com.fitdecoded.india.data.prefs.SecureStore
import com.fitdecoded.india.data.seed.Seeder
import com.fitdecoded.india.notify.Reminders
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class FitDecodedApp : Application() {
    lateinit var container: AppContainer
        private set

    /** Light/dark switched: redraw the widgets, whose bars and ring are pictures in the old colours. */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        runCatching { com.fitdecoded.india.widget.FitDecodedWidgetProvider.refreshAll(this) }
    }

    override fun onCreate() {
        super.onCreate()
        com.fitdecoded.india.util.CrashReporter.install(this)
        container = AppContainer(this)
        com.fitdecoded.india.ui.i18n.Translator.init(this)
        Reminders.createChannels(this)
        com.fitdecoded.india.notify.MedReminders.createChannel(this)
        com.fitdecoded.india.notify.Alerts.createChannel(this)
        container.appScope.launch {
            val flags = getSharedPreferences("fd_flags", MODE_PRIVATE)
            val applied = flags.getInt("food_seed_version", 0).let { v ->
                Seeder.seedIfNeeded(container.db, v) { com.fitdecoded.india.data.seed.OpenExercises.exercises(this@FitDecodedApp) }
            }
            flags.edit().putInt("food_seed_version", applied).apply()
            container.watchConsents()
            // Cloud sync watches the database only after seeding, so seed data isn't treated as a user change.
            container.sync.attach(container.db)
            if (container.sync.enabled) { container.sync.schedulePeriodic(); container.sync.schedule(delaySeconds = 5) }
            // Health Connect: push app changes within seconds and keep a 15-minute background sync.
            com.fitdecoded.india.health.HealthAutoSync.attach(this@FitDecodedApp, container.db)
            com.fitdecoded.india.health.HealthAutoSync.schedulePeriodic(this@FitDecodedApp)
            runCatching { com.fitdecoded.india.notify.MedReminders.syncAll(this@FitDecodedApp) }
            // Daily reminders come back with a restored backup, but their queued work doesn't: queue what's missing.
            runCatching { Reminders.ensureScheduled(this@FitDecodedApp, container.repo.habitDao.reminders()) }
            // "Your trial ends tomorrow": queued again on each start, in case an update dropped it.
            container.billing.scheduleTrialReminder()
            // New owner-console settings (Pro grants, payment mode, plan prices) take effect as soon as they arrive.
            launch { container.owner.state.collect { container.billing.recompute(); container.billing.refresh() } }
            // The home-screen widget is Pro: redraw it whenever Pro is gained or lost.
            launch { container.billing.isPro.collect { com.fitdecoded.india.widget.FitDecodedWidgetProvider.refreshAll(this@FitDecodedApp) } }
            // Signed in, signed out, session ended or another account: the widgets follow at once, not when the app is left.
            launch {
                container.auth.session.map { it?.userId }.distinctUntilChanged().drop(1)
                    .collect { com.fitdecoded.india.widget.FitDecodedWidgetProvider.refreshAll(this@FitDecodedApp) }
            }
            // When Pro or the trial ends, ask the server again so the AI credit on screen is the free one, not the old one.
            launch {
                var was = container.billing.isPro.value
                container.billing.isPro.collect { now ->
                    if (was && !now) launch { runCatching { container.owner.hello(null, null) } }
                    was = now
                }
            }
            // AI is managed by the owner only: a key the user once added in the app is no longer used, so remove it.
            if (container.secure.get(SecureStore.GEMINI_KEY) != null) container.secure.put(SecureStore.GEMINI_KEY, null)
            // Installs that were left on "Offline" before the built-in key existed are switched to Gemini once.
            val aiFlags = getSharedPreferences("fd_flags", MODE_PRIVATE)
            if (com.fitdecoded.india.ai.AiService.hasBuiltInKey && !aiFlags.getBoolean("ai_builtin_default", false)) {
                // Older builds copied the built-in key into the user's key slot; clear that copy so Settings is accurate.
                if (container.secure.get(SecureStore.GEMINI_KEY) == BuildConfig.GEMINI_API_KEY) container.secure.put(SecureStore.GEMINI_KEY, null)
                if (container.settings.current().aiProvider == com.fitdecoded.india.data.prefs.AiProvider.NONE) {
                    container.settings.setAiProvider(com.fitdecoded.india.data.prefs.AiProvider.GEMINI)
                }
                aiFlags.edit().putBoolean("ai_builtin_default", true).apply()
            }
        }
    }
}

val android.content.Context.container: AppContainer get() = (applicationContext as FitDecodedApp).container
