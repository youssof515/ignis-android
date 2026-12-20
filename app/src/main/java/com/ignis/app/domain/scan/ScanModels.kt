package com.ignis.app.domain.scan

import com.ignis.app.domain.nutrition.Food
import com.ignis.app.domain.nutrition.Macros
import com.ignis.app.domain.usecase.FoodLogRules

/** The consent text version the app shows. The Edge Function requires an ai_consents row with version >= this. */
const val SCAN_CONSENT_VERSION = 1

/** Same as public.scan_daily_limit() and DAILY_LIMIT in supabase/functions/scan-food/index.ts. */
const val SCAN_DAILY_LIMIT = 10

/** What the AI said about one item. Unknown values from the server become LOW. */
enum class AiConfidence(val serverValue: String) {
    HIGH("high"), MEDIUM("medium"), LOW("low");

    companion object {
        fun fromServer(value: String?): AiConfidence = entries.firstOrNull { it.serverValue == value } ?: LOW
    }
}

/** One food the AI saw: a generic English name and the estimated grams (1..3000). */
data class ScannedItem(val name: String, val grams: Double, val confidence: AiConfidence)

/** The scan-food answer: the items (at most 8, may be empty) and the scans left today. */
data class ScanResult(val items: List<ScannedItem>, val scansLeft: Int)

/** Every way a scan can fail. Each one has its own friendly message on the screen (ScanMessages). */
enum class ScanError {
    /** 403 consent_required: show the consent screen again. */
    CONSENT_REQUIRED,
    ATHLETES_ONLY,
    DAILY_LIMIT,
    AI_UNAVAILABLE,
    AI_BUSY,
    TIMEOUT,
    NOT_CONFIGURED,
    TOO_LARGE,
    /** The photo couldn't be read on the phone, or the server refused it (400). */
    BAD_PHOTO,
    /** 401: the session is gone. */
    SIGNED_OUT,
    NETWORK,
    /** The answer is not what we expect (never shown raw). */
    MALFORMED,
    UNKNOWN,
}

class ScanException(val error: ScanError, cause: Throwable? = null) : Exception(error.toString(), cause)

/** The chip on a review row. CHECK = "Check this": low AI confidence, no food found, or a weak name match. */
enum class ReviewChip { HIGH, MEDIUM, CHECK }

/**
 * One row of the review screen. [food] is the matched (or picked) foods row; null = no match yet, the athlete must pick
 * one or remove the row before logging. [scannedName] is what the AI said (shown when it differs from the food's name).
 * [chip] is null for a row the athlete added or swapped by hand (they picked the food themselves).
 */
data class ReviewItem(
    val key: String,
    val scannedName: String?,
    val food: Food?,
    val grams: Double?,
    val chip: ReviewChip?,
) {
    val validGrams: Boolean get() = grams != null && FoodLogRules.validGrams(grams)
    val ready: Boolean get() = food != null && validGrams
    val macros: Macros? get() = if (food != null && validGrams) food.macrosFor(grams!!) else null
}

/** The totals at the bottom of the review screen and the "Log N items" rule. */
object ScanTotals {
    /** Sum of the rows that can be logged (a food and 1..3000 g); the others don't count yet. */
    fun of(items: List<ReviewItem>): Macros = items.mapNotNull { it.macros }.fold(Macros.ZERO) { acc, m -> acc + m }

    /** Log is allowed when there is at least one row and every row has a food and valid grams. */
    fun canLog(items: List<ReviewItem>): Boolean = items.isNotEmpty() && items.all { it.ready }
}

/** "Check this" rule: low confidence from the AI, no food found, or a weak name match. */
object ScanReviewRules {
    /** Below this FoodMatcher score the match only shares a word or two with the AI's name (e.g. "chicken" for "chicken shawarma"). */
    const val WEAK_MATCH = 0.5

    fun chip(ai: AiConfidence, food: Food?, matchScore: Double): ReviewChip = when {
        food == null -> ReviewChip.CHECK
        ai == AiConfidence.LOW -> ReviewChip.CHECK
        matchScore < WEAK_MATCH -> ReviewChip.CHECK
        ai == AiConfidence.HIGH -> ReviewChip.HIGH
        else -> ReviewChip.MEDIUM
    }
}
