package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.AthleteSummary
import com.ignis.app.domain.model.AttentionReason
import com.ignis.app.domain.model.CoachDashboard
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/** Pure: turns the per-athlete rows into the numbers and lists shown on the coach dashboard. */
class BuildCoachDashboardUseCase @Inject constructor() {

    operator fun invoke(summaries: List<AthleteSummary>, today: LocalDate, now: Instant): CoachDashboard {
        val complete = summaries.filter { it.profileComplete }

        val consistency = if (complete.isEmpty()) {
            0
        } else {
            val logged = complete.sumOf { it.weighIns7d.coerceIn(0, WINDOW_DAYS) }
            Math.round(logged * 100.0 / (complete.size * WINDOW_DAYS)).toInt()
        }

        val newThisWeek = summaries.count { !it.linkedAt.isBefore(now.minus(Duration.ofDays(WINDOW_DAYS.toLong()))) }

        val attention = buildList {
            summaries.forEach { athlete ->
                if (!athlete.profileComplete) {
                    add(athlete to AttentionReason.ProfileIncomplete)
                } else {
                    weighInIssue(athlete, today)?.let { add(athlete to it) }
                }
            }
        }.sortedWith(
            compareBy<Pair<AthleteSummary, AttentionReason>>(
                { rank(it.second) },
                { -(daysOf(it.second)) },
                { it.first.fullName.lowercase() },
            ),
        )

        return CoachDashboard(
            activeAthletes = summaries.size,
            weighInConsistencyPercent = consistency,
            profilesIncomplete = summaries.count { !it.profileComplete },
            noWeighIn7d = complete.count { weighInIssue(it, today) != null },
            newThisWeek = newThisWeek,
            needsAttention = attention,
            recentWeighIns = summaries
                .filter { it.lastWeighIn != null }
                .sortedWith(compareByDescending<AthleteSummary> { it.lastWeighIn }.thenBy { it.fullName.lowercase() })
                .take(RECENT_LIMIT),
        )
    }

    /** null when the athlete weighed in within the last 7 days. */
    private fun weighInIssue(athlete: AthleteSummary, today: LocalDate): AttentionReason? {
        val last = athlete.lastWeighIn ?: return AttentionReason.NoWeighInYet
        val days = ChronoUnit.DAYS.between(last, today).toInt()
        return if (days > WINDOW_DAYS) AttentionReason.NoWeighInFor(days) else null
    }

    private fun rank(reason: AttentionReason) = when (reason) {
        AttentionReason.ProfileIncomplete -> 0
        AttentionReason.NoWeighInYet -> 1
        is AttentionReason.NoWeighInFor -> 2
    }

    private fun daysOf(reason: AttentionReason) = (reason as? AttentionReason.NoWeighInFor)?.days ?: 0

    private companion object {
        const val WINDOW_DAYS = 7
        const val RECENT_LIMIT = 5
    }
}