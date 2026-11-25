package com.ignis.app.core.designsystem.firemap

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.PathParser

/**
 * Bounds of an SVG path string in pure Kotlin (no android.graphics), so they can be used and tested anywhere.
 * Control points are included, so a curved shape can be a little larger than its drawn outline; arcs count
 * their end points only. That is accurate enough for cropping and for finding joints.
 */
object PathBounds {

    fun of(d: String): Rect {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var x = 0f
        var y = 0f
        var startX = 0f
        var startY = 0f

        fun add(px: Float, py: Float) {
            if (px < minX) minX = px
            if (px > maxX) maxX = px
            if (py < minY) minY = py
            if (py > maxY) maxY = py
        }

        for (node in PathParser().parsePathString(d).toNodes()) {
            when (node) {
                is PathNode.MoveTo -> { x = node.x; y = node.y; startX = x; startY = y; add(x, y) }
                is PathNode.RelativeMoveTo -> { x += node.dx; y += node.dy; startX = x; startY = y; add(x, y) }
                is PathNode.LineTo -> { x = node.x; y = node.y; add(x, y) }
                is PathNode.RelativeLineTo -> { x += node.dx; y += node.dy; add(x, y) }
                is PathNode.HorizontalTo -> { x = node.x; add(x, y) }
                is PathNode.RelativeHorizontalTo -> { x += node.dx; add(x, y) }
                is PathNode.VerticalTo -> { y = node.y; add(x, y) }
                is PathNode.RelativeVerticalTo -> { y += node.dy; add(x, y) }
                is PathNode.CurveTo -> {
                    add(node.x1, node.y1); add(node.x2, node.y2); x = node.x3; y = node.y3; add(x, y)
                }
                is PathNode.RelativeCurveTo -> {
                    add(x + node.dx1, y + node.dy1); add(x + node.dx2, y + node.dy2)
                    x += node.dx3; y += node.dy3; add(x, y)
                }
                is PathNode.ReflectiveCurveTo -> { add(node.x1, node.y1); x = node.x2; y = node.y2; add(x, y) }
                is PathNode.RelativeReflectiveCurveTo -> {
                    add(x + node.dx1, y + node.dy1); x += node.dx2; y += node.dy2; add(x, y)
                }
                is PathNode.QuadTo -> { add(node.x1, node.y1); x = node.x2; y = node.y2; add(x, y) }
                is PathNode.RelativeQuadTo -> {
                    add(x + node.dx1, y + node.dy1); x += node.dx2; y += node.dy2; add(x, y)
                }
                is PathNode.ReflectiveQuadTo -> { x = node.x; y = node.y; add(x, y) }
                is PathNode.RelativeReflectiveQuadTo -> { x += node.dx; y += node.dy; add(x, y) }
                is PathNode.ArcTo -> { x = node.arcStartX; y = node.arcStartY; add(x, y) }
                is PathNode.RelativeArcTo -> { x += node.arcStartDx; y += node.arcStartDy; add(x, y) }
                PathNode.Close -> { x = startX; y = startY }
            }
        }
        return if (minX > maxX) Rect.Zero else Rect(minX, minY, maxX, maxY)
    }

    fun union(rects: List<Rect>): Rect? {
        if (rects.isEmpty()) return null
        return Rect(rects.minOf { it.left }, rects.minOf { it.top }, rects.maxOf { it.right }, rects.maxOf { it.bottom })
    }
}