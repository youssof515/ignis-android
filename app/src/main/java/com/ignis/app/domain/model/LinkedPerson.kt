package com.ignis.app.domain.model

/** [linkedAt] is the ISO-8601 timestamp from the server; the UI layer formats it. */
data class LinkedPerson(
    val id: String,
    val fullName: String,
    val linkedAt: String,
)