package com.ignis.app.feature.athlete.progress

import androidx.compose.runtime.Immutable
import com.ignis.app.domain.progress.TrendRange

/** One personal-record row: "Barbell bench press · 100 kg × 5 · est. 1RM 116 kg". */
@Immutable
data class PrRow(
    val exerciseId: String,
    val name: String,
    val headline: String,
    val detail: String,
    val isNew: Boolean,
    /** The server's records, to find the trophy session on the chart. */
    val bestE1rmKg: Double? = null,
    val bestWeightKg: Double? = null,
)

/** The trend of the selected exercise. */
@Immutable
data class ExerciseTrend(
    val exerciseId: String,
    val name: String,
    val range: TrendRange = TrendRange.QUARTER,
    val isLoading: Boolean = true,
    val error: String? = null,
    val chart: TrendChartData? = null,
    /** The tapped session (index into chart.infos). */
    val selected: Int? = null,
)

@Immutable
data class WeightCard(
    val latest: String,
    val subtitle: String,
    val line: LineData?,
)

@Immutable
data class ProgressUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    /** Coach view: same screen, nothing to edit (there is nothing to edit here anyway; the flag keeps it explicit). */
    val readOnly: Boolean = false,
    /** Consecutive weeks with a workout, or null before the first load. */
    val streak: Int? = null,
    /** "This week: 12,400 kg · 3 workouts · 24 sets" or null when there is no volume yet. */
    val thisWeek: String? = null,
    val weekBars: BarsData? = null,
    /** 8 weeks x 7 days (Mon..Sun): true trained, false rest, null future. */
    val grid: List<List<Boolean?>> = emptyList(),
    val gridDescription: String = "",
    val prs: List<PrRow> = emptyList(),
    val trend: ExerciseTrend? = null,
    val weight: WeightCard? = null,
)
