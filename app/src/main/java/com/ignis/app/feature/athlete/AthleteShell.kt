package com.ignis.app.feature.athlete

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Today
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ignis.app.core.designsystem.components.BottomItem
import com.ignis.app.core.designsystem.components.ComingSoonScreen
import com.ignis.app.core.designsystem.components.IgnisBottomBar
import com.ignis.app.feature.athlete.profile.AthleteProfileRoute
import com.ignis.app.feature.athlete.progress.FireMapRoute
import com.ignis.app.feature.athlete.workout.WorkoutCompleteRoute
import com.ignis.app.feature.athlete.today.AthleteTodayRoute
import com.ignis.app.navigation.AthleteNutrition
import com.ignis.app.navigation.AthleteProfile
import com.ignis.app.navigation.AthleteProgress
import com.ignis.app.feature.credits.CreditsRoute
import com.ignis.app.feature.settings.SettingsRoute
import com.ignis.app.feature.exercises.BestForRoute
import com.ignis.app.feature.exercises.ExerciseCardRoute
import com.ignis.app.navigation.BestFor
import com.ignis.app.navigation.Credits
import com.ignis.app.navigation.Settings
import com.ignis.app.navigation.ExerciseCard
import com.ignis.app.navigation.AthleteToday
import com.ignis.app.navigation.AthleteWorkoutComplete
import com.ignis.app.navigation.AthleteWorkout
import com.ignis.app.navigation.navigateToTab

private data class AthleteTab(val route: Any, val item: BottomItem)

private val athleteTabs = listOf(
    AthleteTab(AthleteToday, BottomItem("Today", Icons.Outlined.Today)),
    AthleteTab(AthleteWorkout, BottomItem("Workout", Icons.Outlined.FitnessCenter)),
    AthleteTab(AthleteNutrition, BottomItem("Food", Icons.Outlined.Restaurant)),
    AthleteTab(AthleteProgress, BottomItem("Progress", Icons.Outlined.ShowChart)),
    AthleteTab(AthleteProfile, BottomItem("Profile", Icons.Outlined.Person)),
)

private const val PICKED_SLUG = "picked_exercise_slug"

/** The Workout tab and Today's "Start workout" share one screen; the picker hands an exercise back by slug. */
@Composable
private fun WorkoutEntry(entry: androidx.navigation.NavBackStackEntry, navController: androidx.navigation.NavHostController) {
    val picked by entry.savedStateHandle.getStateFlow<String?>(PICKED_SLUG, null).collectAsStateWithLifecycle()
    com.ignis.app.feature.athlete.workout.WorkoutRoute(
        pickedSlug = picked,
        onPickedConsumed = { entry.savedStateHandle[PICKED_SLUG] = null },
        onAddExercise = { navController.navigate(com.ignis.app.navigation.WorkoutExercisePicker) },
        // Celebrate replaces the workout screen on the stack: switching tabs later must not restore "workout + Celebrate".
        onFinished = { navController.navigate(AthleteWorkoutComplete) { popUpTo(entry.destination.id) { inclusive = true } } },
    )
}

@Composable
fun AthleteShellScreen(
    pendingUpload: com.ignis.app.feature.athlete.workout.PendingWorkoutUploadViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    androidx.compose.runtime.LaunchedEffect(Unit) { pendingUpload.retryOnce() }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    // The workout-complete preview belongs to the Today tab.
    val selectedIndex = if (destination?.hasRoute<BestFor>() == true || destination?.hasRoute<ExerciseCard>() == true) {
        // exercise pages are opened from the Fire Map (Progress tab)
        athleteTabs.indexOfFirst { it.route == AthleteProgress }
    } else if (destination?.hasRoute<Credits>() == true || destination?.hasRoute<Settings>() == true) {
        athleteTabs.indexOfFirst { it.route == AthleteProfile }
    } else if (destination?.hasRoute<com.ignis.app.navigation.StartWorkout>() == true || destination?.hasRoute<com.ignis.app.navigation.WorkoutExercisePicker>() == true) {
        athleteTabs.indexOfFirst { it.route == AthleteWorkout }
    } else if (destination?.hasRoute<com.ignis.app.navigation.WorkoutHistory>() == true || destination?.hasRoute<com.ignis.app.navigation.WorkoutDetail>() == true) {
        athleteTabs.indexOfFirst { it.route == AthleteProfile }
    } else if (destination?.hasRoute<com.ignis.app.navigation.FoodAdd>() == true || destination?.hasRoute<com.ignis.app.navigation.FoodScan>() == true) {
        athleteTabs.indexOfFirst { it.route == AthleteNutrition }
    } else if (destination?.hasRoute<AthleteWorkoutComplete>() == true) {
        athleteTabs.indexOfFirst { it.route == AthleteToday }
    } else {
        athleteTabs.indexOfFirst { destination?.hasRoute(it.route::class) == true }.coerceAtLeast(0)
    }

    val barHidden = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.CompositionLocalProvider(com.ignis.app.core.designsystem.components.LocalBottomBarHidden provides barHidden) {
    Column(Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = AthleteToday,
            modifier = Modifier.weight(1f),
        ) {
            composable<AthleteToday> {
                AthleteTodayRoute(
                    onPreviewWorkoutComplete = { navController.navigate(AthleteWorkoutComplete) },
                    onOpenExercise = { navController.navigate(ExerciseCard(it)) },
                    onStartWorkout = { day -> if (day > 0) navController.navigate(com.ignis.app.navigation.StartWorkout(day)) else navController.navigateToTab(AthleteWorkout, AthleteToday) },
                )
            }
            composable<AthleteWorkout> { entry -> WorkoutEntry(entry, navController) }
            composable<com.ignis.app.navigation.StartWorkout> { entry -> WorkoutEntry(entry, navController) }
            composable<com.ignis.app.navigation.WorkoutExercisePicker> {
                com.ignis.app.feature.exercises.ExercisePickerRoute(
                    onPick = { exercise ->
                        navController.previousBackStackEntry?.savedStateHandle?.set(PICKED_SLUG, exercise.slug)
                        navController.popBackStack()
                    },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<com.ignis.app.navigation.WorkoutHistory> {
                com.ignis.app.feature.athlete.workout.WorkoutHistoryRoute(
                    onBack = { navController.popBackStack() },
                    onOpen = { navController.navigate(com.ignis.app.navigation.WorkoutDetail(it)) },
                )
            }
            composable<com.ignis.app.navigation.WorkoutDetail> {
                com.ignis.app.feature.athlete.workout.WorkoutDetailRoute(onBack = { navController.popBackStack() })
            }
            composable<AthleteNutrition> {
                com.ignis.app.feature.athlete.nutrition.FoodRoute(
                    onAddFood = { date, meal -> navController.navigate(com.ignis.app.navigation.FoodAdd(date.toString(), meal.serverValue)) },
                    onScanFood = { date, meal -> navController.navigate(com.ignis.app.navigation.FoodScan(date.toString(), meal.serverValue)) },
                )
            }
            composable<com.ignis.app.navigation.FoodAdd> {
                com.ignis.app.feature.athlete.nutrition.AddFoodRoute(onBack = { navController.popBackStack() })
            }
            composable<com.ignis.app.navigation.FoodScan> {
                com.ignis.app.feature.athlete.nutrition.scan.ScanRoute(onBack = { navController.popBackStack() })
            }
            composable<AthleteProgress> {
                FireMapRoute(
                    onOpenBestFor = { navController.navigate(BestFor(it)) },
                    onOpenProgress = { navController.navigate(com.ignis.app.navigation.ProgressDetail) },
                )
            }
            composable<com.ignis.app.navigation.ProgressDetail> {
                com.ignis.app.feature.athlete.progress.ProgressRoute(onBack = { navController.popBackStack() })
            }
            composable<BestFor> {
                BestForRoute(
                    onOpenExercise = { navController.navigate(ExerciseCard(it)) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<ExerciseCard> {
                ExerciseCardRoute(
                    onBack = { navController.popBackStack() },
                    onOpenBestFor = { navController.navigate(BestFor(it)) },
                )
            }
            composable<AthleteWorkoutComplete> {
                WorkoutCompleteRoute(onSeeFireMap = { navController.navigateToTab(AthleteProgress, AthleteToday) })
            }
            composable<AthleteProfile> { AthleteProfileRoute(onOpenSettings = { navController.navigate(Settings) }, onOpenWorkouts = { navController.navigate(com.ignis.app.navigation.WorkoutHistory) }) }
            composable<Settings> { SettingsRoute(onBack = { navController.popBackStack() }, onOpenCredits = { navController.navigate(Credits) }, showAiScanning = true) }
            composable<Credits> { CreditsRoute(onBack = { navController.popBackStack() }) }
        }
        if (!barHidden.value) {
            IgnisBottomBar(
                items = athleteTabs.map { it.item },
                selectedIndex = selectedIndex,
                onSelect = { navController.navigateToTab(athleteTabs[it].route, AthleteToday) },
            )
        }
    }
    }
}
