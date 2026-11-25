package com.ignis.app.domain.model

enum class Equipment(val serverValue: String) {
    BARBELL("barbell"), DUMBBELL("dumbbell"), MACHINE("machine"), CABLE("cable"),
    BODYWEIGHT("bodyweight"), KETTLEBELL("kettlebell"), BAND("band"), OTHER("other");

    companion object {
        fun fromServer(value: String?): Equipment = entries.firstOrNull { it.serverValue == value } ?: OTHER
    }
}