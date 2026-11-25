package com.ignis.app.core.common

import java.util.Locale

/** 82.35 -> "82.4" (locale independent). */
fun formatKg(value: Double): String = String.format(Locale.US, "%.1f", value)

/** "82,4" or "82.4" -> 82.4; blank or invalid -> null. */
fun String.toDecimalOrNull(): Double? = trim().replace(',', '.').toDoubleOrNull()