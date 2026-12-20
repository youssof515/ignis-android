package com.ignis.app.domain.repository

import com.ignis.app.domain.scan.ScanResult
import kotlinx.coroutines.flow.StateFlow

/**
 * The AI food scanner on Supabase (docs/sql/mission_14_scan.sql + the scan-food Edge Function).
 * Failures are `Result.failure(ScanException(error))`. The photo is sent once and kept nowhere.
 */
interface ScanRepository {
    /** The consent version the signed-in user accepted, or null when there is none (ai_consents, own row only). */
    suspend fun consentVersion(): Result<Int?>

    /** accept_scan_consent(p_version): athletes only. */
    suspend fun acceptConsent(version: Int): Result<Unit>

    /** revoke_scan_consent(): deletes the caller's own consent. */
    suspend fun revokeConsent(): Result<Unit>

    /** my_scans_left(): 0..10 for today (UTC day). */
    suspend fun scansLeft(): Result<Int>

    /** POST the JPEG to scan-food. */
    suspend fun scan(jpeg: ByteArray): Result<ScanResult>
}

/** Is there a usable internet connection right now? (Scan is disabled offline: "Scanning needs internet.") */
interface NetworkMonitor {
    val isOnline: StateFlow<Boolean>
}
