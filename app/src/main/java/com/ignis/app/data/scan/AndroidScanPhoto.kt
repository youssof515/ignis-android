package com.ignis.app.data.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import com.ignis.app.core.common.safeWarn
import com.ignis.app.domain.scan.JpegMetadata
import com.ignis.app.domain.scan.PhotoCompressor
import com.ignis.app.domain.scan.ScanError
import com.ignis.app.domain.scan.ScanException
import com.ignis.app.domain.scan.ScanPhotoMath
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The camera writes its photo into the app's cache (cache/scan/, shared through a FileProvider, see
 * res/xml/scan_photo_paths.xml). The file only lives until it is compressed, then it is deleted: IGNIS keeps no photo.
 */
object ScanCameraFiles {
    private const val DIR = "scan"

    fun authority(context: Context) = "${context.packageName}.scanphotos"

    /** A new empty file for the camera app to write into, as a content:// uri. */
    fun newUri(context: Context): Uri {
        clear(context) // leftovers of a cancelled camera or a killed app; nothing else is waiting when Take photo is tapped
        val dir = File(context.cacheDir, DIR).apply { mkdirs() }
        val file = File.createTempFile("meal_", ".jpg", dir)
        return FileProvider.getUriForFile(context, authority(context), file)
    }

    /** Deletes every photo the camera left (also the ones of a cancelled or crashed scan). */
    fun clear(context: Context) {
        File(context.cacheDir, DIR).listFiles()?.forEach { it.delete() }
    }

    /**
     * At app start: deletes only photos older than an hour, never a fresh one (after process death the app starts
     * again just before the camera's photo is handed back, and that photo must survive).
     */
    fun clearStale(context: Context, nowMs: Long = System.currentTimeMillis()) {
        File(context.cacheDir, DIR).listFiles()
            ?.filter { ScanPhotoMath.isStaleTempPhoto(it.lastModified(), nowMs) }
            ?.forEach { it.delete() }
    }
}

/** Decodes small (inSampleSize), scales to 1024 px, turns it upright, re-encodes at 80 and strips any metadata. */
class AndroidPhotoCompressor @Inject constructor(
    @ApplicationContext private val context: Context,
) : PhotoCompressor {

    override fun discardTemporaryPhotos() = ScanCameraFiles.clear(context)

    override suspend fun compress(uri: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        try {
            Result.success(encode(Uri.parse(uri)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: ScanException) {
            safeWarn("scan photo ${e.error}", e)
            Result.failure(e)
        } catch (e: Exception) {
            safeWarn("scan photo", e)
            Result.failure(ScanException(ScanError.BAD_PHOTO, e))
        } catch (e: OutOfMemoryError) {
            safeWarn("scan photo", e)
            Result.failure(ScanException(ScanError.BAD_PHOTO))
        } finally {
            ScanCameraFiles.clear(context)
        }
    }

    private fun encode(uri: Uri): ByteArray {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // A bounds-only decode always returns null (it only fills outWidth/outHeight), so only a missing
        // stream is an error here, never the decode's result.
        val boundsStream = resolver.openInputStream(uri) ?: throw ScanException(ScanError.BAD_PHOTO)
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw ScanException(ScanError.BAD_PHOTO)

        val options = BitmapFactory.Options().apply {
            inSampleSize = ScanPhotoMath.inSampleSize(bounds.outWidth, bounds.outHeight)
            // strip() drops the ICC profile (APP2), so the pixels must already be plain sRGB
            inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
        }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: throw ScanException(ScanError.BAD_PHOTO)
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val (w, h) = ScanPhotoMath.targetSize(decoded.width, decoded.height)
        val scaled = if (w != decoded.width || h != decoded.height) Bitmap.createScaledBitmap(decoded, w, h, true) else decoded
        val rotation = ScanPhotoMath.rotationFor(orientation)
        val upright = if (rotation != 0) {
            Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
        } else scaled

        var bytes = jpeg(upright, ScanPhotoMath.JPEG_QUALITY)
        if (bytes.size > ScanPhotoMath.MAX_BYTES) bytes = jpeg(upright, ScanPhotoMath.FALLBACK_QUALITY)
        listOf(decoded, scaled, upright).distinct().forEach { it.recycle() }
        if (bytes.size > ScanPhotoMath.MAX_BYTES) throw ScanException(ScanError.TOO_LARGE)
        // a re-encoded Bitmap carries no EXIF; strip anyway so no location can ever leave the phone
        return JpegMetadata.strip(bytes) ?: throw ScanException(ScanError.BAD_PHOTO)
    }

    private fun jpeg(bitmap: Bitmap, quality: Int): ByteArray =
        ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            out.toByteArray()
        }
}
