package com.ignis.app.ui.body

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ignis.app.core.designsystem.firemap.BodyMap
import com.ignis.app.core.designsystem.firemap.BodyPathsRepository
import com.ignis.app.core.designsystem.firemap.BodyViewShapes
import com.ignis.app.core.designsystem.firemap.FireBodyView
import com.ignis.app.core.designsystem.firemap.drawBodyBase
import com.ignis.app.core.designsystem.firemap.drawFire
import com.ignis.app.core.designsystem.firemap.drawRegion
import com.ignis.app.domain.model.BodyView
import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.volume.MuscleRegion
import com.ignis.app.ui.theme.AshColor
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.LocalIgnisPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A small picture of the body with the regions an exercise works on fire (level 1..4) and the rest ash.
 * It uses the same paths and palette as the Fire Map, and the body file of [gender]. The fire is drawn still
 * (gradient and glow, no moving flames), so a whole list of thumbnails stays smooth.
 */
@Composable
fun BodyThumbnail(
    exercise: Exercise,
    modifier: Modifier = Modifier,
    cropTo: Crop = Crop.TARGETS,
    gender: Gender? = null,
    /** The blurred glow costs a blur per region per frame; list thumbnails turn it off. */
    glow: Boolean = false,
) {
    BodyRegionsView(exercise.view, exercise.regions, modifier, cropTo, gender, glow)
}

/** [levels] maps a region name to its level 1..4. */
@Composable
fun BodyRegionsView(
    view: BodyView,
    levels: Map<String, Int>,
    modifier: Modifier = Modifier,
    crop: Crop = Crop.TARGETS,
    gender: Gender? = null,
    glow: Boolean = true,
) {
    val context = LocalContext.current
    val fire = LocalIgnisPalette.current.fire
    val bodyMap by produceState<BodyMap?>(BodyPathsRepository.cachedOrNull(gender), gender) {
        value = BodyPathsRepository.cachedOrNull(gender)
            ?: withContext(Dispatchers.Default) { BodyPathsRepository.load(context, gender) }
    }
    val map = bodyMap
    if (map == null) {
        Box(modifier)
        return
    }
    val shapes = map.view(if (view == BodyView.FRONT) FireBodyView.FRONT else FireBodyView.BACK)
    val byRegion = remember(levels) {
        levels.mapNotNull { (name, level) -> MuscleRegion.fromServer(name)?.let { it to level } }.toMap()
    }

    Canvas(modifier.clipToBounds()) {
        val viewport = viewportFor(crop, shapes, byRegion, size.width / size.height)
        val s = size.width / viewport.width
        withTransform({
            translate(-viewport.left * s, -viewport.top * s)
            scale(s, s, pivot = Offset.Zero)
        }) {
            drawBodyBase(shapes)
            shapes.regions.forEach { drawRegion(it, AshColor) }
            shapes.regions.forEach { shape ->
                val level = byRegion[shape.region] ?: 0
                if (level > 0) drawFire(shape, level, 1f, s, fire, glowFactor = if (glow) 0.35f else 0f)
            }
        }
    }
}

/** Which part of the body to show. TARGETS zooms to the regions at level 3 and 4 (any level if there are none). */
internal fun viewportFor(crop: Crop, shapes: BodyViewShapes, levels: Map<MuscleRegion, Int>, aspect: Float): Rect =
    when (crop) {
        Crop.FULL -> fullViewport(shapes.width, shapes.height, aspect)
        Crop.UPPER -> upperViewport(shapes.width, shapes.height, aspect)
        Crop.TARGETS -> {
            val strong = shapes.regions.filter { (levels[it.region] ?: 0) >= 3 }
            val chosen = strong.ifEmpty { shapes.regions.filter { (levels[it.region] ?: 0) >= 1 } }
            cropViewport(chosen.map { it.bounds }, shapes.width, shapes.height, aspect)
        }
    }

@Preview(showBackground = true, backgroundColor = 0xFF050505, widthDp = 120, heightDp = 100)
@Composable
private fun BodyThumbnailPreview() {
    IgnisTheme {
        BodyRegionsView(
            BodyView.FRONT,
            mapOf("chest_upper" to 4, "chest_mid" to 3, "chest_lower" to 2, "front_delts" to 2),
            Modifier.size(80.dp, 66.dp),
        )
    }
}

