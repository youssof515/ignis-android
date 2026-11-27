package com.ignis.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.ignis.app.domain.model.UserRole
import com.ignis.app.feature.athlete.AthleteShellScreen
import com.ignis.app.feature.athlete.onboarding.OnboardingRoute
import com.ignis.app.feature.auth.gender.GenderRoute
import com.ignis.app.feature.auth.signin.SignInRoute
import com.ignis.app.feature.auth.signup.SignUpRoute
import com.ignis.app.feature.coach.CoachShellScreen
import com.ignis.app.feature.welcome.WelcomeRoute

/** Where the signed-in/out state says the user belongs. */
private enum class Target { WELCOME, GENDER, COACH, ATHLETE, ONBOARDING }

private fun RootUiState.Ready.target(): Target = when {
    role == null -> Target.WELCOME
    needsGender -> Target.GENDER
    role == UserRole.COACH -> Target.COACH
    needsOnboarding -> Target.ONBOARDING
    else -> Target.ATHLETE
}

@Composable
fun IgnisNavHost(rootViewModel: RootViewModel = hiltViewModel()) {
    val state by rootViewModel.uiState.collectAsStateWithLifecycle()
    // Loading: draw nothing (the themed background is already visible),
    // so Welcome never flashes before the saved session is known.
    when (val s = state) {
        RootUiState.Loading -> Unit
        RootUiState.ProfileError -> ProfileErrorRoute()
        is RootUiState.Ready -> RootGraph(target = s.target(), role = s.role)
    }
}

@Composable
private fun RootGraph(target: Target, role: UserRole?) {
    val navController = rememberNavController()
    val startTarget = remember { target }
    LaunchedEffect(target) { com.ignis.app.core.common.debugLog { "route target=$target role=$role" } }
    val appliedTarget = remember { mutableStateOf(target) }

    // The auth state drives navigation. Screens never navigate after sign-in/sign-up/sign-out themselves.
    LaunchedEffect(target) {
        if (target != appliedTarget.value) {
            appliedTarget.value = target
            navController.openTarget(target)
        }
    }

    val graph: NavGraphBuilder.() -> Unit = {
        composable<Welcome> {
            WelcomeRoute(
                onCreateAccount = { navController.navigate(SignUp()) },
                onSignIn = { navController.navigate(SignIn) },
            )
        }
        composable<SignUp> {
            SignUpRoute(
                onNavigateToSignIn = {
                    navController.navigate(SignIn) { popUpTo<SignUp> { inclusive = true } }
                },
            )
        }
        composable<SignIn> {
            SignInRoute(
                onNavigateToSignUp = {
                    navController.navigate(SignUp()) { popUpTo<SignIn> { inclusive = true } }
                },
            )
        }
        composable<GenderRequired> { GenderRoute() }
        composable<AthleteOnboarding> {
            if (role == UserRole.ATHLETE) {
                OnboardingRoute(
                    onFinished = {
                        appliedTarget.value = Target.ATHLETE
                        navController.openTarget(Target.ATHLETE)
                    },
                )
            } else {
                // Guard: onboarding belongs to athletes only. A coach (or anyone else) is sent to where they belong.
                LaunchedEffect(role) {
                    val home = if (role == UserRole.COACH) Target.COACH else Target.WELCOME
                    appliedTarget.value = home
                    navController.openTarget(home)
                }
            }
        }
        composable<CoachShell> {
            if (role == UserRole.COACH) {
                CoachShellScreen()
            } else {
                // Guard: the coach screens (programs, editor, assign) are for coaches only. Anyone else goes home.
                LaunchedEffect(role) {
                    val home = if (role == UserRole.ATHLETE) Target.ATHLETE else Target.WELCOME
                    appliedTarget.value = home
                    navController.openTarget(home)
                }
            }
        }
        composable<AthleteShell> { AthleteShellScreen() }
    }

    when (startTarget) {
        Target.WELCOME -> NavHost(navController, startDestination = Welcome, builder = graph)
        Target.COACH -> NavHost(navController, startDestination = CoachShell, builder = graph)
        Target.ATHLETE -> NavHost(navController, startDestination = AthleteShell, builder = graph)
        Target.GENDER -> NavHost(navController, startDestination = GenderRequired, builder = graph)
        Target.ONBOARDING -> NavHost(navController, startDestination = AthleteOnboarding, builder = graph)
    }
}

private fun NavController.openTarget(target: Target) {
    val clear: androidx.navigation.NavOptionsBuilder.() -> Unit = { popUpTo(graph.id) { inclusive = true } }
    when (target) {
        Target.WELCOME -> navigate(Welcome, builder = clear)
        Target.COACH -> navigate(CoachShell, builder = clear)
        Target.ATHLETE -> navigate(AthleteShell, builder = clear)
        Target.ONBOARDING -> navigate(AthleteOnboarding, builder = clear)
        Target.GENDER -> navigate(GenderRequired, builder = clear)
    }
}