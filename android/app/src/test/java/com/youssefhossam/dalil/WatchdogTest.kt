package com.youssefhossam.dalil

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A stalled turn or task must end itself instead of leaving the assistant busy. */
class WatchdogTest {

    @Test
    fun aTurnEndsWhenItOverrunsItsLimit() {
        val start = 1_000L
        assertFalse(Watchdog.turnExpired(start, start + 1_000L))
        assertFalse(Watchdog.turnExpired(start, start + Watchdog.TURN_TIMEOUT_MS - 1))
        assertTrue(Watchdog.turnExpired(start, start + Watchdog.TURN_TIMEOUT_MS))
        assertTrue(Watchdog.turnExpired(start, start + Watchdog.TURN_TIMEOUT_MS * 4))
    }

    @Test
    fun aTaskEndsWhenItOverrunsItsLimit() {
        val start = 5_000L
        assertFalse(Watchdog.taskExpired(start, start + Watchdog.TURN_TIMEOUT_MS))
        assertTrue(Watchdog.taskExpired(start, start + Watchdog.TASK_TIMEOUT_MS))
    }

    @Test
    fun theTaskLimitIsLongerThanOneTurn() {
        assertTrue(Watchdog.TASK_TIMEOUT_MS > Watchdog.TURN_TIMEOUT_MS)
    }
}
