package com.ignis.app.domain.model

data class UserProfile(
    val id: String,
    val role: UserRole,
    val fullName: String,
    /** null for accounts created before the gender question existed. */
    val gender: Gender? = null,
)