package com.ignis.app.feature.athlete.nutrition

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import java.time.LocalDate
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * The animated values of the kcal ring and the macro bars. Kept by the Food screen (above the summary card, which
 * leaves the screen while loading) with rememberSaveable, so coming back from Add food / Scan animates from the old
 * values instead of filling from 0 again. The values are read in the draw phase only; the centre number reads them
 * through derivedStateOf, so only that Text recomposes while the ring moves.
 */
@Stable
internal class NutritionAnimation(start: NutritionFrame) {
    /** kcal eaten as drawn now (the ring fill and the centre number both come from this, so they stay in sync). */
    val consumed = Animatable(start.consumedKcal)
    val protein = Animatable(start.protein)
    val carbs = Animatable(start.carbs)
    val fat = Animatable(start.fat)
    val pop = Animatable(1f)

    /** The kcal target the ring is drawn against (the new one while it moves). */
    var target: Int? by mutableStateOf(start.targetKcal)
        private set

    /** False until the first change starts (first open): the centre stays blank instead of showing "0 kcal eaten". */
    var started: Boolean by mutableStateOf(start.date != null)
        private set

    /** The values the last change went to: where the next one starts from. */
    var shown: NutritionFrame = start
        private set

    /** Goes to [to]: animated ("E + C") or, with "Remove animations" ([animate] false), straight to the end. */
    suspend fun goTo(to: NutritionFrame, animate: Boolean) = coroutineScope {
        val from = shown
        val style = NutritionMotion.style(from.date, to.date ?: from.date ?: LocalDate.MIN)
        val startKcal = NutritionMotion.startConsumed(from, consumed.value, to)
        shown = to
        target = to.targetKcal
        started = true
        pop.snapTo(1f)
        if (!animate) {
            consumed.snapTo(to.consumedKcal)
            protein.snapTo(to.protein)
            carbs.snapTo(to.carbs)
            fat.snapTo(to.fat)
            return@coroutineScope
        }
        val ringMoves = startKcal != to.consumedKcal
        consumed.snapTo(startKcal)
        launch {
            consumed.animateTo(to.consumedKcal, tween(NutritionMotion.ringMs(style), easing = NutritionMotion.EaseOut))
            if (ringMoves && NutritionMotion.pops(style)) {
                pop.animateTo(
                    1f,
                    keyframes {
                        durationMillis = NutritionMotion.POP_MS
                        NutritionMotion.POP_SCALE at NutritionMotion.POP_MS / 2 using NutritionMotion.EaseOut
                    },
                )
            }
        }
        listOf(protein to to.protein, carbs to to.carbs, fat to to.fat).forEachIndexed { i, (bar, value) ->
            launch {
                bar.animateTo(
                    value,
                    tween(NutritionMotion.barMs(style), delayMillis = NutritionMotion.barDelayMs(style, i), easing = NutritionMotion.EaseOut),
                )
            }
        }
    }

    companion object {
        /** Saves only the values last gone to (a restored screen starts there, so the next change animates from them). */
        val Saver: Saver<NutritionAnimation, Any> = listSaver(
            save = { a ->
                val f = a.shown
                listOf(f.date?.toEpochDay() ?: NO_DATE, f.consumedKcal, f.targetKcal ?: NO_TARGET, f.protein, f.carbs, f.fat)
            },
            restore = { v ->
                NutritionAnimation(
                    NutritionFrame(
                        date = (v[0] as Long).takeIf { it != NO_DATE }?.let(LocalDate::ofEpochDay),
                        consumedKcal = v[1] as Float,
                        targetKcal = (v[2] as Int).takeIf { it != NO_TARGET },
                        protein = v[3] as Float,
                        carbs = v[4] as Float,
                        fat = v[5] as Float,
                    ),
                )
            },
        )
        private const val NO_DATE = Long.MIN_VALUE
        private const val NO_TARGET = -1
    }
}

/**
 * The Food screen's ring + bars animation: kept across Add food / Scan (rememberSaveable), started on every change of
 * the day's values. Reads the system "Remove animations" setting at each change: off means jump to the end.
 */
@Composable
internal fun rememberNutritionAnimation(state: FoodUiState): NutritionAnimation {
    val anim = rememberSaveable(saver = NutritionAnimation.Saver) { NutritionAnimation(NutritionFrame.EMPTY) }
    val frame = remember(state.date, state.summary) { NutritionFrame.of(state.date, state.summary) }
    val resolver = LocalContext.current.contentResolver
    val waiting = NutritionMotion.waitForData(state.isLoading, state.targetsKnown, loadFailed = state.error != null)
    LaunchedEffect(anim, frame, waiting) {
        val animate = NutritionMotion.shouldAnimate(Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f))
        // First open: wait for the targets so the ring fills once, with them (NutritionMotion.TARGETS_WAIT_MS).
        if (animate && anim.shown.date == null && waiting) delay(NutritionMotion.TARGETS_WAIT_MS)
        anim.goTo(frame, animate)
    }
    return anim
}
