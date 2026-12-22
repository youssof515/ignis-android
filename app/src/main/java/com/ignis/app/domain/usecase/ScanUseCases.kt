package com.ignis.app.domain.usecase

import com.ignis.app.domain.repository.ScanRepository
import com.ignis.app.domain.scan.PhotoCompressor
import com.ignis.app.domain.scan.ReviewItem
import com.ignis.app.domain.scan.SCAN_CONSENT_VERSION
import com.ignis.app.domain.scan.ScanError
import com.ignis.app.domain.scan.ScanException
import com.ignis.app.domain.scan.ScanReviewRules
import com.ignis.app.domain.scan.ScannedItem
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** What one scan gives the review screen: the rows (maybe none: no food seen) and the scans left today. */
data class ScanOutcome(val items: List<ReviewItem>, val scansLeft: Int)

/** Has the athlete accepted the current consent text? */
class GetScanConsentUseCase @Inject constructor(private val repository: ScanRepository) {
    suspend operator fun invoke(): Result<Boolean> = repository.consentVersion().map { (it ?: 0) >= SCAN_CONSENT_VERSION }
}

class AcceptScanConsentUseCase @Inject constructor(private val repository: ScanRepository) {
    suspend operator fun invoke(): Result<Unit> = repository.acceptConsent(SCAN_CONSENT_VERSION)
}

class RevokeScanConsentUseCase @Inject constructor(private val repository: ScanRepository) {
    suspend operator fun invoke(): Result<Unit> = repository.revokeConsent()
}

class GetScansLeftUseCase @Inject constructor(private val repository: ScanRepository) {
    suspend operator fun invoke(): Result<Int> = repository.scansLeft()
}

/**
 * Photo -> review rows: compress (1024 px, JPEG 80, no EXIF), send to scan-food, then match each item to a foods row
 * (MatchFood, in parallel). Low AI confidence, no match or a weak match = "Check this". A failed match (e.g. the
 * connection dropped after the scan) just leaves that row without a food; the scan itself is never lost.
 */
class ScanFoodUseCase @Inject constructor(
    private val compressor: PhotoCompressor,
    private val repository: ScanRepository,
    private val matchFood: MatchFoodUseCase,
) {
    /** The scan screen is gone for good: delete a camera photo that was never scanned (e.g. camera cancelled). */
    fun discardPhotos() = compressor.discardTemporaryPhotos()

    suspend operator fun invoke(photoUri: String): Result<ScanOutcome> {
        val jpeg = compressor.compress(photoUri).getOrElse {
            return Result.failure(it as? ScanException ?: ScanException(ScanError.BAD_PHOTO, it))
        }
        val result = repository.scan(jpeg).getOrElse { return Result.failure(it) }
        val rows = coroutineScope {
            result.items.mapIndexed { i, item -> async { review("scan-$i", item) } }.awaitAll()
        }
        return Result.success(ScanOutcome(rows, result.scansLeft))
    }

    private suspend fun review(key: String, item: ScannedItem): ReviewItem {
        val match = matchFood.match(item.name).getOrNull()
        return ReviewItem(
            key = key,
            scannedName = item.name,
            food = match?.food,
            grams = item.grams,
            chip = ScanReviewRules.chip(item.confidence, match?.food, match?.score ?: 0.0),
        )
    }
}

