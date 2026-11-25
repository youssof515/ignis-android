package com.ignis.app.domain.model

enum class Sex(val serverValue: String) {
    MALE("male"), FEMALE("female");

    companion object {
        fun fromServer(value: String): Sex? = entries.firstOrNull { it.serverValue == value }
    }
}

enum class Experience(val serverValue: String) {
    BEGINNER("beginner"), INTERMEDIATE("intermediate"), ADVANCED("advanced");

    companion object {
        fun fromServer(value: String): Experience? = entries.firstOrNull { it.serverValue == value }
    }
}

enum class ActivityLevel(val serverValue: String) {
    SEDENTARY("sedentary"), LIGHT("light"), MODERATE("moderate"), ACTIVE("active"), VERY_ACTIVE("very_active");

    companion object {
        fun fromServer(value: String): ActivityLevel? = entries.firstOrNull { it.serverValue == value }
    }
}

enum class Goal(val serverValue: String) {
    FAT_LOSS("fat_loss"), MAINTENANCE("maintenance"), MUSCLE_GAIN("muscle_gain");

    companion object {
        fun fromServer(value: String): Goal? = entries.firstOrNull { it.serverValue == value }
    }
}