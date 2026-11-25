package com.ignis.app.feature.coach.home

import com.ignis.app.domain.model.CoachDashboard
import java.time.LocalDate

sealed interface CoachHomeContent {
    data object Loading : CoachHomeContent
    data object Empty : CoachHomeContent
    data class Error(val message: String) : CoachHomeContent
    data class Content(val dashboard: CoachDashboard, val coachName: String) : CoachHomeContent
}

data class CoachHomeUiState(
    /** "Good evening, Alex" */
    val greeting: String = "",
    val isRefreshing: Boolean = false,
    val content: CoachHomeContent = CoachHomeContent.Loading,
    val today: LocalDate = LocalDate.of(1970, 1, 1),
    /** True once, when the first data arrives: the screen animates the ring and counts the number up. */
    val playIntro: Boolean = false,
)