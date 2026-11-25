package com.ignis.app.domain.volume

/** Anatomical regions inside a [Muscle]. [serverValue] is the database value. */
enum class MuscleRegion(val parent: Muscle, val displayName: String, val serverValue: String) {
    CHEST_UPPER(Muscle.CHEST, "Upper chest", "chest_upper"),
    CHEST_MID(Muscle.CHEST, "Middle chest", "chest_mid"),
    CHEST_LOWER(Muscle.CHEST, "Lower chest", "chest_lower"),

    BICEPS_LONG(Muscle.BICEPS, "Biceps long head", "biceps_long"),
    BICEPS_SHORT(Muscle.BICEPS, "Biceps short head", "biceps_short"),
    BRACHIALIS(Muscle.BICEPS, "Brachialis", "brachialis"),

    TRICEPS_LONG(Muscle.TRICEPS, "Triceps long head", "triceps_long"),
    TRICEPS_LATERAL(Muscle.TRICEPS, "Triceps lateral head", "triceps_lateral"),
    TRICEPS_MEDIAL(Muscle.TRICEPS, "Triceps medial head", "triceps_medial"),

    LATS(Muscle.BACK, "Lats", "lats"),
    UPPER_BACK(Muscle.BACK, "Upper back", "upper_back"),
    LOWER_BACK(Muscle.BACK, "Lower back", "lower_back"),

    UPPER_TRAPS(Muscle.TRAPS, "Upper traps", "upper_traps"),

    ABS_UPPER(Muscle.ABS, "Upper abs", "abs_upper"),
    ABS_LOWER(Muscle.ABS, "Lower abs", "abs_lower"),
    OBLIQUES(Muscle.ABS, "Obliques", "obliques"),

    FOREARM_FLEXORS(Muscle.FOREARMS, "Forearm flexors", "forearm_flexors"),
    FOREARM_EXTENSORS(Muscle.FOREARMS, "Forearm extensors", "forearm_extensors"),

    RECTUS_FEMORIS(Muscle.QUADRICEPS, "Rectus femoris", "rectus_femoris"),
    VASTUS_LATERALIS(Muscle.QUADRICEPS, "Vastus lateralis", "vastus_lateralis"),
    VASTUS_MEDIALIS(Muscle.QUADRICEPS, "Vastus medialis", "vastus_medialis"),

    BICEPS_FEMORIS(Muscle.HAMSTRINGS, "Biceps femoris", "biceps_femoris"),
    SEMITENDINOSUS(Muscle.HAMSTRINGS, "Semitendinosus", "semitendinosus"),

    GLUTE_MAX(Muscle.GLUTES, "Gluteus maximus", "glute_max"),
    GLUTE_MED(Muscle.GLUTES, "Gluteus medius", "glute_med"),

    GASTROCNEMIUS(Muscle.CALVES, "Gastrocnemius", "gastrocnemius"),
    SOLEUS(Muscle.CALVES, "Soleus", "soleus"),

    FRONT_DELTS(Muscle.FRONT_DELTS, "Front delts", "front_delts"),
    SIDE_DELTS(Muscle.SIDE_DELTS, "Side delts", "side_delts"),
    REAR_DELTS(Muscle.REAR_DELTS, "Rear delts", "rear_delts");

    companion object {
        fun fromServer(value: String): MuscleRegion? = entries.firstOrNull { it.serverValue == value }
    }
}

/**
 * What the user taps on the body drawing. Several muscles can share one group (shoulders = the three
 * delts). [id] matches the `group` field in body_paths.json.
 */
enum class MuscleGroup(val id: String, val displayName: String, val muscles: List<Muscle>) {
    CHEST("chest", "Chest", listOf(Muscle.CHEST)),
    SHOULDERS("shoulders", "Shoulders", listOf(Muscle.FRONT_DELTS, Muscle.SIDE_DELTS, Muscle.REAR_DELTS)),
    BICEPS("biceps", "Biceps", listOf(Muscle.BICEPS)),
    TRICEPS("triceps", "Triceps", listOf(Muscle.TRICEPS)),
    FOREARMS("forearms", "Forearms", listOf(Muscle.FOREARMS)),
    ABS("abs", "Abs", listOf(Muscle.ABS)),
    TRAPS("traps", "Traps", listOf(Muscle.TRAPS)),
    BACK("back", "Back", listOf(Muscle.BACK)),
    QUADS("quads", "Quads", listOf(Muscle.QUADRICEPS)),
    HAMSTRINGS("hamstrings", "Hamstrings", listOf(Muscle.HAMSTRINGS)),
    GLUTES("glutes", "Glutes", listOf(Muscle.GLUTES)),
    CALVES("calves", "Calves", listOf(Muscle.CALVES));

    val regions: List<MuscleRegion> get() = muscles.flatMap { it.regions }

    companion object {
        fun fromId(id: String): MuscleGroup? = entries.firstOrNull { it.id == id }
    }
}