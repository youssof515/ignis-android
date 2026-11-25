package com.ignis.app.data.exercise

import com.ignis.app.domain.model.BodyView
import com.ignis.app.domain.model.Equipment
import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.ExerciseGroup
import com.ignis.app.domain.model.Motion
import com.ignis.app.domain.model.TechniqueTip
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ExerciseRegionDto(val region: String, val level: Int)

/** One row of public.exercises with its exercise_regions embedded. */
@Serializable
data class ExerciseDto(
    val id: String,
    val slug: String? = null,
    val name: String,
    @SerialName("muscle_group") val muscleGroup: String? = null,
    val rank: Int = 99,
    val flames: Int = 1,
    val focus: String? = null,
    val view: String = "front",
    val motion: String = "none",
    val equipment: String = "other",
    val tips: List<String> = emptyList(),
    @SerialName("exercise_regions") val regions: List<ExerciseRegionDto> = emptyList(),
)

/** Null for rows that are not library rows (no slug) or have a group the app does not know. */
fun ExerciseDto.toDomain(): Exercise? {
    val slug = slug?.takeIf { it.isNotBlank() } ?: return null
    val group = ExerciseGroup.fromServer(muscleGroup) ?: return null
    return Exercise(
        id = id,
        slug = slug,
        name = name,
        group = group,
        rank = rank,
        flames = flames.coerceIn(1, 3),
        focus = focus?.takeIf { it.isNotBlank() },
        view = if (view == "back") BodyView.BACK else BodyView.FRONT,
        motion = when (motion) {
            "curl" -> Motion.CURL
            "raise" -> Motion.RAISE
            else -> Motion.NONE
        },
        equipment = Equipment.fromServer(equipment),
        tips = tips.mapNotNull(TechniqueTip::fromServer),
        regions = regions.filter { it.level in 1..4 }.associate { it.region to it.level },
    )
}