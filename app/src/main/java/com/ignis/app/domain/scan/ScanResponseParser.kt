package com.ignis.app.domain.scan

import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Reads the scan-food answer (status + body) defensively: the server already cleans the list, but the app never trusts it.
 * Same rules as the server: at most 8 items, names 2..80 characters, grams rounded and kept in 1..3000, unknown
 * confidence = low; an unusable item is dropped. Anything that is not the expected shape is MALFORMED (never shown raw).
 */
object ScanResponseParser {
    const val MAX_ITEMS = 8
    private const val MIN_NAME = 2
    private const val MAX_NAME = 80
    private const val MAX_GRAMS = 3000.0

    private val json = Json { ignoreUnknownKeys = true; isLenient = false }

    fun parse(status: Int, body: String?): Result<ScanResult> {
        if (status != 200) return Result.failure(ScanException(errorOf(status, errorCode(body))))
        val root = runCatching { json.parseToJsonElement(body.orEmpty()) }.getOrNull() as? JsonObject
            ?: return malformed()
        val rawItems = root["items"] as? JsonArray ?: return malformed()
        val items = rawItems.asSequence().mapNotNull(::item).take(MAX_ITEMS).toList()
        val left = (root["left"] as? JsonPrimitive)?.intOrNull?.coerceIn(0, SCAN_DAILY_LIMIT) ?: return malformed()
        return Result.success(ScanResult(items, left))
    }

    /** One item, or null when it can't be used. */
    fun item(raw: JsonElement): ScannedItem? {
        val o = raw as? JsonObject ?: return null
        val name = (o["name"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?.replace(Regex("[\\u0000-\\u001f\\u007f]"), " ")?.replace(Regex("\\s+"), " ")?.trim()
            ?: return null
        if (name.length !in MIN_NAME..MAX_NAME) return null
        val gramsPrimitive = o["grams"] as? JsonPrimitive ?: return null
        val g = gramsPrimitive.doubleOrNull ?: return null
        if (!g.isFinite() || g <= 0) return null
        val grams = g.roundToInt().toDouble().coerceIn(1.0, MAX_GRAMS)
        val confidence = AiConfidence.fromServer((o["confidence"] as? JsonPrimitive)?.contentOrNull)
        return ScannedItem(name, grams, confidence)
    }

    private fun errorCode(body: String?): String? =
        runCatching { ((json.parseToJsonElement(body.orEmpty()) as? JsonObject)?.get("error") as? JsonPrimitive)?.contentOrNull }.getOrNull()

    /** The function's own error codes first, then the HTTP status (the gateway answers some of these itself). */
    fun errorOf(status: Int, code: String?): ScanError = when (code) {
        "consent_required" -> ScanError.CONSENT_REQUIRED
        "athletes_only" -> ScanError.ATHLETES_ONLY
        "daily_limit" -> ScanError.DAILY_LIMIT
        "ai_unavailable" -> ScanError.AI_UNAVAILABLE
        "ai_busy" -> ScanError.AI_BUSY
        "timeout" -> ScanError.TIMEOUT
        "not_configured" -> ScanError.NOT_CONFIGURED
        "too_large" -> ScanError.TOO_LARGE
        "bad_request" -> ScanError.BAD_PHOTO
        "unauthorized" -> ScanError.SIGNED_OUT
        else -> when (status) {
            400 -> ScanError.BAD_PHOTO
            401 -> ScanError.SIGNED_OUT
            413 -> ScanError.TOO_LARGE
            429 -> ScanError.DAILY_LIMIT
            502 -> ScanError.AI_UNAVAILABLE
            503 -> ScanError.AI_BUSY
            504 -> ScanError.TIMEOUT
            else -> ScanError.UNKNOWN
        }
    }

    private fun malformed(): Result<ScanResult> = Result.failure(ScanException(ScanError.MALFORMED))
}
