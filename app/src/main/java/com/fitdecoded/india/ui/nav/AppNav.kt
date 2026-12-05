package com.fitdecoded.india.ui.nav

import androidx.compose.foundation.layout.padding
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
import com.fitdecoded.india.ui.screens.fuel.*
import com.fitdecoded.india.ui.screens.home.HomeScreen
import com.fitdecoded.india.ui.screens.lifestyle.*
import com.fitdecoded.india.ui.screens.profile.*
import com.fitdecoded.india.ui.screens.progress.*
import com.fitdecoded.india.ui.screens.train.*
import com.fitdecoded.india.ui.screens.weight.AddWeightScreen
import com.fitdecoded.india.ui.screens.weight.WeightHistoryScreen
import com.fitdecoded.india.ui.theme.FD

private data class Tab(val route: String, val label: String, val icon: ImageVector)
private val tabs = listOf(
    Tab(R.HOME, "HOME", Icons.Default.Home), Tab(R.TRAIN, "TRAIN", Icons.Default.FitnessCenter), Tab(R.FUEL, "FUEL", Icons.Default.Restaurant),
    Tab(R.PROGRESS, "PROGRESS", Icons.Default.ShowChart), Tab(R.PROFILE, "PROFILE", Icons.Default.Person),
)

private const val PICKED = "picked_exercise"

@Composable
fun AppNav() {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = tabs.any { it.route == route }
    CompositionLocalProvider(LocalSnackbar provides snackbar) {
        Scaffold(containerColor = FD.Bg, snackbarHost = { SnackbarHost(snackbar) { Snackbar(it, containerColor = FD.CardRaised, contentColor = FD.Text, actionColor = FD.Accent) } },
            bottomBar = {
                if (showBar) NavigationBar(containerColor = FD.BgSecondary) {
                    tabs.forEach { t ->
                        NavigationBarItem(selected = route == t.route, onClick = {
                            nav.navigate(t.route) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
                        }, icon = { Icon(t.icon, null) }, label = { Text(t.label, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = FD.OnAccent, indicatorColor = FD.Accent, selectedTextColor = FD.Accent, unselectedIconColor = FD.TextMuted, unselectedTextColor = FD.TextMuted))
                    }
                }
            }) { pad -> Graph(nav, Modifier.padding(pad)) }
    }
}

@Composable
private fun Graph(nav: NavHostController, modifier: Modifier) {
    val go: (String) -> Unit = { nav.navigate(it) { launchSingleTop = true } }
    val back: () -> Unit = { nav.popBackStack() }
    fun picked(): Long? = nav.currentBackStackEntry?.savedStateHandle?.get<Long>(PICKED)
    val consume: () -> Unit = { nav.currentBackStackEntry?.savedStateHandle?.remove<Long>(PICKED) }
    NavHost(nav, startDestination = R.HOME, modifier = modifier) {
        composable(R.HOME) { HomeScreen(go) }
        composable(R.TRAIN) { TrainScreen(go) }
        composable(R.FUEL) { FuelScreen(go) }
        composable(R.PROGRESS) { ProgressScreen(go) }
        composable(R.PROFILE) { ProfileScreen(go) }

        composable(R.WEIGHT) { WeightHistoryScreen(go, back) }
        composable(R.WEIGHT_ADD, listOf(navArgument("ocr") { type = NavType.BoolType; defaultValue = false })) { AddWeightScreen(it.arguments!!.getBoolean("ocr"), back) }

        val mealArgs = listOf(navArgument("meal") { type = NavType.StringType; defaultValue = "LUNCH" }, navArgument("day") { type = NavType.LongType; defaultValue = 0L })
        fun day(v: Long) = if (v == 0L) com.fitdecoded.india.util.Dates.today() else v
        composable(R.FOOD_ADD, mealArgs) { AddFoodScreen(it.arguments!!.getString("meal")!!, day(it.arguments!!.getLong("day")), go, back) }
        composable(R.FOOD_PHOTO, mealArgs) { FoodPhotoScreen(it.arguments!!.getString("meal")!!, day(it.arguments!!.getLong("day")), go, back) }
        composable(R.BARCODE, mealArgs) { BarcodeScreen(it.arguments!!.getString("meal")!!, day(it.arguments!!.getLong("day")), go, back) }
        composable(R.FOOD_EDIT, listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L }, navArgument("barcode") { type = NavType.StringType; defaultValue = "" })) {
            FoodEditScreen(it.arguments!!.getLong("id"), it.arguments!!.getString("barcode").orEmpty(), back)
        }
        composable(R.RECIPES) { RecipesScreen(go, back) }
        composable(R.RECIPE_EDIT, listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L })) { RecipeEditScreen(it.arguments!!.getLong("id"), back) }
        composable(R.NUTRITION_INSIGHTS) { NutritionInsightsScreen(back) }

        composable(R.SESSION) { e ->
            val p by e.savedStateHandle.getStateFlow<Long?>(PICKED, null).collectAsState()
            SessionScreen(go, p, { e.savedStateHandle.remove<Long>(PICKED) }, back) { id -> nav.navigate(R.sessionDetail(id)) { popUpTo(R.SESSION) { inclusive = true } } }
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
        composable(R.SESSION_DETAIL, listOf(navArgument("id") { type = NavType.LongType })) { SessionDetailScreen(it.arguments!!.getLong("id"), back) }
        composable(R.COACH_WORKOUT) { CoachWorkoutScreen(go, back) }
        composable(R.RECORDS) { RecordsScreen(go, back) }

        composable(R.MEASUREMENTS) { MeasurementsScreen(back) }
        composable(R.PHOTOS) { PhotosScreen(go, back) }
        composable(R.COMPARE) { CompareScreen(back) }
        composable(R.REPORTS) { ReportsScreen(back) }

        composable(R.EDIT_PROFILE) { EditProfileScreen(back) }
        composable(R.TARGETS) { TargetsScreen(back) }
        composable(R.GOALS) { GoalsScreen(back) }
        composable(R.WATER) { WaterScreen(back) }
        composable(R.SLEEP) { SleepScreen(back) }
        composable(R.RECOVERY) { RecoveryScreen(back) }
        composable(R.ACTIVITY) { ActivityScreen(back) }
        composable(R.SUPPLEMENTS) { SupplementsScreen(go, back) }
        composable(R.SUPPLEMENT, listOf(navArgument("id") { type = NavType.LongType })) { SupplementDetailScreen(it.arguments!!.getLong("id"), back) }
        composable(R.CHALLENGES) { ChallengesScreen(back) }
        composable(R.COACH_CHAT) { CoachChatScreen(go, back) }
        composable(R.SETTINGS) { SettingsScreen(go, back) }
        composable(R.AI_SETTINGS) { AiSettingsScreen(back) }
        composable(R.REMINDERS) { RemindersScreen(back) }
        composable(R.BACKUP) { BackupScreen(back) }
        composable(R.PRIVACY) { PrivacyScreen(back) }
        composable(R.ABOUT) { AboutScreen(back) }
    }
}
