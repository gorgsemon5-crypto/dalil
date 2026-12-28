package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Threshold 0.9, two consecutive frames, 0.6 s cooldown — the numbers the model was measured at. */
class WakeGateTest {

    @Test
    fun oneFrameAboveTheThresholdIsNotEnough() {
        var streak = 0
        streak = WakeGate.nextStreak(streak, 0.95f)
        assertEquals(1, streak)
        assertFalse(WakeGate.shouldFire(streak, 10_000L))
    }

    @Test
    fun twoFramesInARowFire() {
        var streak = 0
        streak = WakeGate.nextStreak(streak, 0.92f)
        streak = WakeGate.nextStreak(streak, 0.99f)
        assertEquals(2, streak)
        assertTrue(WakeGate.shouldFire(streak, 10_000L))
    }

    @Test
    fun aFrameBelowTheThresholdBreaksTheRun() {
        var streak = 0
        streak = WakeGate.nextStreak(streak, 0.95f)
        streak = WakeGate.nextStreak(streak, 0.40f)
        assertEquals(0, streak)
        assertFalse(WakeGate.shouldFire(streak, 10_000L))
    }

    @Test
    fun justUnderTheThresholdDoesNotCount() {
        var streak = 0
        streak = WakeGate.nextStreak(streak, 0.89f)
        streak = WakeGate.nextStreak(streak, 0.89f)
        assertEquals(0, streak)
        assertFalse(WakeGate.shouldFire(streak, 10_000L))
    }

    @Test
    fun theCooldownStopsOneUtteranceFiringTwice() {
        assertFalse(WakeGate.shouldFire(2, 0L))
        assertFalse(WakeGate.shouldFire(2, 599L))
        assertTrue(WakeGate.shouldFire(2, 600L))
    }
}
