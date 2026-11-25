package com.ignis.app.feature.exercises

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.ignis.app.R
import com.ignis.app.domain.model.TechniqueTip
import com.ignis.app.domain.volume.MuscleGroup
import com.ignis.app.domain.volume.MuscleRegion
import com.ignis.app.domain.model.ExerciseGroup

/** Human name of a region, from strings.xml. */
@StringRes
fun MuscleRegion.nameRes(): Int = when (this) {
    MuscleRegion.CHEST_UPPER -> R.string.region_chest_upper
    MuscleRegion.CHEST_MID -> R.string.region_chest_mid
    MuscleRegion.CHEST_LOWER -> R.string.region_chest_lower
    MuscleRegion.BICEPS_LONG -> R.string.region_biceps_long
    MuscleRegion.BICEPS_SHORT -> R.string.region_biceps_short
    MuscleRegion.BRACHIALIS -> R.string.region_brachialis
    MuscleRegion.TRICEPS_LONG -> R.string.region_triceps_long
    MuscleRegion.TRICEPS_LATERAL -> R.string.region_triceps_lateral
    MuscleRegion.TRICEPS_MEDIAL -> R.string.region_triceps_medial
    MuscleRegion.LATS -> R.string.region_lats
    MuscleRegion.UPPER_BACK -> R.string.region_upper_back
    MuscleRegion.LOWER_BACK -> R.string.region_lower_back
    MuscleRegion.UPPER_TRAPS -> R.string.region_upper_traps
    MuscleRegion.ABS_UPPER -> R.string.region_abs_upper
    MuscleRegion.ABS_LOWER -> R.string.region_abs_lower
    MuscleRegion.OBLIQUES -> R.string.region_obliques
    MuscleRegion.FOREARM_FLEXORS -> R.string.region_forearm_flexors
    MuscleRegion.FOREARM_EXTENSORS -> R.string.region_forearm_extensors
    MuscleRegion.RECTUS_FEMORIS -> R.string.region_rectus_femoris
    MuscleRegion.VASTUS_LATERALIS -> R.string.region_vastus_lateralis
    MuscleRegion.VASTUS_MEDIALIS -> R.string.region_vastus_medialis
    MuscleRegion.BICEPS_FEMORIS -> R.string.region_biceps_femoris
    MuscleRegion.SEMITENDINOSUS -> R.string.region_semitendinosus
    MuscleRegion.GLUTE_MAX -> R.string.region_glute_max
    MuscleRegion.GLUTE_MED -> R.string.region_glute_med
    MuscleRegion.GASTROCNEMIUS -> R.string.region_gastrocnemius
    MuscleRegion.SOLEUS -> R.string.region_soleus
    MuscleRegion.FRONT_DELTS -> R.string.region_front_delts
    MuscleRegion.SIDE_DELTS -> R.string.region_side_delts
    MuscleRegion.REAR_DELTS -> R.string.region_rear_delts
}

@StringRes
fun TechniqueTip.labelRes(): Int = when (this) {
    TechniqueTip.ELBOW_STILL -> R.string.tip_elbow_still
    TechniqueTip.FULL_STRETCH -> R.string.tip_full_stretch
    TechniqueTip.SLOW_3S -> R.string.tip_slow_3s
    TechniqueTip.TO_SHOULDER -> R.string.tip_to_shoulder
    TechniqueTip.NO_SWING -> R.string.tip_no_swing
    TechniqueTip.ARM_ON_PAD -> R.string.tip_arm_on_pad
}

@DrawableRes
fun TechniqueTip.iconRes(): Int = when (this) {
    TechniqueTip.ELBOW_STILL -> R.drawable.ic_tip_elbow_still
    TechniqueTip.FULL_STRETCH -> R.drawable.ic_tip_full_stretch
    TechniqueTip.SLOW_3S -> R.drawable.ic_tip_slow_3s
    TechniqueTip.TO_SHOULDER -> R.drawable.ic_tip_to_shoulder
    TechniqueTip.NO_SWING -> R.drawable.ic_tip_no_swing
    TechniqueTip.ARM_ON_PAD -> R.drawable.ic_tip_arm_on_pad
}

/** The library group a tapped muscle on the fire map belongs to (forearms go with biceps, traps with back). */
fun MuscleGroup.toExerciseGroup(): ExerciseGroup = when (this) {
    MuscleGroup.CHEST -> ExerciseGroup.CHEST
    MuscleGroup.SHOULDERS -> ExerciseGroup.SHOULDERS
    MuscleGroup.BICEPS, MuscleGroup.FOREARMS -> ExerciseGroup.BICEPS
    MuscleGroup.TRICEPS -> ExerciseGroup.TRICEPS
    MuscleGroup.ABS -> ExerciseGroup.ABS
    MuscleGroup.BACK, MuscleGroup.TRAPS -> ExerciseGroup.BACK
    MuscleGroup.QUADS -> ExerciseGroup.QUADS
    MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES -> ExerciseGroup.HAMSTRINGS_GLUTES
    MuscleGroup.CALVES -> ExerciseGroup.CALVES
}