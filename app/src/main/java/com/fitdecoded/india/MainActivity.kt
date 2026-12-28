package com.fitdecoded.india

import com.fitdecoded.india.ui.i18n.Text
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.fitdecoded.india.ui.components.LocalSnackbar
import com.fitdecoded.india.ui.components.AppBackground
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitdecoded.india.data.prefs.Settings
import com.fitdecoded.india.ui.components.*
import com.fitdecoded.india.ui.nav.AppNav
import com.fitdecoded.india.ui.screens.onboarding.DeveloperCredit
import com.fitdecoded.india.ui.screens.onboarding.OnboardingScreen
import com.fitdecoded.india.ui.theme.FD
import com.fitdecoded.india.ui.theme.FitDecodedTheme
import kotlinx.coroutines.delay
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.lifecycle.repeatOnLifecycle

/** FragmentActivity is required by BiometricPrompt. */
class MainActivity : FragmentActivity() {
    private val pendingRoute = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val c = container
        if (savedInstanceState == null) {
            intent?.data?.let { c.auth.handleCallback(it) }
            intent?.getStringExtra("route")?.takeIf { com.fitdecoded.india.ui.nav.R.isExternalEntry(it) }?.let { pendingRoute.value = it }
            intent?.let(::startFromWidget)
        }
        publishShortcuts()
        setContent {
            val session by c.auth.session.collectAsStateWithLifecycle()
            val appearance by c.settings.settings.collectAsStateWithLifecycle(null)
            // Every page after the splash and lock screens starts with a dark header, so the status bar matches it.
            var darkHeader by remember { mutableStateOf(false) }
            FitDecodedTheme(appearance?.themeMode ?: com.fitdecoded.india.ui.theme.ThemeMode.SYSTEM, darkStatusBar = darkHeader) {
                val settings by c.settings.settings.collectAsStateWithLifecycle(null)
                val callback by c.auth.callback.collectAsStateWithLifecycle()
                val routeToOpen by pendingRoute.collectAsStateWithLifecycle()
                var splashDone by rememberSaveable { mutableStateOf(false) }
                var unlocked by rememberSaveable { mutableStateOf(false) }
                var cloudCheck by remember(session?.userId, settings?.onboarded) { mutableStateOf<Boolean?>(null) }
                LaunchedEffect(session?.userId) { unlocked = false }
                // With the app lock on, the recent-apps preview mustn't show health data either.
                val lockOn = settings?.biometricLock == true
                LaunchedEffect(lockOn) { if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!lockOn) }
                // Turning the lock on in Settings mustn't lock the person out on the spot (FIT-52): the switch says so,
                // and the lock starts the next time the app comes back from the background.
                LaunchedEffect(Unit) { AppLockEvents.enabledHere.collect { unlocked = true } }
                LaunchedEffect(settings != null) {
                    val s = settings ?: return@LaunchedEffect
                    if (!s.onboarded) delay(600)
                    splashDone = true
                }
                LaunchedEffect(session?.userId, settings?.onboarded) {
                    cloudCheck = if (session != null && settings?.onboarded == false) c.sync.hasCloudData() else false
                }
                // Live sync while the app is on screen.
                val lifecycle = LocalLifecycleOwner.current.lifecycle
                LaunchedEffect(lifecycle, session?.userId) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { c.sync.live() } }
                // Health Connect: sync on open / return to the app, then every minute while it is on screen.
                LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { com.fitdecoded.india.health.HealthAutoSync.live(this@MainActivity) } }
                // Re-lock when the app goes to the background.
                val owner = LocalLifecycleOwner.current
                DisposableEffect(owner) {
                    val obs = LifecycleEventObserver { _, e ->
                        if (e == Lifecycle.Event.ON_STOP && !isChangingConfigurations) { unlocked = false; c.sync.onAppLeft() }
                        if (e == Lifecycle.Event.ON_START) c.sync.onAppOpened()
                    }
                    owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
                }
                // Content keeps clear of the camera cutout in landscape and stays a readable width on tablets,
                // foldables and phones turned sideways; the background still fills the screen.
                AppBackground {
                if (darkHeader) Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.systemBars.union(WindowInsets.displayCutout)).background(com.fitdecoded.india.ui.theme.FDBrand.Header))
                // The bottom bar reaches the screen's edge, behind the system's own navigation.
                if (com.fitdecoded.india.ui.nav.tabBarShown.value) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .windowInsetsBottomHeight(WindowInsets.systemBars.union(WindowInsets.displayCutout)).background(FD.Panel))
                Box(
                    Modifier.fillMaxSize()
                        .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                        .imePadding()
                        .wrapContentWidth(Alignment.CenterHorizontally)
                        .widthIn(max = 840.dp)
                        .fillMaxWidth(),
                ) {
                    com.fitdecoded.india.owner.ForceUpdateDialog()
                    val s = settings
                    val stage = resolveLaunchStage(
                        splashDone = splashDone,
                        hasSettings = s != null,
                        biometricLocked = s?.biometricLock == true,
                        unlocked = unlocked,
                        authConfigured = c.auth.configured,
                        signedIn = session != null,
                        onboarded = s?.onboarded == true,
                    )
                    SideEffect { darkHeader = stage >= 2 }
                    AnimatedContent(stage, label = "stage", transitionSpec = {
                        (fadeIn(tween(420, delayMillis = 80)) + scaleIn(tween(520, easing = FastOutSlowInEasing), initialScale = 0.9f)) togetherWith
                            (fadeOut(tween(260)) + scaleOut(tween(360), targetScale = 1.08f))
                    }) { st ->
                        when (st) {
                            0 -> Splash()
                            1 -> LockScreen { authenticate { unlocked = true } }
                            2 -> {
                                // Onboarding lives outside AppNav, so it needs its own snackbar host for validation messages.
                                val host = remember { SnackbarHostState() }
                                CompositionLocalProvider(LocalSnackbar provides host) {
                                    Box(Modifier.fillMaxSize()) {
                                        when (cloudCheck) {
                                            null -> InlineLoader(modifier = Modifier.align(Alignment.Center))
                                            true -> Column(Modifier.fillMaxSize().verticalScrollSafe().padding(start = 24.dp, end = 24.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                                FDBrandHero(R.drawable.hero_auth_welcome, Modifier.bleed(24.dp), height = 220.dp) {
                                                    HeroPill("Welcome back")
                                                    BrandHeadline()
                                                    com.fitdecoded.india.ui.components.BrandTagline()
                                                }
                                                com.fitdecoded.india.ui.screens.account.RestoreCard(onSkip = { cloudCheck = false })
                                            }
                                            false -> OnboardingScreen(onDone = {})
                                        }
                                        SnackbarHost(host, Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp).imePadding()) {
                                            Snackbar(it, containerColor = FD.CardRaised, contentColor = FD.Text, actionColor = FD.Accent)
                                        }
                                    }
                                }
                            }
                            4 -> {
                                val host = remember { SnackbarHostState() }
                                CompositionLocalProvider(LocalSnackbar provides host) {
                                    Box(Modifier.fillMaxSize()) {
                                        com.fitdecoded.india.ui.screens.account.AuthScreen(onDone = {})
                                        SnackbarHost(host, Modifier.align(Alignment.BottomCenter).imePadding()) {
                                            Snackbar(it, containerColor = FD.CardRaised, contentColor = FD.Text, actionColor = FD.Accent)
                                        }
                                    }
                                }
                            }
                            else -> AppNav(pendingRoute = routeToOpen, onRouteConsumed = { pendingRoute.value = null })
                        }
                    }
                    val cb = callback
                    if (stage != 4 && cb is com.fitdecoded.india.auth.SupabaseAuth.Callback.Recovery) {
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { c.auth.consumeCallback() },
                            containerColor = FD.Panel,
                            text = { com.fitdecoded.india.ui.screens.account.NewPasswordCard(cb, inDialog = true) },
                            confirmButton = {},
                        )
                    }
                    val busy by com.fitdecoded.india.ui.components.Busy.count.collectAsStateWithLifecycle()
                    com.fitdecoded.india.ui.components.LoadingOverlay(busy > 0)
                } }
            }
        }
    }

    /**
     * Long-press the app icon: Snap a meal, Log water, Train. Built in code (not shortcuts.xml) so they
     * point at whichever build is installed, including the ".staging" one.
     */
    private fun publishShortcuts() = runCatching {
        fun shortcut(id: String, label: String, route: String, icon: Int) =
            androidx.core.content.pm.ShortcutInfoCompat.Builder(this, id)
                .setShortLabel(com.fitdecoded.india.ui.i18n.Translator.lookup(label))
                .setIcon(androidx.core.graphics.drawable.IconCompat.createWithResource(this, icon))
                .setIntent(android.content.Intent(android.content.Intent.ACTION_VIEW, null, this, MainActivity::class.java).putExtra("route", route))
                .build()
        androidx.core.content.pm.ShortcutManagerCompat.setDynamicShortcuts(this, listOf(
            shortcut("snap_meal", "Snap a meal", com.fitdecoded.india.ui.nav.R.SNAP, R.drawable.ic_shortcut_camera),
            shortcut("log_water", "Log water", com.fitdecoded.india.ui.nav.R.WATER, R.drawable.ic_shortcut_water),
            shortcut("train", "Train", com.fitdecoded.india.ui.nav.R.TRAIN, R.drawable.ic_shortcut_train),
        ))
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.let { container.auth.handleCallback(it) }
        intent.getStringExtra("route")?.takeIf { com.fitdecoded.india.ui.nav.R.isExternalEntry(it) }?.let { pendingRoute.value = it }
        startFromWidget(intent)
    }

    /** The Workout widget's Start: begin today's plan day and open the workout (behind app lock, if it is on). */
    private fun startFromWidget(intent: android.content.Intent) {
        val dayId = intent.getLongExtra(com.fitdecoded.india.widget.WidgetKit.EXTRA_START_DAY, 0L)
        if (dayId <= 0L) return
        val name = intent.getStringExtra(com.fitdecoded.india.widget.WidgetKit.EXTRA_START_NAME) ?: "Workout"
        intent.removeExtra(com.fitdecoded.india.widget.WidgetKit.EXTRA_START_DAY)
        if (com.fitdecoded.india.widget.widgetsSignedOut(this)) return
        val repo = container.repo
        container.appScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { if (repo.sessionDao.open() == null) repo.startSession(name, dayId) }
            pendingRoute.value = com.fitdecoded.india.ui.nav.R.SESSION
        }
    }

    override fun onResume() {
        super.onResume()
        // Re-check the Pro subscription with Google Play (renewals, cancellations, purchases made on another phone).
        container.billing.refresh()
        // Owner console: report this install, pick up remote settings and any Pro the owner granted.
        container.ownerSync()
        showTrialEndOnce()
    }

    /** The first time the app opens after the free trial ended without a plan, show the trial recap and the plans. */
    private fun showTrialEndOnce() {
        val billing = container.billing
        val until = billing.endedTrialUntil ?: return
        if (billing.isPro.value || pendingRoute.value != null) return
        val flags = getSharedPreferences("fd_flags", MODE_PRIVATE)
        if (flags.getLong("trial_end_shown", 0L) >= until) return
        flags.edit().putLong("trial_end_shown", until).apply()
        pendingRoute.value = com.fitdecoded.india.ui.nav.R.TRIAL_END
    }

    private fun isDeviceSecure(): Boolean =
        getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure == true

    override fun onStop() {
        super.onStop()
        com.fitdecoded.india.widget.FitDecodedWidgetProvider.refreshAll(this)
    }

    private fun authenticate(onSuccess: () -> Unit) {
        // The phone's screen lock or fingerprint was removed after the app lock was turned on: there is nothing
        // to check against, so let the user in instead of locking them out of their data for good.
        val can = androidx.biometric.BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
        if (can == androidx.biometric.BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ||
            can == androidx.biometric.BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ||
            can == androidx.biometric.BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE && !isDeviceSecure()
        ) { onSuccess(); return }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                // No screen lock or biometrics left on the phone: don't lock the user out.
                if (errorCode == BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL ||
                    errorCode == BiometricPrompt.ERROR_NO_BIOMETRICS && !isDeviceSecure() ||
                    errorCode == BiometricPrompt.ERROR_HW_NOT_PRESENT && !isDeviceSecure()
                ) onSuccess()
                // Otherwise keep LockScreen interactive so the user can tap Unlock again cleanly.
            }
        })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock FitDecoded").setSubtitle("Your fitness data is protected")
            .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL).build())
    }
}

@Composable
private fun Splash() {
    Column(Modifier.fillMaxSize().verticalScrollSafe().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        BrandLogo(170.dp)
        Spacer(Modifier.height(20.dp))
        Wordmark(fontSize = 34)
        Spacer(Modifier.height(8.dp))
        Text(Brand.TAGLINE, style = MaterialTheme.typography.labelLarge, color = FD.TextMuted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        com.fitdecoded.india.ui.components.BarbellLoader(size = 64.dp)
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val quote = remember { com.fitdecoded.india.ui.components.GymQuotes.next(ctx) }
        Text("“$quote”", style = MaterialTheme.typography.bodyMedium, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
            color = FD.TextMuted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp, start = 16.dp, end = 16.dp))
        Spacer(Modifier.weight(1f, fill = false).height(60.dp))
        Text("Developed by ${Brand.DEVELOPER}", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint, textAlign = TextAlign.Center)
    }
}

@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    LaunchedEffect(Unit) { onUnlock() }
    Column(Modifier.fillMaxSize().verticalScrollSafe().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        BrandLogo(110.dp)
        Spacer(Modifier.height(24.dp))
        Icon(Icons.Default.Lock, null, tint = FD.Accent, modifier = Modifier.size(32.dp))
        Text("FitDecoded is locked", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Unlock", onUnlock)
    }
}

internal fun resolveLaunchStage(
    splashDone: Boolean,
    hasSettings: Boolean,
    biometricLocked: Boolean,
    unlocked: Boolean,
    authConfigured: Boolean,
    signedIn: Boolean,
    onboarded: Boolean,
): Int = when {
    !splashDone || !hasSettings -> 0
    biometricLocked && !unlocked -> 1
    authConfigured && !signedIn -> 4
    !onboarded -> 2
    else -> 3
}

/** Sent by the App lock switch when the person turns the lock on while using the app. */
object AppLockEvents {
    val enabledHere = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
}
