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
    AthleteTab(AthleteNutrition, BottomItem("Nutrition", Icons.Outlined.Restaurant)),
    AthleteTab(AthleteProgress, BottomItem("Progress", Icons.Outlined.ShowChart)),
    AthleteTab(AthleteProfile, BottomItem("Profile", Icons.Outlined.Person)),
)

@Composable
fun AthleteShellScreen() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    // The workout-complete preview belongs to the Today tab.
    val selectedIndex = if (destination?.hasRoute<BestFor>() == true || destination?.hasRoute<ExerciseCard>() == true) {
        // exercise pages are opened from the Fire Map (Progress tab)
        athleteTabs.indexOfFirst { it.route == AthleteProgress }
    } else if (destination?.hasRoute<Credits>() == true || destination?.hasRoute<Settings>() == true) {
        athleteTabs.indexOfFirst { it.route == AthleteProfile }
    } else if (destination?.hasRoute<AthleteWorkoutComplete>() == true) {
        athleteTabs.indexOfFirst { it.route == AthleteToday }
    } else {
        athleteTabs.indexOfFirst { destination?.hasRoute(it.route::class) == true }.coerceAtLeast(0)
    }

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
                )
            }
            composable<AthleteWorkout> { ComingSoonScreen("Workout") }
            composable<AthleteNutrition> { ComingSoonScreen("Nutrition") }
            composable<AthleteProgress> {
                FireMapRoute(onOpenBestFor = { navController.navigate(BestFor(it)) })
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
            composable<AthleteProfile> { AthleteProfileRoute(onOpenSettings = { navController.navigate(Settings) }) }
            composable<Settings> { SettingsRoute(onBack = { navController.popBackStack() }, onOpenCredits = { navController.navigate(Credits) }) }
            composable<Credits> { CreditsRoute(onBack = { navController.popBackStack() }) }
        }
        IgnisBottomBar(
            items = athleteTabs.map { it.item },
            selectedIndex = selectedIndex,
            onSelect = { navController.navigateToTab(athleteTabs[it].route, AthleteToday) },
        )
    }
}