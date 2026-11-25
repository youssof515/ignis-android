package com.ignis.app.core.common

/** "Alex Coach" -> "AC", "alex" -> "A", blank -> "?". */
fun String.initials(): String {
    val letters = trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).map { it.first().uppercaseChar() }
    return if (letters.isEmpty()) "?" else letters.joinToString("")
}