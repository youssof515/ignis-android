package com.ignis.app.feature.coach.home

import com.ignis.app.domain.model.AttentionReason
import java.time.LocalDate
import java.time.temporal.ChronoUnit

fun AttentionReason.toText(): String = when (this) {
    AttentionReason.ProfileIncomplete -> "Profile not completed"
    AttentionReason.NoWeighInYet -> "No weigh-in yet"
    is AttentionReason.NoWeighInFor -> "No weigh-in for $days days"
}

/** "today", "yesterday", "3 days ago". */
fun relativeDay(date: LocalDate, today: LocalDate): String = when (val days = ChronoUnit.DAYS.between(date, today)) {
    in Long.MIN_VALUE..0L -> "today"
    1L -> "yesterday"
    else -> "$days days ago"
}