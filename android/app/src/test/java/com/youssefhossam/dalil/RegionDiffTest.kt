package com.youssefhossam.dalil

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RegionDiffTest {
    private fun pixels(vararg colours: Int) = colours

    @Test fun identicalCapturesHaveNotChanged() {
        val frame = IntArray(200) { 0xFF334455.toInt() }
        assertFalse(RegionDiff.changed(frame, frame.copyOf()))
    }

    @Test fun aFewChangedPixelsAreCompressionNoise() {
        val before = IntArray(400) { 0xFF808080.toInt() }
        val after = before.copyOf()
        repeat(RegionDiff.MIN_CHANGED - 1) { after[it] = 0xFFFFFFFF.toInt() }
        assertFalse(RegionDiff.changed(before, after))
    }

    @Test fun aRealChangeUnderTheControlIsDetected() {
        val before = IntArray(400) { 0xFF808080.toInt() }
        val after = before.copyOf()
        for (i in 100 until 100 + RegionDiff.MIN_CHANGED) after[i] = 0xFF202020.toInt()
        assertTrue(RegionDiff.changed(before, after))
    }

    @Test fun aSmallColourStepIsNotAChange() {
        val before = IntArray(400) { 0xFF808080.toInt() }
        val after = IntArray(400) { 0xFF858585.toInt() }
        assertFalse(RegionDiff.changed(before, after))
    }

    @Test fun mismatchedOrEmptyCapturesAreNeverAChange() {
        assertFalse(RegionDiff.changed(IntArray(0), IntArray(0)))
        assertFalse(RegionDiff.changed(IntArray(10), IntArray(20)))
        assertFalse(RegionDiff.changed(pixels(1, 2, 3), IntArray(0)))
    }
}
