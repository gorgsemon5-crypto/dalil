package com.youssefhossam.dalil

/** How old a captured screenshot may be before it stops describing the screen it came from. */
internal object FrameAge {
    /**
     * Past this age the app has usually moved on: the picture would show a screen the model can no
     * longer act on, so it is dropped and the element table goes on its own.
     */
    const val MAX_IMAGE_AGE_MS = 2_500L

    fun usable(takenAt: Long, now: Long, maxAgeMs: Long = MAX_IMAGE_AGE_MS): Boolean =
        now - takenAt in 0..maxAgeMs
}

/**
 * Compares two captures of the same region. Apps draw into canvases, calculators and games that never
 * report a change to accessibility, so an identical tree does not prove nothing happened.
 */
internal object RegionDiff {
    /** Per-channel difference that counts as a changed pixel. */
    const val PIXEL_THRESHOLD = 24
    /** How many changed pixels make the region "changed" rather than compression noise. */
    const val MIN_CHANGED = 10

    fun changed(
        before: IntArray,
        after: IntArray,
        threshold: Int = PIXEL_THRESHOLD,
        minChanged: Int = MIN_CHANGED
    ): Boolean {
        if (before.isEmpty() || before.size != after.size) return false
        var count = 0
        for (i in before.indices) {
            val a = before[i]
            val b = after[i]
            val distance = (
                kotlin.math.abs((a and 0xFF) - (b and 0xFF)) +
                    kotlin.math.abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) +
                    kotlin.math.abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF))
                ) / 3
            if (distance >= threshold && ++count >= minChanged) return true
        }
        return false
    }
}
