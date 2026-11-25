package com.ignis.app.domain.model

import java.time.Instant
import java.time.LocalDate

data class AthleteSummary(
    val id: String,
    val fullName: String,
    val linkedAt: Instant,
    val profileComplete: Boolean,
    val lastWeighIn: LocalDate?,
    val latestWeightKg: Double?,
    val weighIns7d: Int,
)

sealed interface AttentionReason {
    data object ProfileIncomplete : AttentionReason
    data object NoWeighInYet : AttentionReason
    data class NoWeighInFor(val days: Int) : AttentionReason
}

data class CoachDashboard(
    val activeAthletes: Int,
    /** sum(min(weighIns7d, 7)) / (athletes with a complete profile * 7), rounded; 0 when there are none. */
    val weighInConsistencyPercent: Int,
    val profilesIncomplete: Int,
    /** Complete profiles whose last weigh-in is missing or older than 7 days. */
    val noWeighIn7d: Int,
    /** Linked within the last 7 days. */
    val newThisWeek: Int,
    /** Incomplete profiles first, then "never weighed in", then the longest without a weigh-in first. */
    val needsAttention: List<Pair<AthleteSummary, AttentionReason>>,
    /** Latest 5 athletes that have a weigh-in, newest first. */
    val recentWeighIns: List<AthleteSummary>,
)