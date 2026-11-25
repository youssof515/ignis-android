package com.ignis.app.feature.coach.athletes

import com.ignis.app.domain.model.LinkedPerson

data class CoachAthletesUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val athletes: List<LinkedPerson> = emptyList(),
    val errorMessage: String? = null,
    val inviteCode: String? = null,
    val isCreatingInvite: Boolean = false,
    val actionError: String? = null,
    val athletePendingRemoval: LinkedPerson? = null,
) {
    val isEmpty: Boolean get() = !isLoading && errorMessage == null && athletes.isEmpty()
}