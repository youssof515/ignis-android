package com.ignis.app.domain.scan

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The resize maths and the EXIF / location strip, on a plain JVM (no Android Bitmap). */
class ScanPhotoTest {

    @Test fun longSideBecomes1024AndTheRatioIsKept() {
        assertEquals(1024 to 768, ScanPhotoMath.targetSize(4000, 3000))
        assertEquals(768 to 1024, ScanPhotoMath.targetSize(3000, 4000))
        assertEquals(1024 to 461, ScanPhotoMath.targetSize(4000, 1800))
        assertEquals(1024 to 1024, ScanPhotoMath.targetSize(2048, 2048))
    }

    @Test fun smallPhotosAreNeverEnlarged() {
        assertEquals(800 to 600, ScanPhotoMath.targetSize(800, 600))
        assertEquals(1024 to 10, ScanPhotoMath.targetSize(1024, 10))
        assertEquals(1024 to 1, ScanPhotoMath.targetSize(5000, 1))
    }

    @Test fun sampleSizeDecodesSmallButNeverBelowTheTarget() {
        assertEquals(1, ScanPhotoMath.inSampleSize(1000, 800))
        assertEquals(1, ScanPhotoMath.inSampleSize(2047, 1000))
        assertEquals(2, ScanPhotoMath.inSampleSize(2048, 1536))
        assertEquals(2, ScanPhotoMath.inSampleSize(4000, 3000)) // decoded 2000 px, then scaled to 1024
        assertEquals(4, ScanPhotoMath.inSampleSize(4096, 3072))
        for ((w, h) in listOf(4000 to 3000, 9000 to 6000, 3000 to 4000, 1500 to 1500)) {
            val s = ScanPhotoMath.inSampleSize(w, h)
            assertTrue("$w x $h", maxOf(w, h) / s >= minOf(1024, maxOf(w, h)))
        }
    }

    @Test fun exifOrientationToRotation() {
        assertEquals(0, ScanPhotoMath.rotationFor(1))
        assertEquals(90, ScanPhotoMath.rotationFor(6))
        assertEquals(180, ScanPhotoMath.rotationFor(3))
        assertEquals(270, ScanPhotoMath.rotationFor(8))
        assertEquals(0, ScanPhotoMath.rotationFor(0))
    }

    // ------------------------------------------------------------------ EXIF strip

    private fun segment(marker: Int, payload: ByteArray): ByteArray {
        val len = payload.size + 2
        return byteArrayOf(0xFF.toByte(), marker.toByte(), (len shr 8).toByte(), len.toByte()) + payload
    }

    private val app0 = segment(0xE0, "JFIF\u0000".toByteArray(Charsets.US_ASCII) + byteArrayOf(1, 1, 0, 0, 1, 0, 1, 0, 0))
    /** An EXIF block holding a fake GPS position: this must never leave the phone. */
    private val exif = segment(0xE1, "Exif\u0000\u0000".toByteArray(Charsets.US_ASCII) + "GPS 33.8938N 35.5018E".toByteArray(Charsets.US_ASCII))
    private val xmp = segment(0xE1, "http://ns.adobe.com/xap/1.0/\u0000<x:xmpmeta/>".toByteArray(Charsets.US_ASCII))
    private val comment = segment(0xFE, "taken at home".toByteArray(Charsets.US_ASCII))
    private val dqt = segment(0xDB, ByteArray(65) { it.toByte() })
    private val sof = segment(0xC0, byteArrayOf(8, 0, 16, 0, 16, 1, 1, 0x11, 0))
    private val sos = segment(0xDA, byteArrayOf(1, 1, 0, 0, 63, 0))
    /** Compressed data, with a stuffed FF 00 and a restart marker inside: copied as it is. */
    private val scan = byteArrayOf(0x12, 0x34, 0xFF.toByte(), 0x00, 0x56, 0xFF.toByte(), 0xD0.toByte(), 0x78)
    private val eoi = byteArrayOf(0xFF.toByte(), 0xD9.toByte())
    private val soi = byteArrayOf(0xFF.toByte(), 0xD8.toByte())

    private fun jpeg(vararg parts: ByteArray): ByteArray = ByteArrayOutputStream().apply { parts.forEach { write(it) } }.toByteArray()

    @Test fun stripRemovesExifXmpAndCommentsAndKeepsThePicture() {
        val withGps = jpeg(soi, app0, exif, xmp, comment, dqt, sof, sos, scan, eoi)
        assertTrue(JpegMetadata.hasExif(withGps))
        val stripped = JpegMetadata.strip(withGps)!!
        assertArrayEquals(jpeg(soi, app0, dqt, sof, sos, scan, eoi), stripped)
        assertFalse(JpegMetadata.hasExif(stripped))
        assertFalse(String(stripped, Charsets.ISO_8859_1).contains("GPS"))
    }

    @Test fun aCleanJpegStaysTheSame() {
        val clean = jpeg(soi, app0, dqt, sof, sos, scan, eoi)
        assertArrayEquals(clean, JpegMetadata.strip(clean))
        assertFalse(JpegMetadata.hasExif(clean))
    }

    @Test fun notAJpegIsRefused() {
        assertNull(JpegMetadata.strip(byteArrayOf()))
        assertNull(JpegMetadata.strip(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A))) // PNG
        assertNull(JpegMetadata.strip(jpeg(soi, byteArrayOf(0xFF.toByte(), 0xE1.toByte(), 0x7F, 0x00)))) // length past the end
        assertNull(JpegMetadata.strip(jpeg(soi, app0))) // no picture
    }

    @Test fun onlyCameraPhotosOlderThanAnHourAreStaleAtAppStart() {
        val now = 10_000_000_000L
        assertFalse(ScanPhotoMath.isStaleTempPhoto(modifiedAtMs = now, nowMs = now))
        assertFalse(ScanPhotoMath.isStaleTempPhoto(modifiedAtMs = now - 59 * 60_000L, nowMs = now)) // just taken before a process death
        assertFalse(ScanPhotoMath.isStaleTempPhoto(modifiedAtMs = now - 60 * 60_000L, nowMs = now))
        assertTrue(ScanPhotoMath.isStaleTempPhoto(modifiedAtMs = now - 61 * 60_000L, nowMs = now))
        assertTrue(ScanPhotoMath.isStaleTempPhoto(modifiedAtMs = 0L, nowMs = now))
    }
}
