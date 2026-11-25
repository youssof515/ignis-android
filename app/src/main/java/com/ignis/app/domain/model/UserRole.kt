package com.ignis.app.domain.model

enum class UserRole {
    COACH, ATHLETE;

    companion object {
        /** "coach"/"COACH" -> COACH, "athlete"/"ATHLETE" -> ATHLETE, anything else -> null (unknown). Never defaults. */
        fun fromServer(value: String?): UserRole? = entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) }
    }
}