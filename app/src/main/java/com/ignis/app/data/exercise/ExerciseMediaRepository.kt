package com.ignis.app.data.exercise

import android.content.Context
import com.ignis.app.domain.model.Gender
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The pictures of one exercise for one body: paths are relative to the assets folder
 * (for example `exercise_media/male/dumbbell_curl_start.webp`). A pair has [start] and [end]; a single picture has [single].
 * [credit] says whose picture it is ("RepDB", "IGNIS").
 */
data class MediaPair(
    val start: String?,
    val end: String?,
    val single: String?,
    val credit: String,
) {
    val hasPair: Boolean get() = start != null && end != null

    /** The picture used for small thumbnails: the END position, or the single picture. */
    val thumbnail: String? get() = end ?: single ?: start
}

data class ExerciseMedia(val male: MediaPair?, val female: MediaPair?)

@Serializable
private data class ManifestDto(
    val credits: Map<String, String> = emptyMap(),
    val exercises: Map<String, ExerciseMediaDto> = emptyMap(),
)

@Serializable
private data class ExerciseMediaDto(val male: MediaPairDto? = null, val female: MediaPairDto? = null)

@Serializable
private data class MediaPairDto(
    val start: String? = null,
    val end: String? = null,
    val single: String? = null,
    val credit: String = "",
)

/** Reads manifest.json. Nothing about a specific exercise is written in code: new pictures need only files and a manifest line. */
object ExerciseMediaParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): Map<String, ExerciseMedia> =
        json.decodeFromString(ManifestDto.serializer(), text).exercises.mapValues { (_, dto) ->
            ExerciseMedia(dto.male?.toDomain(), dto.female?.toDomain())
        }

    private fun MediaPairDto.toDomain() = MediaPair(start, end, single, credit)
}

@Singleton
class ExerciseMediaRepository(private val loadManifest: () -> Map<String, ExerciseMedia>) {

    @Inject
    constructor(@ApplicationContext context: Context) : this({
        ExerciseMediaParser.parse(context.assets.open(MANIFEST).bufferedReader().use { it.readText() })
    })

    private val media: Map<String, ExerciseMedia> by lazy { runCatching(loadManifest).getOrDefault(emptyMap()) }

    /**
     * The pictures to show for [slug] on a [gender] body, or null when there are none.
     * A female athlete NEVER gets the male pictures; an unknown gender uses the male set (like the body drawing).
     */
    fun mediaFor(slug: String, gender: Gender?): MediaPair? = when (gender) {
        Gender.FEMALE -> media[slug]?.female
        else -> media[slug]?.male
    }

    /** Every slug that has female pictures, with them (for the debug startup check). */
    fun femaleEntries(): Map<String, MediaPair> = media.mapNotNull { (slug, m) -> m.female?.let { slug to it } }.toMap()

    private companion object {
        const val MANIFEST = "exercise_media/manifest.json"
    }
}