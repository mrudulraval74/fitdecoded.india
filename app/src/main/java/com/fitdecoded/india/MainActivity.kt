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
            intent?.getStringExtra("route")?.let { pendingRoute.value = it }
        }
        publishShortcuts()
        setContent {
            val appearance by c.settings.settings.collectAsStateWithLifecycle(null)
            FitDecodedTheme(appearance?.themeMode ?: com.fitdecoded.india.ui.theme.ThemeMode.SYSTEM) {
                val settings by c.settings.settings.collectAsStateWithLifecycle(null)
                val session by c.auth.session.collectAsStateWithLifecycle()
                val callback by c.auth.callback.collectAsStateWithLifecycle()
                val routeToOpen by pendingRoute.collectAsStateWithLifecycle()
                var splashDone by rememberSaveable { mutableStateOf(false) }
                var unlocked by rememberSaveable { mutableStateOf(false) }
                var cloudCheck by remember(session?.userId, settings?.onboarded) { mutableStateOf<Boolean?>(null) }
                // Whose data is on this phone. A different account that hasn't set anything up yet simply takes over;
                // one with data waiting must not see it (stage 5).
                var dataOwner by remember(session?.userId) { mutableStateOf(c.auth.dataOwner()) }
                val otherAccountsData = session != null && dataOwner != null && dataOwner != session?.userId
                LaunchedEffect(otherAccountsData, settings?.onboarded) {
                    val uid = session?.userId
                    if (otherAccountsData && settings?.onboarded == false && uid != null) { c.auth.claimData(uid); dataOwner = uid }
                }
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
                LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { c.sync.live() } }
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
                AppBackground { Box(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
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
                        otherAccountsData = otherAccountsData && s?.onboarded == true,
                    )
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
                                                FDBrandHero(R.drawable.hero_auth_welcome, Modifier.bleed(24.dp), height = 440.dp) {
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
                            5 -> OtherAccountDataScreen(session?.email)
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
        intent.getStringExtra("route")?.let { pendingRoute.value = it }
    }

    override fun onResume() {
        super.onResume()
        // Re-check the Pro subscription with Google Play (renewals, cancellations, purchases made on another phone).
        container.billing.refresh()
        // Owner console: report this install, pick up remote settings and any Pro the owner granted.
        container.ownerSync()
    }

    override fun onStop() {
        super.onStop()
        com.fitdecoded.india.widget.FitDecodedWidgetProvider.refreshAll(this)
    }

    private fun authenticate(onSuccess: () -> Unit) {
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                // Keep LockScreen interactive so the user can tap Unlock again cleanly.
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
        Text("Developed by ${Brand.DEVELOPER}", style = MaterialTheme.typography.labelSmall, color = FD.TextFaint)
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
    otherAccountsData: Boolean = false,
): Int = when {
    !splashDone || !hasSettings -> 0
    biometricLocked && !unlocked -> 1
    authConfigured && !signedIn -> 4
    otherAccountsData -> 5
    !onboarded -> 2
    else -> 3
}

/**
 * Shown when an account signs in on a phone that holds another account's data (data stays on the phone after
 * sign-out). That data must not be opened from a different account: erase it, or sign out so its owner can sign in.
 */
@androidx.compose.runtime.Composable
private fun OtherAccountDataScreen(email: String?) {
    val c = LocalContext.current.container
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var erasing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScrollSafe().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        Icon(Icons.Default.Lock, null, tint = FD.Accent, modifier = Modifier.size(48.dp))
        Text("This phone has another account's data", style = MaterialTheme.typography.headlineSmall)
        Text(
            "The fitness data on this phone belongs to a different FitDecoded account" + (email?.let { ", not $it" } ?: "") +
                ". To keep it private, it can't be opened from this account.\n\nIf it's yours, sign out and sign in with the account you used before. " +
                "Otherwise, erase this phone's data to start fresh.",
            style = MaterialTheme.typography.bodyMedium, color = FD.TextMuted,
        )
        PrimaryButton("Sign out", { scope.launch { c.auth.signOut() } }, Modifier.fillMaxWidth())
        SecondaryButton("Erase this phone's data", { erasing = true }, Modifier.fillMaxWidth(), color = FD.Error)
    }
    if (erasing) com.fitdecoded.india.ui.screens.profile.ResetAppDialog { erasing = false }
}
