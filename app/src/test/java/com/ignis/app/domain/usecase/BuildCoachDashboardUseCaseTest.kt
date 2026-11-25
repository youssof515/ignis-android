package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.AthleteSummary
import com.ignis.app.domain.model.AttentionReason
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildCoachDashboardUseCaseTest {

    private val build = BuildCoachDashboardUseCase()
    private val today = LocalDate.of(2026, 11, 17)
    private val now = Instant.parse("2026-11-17T12:00:00Z")

    private fun athlete(
        name: String,
        complete: Boolean = true,
        lastWeighIn: LocalDate? = today,
        weighIns7d: Int = 0,
        linkedDaysAgo: Long = 30,
        kg: Double? = 80.0,
    ) = AthleteSummary(
        id = name.lowercase(),
        fullName = name,
        linkedAt = now.minus(Duration.ofDays(linkedDaysAgo)),
        profileComplete = complete,
        lastWeighIn = lastWeighIn,
        latestWeightKg = if (lastWeighIn == null) null else kg,
        weighIns7d = weighIns7d,
    )

    @Test
    fun noAthletes_allZeros() {
        val d = build(emptyList(), today, now)
        assertEquals(0, d.activeAthletes)
        assertEquals(0, d.weighInConsistencyPercent)
        assertEquals(0, d.profilesIncomplete)
        assertEquals(0, d.noWeighIn7d)
        assertEquals(0, d.newThisWeek)
        assertTrue(d.needsAttention.isEmpty())
        assertTrue(d.recentWeighIns.isEmpty())
    }

    @Test
    fun consistency_isSumOverCompleteProfilesTimesSeven_rounded() {
        // complete: 7 + 3 = 10 of 14 -> 71.43% -> 71. The incomplete athlete is ignored.
        val d = build(
            listOf(
                athlete("A", weighIns7d = 7),
                athlete("B", weighIns7d = 3),
                athlete("C", complete = false, weighIns7d = 7),
            ),
            today, now,
        )
        assertEquals(71, d.weighInConsistencyPercent)
        assertEquals(3, d.activeAthletes)
    }

    @Test
    fun consistency_capsEachAthleteAtSeven_andRoundsHalfUp() {
        // min(9,7)=7 of 7 -> 100
        assertEquals(100, build(listOf(athlete("A", weighIns7d = 9)), today, now).weighInConsistencyPercent)
        // 1 of 14 -> 7.14 -> 7 ; 1 of 7 -> 14.29 -> 14 ; 4 of 8*... covered by the others
        assertEquals(14, build(listOf(athlete("A", weighIns7d = 1)), today, now).weighInConsistencyPercent)
    }

    @Test
    fun onlyIncompleteProfiles_consistencyIsZero() {
        val d = build(listOf(athlete("A", complete = false, weighIns7d = 5)), today, now)
        assertEquals(0, d.weighInConsistencyPercent)
        assertEquals(1, d.profilesIncomplete)
    }

    @Test
    fun incompleteProfiles_comeBeforeWeighInIssues() {
        val d = build(
            listOf(
                athlete("Zed", lastWeighIn = today.minusDays(20)), // long without weigh-in
                athlete("Yan", lastWeighIn = null),                 // never
                athlete("Bob", complete = false, lastWeighIn = today),
                athlete("Amy", complete = false, lastWeighIn = null),
            ),
            today, now,
        )
        val order = d.needsAttention.map { it.first.fullName to it.second }
        assertEquals(
            listOf(
                "Amy" to AttentionReason.ProfileIncomplete,
                "Bob" to AttentionReason.ProfileIncomplete,
                "Yan" to AttentionReason.NoWeighInYet,
                "Zed" to AttentionReason.NoWeighInFor(20),
            ),
            order,
        )
    }

    @Test
    fun nineDaysWithoutWeighIn_hasThatReason_andLongestComesFirst() {
        val d = build(
            listOf(
                athlete("A", lastWeighIn = today.minusDays(9)),
                athlete("B", lastWeighIn = today.minusDays(12)),
            ),
            today, now,
        )
        assertEquals(AttentionReason.NoWeighInFor(12), d.needsAttention[0].second)
        assertEquals(AttentionReason.NoWeighInFor(9), d.needsAttention[1].second)
        assertEquals(2, d.noWeighIn7d)
    }

    @Test
    fun sevenDaysAgoIsStillFine_eightIsNot() {
        val d = build(
            listOf(
                athlete("A", lastWeighIn = today.minusDays(7)),
                athlete("B", lastWeighIn = today.minusDays(8)),
            ),
            today, now,
        )
        assertEquals(1, d.noWeighIn7d)
        assertEquals(listOf("B"), d.needsAttention.map { it.first.fullName })
    }

    @Test
    fun incompleteProfile_isNotCountedAsMissingWeighIn() {
        val d = build(listOf(athlete("A", complete = false, lastWeighIn = null)), today, now)
        assertEquals(0, d.noWeighIn7d)
        assertEquals(1, d.profilesIncomplete)
    }

    @Test
    fun newThisWeek_boundary() {
        val d = build(
            listOf(
                athlete("Today", linkedDaysAgo = 0),
                athlete("SixDays", linkedDaysAgo = 6),
                athlete("Exactly7", linkedDaysAgo = 7), // exactly 7 days ago still counts
                athlete("Eight", linkedDaysAgo = 8),
            ),
            today, now,
        )
        assertEquals(3, d.newThisWeek)
    }

    @Test
    fun recentWeighIns_newestFirst_limitedToFive_skippingNeverWeighedIn() {
        val athletes = (0..6).map { athlete("A$it", lastWeighIn = today.minusDays(it.toLong())) } +
            athlete("Never", lastWeighIn = null)
        val d = build(athletes, today, now)
        assertEquals(listOf("A0", "A1", "A2", "A3", "A4"), d.recentWeighIns.map { it.fullName })
    }
}