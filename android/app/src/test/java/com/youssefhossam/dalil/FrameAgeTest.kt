package com.youssefhossam.dalil

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameAgeTest {

    @Test fun aFreshFrameIsUsable() {
        assertTrue(FrameAge.usable(takenAt = 1_000, now = 1_000))
        assertTrue(FrameAge.usable(takenAt = 1_000, now = 1_000 + FrameAge.MAX_IMAGE_AGE_MS))
    }

    @Test fun anOldFrameIsNot() {
        assertFalse(FrameAge.usable(takenAt = 1_000, now = 1_001 + FrameAge.MAX_IMAGE_AGE_MS))
        assertFalse(FrameAge.usable(takenAt = 1_000, now = 60_000))
    }

    @Test fun aClockThatWentBackwardsIsNotTreatedAsFresh() {
        assertFalse(FrameAge.usable(takenAt = 5_000, now = 4_000))
    }
}
