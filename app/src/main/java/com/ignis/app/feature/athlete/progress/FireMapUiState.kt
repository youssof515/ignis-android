package com.ignis.app.feature.athlete.progress

import com.ignis.app.core.designsystem.firemap.FireBodyView
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.training.MuscleWeek
import com.ignis.app.domain.volume.FireLevel
import com.ignis.app.domain.volume.MuscleGroup
import com.ignis.app.domain.volume.MuscleRegion
import com.ignis.app.domain.volume.RegionTip
import kotlin.math.ceil

data class FireMapUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    /** "THIS WEEK \u00B7 16\u201322 NOV" */
    val weekLabel: String = "",
    val view: FireBodyView = FireBodyView.FRONT,
    val selectedGroup: MuscleGroup = MuscleGroup.CHEST,
    val regionLevels: Map<MuscleRegion, Int> = emptyMap(),
    /** Decides the body drawing. */
    val gender: Gender? = null,
    /** Done and planned direct sets of the selected group (all its muscles together). */
    val selectedWeek: MuscleWeek = MuscleWeek(0.0, 0.0, 0.0),
    val tip: RegionTip? = null,
) {
    val groupLevel: FireLevel get() = FireLevel.of(selectedWeek.done, selectedWeek.planned)

    /** Whole sets still missing to reach the target; athletes never see fractions. */
    val setsToGo: Int get() = ceil((selectedWeek.planned - selectedWeek.done).coerceAtLeast(0.0)).toInt()

    fun regionLevel(region: MuscleRegion): FireLevel = FireLevel.fromLevel(regionLevels[region] ?: 0)
}