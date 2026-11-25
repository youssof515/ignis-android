package com.ignis.app.domain.progression

/**
 * Estimated one-rep max (Epley with reps in reserve): load * (1 + (reps + rir) / 30).
 * It is an estimate; it is least accurate for sets above about 10 reps.
 */
fun estimateE1rm(load: Double, reps: Int, rir: Int): Double = load * (1 + (reps + rir) / 30.0)

/** The load that should allow [reps] reps with [rir] reps in reserve, given an e1RM. Inverse of [estimateE1rm]. */
fun loadForReps(e1rm: Double, reps: Int, rir: Double): Double = e1rm / (1 + (reps + rir) / 30.0)

fun loadForReps(e1rm: Double, reps: Int, rir: Int): Double = loadForReps(e1rm, reps, rir.toDouble())