package com.ignis.app.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity

/**
 * The full-screen smoke background, decoded ONCE at the screen's own size (centre-cropped like ContentScale.Crop).
 * The source files are 1080 x 2400; drawing them scaled every frame costs the GPU a large texture read per frame.
 */
@Composable
fun ScreenBackground(@DrawableRes res: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val w = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
        val h = with(density) { maxHeight.roundToPx() }.coerceAtLeast(1)
        val bitmap = remember(res, w, h) { BackgroundCache.get(context, res, w, h) }
        Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
    }
}

internal object BackgroundCache {
    private val cache = HashMap<Triple<Int, Int, Int>, ImageBitmap>()

    @Synchronized
    fun get(context: Context, res: Int, w: Int, h: Int): ImageBitmap = cache.getOrPut(Triple(res, w, h)) {
        val source = BitmapFactory.decodeResource(context.resources, res, BitmapFactory.Options().apply { inScaled = false })
        // Centre crop to the screen's aspect ratio, then scale to the exact screen size.
        val scale = maxOf(w.toFloat() / source.width, h.toFloat() / source.height)
        val cropW = (w / scale).toInt().coerceIn(1, source.width)
        val cropH = (h / scale).toInt().coerceIn(1, source.height)
        val cropped = Bitmap.createBitmap(source, (source.width - cropW) / 2, (source.height - cropH) / 2, cropW, cropH)
        val scaled = Bitmap.createScaledBitmap(cropped, w, h, true)
        if (cropped !== source) cropped.recycle()
        if (scaled !== source) source.recycle()
        // Only the last few screen sizes matter (one per palette); keep the map small.
        if (cache.size > 6) cache.clear()
        scaled.asImageBitmap().also { it.prepareToDraw() }
    }
}