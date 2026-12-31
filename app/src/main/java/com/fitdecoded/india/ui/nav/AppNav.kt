package com.fitdecoded.india.ui.nav

import com.fitdecoded.india.ui.help.coachTarget
import kotlinx.coroutines.flow.first
import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.background
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.navigation.NavBackStackEntry
import com.fitdecoded.india.container
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fitdecoded.india.ui.components.LocalSnackbar
import com.fitdecoded.india.ui.components.PageEnter
import com.fitdecoded.india.ui.screens.fuel.*
import com.fitdecoded.india.ui.screens.home.HomeScreen
import com.fitdecoded.india.ui.screens.lifestyle.*
import com.fitdecoded.india.ui.screens.profile.*
import com.fitdecoded.india.ui.screens.progress.*
import com.fitdecoded.india.ui.screens.train.*
import com.fitdecoded.india.ui.screens.weight.AddWeightScreen
import com.fitdecoded.india.ui.screens.weight.WeightHistoryScreen
import com.fitdecoded.india.ui.theme.FD
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

/**
 * Four labelled tabs around a raised + button: Today · Food · [+ Log] · Train · You.
 * + opens "Log anything" (Snap is its first tile). "You" holds Progress and Health behind one switch;
 * [aliases] are the other routes that show the same tab, so old links still land on it.
 */
private data class Tab(val route: String, val label: String, val icon: ImageVector, val aliases: Set<String> = emptySet()) {
    fun owns(r: String?) = r == route || r in aliases
}
private val tabs = listOf(
    Tab(R.HOME, "Today", Icons.Default.Home),
    Tab(R.FUEL, "Food", Icons.Default.Restaurant),
    Tab(R.TRAIN, "Train", Icons.Default.FitnessCenter),
    Tab(R.PROGRESS, "You", Icons.Default.Person, aliases = setOf(R.HEALTH_HUB)),
)
private fun isTabRoot(r: String?) = tabs.any { it.owns(r) }
/** Pages that show the bottom bar: the tab roots. */
private fun showsBar(r: String?) = isTabRoot(r)

/**
 * Opens a bottom-bar tab, keeping each tab's own page and scroll for when you come back to it.
 *
 * Today is the graph's start page, and it must never ask to restore saved state. Leaving a page for
 * Today saves that page's state under Today's id too (Navigation does this for the page named in
 * popUpTo), so "restore Today" put the page you just left straight back. That is why tapping Today
 * sometimes did nothing: most often after opening Food from the Today page (a day in the week strip,
 * the calories card or Today's meals) rather than from the tab bar.
 */
private fun NavHostController.switchTab(route: String, restore: Boolean = true) {
    val start = graph.findStartDestination()
    // Going "to" the start tab (Today) is just going back to it. Navigating to it with a saved-state pop left a
    // copy whose data never loaded (seen when a reminder notification opened the app with route=home).
    if (route == start.route) { popBackStack(start.id, inclusive = false); return }
    navigate(route) {
        popUpTo(start.id) { saveState = true }
        launchSingleTop = true
        restoreState = restore && route != start.route
    }
}

private const val PICKED = "picked_exercise"

@Composable
fun AppNav(pendingRoute: String? = null, onRouteConsumed: () -> Unit = {}) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    // The tab bar hides while the keyboard is open so it never sits on top of the field being typed in.
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    val imeOpen = WindowInsets.isImeVisible
    val showBar = showsBar(route) && !imeOpen
    val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    LaunchedEffect(pendingRoute) {
        val target = pendingRoute ?: return@LaunchedEffect
        // Opened from a notification, the widget or a shortcut: this runs before the pages exist, and moving to one
        // then crashed the app. Wait for the first page to be there and drawn.
        nav.currentBackStackEntryFlow.first()
        repeat(2) { withFrameNanos { } }
        if (target.isNotBlank() && target != route) {
            if (isTabRoot(target)) {
                // The tab itself, not the page last left open inside it.
                nav.switchTab(target, restore = false)
            } else {
                nav.navigate(target) { launchSingleTop = true }
            }
        }
        onRouteConsumed()
    }
    val settingsState by appCtx.container.settings.settings.collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    var showLog by remember { mutableStateOf(false) }
    var showIssueReport by remember { mutableStateOf(false) }
    // Remember which features this person has opened (for "New to you" and Discover), and count it for
    // the anonymous usage report when they have allowed that.
    LaunchedEffect(route) {
        if (route == R.PROGRESS) com.fitdecoded.india.ui.screens.home.FirstWeekPrefs.markProgressSeen(appCtx)
        val id = com.fitdecoded.india.ui.screens.home.toolIdForRoute(route) ?: return@LaunchedEffect
        appCtx.container.settings.markToolUsed(id)
        com.fitdecoded.india.owner.UsageReport.open(appCtx, id)
    }
    CompositionLocalProvider(
        LocalSnackbar provides snackbar,
        com.fitdecoded.india.ui.components.LocalIssueReporter provides { showIssueReport = true },
    ) {
      Box(Modifier.fillMaxSize()) {
        Scaffold(containerColor = FD.Clear, snackbarHost = { SnackbarHost(snackbar) { Snackbar(it, containerColor = FD.CardRaised, contentColor = FD.Text, actionColor = FD.Accent) } },
            bottomBar = {
                if (showBar) TabBar(route, onLog = { showLog = true }) { t -> nav.switchTab(t) }
            }) { pad ->
                Box(Modifier.fillMaxSize()) {
                    Graph(nav, Modifier.padding(pad))
                    com.fitdecoded.india.ui.help.PageTipBar(route, { nav.navigate(R.GUIDE) { launchSingleTop = true } },
                        Modifier.align(Alignment.BottomCenter).padding(bottom = pad.calculateBottomPadding()))
                }
            }
        // Lives as long as the app screen, so a one-tap log's "Undo" still works after the sheet closes.
        val appActions = com.fitdecoded.india.ui.components.rememberActions()
        if (showIssueReport) com.fitdecoded.india.ui.components.IssueReportDialog(
            page = issueReportPageName(route),
            owner = appCtx.container.owner,
            onDismiss = { showIssueReport = false },
            onSent = {
                showIssueReport = false
                scope.launch { snackbar.showSnackbar("Thanks — your issue report was sent.") }
            },
        )
        if (showLog) {
            com.fitdecoded.india.ui.screens.log.LogSheet(
                actions = appActions,
                onDismiss = { showLog = false },
                go = { r -> showLog = false; nav.navigate(r) { launchSingleTop = true } },
            )
        }
        var crash by remember { mutableStateOf(com.fitdecoded.india.util.CrashReporter.pending(appCtx)) }
        crash?.let { report ->
            com.fitdecoded.india.ui.components.ConfirmDialog(
                "FitDecoded closed unexpectedly",
                "Sorry about that. Send the crash details to the developer so it can be fixed? It's one tap and contains only technical information about the app and your phone model, no health data.",
                "Send report",
                {
                    crash = null
                    // Straight to the developer's server; if that can't be reached, fall back to the share sheet.
                    scope.launch {
                        if (appCtx.container.owner.sendCrash(report)) {
                            com.fitdecoded.india.util.CrashReporter.clear(appCtx)
                            android.widget.Toast.makeText(appCtx, "Thanks, report sent", android.widget.Toast.LENGTH_SHORT).show()
                        } else com.fitdecoded.india.util.CrashReporter.share(appCtx, report)
                    }
                },
                { com.fitdecoded.india.util.CrashReporter.clear(appCtx); crash = null },
            )
        }
        val s = settingsState
        // Existing users agree to a new privacy policy version before anything else; then the first-visit tour.
        AnimatedVisibility(s != null && !s.policyCurrent, enter = fadeIn(), exit = fadeOut()) {
            com.fitdecoded.india.ui.components.PolicyUpdateScreen()
        }
        // First visit, or "Replay tour" in the App guide: the guided tour on Today, pointing at the real buttons.
        var coach by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(s?.policyCurrent, s?.tourSeen) {
            if (s != null && s.policyCurrent && !s.tourSeen) {
                if (route != R.HOME) nav.switchTab(R.HOME)
                kotlinx.coroutines.delay(700) // let Today and the bottom bar settle first
                coach = true
                appCtx.container.settings.setTourSeen(true)
            }
        }
        LaunchedEffect(coach) { com.fitdecoded.india.ui.help.TourRequests.coachOpen.value = coach }
        if (coach && showBar) com.fitdecoded.india.ui.help.CoachTour(com.fitdecoded.india.ui.help.firstDaySteps) { coach = false }
        val slides by com.fitdecoded.india.ui.help.TourRequests.slides
        AnimatedVisibility(slides, enter = fadeIn(), exit = fadeOut()) {
            com.fitdecoded.india.ui.help.AppTour(onDone = { com.fitdecoded.india.ui.help.TourRequests.slides.value = false })
        }
      }
    }
}

private fun issueReportPageName(route: String?): String {
    val path = route.orEmpty().substringBefore('?').trim('/')
    return when (path) {
        "food/add" -> "Add food"
        "food/photo" -> "Meal photo"
        "food/barcode" -> "Barcode scanner"
        else -> path.substringAfterLast('/').ifBlank { "Today" }
            .replace('_', ' ').replace('-', ' ')
            .split(' ').filter(String::isNotBlank)
            .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
    }
}

@Composable
private fun Graph(nav: NavHostController, modifier: Modifier) {
    // Today is always at the bottom of the stack, so going there is going back; a second copy never loads its data.
    val go: (String) -> Unit = { if (it == R.HOME) nav.popBackStack(R.HOME, inclusive = false) else nav.navigate(it) { launchSingleTop = true } }
    // Never past Today: a quick second tap on the back arrow removed Today as well, which left an empty page and a
    // Today tab that did nothing until the app was restarted.
    val back: () -> Unit = { if (nav.previousBackStackEntry != null) nav.popBackStack() }
    // After a meal is logged, close every food-logging screen that is open (search, snap, barcode) and land
    // where the user started: Today when they came from the home page, the Fuel diary when they came from there.
    val loggingRoutes = setOf(R.FOOD_ADD, R.FOOD_PHOTO, R.BARCODE)
    val logged: () -> Unit = {
        while (nav.currentBackStackEntry?.destination?.route in loggingRoutes && nav.previousBackStackEntry != null) nav.popBackStack()
    }
    NavHost(nav, startDestination = R.HOME, modifier = modifier,
        enterTransition = { if (isTabSwitch()) Motion.tabIn else Motion.pushIn },
        exitTransition = { if (isTabSwitch()) Motion.tabOut else Motion.pushOut },
        popEnterTransition = { if (isTabSwitch()) Motion.tabIn else Motion.popIn },
        popExitTransition = { if (isTabSwitch()) Motion.tabOut else Motion.popOut }) {
        // Pro screens show the paywall instead of their content until the user subscribes (see ProPlans.proRoutes).
        // Every feature page shows its own photo in its hero (see FeatureHeroes); tab roots choose theirs.
        fun screen(route: String, arguments: List<androidx.navigation.NamedNavArgument> = emptyList(), content: @Composable (NavBackStackEntry) -> Unit) =
            composable(route, arguments) { e -> PageEnter { com.fitdecoded.india.ui.components.FeatureHero(route) { content(e) } } }
        fun page(route: String, content: @Composable () -> Unit) = composable(route) { PageEnter(content) }
        fun gated(route: String, arguments: List<androidx.navigation.NamedNavArgument> = emptyList(), free: com.fitdecoded.india.ui.screens.pro.FreeAlternative? = null, content: @Composable (NavBackStackEntry) -> Unit) =
            screen(route, arguments) { e -> com.fitdecoded.india.ui.screens.pro.ProGate(com.fitdecoded.india.billing.ProPlans.featureFor(route), back, com.fitdecoded.india.billing.ProPlans.screenName(route), free) { content(e) } }
        page(R.PAYWALL) { com.fitdecoded.india.ui.screens.pro.PaywallScreen(back) }
        page(R.TRIAL_END) { com.fitdecoded.india.ui.screens.pro.TrialEndScreen(back) }
        page(R.HOME) { HomeScreen(go) }
        page(R.TRAIN) { TrainScreen(go) }
        page(R.FUEL) { FuelScreen(go) }
        page(R.HEALTH_HUB) { com.fitdecoded.india.ui.screens.you.YouScreen(go, initial = com.fitdecoded.india.ui.screens.you.YouSection.HEALTH) }
        page(R.PROGRESS) { com.fitdecoded.india.ui.screens.you.YouScreen(go) }
        page(R.PROFILE) { SettingsPage(go, back) }  // old name of the Settings page, kept for saved links
        screen(R.ACTIVITY_LOG) { com.fitdecoded.india.ui.screens.log.ActivityLogScreen(go, back) }
        screen(R.ARRANGE_TODAY) { com.fitdecoded.india.ui.screens.home.ArrangeTodayScreen(back) }
        screen(R.GUIDE) {
            val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
            val sc = rememberCoroutineScope()
            com.fitdecoded.india.ui.help.UserGuideScreen(go, back, onReplayTour = { sc.launch { ctx.container.settings.setTourSeen(false) } })
        }
        gated(R.PHOTO, listOf(navArgument("id") { type = NavType.LongType })) { com.fitdecoded.india.ui.screens.progress.PhotoDetailScreen(it.arguments!!.getLong("id"), go, back) }
        gated(R.RECIPE_LIBRARY) { RecipeLibraryScreen(go, back) }
        gated(R.RECIPE_AI) { com.fitdecoded.india.ui.screens.fuel.AiRecipeScreen(back) }
        gated(R.LIBRARY_RECIPE, listOf(navArgument("i") { type = NavType.IntType })) { LibraryRecipeScreen(it.arguments!!.getInt("i"), go, back) }
        gated(R.PLAN_BUILDER) { PlanBuilderScreen(go, back) }
        gated(R.TRANSFORMATION) { com.fitdecoded.india.ui.screens.train.TransformationScreen(go, back) }
        gated(R.MEAL_PLAN) { com.fitdecoded.india.ui.screens.fuel.MealPlanScreen(go, back) }
        gated(R.SAVED_MEALS) { com.fitdecoded.india.ui.screens.fuel.SavedMealsScreen(back) }
        gated(R.FASTING) { com.fitdecoded.india.ui.screens.lifestyle.FastingScreen(back) }
        gated(R.HEALTH) { com.fitdecoded.india.ui.screens.lifestyle.HealthScreen(back, go) }
        gated(R.BREATHWORK) { com.fitdecoded.india.ui.screens.lifestyle.BreathworkScreen(back) }
        gated(R.BIOMARKERS) { com.fitdecoded.india.ui.screens.lifestyle.BiomarkersScreen(back) }
        gated(R.CYCLE) { com.fitdecoded.india.ui.screens.lifestyle.CycleScreen(back) }
        page(R.AUTH) { com.fitdecoded.india.ui.screens.account.AuthScreen(onDone = back, onBack = back) }
        screen(R.ACCOUNT) { com.fitdecoded.india.ui.screens.profile.BackupSyncScreen(go, back, showAccount = true) }

        screen(R.WEIGHT) { WeightHistoryScreen(go, back) }
        screen(R.WEIGHT_ADD, listOf(navArgument("ocr") { type = NavType.BoolType; defaultValue = false })) { AddWeightScreen(it.arguments!!.getBoolean("ocr"), back) }

        val mealArgs = listOf(navArgument("meal") { type = NavType.StringType; defaultValue = "auto" }, navArgument("day") { type = NavType.LongType; defaultValue = 0L })
        val photoArgs = mealArgs + navArgument("cam") { type = NavType.BoolType; defaultValue = false }
        fun day(v: Long) = if (v == 0L) com.fitdecoded.india.util.Dates.today() else v
        fun mealSlot(raw: String?) = if (raw.isNullOrBlank() || raw == "auto") com.fitdecoded.india.ui.screens.home.defaultMeal().name else R.decodeArg(raw)
        screen(R.FOOD_ADD, mealArgs) { AddFoodScreen(mealSlot(it.arguments!!.getString("meal")), day(it.arguments!!.getLong("day")), go, back, onLogged = logged) }
        gated(R.FOOD_PHOTO, photoArgs) { FoodPhotoScreen(mealSlot(it.arguments!!.getString("meal")), day(it.arguments!!.getLong("day")), go, back, openCamera = it.arguments!!.getBoolean("cam"), onLogged = logged) }
        gated(R.BARCODE, mealArgs) { BarcodeScreen(mealSlot(it.arguments!!.getString("meal")), day(it.arguments!!.getLong("day")), go, back, onLogged = logged) }
        screen(R.FOOD_EDIT, listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L }, navArgument("barcode") { type = NavType.StringType; defaultValue = "" }, navArgument("category") { type = NavType.StringType; defaultValue = "" })) {
            FoodEditScreen(it.arguments!!.getLong("id"), R.decodeArg(it.arguments!!.getString("barcode").orEmpty()), back, R.decodeArg(it.arguments!!.getString("category").orEmpty()))
        }
        screen(R.RECIPES) { RecipesScreen(go, back) }
        screen(R.RECIPE_EDIT, listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L })) { RecipeEditScreen(it.arguments!!.getLong("id"), back) }
        gated(R.NUTRITION_INSIGHTS) { NutritionInsightsScreen(back) }

        screen(R.SESSION) { e ->
            val p by e.savedStateHandle.getStateFlow<Long?>(PICKED, null).collectAsState()
            SessionScreen(go, p, { e.savedStateHandle.remove<Long>(PICKED) }, back) { id, prs -> nav.navigate(R.afterWorkout(id, prs)) { popUpTo(R.SESSION) { inclusive = true } } }
        }
        screen(R.EXERCISES, listOf(navArgument("pick") { type = NavType.BoolType; defaultValue = false })) {
            ExerciseLibraryScreen(it.arguments!!.getBoolean("pick"), go, onPick = { id -> nav.previousBackStackEntry?.savedStateHandle?.set(PICKED, id); back() }, back)
        }
        screen(R.EXERCISE, listOf(navArgument("id") { type = NavType.LongType })) { ExerciseDetailScreen(it.arguments!!.getLong("id"), go, back) }
        gated(R.EXERCISE_EDIT, listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L })) { ExerciseEditScreen(it.arguments!!.getLong("id"), back) }
        screen(R.PLANS) { PlansScreen(go, back) }
        screen(R.PLAN, listOf(navArgument("id") { type = NavType.LongType })) { e ->
            val p by e.savedStateHandle.getStateFlow<Long?>(PICKED, null).collectAsState()
            PlanDetailScreen(e.arguments!!.getLong("id"), p, { e.savedStateHandle.remove<Long>(PICKED) }, go, back)
        }
        screen(R.HISTORY) { HistoryScreen(go, back) }
        screen(R.SESSION_DETAIL, listOf(navArgument("id") { type = NavType.LongType }, navArgument("prs") { type = NavType.IntType; defaultValue = 0 })) {
            SessionDetailScreen(it.arguments!!.getLong("id"), it.arguments!!.getInt("prs"), back)
        }
        gated(R.COACH_WORKOUT) { CoachWorkoutScreen(go, back) }
        screen(R.HYROX) { HyroxScreen(go, back) { id, prs -> nav.navigate(R.afterWorkout(id, prs)) { popUpTo(R.HYROX) { inclusive = true } } } }
        screen(R.YOGA, listOf(
            navArgument("sessionId") { type = NavType.LongType; defaultValue = 0L },
            navArgument("prs") { type = NavType.IntType; defaultValue = 0 },
        )) { e ->
            // After a workout's cooldown, the summary replaces the cooldown, so Back from the summary doesn't reopen it.
            val goFromCooldown: (String) -> Unit = { r ->
                if (r.startsWith("history/")) nav.navigate(r) { popUpTo(R.YOGA) { inclusive = true } } else go(r)
            }
            YogaScreen(goFromCooldown, back, e.arguments!!.getLong("sessionId"), e.arguments!!.getInt("prs"))
        }
        gated(R.RECORDS) { RecordsScreen(go, back) }

        gated(R.MEASUREMENTS) { MeasurementsScreen(back) }
        gated(R.PHOTOS) { PhotosScreen(go, back) }
        gated(R.COMPARE) { CompareScreen(back) }
        gated(R.REPORTS) { ReportsScreen(back) }

        screen(R.EDIT_PROFILE) { EditProfileScreen(back) }
        screen(R.TARGETS) { TargetsScreen(back) }
        screen(R.GOALS) { GoalsScreen(back) }
        screen(R.WATER) { WaterScreen(back) }
        screen(R.SLEEP) { SleepScreen(back) }
        screen(R.RECOVERY) { RecoveryScreen(back) }
        screen(R.ACTIVITY) { ActivityScreen(back) }
        // The tracker is Pro, but logging a supplement in the food diary is free: say so instead of looking like a dead end.
        val freeSupplements = com.fitdecoded.india.ui.screens.pro.FreeAlternative(
            "Just want to log a supplement?", "Add creatine, whey and more to your food diary for free. Calories and protein count towards your day.", "Log in Food (free)",
        ) { go(R.foodAdd("CUSTOM:" + com.fitdecoded.india.ui.screens.fuel.SUPPLEMENTS_MEAL, com.fitdecoded.india.util.Dates.today())) }
        gated(R.SUPPLEMENTS, free = freeSupplements) { SupplementsScreen(go, back) }
        gated(R.SUPPLEMENT, listOf(navArgument("id") { type = NavType.LongType }), freeSupplements) { SupplementDetailScreen(it.arguments!!.getLong("id"), back) }
        screen(R.MEDICAL_PROFILE) { MedicalProfileScreen(back) }
        screen(R.MEDICATIONS) { MedicationsScreen(go, back) }
        screen(R.MEDICATION, listOf(navArgument("id") { type = NavType.LongType })) { MedicationDetailScreen(it.arguments!!.getLong("id"), back) }
        gated(R.CHALLENGES) { ChallengesScreen(go, back) }
        gated(R.CHALLENGE_PLANS, listOf(
            navArgument("days") { type = NavType.IntType; defaultValue = 0 },
            navArgument("challenge") { type = NavType.LongType; defaultValue = 0L },
            navArgument("name") { type = NavType.StringType; defaultValue = "" },
            navArgument("habits") { type = NavType.StringType; defaultValue = "" },
        )) { e ->
            val a = e.arguments!!
            com.fitdecoded.india.ui.screens.train.ChallengePlansScreen(a.getInt("days"), a.getLong("challenge"), a.getString("name").orEmpty(), a.getString("habits").orEmpty(),
                nav = go, started = { back(); go(R.TRANSFORMATION) }, back = back)
        }
        gated(R.COACH_CHAT, listOf(navArgument("q") { type = NavType.StringType; defaultValue = "" })) { CoachChatScreen(go, back, it.arguments?.getString("q").orEmpty()) }
        screen(R.CARE) { com.fitdecoded.india.ui.screens.care.CareScreen(go, back) }
        screen(R.CARE_TOPIC, listOf(navArgument("id") { type = NavType.StringType })) { com.fitdecoded.india.ui.screens.care.CareTopicScreen(it.arguments?.getString("id").orEmpty(), go, back) }
        composable(R.SETTINGS, listOf(
            navArgument("section") { type = NavType.StringType; defaultValue = "" },
            navArgument("item") { type = NavType.StringType; defaultValue = "" },
        )) { e ->
            PageEnter { SettingsPage(go, back, SettingsSection.of(e.arguments?.getString("section")), SettingsItem.of(e.arguments?.getString("item"))) }
        }
        screen(R.AI_SETTINGS) { AiSettingsScreen(back) }
        screen(R.REMINDERS) { RemindersScreen(back) }
        screen(R.FEATURES, listOf(navArgument("group") { type = NavType.StringType; defaultValue = "" })) {
            com.fitdecoded.india.ui.screens.home.FeaturesScreen(go, back, it.arguments?.getString("group").orEmpty())
        }
        screen(R.BACKUP) { com.fitdecoded.india.ui.screens.profile.BackupSyncScreen(go, back) }
        screen(R.PRIVACY) { PrivacyScreen(back) }
        screen(R.ABOUT) { AboutScreen(back) }
    }
}

/** True while the tab bar shows, so the strip behind the system navigation can take the bar's colour. */
val tabBarShown = mutableStateOf(false)

/**
 * Bottom bar: fixed to the bottom edge at full width, with two tabs, the + button and two tabs. Every tab keeps
 * its label (easier to learn than icon-only), and the current one is green.
 */
@Composable
private fun TabBar(route: String?, onLog: () -> Unit, onSelect: (String) -> Unit) {
    DisposableEffect(Unit) { tabBarShown.value = true; onDispose { tabBarShown.value = false } }
    Column(Modifier.fillMaxWidth().background(FD.Panel).navigationBarsPadding()) {
        HorizontalDivider(color = FD.Border)
        Row(Modifier.fillMaxWidth().height(62.dp), verticalAlignment = Alignment.CenterVertically) {
            tabs.take(2).forEach { TabItem(it, it.owns(route), Modifier.weight(1f).coachTarget("tab_" + it.label.lowercase())) { onSelect(it.route) } }
            LogButton(onLog, Modifier.weight(1f).coachTarget("log"))
            tabs.drop(2).forEach { TabItem(it, it.owns(route), Modifier.weight(1f).coachTarget("tab_" + it.label.lowercase())) { onSelect(it.route) } }
        }
    }
}

@Composable
private fun TabItem(t: Tab, sel: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val fill by androidx.compose.animation.animateColorAsState(if (sel) FD.Accent.copy(alpha = 0.16f) else FD.Accent.copy(alpha = 0f), label = "tabPill")
    val ink = if (sel) FD.Accent else FD.TextFaint
    Column(
        modifier.fillMaxHeight()
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = sel; contentDescription = t.label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(width = 52.dp, height = 30.dp).clip(androidx.compose.foundation.shape.CircleShape).background(fill), contentAlignment = Alignment.Center) {
            Icon(t.icon, null, tint = ink, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(2.dp))
        Text(t.label, style = MaterialTheme.typography.labelSmall, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
            color = ink, maxLines = 1, softWrap = false, fontSize = 11.sp)
    }
}

/**
 * The one thing people do most: log something. Central and always one tap away. It opens
 * "Log anything", where Snap a meal is the first card and water, doses and fasting take one tap.
 */
@Composable
private fun LogButton(onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier.fillMaxHeight()
            .clickable(role = Role.Button, onClickLabel = "Log anything", onClick = onClick)
            .semantics { contentDescription = "Log anything" },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(30.dp).clip(androidx.compose.foundation.shape.CircleShape).background(FD.Accent), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Add, null, tint = FD.OnAccent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(2.dp))
        Text("Log", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
            color = FD.Text, maxLines = 1, softWrap = false, fontSize = 11.sp)
    }
}

/** Between bottom-bar tabs: a soft cross-fade with a slight zoom. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(): Boolean =
    isTabRoot(initialState.destination.route) && isTabRoot(targetState.destination.route)

/**
 * "Lift" motion used across the app. Opening a page: the new page rises and settles from slightly
 * smaller while the old one sinks back, zooms past and dims. Going back reverses it, so depth always
 * matches direction. Spring-based, so it feels physical rather than linear.
 */
private object Motion {
    private val settle = spring<Float>(dampingRatio = 0.82f, stiffness = 380f)
    private val settleOffset = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.85f, stiffness = 380f)
    val pushIn = fadeIn(tween(260, delayMillis = 60)) + scaleIn(settle, initialScale = 0.92f) + slideInVertically(settleOffset) { it / 14 }
    val pushOut = fadeOut(tween(220)) + scaleOut(tween(320, easing = FastOutSlowInEasing), targetScale = 1.06f)
    val popIn = fadeIn(tween(260, delayMillis = 40)) + scaleIn(settle, initialScale = 1.06f)
    val popOut = fadeOut(tween(200)) + scaleOut(tween(300, easing = FastOutSlowInEasing), targetScale = 0.92f) + slideOutVertically(tween(300)) { it / 14 }
    val tabIn = fadeIn(tween(240, delayMillis = 40)) + scaleIn(tween(320, easing = FastOutSlowInEasing), initialScale = 0.97f)
    val tabOut = fadeOut(tween(180))
}
