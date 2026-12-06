package com.ignis.app.feature.athlete.progress

import com.ignis.app.domain.model.WeightEntry
import com.ignis.app.domain.progress.ExerciseSessionPoint
import com.ignis.app.domain.progress.WeekVolume

/** One personal-record row: "Barbell bench press · 100 kg × 5 · est. 1RM 116 kg". */
data class PrRow(
    val exerciseId: String,
    val name: String,
    val headline: String,
    val detail: String,
    val isNew: Boolean,
)

/** The trend of the selected exercise (one point per session, oldest first). */
data class ExerciseTrend(
    val exerciseId: String,
    val name: String,
    val isLoading: Boolean = true,
    val points: List<ExerciseSessionPoint> = emptyList(),
    val error: String? = null,
)

data class ProgressUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val weeks: List<WeekVolume> = emptyList(),
    val prs: List<PrRow> = emptyList(),
    val trend: ExerciseTrend? = null,
    /** Body weight, oldest first (last 90 days). */
    val weights: List<WeightEntry> = emptyList(),
)
