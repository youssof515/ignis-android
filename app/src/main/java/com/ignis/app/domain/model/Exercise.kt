package com.ignis.app.domain.model

import com.ignis.app.domain.volume.ExerciseMuscles
import com.ignis.app.domain.volume.MuscleContribution
import com.ignis.app.domain.volume.MuscleRegion

/**
 * The groups of the exercise library. (Named ExerciseGroup because `MuscleGroup` already means "what you tap
 * on the body" in the fire map.)
 */
enum class ExerciseGroup(val serverValue: String, val label: String) {
    CHEST("chest", "Chest"),
    BACK("back", "Back"),
    SHOULDERS("shoulders", "Shoulders"),
    BICEPS("biceps", "Biceps"),
    TRICEPS("triceps", "Triceps"),
    QUADS("quads", "Quads"),
    HAMSTRINGS_GLUTES("hamstrings_glutes", "Hamstrings & glutes"),
    CALVES("calves", "Calves"),
    ABS("abs", "Abs");

    companion object {
        fun fromServer(value: String?): ExerciseGroup? = entries.firstOrNull { it.serverValue == value }
    }
}

/** Which side of the body the exercise picture shows. */
enum class BodyView { FRONT, BACK }

enum class Motion { CURL, RAISE, NONE }

/** Technique reminders shown as an icon and two words, never as text. */
enum class TechniqueTip(val serverValue: String) {
    ELBOW_STILL("elbow_still"),
    FULL_STRETCH("full_stretch"),
    SLOW_3S("slow_3s"),
    TO_SHOULDER("to_shoulder"),
    NO_SWING("no_swing"),
    ARM_ON_PAD("arm_on_pad");

    companion object {
        fun fromServer(value: String?): TechniqueTip? = entries.firstOrNull { it.serverValue == value }
    }
}

/** From the read-only library tables. [regions] maps a region name to its level 1..4. */
data class Exercise(
    val id: String,
    val slug: String,
    val name: String,
    val group: ExerciseGroup,
    /** 1 = the top pick of its group. */
    val rank: Int,
    /** 1..3: how good the exercise is. */
    val flames: Int,
    val focus: String?,
    val view: BodyView,
    val motion: Motion,
    val equipment: Equipment,
    val tips: List<TechniqueTip>,
    val regions: Map<String, Int>,
) {
    val isTopPick: Boolean get() = rank == 1

    /** Regions with their level, the highest level first. */
    val regionsByLevel: List<Pair<MuscleRegion, Int>>
        get() = regions.mapNotNull { (name, level) -> MuscleRegion.fromServer(name)?.let { it to level } }
            .sortedWith(compareByDescending<Pair<MuscleRegion, Int>> { it.second }.thenBy { it.first.ordinal })

    /**
     * What the volume engine needs. A region level is a coefficient (4 = 1.0, 3 = 0.75, 2 = 0.5, 1 = 0.25);
     * a muscle's coefficient is the highest one of its regions, and the levels are the region emphasis.
     */
    fun toExerciseMuscles(): ExerciseMuscles {
        val byRegion = regionsByLevel
        val contributions = byRegion
            .groupBy({ it.first.parent }, { levelToCoefficient(it.second) })
            .map { (muscle, coefficients) -> MuscleContribution(muscle, coefficients.max()) }
        val emphasis = byRegion.associate { (region, level) -> region to levelToCoefficient(level) }
        return ExerciseMuscles(id, equipment, contributions, emphasis)
    }

    companion object {
        /** 4 -> 1.0 (direct), 3 -> 0.75, 2 -> 0.5, 1 -> 0.25. */
        fun levelToCoefficient(level: Int): Double = when (level) {
            4 -> 1.0
            3 -> 0.75
            2 -> 0.5
            1 -> 0.25
            else -> 0.0
        }

        /** The flames shown for a region level: 4 -> 3, 3 -> 2, 1..2 -> 1. */
        fun flamesForLevel(level: Int): Int = when {
            level >= 4 -> 3
            level == 3 -> 2
            level >= 1 -> 1
            else -> 0
        }
    }
}