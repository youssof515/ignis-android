package com.ignis.app.domain.scan

import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** Turns a photo (a content:// uri from the camera or the Photo Picker) into the small JPEG that is sent. */
fun interface PhotoCompressor {
    /** At most [ScanPhotoMath.MAX_SIDE] px on the long side, JPEG quality 80, upright, no EXIF / location. */
    suspend fun compress(uri: String): Result<ByteArray>

    /** Deletes any photo the camera left behind (called when the scan screen is gone for good). */
    fun discardTemporaryPhotos() {}
}

/** The plain maths of the resize (unit-tested without Android). */
object ScanPhotoMath {
    /** A camera photo older than this was abandoned (app killed, camera cancelled) and is deleted at app start. */
    const val TEMP_PHOTO_MAX_AGE_MS = 60 * 60 * 1000L

    /** True when a temporary camera photo last written at [modifiedAtMs] should be deleted at [nowMs]. */
    fun isStaleTempPhoto(modifiedAtMs: Long, nowMs: Long): Boolean = nowMs - modifiedAtMs > TEMP_PHOTO_MAX_AGE_MS

    const val MAX_SIDE = 1024
    const val JPEG_QUALITY = 80
    /** Lower quality used once if a photo is still over the server's 1.5 MB limit (very rare at 1024 px). */
    const val FALLBACK_QUALITY = 60
    const val MAX_BYTES = 1_572_864 // 1.5 MB, same as the Edge Function

    /** The output size: the long side becomes [maxSide] (never enlarged), the ratio is kept. */
    fun targetSize(width: Int, height: Int, maxSide: Int = MAX_SIDE): Pair<Int, Int> {
        require(width > 0 && height > 0)
        val long = max(width, height)
        if (long <= maxSide) return width to height
        val k = maxSide.toDouble() / long
        return max(1, (width * k).roundToInt()) to max(1, (height * k).roundToInt())
    }

    /** The largest power of two that keeps the long side >= [maxSide] (decode cheap, then scale exactly). */
    fun inSampleSize(width: Int, height: Int, maxSide: Int = MAX_SIDE): Int {
        var sample = 1
        while (max(width, height) / (sample * 2) >= maxSide) sample *= 2
        return sample
    }

    /** EXIF orientation tag -> clockwise rotation in degrees (mirrored tags are treated as their rotation). */
    fun rotationFor(exifOrientation: Int): Int = when (exifOrientation) {
        3, 4 -> 180
        5, 6 -> 90
        7, 8 -> 270
        else -> 0
    }
}

/**
 * Removes every metadata segment from a JPEG: APP1..APP15 (EXIF with GPS location, XMP, ICC, IPTC…) and comments.
 * Keeps APP0 (JFIF) and everything needed to show the picture. Re-encoding a Bitmap already writes no EXIF; this is the
 * second lock, and the part we can test on a plain JVM. Returns null when the bytes are not a well-formed JPEG.
 */
object JpegMetadata {
    private const val MARKER = 0xFF
    private const val SOI = 0xD8
    private const val EOI = 0xD9
    private const val SOS = 0xDA
    private const val APP0 = 0xE0
    private const val APP15 = 0xEF
    private const val COM = 0xFE

    fun strip(jpeg: ByteArray): ByteArray? {
        if (jpeg.size < 4 || u(jpeg, 0) != MARKER || u(jpeg, 1) != SOI) return null
        val out = ByteArrayOutputStream(jpeg.size)
        out.write(jpeg, 0, 2)
        var i = 2
        while (i < jpeg.size) {
            if (u(jpeg, i) != MARKER) return null
            // fill bytes (FF FF …) are allowed before a marker
            var m = i + 1
            while (m < jpeg.size && u(jpeg, m) == MARKER) m++
            if (m >= jpeg.size) return null
            val marker = u(jpeg, m)
            if (marker == EOI) {
                out.write(jpeg, i, m + 1 - i)
                return out.toByteArray()
            }
            // standalone markers without a length (RSTn, TEM)
            if (marker in 0xD0..0xD7 || marker == 0x01) {
                out.write(jpeg, i, m + 1 - i)
                i = m + 1
                continue
            }
            if (m + 2 >= jpeg.size) return null
            val length = (u(jpeg, m + 1) shl 8) or u(jpeg, m + 2)
            if (length < 2 || m + 1 + length > jpeg.size) return null
            val end = m + 1 + length
            val isMetadata = (marker in (APP0 + 1)..APP15) || marker == COM
            if (!isMetadata) out.write(jpeg, i, end - i)
            if (marker == SOS) {
                // the compressed picture follows until EOI: copy the rest as it is
                out.write(jpeg, end, jpeg.size - end)
                return out.toByteArray()
            }
            i = end
        }
        return null
    }

    /** True when the JPEG still holds an EXIF block (used by the tests and as a last check before sending). */
    fun hasExif(jpeg: ByteArray): Boolean {
        var i = 2
        while (i + 4 < jpeg.size && u(jpeg, i) == MARKER) {
            val marker = u(jpeg, i + 1)
            if (marker == SOS || marker == EOI) return false
            val length = (u(jpeg, i + 2) shl 8) or u(jpeg, i + 3)
            if (marker == 0xE1 && i + 10 <= jpeg.size && String(jpeg, i + 4, 4, Charsets.US_ASCII) == "Exif") return true
            if (length < 2) return false
            i += 2 + length
        }
        return false
    }

    private fun u(b: ByteArray, i: Int): Int = b[i].toInt() and 0xFF
}
