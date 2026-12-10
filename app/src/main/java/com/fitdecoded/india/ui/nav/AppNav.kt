package com.fitdecoded.india.ui.nav

import com.fitdecoded.india.ui.i18n.Text
import androidx.compose.foundation.background
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.navigation.NavBackStackEntry
import com.fitdecoded.india.container
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.fitdecoded.india.ui.components.AccentFillBrush
import com.fitdecoded.india.ui.components.glass
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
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

private data class Tab(val route: String, val label: String, val icon: ImageVector)
private val tabs = listOf(
    Tab(R.HOME, "HOME", Icons.Default.Home),
    Tab(R.TRAIN, "TRAIN", Icons.Default.FitnessCenter),
    Tab(R.FUEL, "FUEL", Icons.Default.Restaurant),
    Tab(R.HEALTH_HUB, "HEALTH", Icons.Default.MonitorHeart),
    Tab(R.PROGRESS, "PROGRESS", Icons.AutoMirrored.Filled.ShowChart),
)

private const val PICKED = "picked_exercise"

@Composable
fun AppNav(pendingRoute: String? = null, onRouteConsumed: () -> Unit = {}) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    // The floating tab bar hides while the keyboard is open so it never sits on top of the field being typed in.
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    val imeOpen = WindowInsets.isImeVisible
    val showBar = tabs.any { it.route == route } && !imeOpen
    val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    LaunchedEffect(pendingRoute) {
        val target = pendingRoute ?: return@LaunchedEffect
        if (target.isNotBlank() && target != route) {
            if (tabs.any { it.route == target }) {
                nav.navigate(target) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
            } else {
                nav.navigate(target) { launchSingleTop = true }
            }
        }
        onRouteConsumed()
    }
    val settingsState by appCtx.container.settings.settings.collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    CompositionLocalProvider(LocalSnackbar provides snackbar) {
      Box(Modifier.fillMaxSize()) {
        Scaffold(containerColor = FD.Clear, snackbarHost = { SnackbarHost(snackbar) { Snackbar(it, containerColor = FD.CardRaised, contentColor = FD.Text, actionColor = FD.Accent) } },
            bottomBar = {
                if (showBar) GlassTabBar(route) { t ->
                    nav.navigate(t) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
                }
            }) { pad ->
                Box(Modifier.fillMaxSize()) {
                    Graph(nav, Modifier.padding(pad))
                    com.fitdecoded.india.ui.help.PageTipBar(route, { nav.navigate(R.GUIDE) { launchSingleTop = true } },
                        Modifier.align(Alignment.BottomCenter).padding(bottom = pad.calculateBottomPadding()))
                }
            }
        var crash by remember { mutableStateOf(com.fitdecoded.india.util.CrashReporter.pending(appCtx)) }
        crash?.let { report ->
            com.fitdecoded.india.ui.components.ConfirmDialog(
                "FITDECODED closed unexpectedly",
                "Sorry about that. Would you like to send the crash details to the developer? They contain only technical information about the app and your phone model, no health data.",
                "Send report",
                { com.fitdecoded.india.util.CrashReporter.share(appCtx, report); crash = null },
                { com.fitdecoded.india.util.CrashReporter.clear(appCtx); crash = null },
            )
        }
        val s = settingsState
        AnimatedVisibility(s != null && !s.tourSeen, enter = fadeIn(), exit = fadeOut()) {
            com.fitdecoded.india.ui.help.AppTour(onDone = { scope.launch { appCtx.container.settings.setTourSeen(true) } })
        }
      }
    }
}

@Composable
private fun Graph(nav: NavHostController, modifier: Modifier) {
    val go: (String) -> Unit = { nav.navigate(it) { launchSingleTop = true } }
    val back: () -> Unit = { nav.popBackStack() }
    NavHost(nav, startDestination = R.HOME, modifier = modifier,
        enterTransition = { if (isTabSwitch()) Motion.tabIn else Motion.pushIn },
        exitTransition = { if (isTabSwitch()) Motion.tabOut else Motion.pushOut },
        popEnterTransition = { if (isTabSwitch()) Motion.tabIn else Motion.popIn },
        popExitTransition = { if (isTabSwitch()) Motion.tabOut else Motion.popOut }) {
        // Pro screens show the paywall instead of their content until the user subscribes (see ProPlans.proRoutes).
        fun gated(route: String, arguments: List<androidx.navigation.NamedNavArgument> = emptyList(), content: @Composable (NavBackStackEntry) -> Unit) =
            composable(route, arguments) { e -> com.fitdecoded.india.ui.screens.pro.ProGate(com.fitdecoded.india.billing.ProPlans.featureFor(route), back) { content(e) } }
        composable(R.PAYWALL) { com.fitdecoded.india.ui.screens.pro.PaywallScreen(back) }
        composable(R.HOME) { HomeScreen(go) }
        composable(R.TRAIN) { TrainScreen(go) }
        composable(R.FUEL) { FuelScreen(go) }
        composable(R.HEALTH_HUB) { HealthHubScreen(go) }
        composable(R.PROGRESS) { ProgressScreen(go) }
        composable(R.PROFILE) { ProfileScreen(go, onBack = back) }
        composable(R.GUIDE) {
            val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
            val sc = rememberCoroutineScope()
            com.fitdecoded.india.ui.help.UserGuideScreen(go, back, onReplayTour = { sc.launch { ctx.container.settings.setTourSeen(false) } })
        }
        gated(R.PHOTO, listOf(navArgument("id") { type = NavType.LongType })) { com.fitdecoded.india.ui.screens.progress.PhotoDetailScreen(it.arguments!!.getLong("id"), go, back) }
        gated(R.RECIPE_LIBRARY) { RecipeLibraryScreen(go, back) }
        gated(R.RECIPE_AI) { com.fitdecoded.india.ui.screens.fuel.AiRecipeScreen(back) }
        gated(R.LIBRARY_RECIPE, listOf(navArgument("i") { type = NavType.IntType })) { LibraryRecipeScreen(it.arguments!!.getInt("i"), go, back) }
        gated(R.PLAN_BUILDER) { PlanBuilderScreen(go, back) }
        gated(R.MEAL_PLAN) { com.fitdecoded.india.ui.screens.fuel.MealPlanScreen(go, back) }
        gated(R.SAVED_MEALS) { com.fitdecoded.india.ui.screens.fuel.SavedMealsScreen(back) }
        gated(R.GROCERY) { com.fitdecoded.india.ui.screens.fuel.GroceryScreen(back) }
        composable(R.FASTING) { com.fitdecoded.india.ui.screens.lifestyle.FastingScreen(back) }
        gated(R.HEALTH) { com.fitdecoded.india.ui.screens.lifestyle.HealthScreen(back, go) }
        gated(R.BREATHWORK) { com.fitdecoded.india.ui.screens.lifestyle.BreathworkScreen(back) }
        gated(R.BIOMARKERS) { com.fitdecoded.india.ui.screens.lifestyle.BiomarkersScreen(back) }
        gated(R.CYCLE) { com.fitdecoded.india.ui.screens.lifestyle.CycleScreen(back) }
        composable(R.AUTH) { com.fitdecoded.india.ui.screens.account.AuthScreen(onDone = back, onBack = back) }
        composable(R.ACCOUNT) { com.fitdecoded.india.ui.screens.account.AccountScreen(go, back) }

        composable(R.WEIGHT) { WeightHistoryScreen(go, back) }
        composable(R.WEIGHT_ADD, listOf(navArgument("ocr") { type = NavType.BoolType; defaultValue = false })) { AddWeightScreen(it.arguments!!.getBoolean("ocr"), back) }

        val mealArgs = listOf(navArgument("meal") { type = NavType.StringType; defaultValue = "auto" }, navArgument("day") { type = NavType.LongType; defaultValue = 0L })
        fun day(v: Long) = if (v == 0L) com.fitdecoded.india.util.Dates.today() else v
        fun mealSlot(raw: String?) = if (raw.isNullOrBlank() || raw == "auto") com.fitdecoded.india.ui.screens.home.defaultMeal().name else R.decodeArg(raw)
        composable(R.FOOD_ADD, mealArgs) { AddFoodScreen(mealSlot(it.arguments!!.getString("meal")), day(it.arguments!!.getLong("day")), go, back) }
        gated(R.FOOD_PHOTO, mealArgs) { FoodPhotoScreen(mealSlot(it.arguments!!.getString("meal")), day(it.arguments!!.getLong("day")), go, back) }
        gated(R.BARCODE, mealArgs) { BarcodeScreen(mealSlot(it.arguments!!.getString("meal")), day(it.arguments!!.getLong("day")), go, back) }
        composable(R.FOOD_EDIT, listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L }, navArgument("barcode") { type = NavType.StringType; defaultValue = "" }, navArgument("category") { type = NavType.StringType; defaultValue = "" })) {
            FoodEditScreen(it.arguments!!.getLong("id"), R.decodeArg(it.arguments!!.getString("barcode").orEmpty()), back, R.decodeArg(it.arguments!!.getString("category").orEmpty()))
        }
        composable(R.RECIPES) { RecipesScreen(go, back) }
        composable(R.RECIPE_EDIT, listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L })) { RecipeEditScreen(it.arguments!!.getLong("id"), back) }
        gated(R.NUTRITION_INSIGHTS) { NutritionInsightsScreen(back) }

        composable(R.SESSION) { e ->
            val p by e.savedStateHandle.getStateFlow<Long?>(PICKED, null).collectAsState()
            SessionScreen(go, p, { e.savedStateHandle.remove<Long>(PICKED) }, back) { id, prs -> nav.navigate(R.sessionDetail(id, prs)) { popUpTo(R.SESSION) { inclusive = true } } }
        }
        composable(R.EXERCISES, listOf(navArgument("pick") { type = NavType.BoolType; defaultValue = false })) {
            ExerciseLibraryScreen(it.arguments!!.getBoolean("pick"), go, onPick = { id -> nav.previousBackStackEntry?.savedStateHandle?.set(PICKED, id); nav.popBackStack() }, back)
        }
        composable(R.EXERCISE, listOf(navArgument("id") { type = NavType.LongType })) { ExerciseDetailScreen(it.arguments!!.getLong("id"), go, back) }
        composable(R.EXERCISE_EDIT, listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L })) { ExerciseEditScreen(it.arguments!!.getLong("id"), back) }
        composable(R.PLANS) { PlansScreen(go, back) }
        composable(R.PLAN, listOf(navArgument("id") { type = NavType.LongType })) { e ->
            val p by e.savedStateHandle.getStateFlow<Long?>(PICKED, null).collectAsState()
            PlanDetailScreen(e.arguments!!.getLong("id"), p, { e.savedStateHandle.remove<Long>(PICKED) }, go, back)
        }
        composable(R.HISTORY) { HistoryScreen(go, back) }
        composable(R.SESSION_DETAIL, listOf(navArgument("id") { type = NavType.LongType }, navArgument("prs") { type = NavType.IntType; defaultValue = 0 })) {
            SessionDetailScreen(it.arguments!!.getLong("id"), it.arguments!!.getInt("prs"), back)
        }
        gated(R.COACH_WORKOUT) { CoachWorkoutScreen(go, back) }
        composable(R.RECORDS) { RecordsScreen(go, back) }

        composable(R.MEASUREMENTS) { MeasurementsScreen(back) }
        gated(R.PHOTOS) { PhotosScreen(go, back) }
        gated(R.COMPARE) { CompareScreen(back) }
        gated(R.REPORTS) { ReportsScreen(back) }

        composable(R.EDIT_PROFILE) { EditProfileScreen(back) }
        composable(R.TARGETS) { TargetsScreen(back) }
        composable(R.GOALS) { GoalsScreen(back) }
        composable(R.WATER) { WaterScreen(back) }
        composable(R.SLEEP) { SleepScreen(back) }
        composable(R.RECOVERY) { RecoveryScreen(back) }
        composable(R.ACTIVITY) { ActivityScreen(back) }
        gated(R.SUPPLEMENTS) { SupplementsScreen(go, back) }
        gated(R.SUPPLEMENT, listOf(navArgument("id") { type = NavType.LongType })) { SupplementDetailScreen(it.arguments!!.getLong("id"), back) }
        composable(R.MEDICAL_PROFILE) { MedicalProfileScreen(back) }
        composable(R.MEDICATIONS) { MedicationsScreen(go, back) }
        composable(R.MEDICATION, listOf(navArgument("id") { type = NavType.LongType })) { MedicationDetailScreen(it.arguments!!.getLong("id"), back) }
        composable(R.CHALLENGES) { ChallengesScreen(back) }
        gated(R.COACH_CHAT, listOf(navArgument("q") { type = NavType.StringType; defaultValue = "" })) { CoachChatScreen(go, back, it.arguments?.getString("q").orEmpty()) }
        composable(R.CARE) { com.fitdecoded.india.ui.screens.care.CareScreen(go, back) }
        composable(R.CARE_TOPIC, listOf(navArgument("id") { type = NavType.StringType })) { com.fitdecoded.india.ui.screens.care.CareTopicScreen(it.arguments?.getString("id").orEmpty(), go, back) }
        composable(R.SETTINGS) { ProfileScreen(go, initialTab = "Settings", onBack = back) }
        composable(R.AI_SETTINGS) { AiSettingsScreen(back) }
        composable(R.REMINDERS) { RemindersScreen(back) }
        composable(R.FEATURES) { com.fitdecoded.india.ui.screens.home.FeaturesScreen(go, back) }
        composable(R.BACKUP) { BackupScreen(back) }
        composable(R.PRIVACY) { PrivacyScreen(back) }
        composable(R.ABOUT) { AboutScreen(back, go) }
    }
}

/**
 * Floating pill tab bar. Unselected tabs are icon-only; the selected tab expands into a Neon Lime pill
 * with its label, so the current place is obvious at a glance.
 */
@Composable
private fun GlassTabBar(route: String?, onSelect: (String) -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp)
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 10.dp, top = 4.dp)) {
        Row(
            Modifier.fillMaxWidth().height(68.dp)
                .shadow(16.dp, shape, ambientColor = androidx.compose.ui.graphics.Color.Black, spotColor = androidx.compose.ui.graphics.Color.Black)
                .clip(shape).background(FD.CardRaised.copy(alpha = 0.97f))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            tabs.forEach { t ->
                val sel = route == t.route
                val pill = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
                val label = t.label.lowercase().replaceFirstChar { it.uppercase() }
                Row(
                    Modifier.height(50.dp).widthIn(min = 50.dp).clip(pill)
                        .then(if (sel) Modifier.background(FD.AccentFill) else Modifier)
                        .clickable(role = Role.Tab) { onSelect(t.route) }
                        .semantics { selected = sel; contentDescription = label }
                        .animateContentSize(spring(dampingRatio = 0.8f, stiffness = 500f))
                        .padding(horizontal = if (sel) 14.dp else 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(t.icon, null, tint = if (sel) FD.OnAccentFill else FD.TextFaint, modifier = Modifier.size(22.dp))
                    if (sel) {
                        Spacer(Modifier.width(6.dp))
                        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                            color = FD.OnAccentFill, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}


/** Between bottom-bar tabs: a soft cross-fade with a slight zoom. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(): Boolean =
    tabs.any { it.route == initialState.destination.route } && tabs.any { it.route == targetState.destination.route }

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
