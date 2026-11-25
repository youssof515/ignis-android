package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.WeightEntry
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import javax.inject.Inject

class SevenDayAverageUseCase @Inject constructor() {

    /** Mean weight of the entries in the last 7 days including [today], rounded to 0.1; null if none. */
    operator fun invoke(entries: List<WeightEntry>, today: LocalDate): Double? {
        val from = today.minusDays(6)
        val recent = entries.filter { !it.date.isBefore(from) && !it.date.isAfter(today) }
        if (recent.isEmpty()) return null
        // Decimal arithmetic: 80.0 and 80.1 must average to exactly 80.05 (rounds to 80.1), not 80.0499...
        val sum = recent.fold(BigDecimal.ZERO) { acc, e -> acc + BigDecimal.valueOf(e.weightKg) }
        return sum.divide(BigDecimal(recent.size), 10, RoundingMode.HALF_UP)
            .setScale(1, RoundingMode.HALF_UP)
            .toDouble()
    }
}
