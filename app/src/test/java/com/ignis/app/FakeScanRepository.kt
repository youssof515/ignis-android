package com.ignis.app

import com.ignis.app.domain.repository.NetworkMonitor
import com.ignis.app.domain.repository.ScanRepository
import com.ignis.app.domain.scan.PhotoCompressor
import com.ignis.app.domain.scan.ScanError
import com.ignis.app.domain.scan.ScanException
import com.ignis.app.domain.scan.ScanResult
import kotlinx.coroutines.flow.MutableStateFlow

fun scanFailure(e: ScanError) = Result.failure<Nothing>(ScanException(e))

class FakeScanRepository : ScanRepository {
    var consent: Result<Int?> = Result.success(null)
    var acceptResult: Result<Unit> = Result.success(Unit)
    var revokeResult: Result<Unit> = Result.success(Unit)
    var left: Result<Int> = Result.success(10)
    var scanResult: Result<ScanResult> = Result.success(ScanResult(emptyList(), 9))
    /** When set, scan() suspends until it is completed (to test Cancel). */
    var scanGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    val accepted = mutableListOf<Int>()
    var revokes = 0
    val scans = mutableListOf<ByteArray>()

    override suspend fun consentVersion() = consent
    override suspend fun acceptConsent(version: Int): Result<Unit> {
        accepted += version
        return acceptResult
    }

    override suspend fun revokeConsent(): Result<Unit> {
        revokes += 1
        return revokeResult
    }

    override suspend fun scansLeft() = left
    override suspend fun scan(jpeg: ByteArray): Result<ScanResult> {
        scans += jpeg
        scanGate?.await()
        return scanResult
    }
}

class FakePhotoCompressor : PhotoCompressor {
    var result: Result<ByteArray> = Result.success(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
    val uris = mutableListOf<String>()
    var discarded = 0
    override fun discardTemporaryPhotos() {
        discarded++
    }
    override suspend fun compress(uri: String): Result<ByteArray> {
        uris += uri
        return result
    }
}

class FakeNetworkMonitor(online: Boolean = true) : NetworkMonitor {
    override val isOnline = MutableStateFlow(online)
}
