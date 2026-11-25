package com.ignis.app.feature.athlete.today

import com.ignis.app.domain.model.LinkedPerson

data class AthleteTodayUiState(
    val title: String = "TODAY",
    val welcome: String = "",
    val message: String = "Coming in Phase 2",
    val isCoachLoading: Boolean = true,
    val coach: LinkedPerson? = null,
    val code: String = "",
    val isJoining: Boolean = false,
    val joinError: String? = null,
    // weight log
    val todayWeightKg: Double? = null,
    val sevenDayAverageKg: Double? = null,
    val isEditingWeight: Boolean = false,
    val weightText: String = "",
    val weightError: String? = null,
    val isSavingWeight: Boolean = false,
) {
    /** The field is shown when nothing is logged today or the athlete chose to edit. */
    val showWeightField: Boolean get() = todayWeightKg == null || isEditingWeight
}