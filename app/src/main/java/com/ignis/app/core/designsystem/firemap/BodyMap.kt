package com.ignis.app.core.designsystem.firemap

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.volume.MuscleGroup
import com.ignis.app.domain.volume.MuscleRegion

enum class FireBodyView { FRONT, BACK }

/** One drawable region. [clip] (view coordinates) limits the path to the part that belongs to this region. */
class RegionShape(
    val region: MuscleRegion,
    val group: MuscleGroup,
    val path: Path,
    val clip: Rect?,
    /** Where the region is actually visible: its path bounds, limited to [clip] when there is one. */
    val bounds: Rect,
) {
    /** The area the fire gradient is stretched over. */
    val gradientBounds: Rect = clip ?: bounds
}

class TapTarget(val group: MuscleGroup, val side: String, val rect: Rect)

/** One side of the body. [width] and [height] are the view size the paths were drawn for. */
class BodyViewShapes(
    val width: Float,
    val height: Float,
    val base: List<Path>,
    /** Bounds of each base path (same order as [base]); the hands are found by index. */
    val baseBounds: List<Rect>,
    val regions: List<RegionShape>,
    val tapTargets: List<TapTarget>,
)

class BodyMap(val front: BodyViewShapes, val back: BodyViewShapes) {
    fun view(view: FireBodyView): BodyViewShapes = if (view == FireBodyView.FRONT) front else back
}

/** Loads the body drawing of a gender (female file for [Gender.FEMALE], the male file otherwise) once and caches it. */
object BodyPathsRepository {
    const val MALE_ASSET = "body/body_paths.json"
    const val FEMALE_ASSET = "body/body_paths_female.json"

    fun assetFor(gender: Gender?): String = if (gender == Gender.FEMALE) FEMALE_ASSET else MALE_ASSET

    @Volatile private var male: BodyMap? = null
    @Volatile private var female: BodyMap? = null

    fun cachedOrNull(gender: Gender?): BodyMap? = if (gender == Gender.FEMALE) female else male

    fun load(context: Context, gender: Gender?): BodyMap {
        cachedOrNull(gender)?.let { return it }
        return synchronized(this) {
            cachedOrNull(gender) ?: build(context, assetFor(gender)).also {
                if (gender == Gender.FEMALE) female = it else male = it
            }
        }
    }

    private fun build(context: Context, asset: String): BodyMap {
        val text = context.assets.open(asset).bufferedReader().use { it.readText() }
        val data = BodyMapParser.parse(text)
        return BodyMap(
            front = data.views.getValue("front").toShapes(data.widthOf("front"), data.heightOf("front")),
            back = data.views.getValue("back").toShapes(data.widthOf("back"), data.heightOf("back")),
        )
    }

    private fun BodyViewJson.toShapes(width: Float, height: Float): BodyViewShapes {
        val shift = Offset(translateX, translateY)
        fun parse(d: String): Path = PathParser().parsePathString(d).toPath().apply { translate(shift) }
        fun bounds(d: String): Rect = PathBounds.of(d).translate(shift)
        return BodyViewShapes(
            width = width,
            height = height,
            base = base.map(::parse),
            baseBounds = base.map(::bounds),
            regions = regions.mapNotNull { r ->
                val region = MuscleRegion.fromServer(r.region) ?: return@mapNotNull null
                val group = MuscleGroup.fromId(r.group) ?: return@mapNotNull null
                val clip = r.clip?.toRect()
                val pathBounds = bounds(r.path)
                val visible = if (clip != null) pathBounds.intersect(clip).takeIf { !it.isEmpty } ?: clip else pathBounds
                RegionShape(region, group, parse(r.path), clip, visible)
            },
            tapTargets = tapTargets.mapNotNull { t ->
                MuscleGroup.fromId(t.group)?.let { TapTarget(it, t.side, t.rect.toRect()) }
            },
        )
    }

    private fun List<Float>.toRect() = Rect(this[0], this[1], this[0] + this[2], this[1] + this[3])
}