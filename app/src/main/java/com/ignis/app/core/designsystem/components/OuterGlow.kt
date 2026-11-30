package com.ignis.app.core.designsystem.components

import android.graphics.BlurMaskFilter
import android.util.LruCache
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp

/**
 * A soft glow around a rounded rectangle, outside its edges only.
 * The blur is rendered ONCE per (size, colour, radius, corner) into a cached bitmap and then just drawn:
 * a live BlurMaskFilter is re-blurred by the GPU on every frame (heavy while a list scrolls).
 */
fun Modifier.outerGlow(color: Color, radius: Dp, cornerRadius: Dp): Modifier = drawBehind {
    val blur = radius.toPx()
    val corner = cornerRadius.toPx()
    val w = size.width.toInt()
    val h = size.height.toInt()
    if (w <= 0 || h <= 0) return@drawBehind
    val bitmap = GlowCache.get(w, h, color, blur, corner)
    val pad = GlowCache.padFor(blur)
    drawImage(bitmap, topLeft = Offset(-pad.toFloat(), -pad.toFloat()))
}

private object GlowCache {
    private data class Key(val w: Int, val h: Int, val color: Int, val blur: Int, val corner: Int)

    // ~1 MB per entry for a list card: keep only a few.
    private val cache = object : LruCache<Key, ImageBitmap>(6) {}

    fun padFor(blur: Float): Int = (blur * 2).toInt() + 2

    fun get(w: Int, h: Int, color: Color, blur: Float, corner: Float): ImageBitmap {
        val key = Key(w, h, color.toArgb(), blur.toInt(), corner.toInt())
        cache.get(key)?.let { return it }
        val pad = padFor(blur)
        val bitmap = android.graphics.Bitmap.createBitmap(w + 2 * pad, h + 2 * pad, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val left = pad.toFloat()
        val top = pad.toFloat()
        canvas.drawRoundRect(left, top, left + w, top + h, corner, corner, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color.toArgb()
            maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        })
        // Outside only: punch out the card's own shape.
        canvas.drawRoundRect(left, top, left + w, top + h, corner, corner, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
        })
        val image = bitmap.asImageBitmap().also { it.prepareToDraw() }
        cache.put(key, image)
        return image
    }
}
