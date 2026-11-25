package com.ignis.app.domain.model

/** Chosen at sign-up (or later for old accounts). It decides the app colors and the body drawing. */
enum class Gender(val serverValue: String) {
    MALE("male"), FEMALE("female");

    /** Used where the athlete profile still stores a "sex" column. */
    fun toSex(): Sex = when (this) {
        MALE -> Sex.MALE
        FEMALE -> Sex.FEMALE
    }

    companion object {
        fun fromServer(value: String?): Gender? = entries.firstOrNull { it.serverValue == value }
    }
}