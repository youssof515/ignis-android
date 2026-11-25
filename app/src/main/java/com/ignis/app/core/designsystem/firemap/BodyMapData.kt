package com.ignis.app.core.designsystem.firemap

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Raw shape of app/src/main/assets/body/body_paths.json. No Android types, so it can be unit tested. */
@Serializable
data class BodyMapJson(
    val source: String? = null,
    /** Male file: one size for both views. The female file sets the size per view instead. */
    val viewWidth: Float? = null,
    val viewHeight: Float? = null,
    val views: Map<String, BodyViewJson>,
) {
    fun widthOf(view: String): Float = views.getValue(view).viewWidth ?: viewWidth ?: error("no width for $view")
    fun heightOf(view: String): Float = views.getValue(view).viewHeight ?: viewHeight ?: error("no height for $view")
}

@Serializable
data class BodyViewJson(
    /** Per-view size (female file). Null = use the file-level size. */
    val viewWidth: Float? = null,
    val viewHeight: Float? = null,
    /** Added to every x and y coordinate (the back paths of the male file start at x = 724). */
    val translateX: Float = 0f,
    val translateY: Float = 0f,
    /** Neutral parts: head, hands, knees... */
    val base: List<String> = emptyList(),
    val regions: List<RegionJson> = emptyList(),
    val tapTargets: List<TapTargetJson> = emptyList(),
)

@Serializable
data class RegionJson(
    val region: String,
    val group: String,
    val path: String,
    /** [x, y, w, h] in view coordinates AFTER translateX; the path is drawn clipped to it. Null = no clip. */
    val clip: List<Float>? = null,
)

@Serializable
data class TapTargetJson(val group: String, val side: String, val rect: List<Float>)

object BodyMapParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): BodyMapJson = json.decodeFromString(BodyMapJson.serializer(), text)
}