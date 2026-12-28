package com.youssefhossam.dalil

/**
 * The decision that turns model scores into one wake: 0.9 on two frames in a row, then a 0.6 s cooldown.
 *
 * The measured numbers behind it: at 0.9 with the two-frame rule the model made no false activations in
 * 80 minutes of held-out Egyptian speech while still catching about 85% of spoken «دليل». A single frame
 * at 0.9 accepted 1.5 times an hour on its own, which is why the second frame is required.
 */
object WakeGate {
    const val THRESHOLD = 0.9f
    const val FRAMES = 2
    const val COOLDOWN_MS = 600L

    /** Counts how many frames in a row cleared the threshold; anything below resets the run. */
    fun nextStreak(streak: Int, score: Float): Int = if (score >= THRESHOLD) streak + 1 else 0

    /** True when the run is long enough and the last wake is old enough. */
    fun shouldFire(streak: Int, sinceLastFireMs: Long): Boolean =
        streak >= FRAMES && sinceLastFireMs >= COOLDOWN_MS
}
