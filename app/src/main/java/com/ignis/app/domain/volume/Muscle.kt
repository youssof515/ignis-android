package com.ignis.app.domain.volume

/** The 14 muscle groups the library and the engine work with. [serverValue] is the database value. */
enum class Muscle(val displayName: String, val serverValue: String) {
    CHEST("Chest", "chest"),
    BACK("Back", "back"),
    FRONT_DELTS("Front delts", "front_delts"),
    SIDE_DELTS("Side delts", "side_delts"),
    REAR_DELTS("Rear delts", "rear_delts"),
    BICEPS("Biceps", "biceps"),
    TRICEPS("Triceps", "triceps"),
    FOREARMS("Forearms", "forearms"),
    QUADRICEPS("Quadriceps", "quadriceps"),
    HAMSTRINGS("Hamstrings", "hamstrings"),
    GLUTES("Glutes", "glutes"),
    CALVES("Calves", "calves"),
    ABS("Abs", "abs"),
    TRAPS("Traps", "traps");

    /** The regions of this muscle (front, side and rear delts are regions of themselves). */
    val regions: List<MuscleRegion> get() = MuscleRegion.entries.filter { it.parent == this }

    companion object {
        fun fromServer(value: String): Muscle? = entries.firstOrNull { it.serverValue == value }
    }
}

/**
 * - WARM_UP: preparation sets, worth 0 by default.
 * - WORKING: normal sets.
 * - DROP: reduced-weight continuation set, counts half by default.
 * - TO_FAILURE: an INTENTIONAL set taken to failure. (A set where the athlete simply could not
 *   finish the planned reps is a WORKING set with `failed = true`.)
 */
enum class SetType { WARM_UP, WORKING, DROP, TO_FAILURE }