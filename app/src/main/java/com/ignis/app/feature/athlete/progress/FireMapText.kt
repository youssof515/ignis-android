package com.ignis.app.feature.athlete.progress

import com.ignis.app.domain.volume.FireLevel
import com.ignis.app.domain.volume.RegionTip

fun RegionTip.toText(): String = when (this) {
    RegionTip.CHEST_UPPER_BEHIND -> "Your upper chest is behind. Add an incline press to even it out."
    RegionTip.DELTS_SIDE_REAR_BEHIND -> "Your side and rear delts are behind the front delts. Add lateral raises and face pulls."
    RegionTip.TRICEPS_LONG_BEHIND -> "Your triceps long head is behind. Try an overhead triceps extension."
    RegionTip.BICEPS_BRACHIALIS_BEHIND -> "Your brachialis is behind. Add hammer curls."
    RegionTip.HAMSTRINGS_INNER_BEHIND -> "Your inner hamstrings are behind. Add a seated or lying leg curl."
}

/** One sentence about the selected muscle; only whole numbers. */
fun FireMapUiState.sentence(): String = when {
    selectedWeek.planned <= 0.0 && selectedWeek.done <= 0.0 -> "No target for this muscle yet."
    groupLevel == FireLevel.ASH -> "Still ash. Not trained yet this week."
    selectedWeek.done >= selectedWeek.planned -> "Target reached. Keep it burning!"
    else -> {
        val sets = if (setsToGo == 1) "1 set to go." else "$setsToGo sets to go."
        if (groupLevel.level >= FireLevel.BURNING.level) "$sets Almost there!" else "$sets Keep building."
    }
}