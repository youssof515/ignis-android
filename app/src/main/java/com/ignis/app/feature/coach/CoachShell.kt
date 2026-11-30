package com.ignis.app.feature.coach

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ignis.app.core.designsystem.components.BottomItem
import com.ignis.app.core.designsystem.components.ComingSoonScreen
import com.ignis.app.core.designsystem.components.IgnisBottomBar
import com.ignis.app.feature.coach.athletedetail.CoachAthleteDetailRoute
import com.ignis.app.feature.coach.athletes.CoachAthletesRoute
import com.ignis.app.feature.coach.home.CoachHomeRoute
import com.ignis.app.feature.credits.CreditsRoute
import com.ignis.app.feature.settings.SettingsRoute
import com.ignis.app.feature.exercises.BestForRoute
import com.ignis.app.feature.exercises.ExerciseCardRoute
import com.ignis.app.feature.exercises.ExercisePickerRoute
import com.ignis.app.navigation.CoachAnalytics
import com.ignis.app.navigation.BestFor
import com.ignis.app.navigation.Credits
import com.ignis.app.navigation.Settings
import com.ignis.app.navigation.ExerciseCard
import com.ignis.app.navigation.CoachAthleteDetail
import com.ignis.app.navigation.CoachAthletes
import com.ignis.app.navigation.CoachHome
import com.ignis.app.navigation.CoachNutrition
import com.ignis.app.navigation.CoachTraining
import com.ignis.app.navigation.navigateToTab

private data class CoachTab(val route: Any, val item: BottomItem)

private val coachTabs = listOf(
    CoachTab(CoachHome, BottomItem("Home", Icons.Outlined.Home)),
    CoachTab(CoachAthletes, BottomItem("Athletes", Icons.Outlined.Group)),
    CoachTab(CoachTraining, BottomItem("Training", Icons.Outlined.FitnessCenter)),
    CoachTab(CoachNutrition, BottomItem("Nutrition", Icons.Outlined.Restaurant)),
    CoachTab(CoachAnalytics, BottomItem("Analytics", Icons.Outlined.BarChart)),
)

private const val PICKED_SLUG = "picked_exercise_slug"

@Composable
fun CoachShellScreen() {
    val navController = rememberNavController()
    // Set by the Home "Invite your first athlete" card: the Athletes tab opens its invite sheet.
    var pendingInvite by remember { mutableStateOf(false) }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    // The athlete detail screen belongs to the Athletes tab.
    val selectedIndex = if (destination?.hasRoute<CoachAthleteDetail>() == true || destination?.hasRoute<com.ignis.app.navigation.CoachWorkoutDetail>() == true) {
        coachTabs.indexOfFirst { it.route == CoachAthletes }
    } else if (destination?.hasRoute<ExerciseCard>() == true || destination?.hasRoute<BestFor>() == true ||
        destination?.hasRoute<com.ignis.app.navigation.ProgramEditor>() == true || destination?.hasRoute<com.ignis.app.navigation.ProgramExercisePicker>() == true
    ) {
        // exercise pages are opened from the Training tab
        coachTabs.indexOfFirst { it.route == CoachTraining }
    } else {
        coachTabs.indexOfFirst { destination?.hasRoute(it.route::class) == true }.coerceAtLeast(0)
    }

    // Column (not overlay): the tab content ends where the floating bar begins.
    Column(Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = CoachHome,
            modifier = Modifier.weight(1f),
        ) {
            composable<CoachHome> {
                CoachHomeRoute(
                    onOpenAthletes = { navController.navigateToTab(CoachAthletes, CoachHome) },
                    onOpenAthlete = { id, name -> navController.navigate(CoachAthleteDetail(id, name)) },
                    onInviteAthlete = {
                        pendingInvite = true
                        navController.navigateToTab(CoachAthletes, CoachHome)
                    },
                    onOpenSettings = { navController.navigate(Settings) },
                )
            }
            composable<Settings> { SettingsRoute(onBack = { navController.popBackStack() }, onOpenCredits = { navController.navigate(Credits) }) }
            composable<Credits> { CreditsRoute(onBack = { navController.popBackStack() }) }
            composable<CoachAthletes> {
                CoachAthletesRoute(
                    onAthleteClick = { navController.navigate(CoachAthleteDetail(it.id, it.fullName)) },
                    openInvite = pendingInvite,
                    onInviteHandled = { pendingInvite = false },
                )
            }
            composable<CoachAthleteDetail> { CoachAthleteDetailRoute(onOpenWorkout = { navController.navigate(com.ignis.app.navigation.CoachWorkoutDetail(it)) }) }
            composable<com.ignis.app.navigation.CoachWorkoutDetail> {
                com.ignis.app.feature.athlete.workout.WorkoutDetailRoute(onBack = { navController.popBackStack() })
            }
            composable<CoachTraining> {
                com.ignis.app.feature.coach.training.ProgramsListRoute(
                    onNewProgram = { navController.navigate(com.ignis.app.navigation.ProgramEditor()) },
                    onEditProgram = { navController.navigate(com.ignis.app.navigation.ProgramEditor(it)) },
                )
            }
            composable<com.ignis.app.navigation.ProgramEditor> { entry ->
                val picked by entry.savedStateHandle.getStateFlow<String?>(PICKED_SLUG, null).collectAsStateWithLifecycle()
                com.ignis.app.feature.coach.training.ProgramEditorRoute(
                    pickedSlug = picked,
                    onPickedConsumed = { entry.savedStateHandle[PICKED_SLUG] = null },
                    onAddExercise = { navController.navigate(com.ignis.app.navigation.ProgramExercisePicker) },
                    onExit = { navController.popBackStack() },
                )
            }
            composable<com.ignis.app.navigation.ProgramExercisePicker> {
                ExercisePickerRoute(
                    onPick = { exercise ->
                        navController.previousBackStackEntry?.savedStateHandle?.set(PICKED_SLUG, exercise.slug)
                        navController.popBackStack()
                    },
                    onBack = { navController.popBackStack() },
                )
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
            composable<CoachNutrition> { ComingSoonScreen("Nutrition") }
            composable<CoachAnalytics> { ComingSoonScreen("Analytics") }
        }
        IgnisBottomBar(
            items = coachTabs.map { it.item },
            selectedIndex = selectedIndex,
            onSelect = { navController.navigateToTab(coachTabs[it].route, CoachHome) },
        )
    }
}