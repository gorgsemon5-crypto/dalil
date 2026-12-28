package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The limits that stop a task hanging or looping, tested without a device. */
class StepGuardTest {

    private var now = 1_000L
    private fun guard() = StepGuard(clock = { now })

    @Test
    fun aNormalRunIsAllowed() {
        val g = guard()
        g.start()
        assertTrue(g.beginStep().allowed)
        assertTrue(g.attempt("tap:send", "screenA").allowed)
        g.stepDone()
        assertTrue(g.beginStep().allowed)
        assertTrue(g.attempt("tap:send", "screenB").allowed)
        assertFalse(g.isCancelled)
    }

    @Test
    fun theSameActionOnTheSameScreenIsRefusedTheSecondTime() {
        val g = guard()
        g.start()
        g.beginStep()
        assertTrue(g.attempt("tap:send", "screenA").allowed)
        val second = g.attempt("tap:send", "screenA")
        assertFalse(second.allowed)
        assertEquals(StepGuard.Verdict.REPEAT, second.verdict)
        assertTrue(second.reason.contains("nothing changed"))
    }

    @Test
    fun theSameActionIsAllowedAgainOnceTheScreenChanges() {
        val g = guard()
        g.start()
        g.beginStep()
        assertTrue(g.attempt("tap:send", "screenA").allowed)
        assertTrue(g.attempt("tap:send", "screenB").allowed)
    }

    @Test
    fun aStepGetsThreeTriesAndNoMore() {
        val g = guard()
        g.start()
        g.beginStep()
        assertTrue(g.attempt("tap:a", "s1").allowed)
        assertTrue(g.attempt("tap:b", "s2").allowed)
        assertTrue(g.attempt("tap:c", "s3").allowed)
        val fourth = g.attempt("tap:d", "s4")
        assertFalse(fourth.allowed)
        assertEquals(StepGuard.Verdict.STEP_ATTEMPTS, fourth.verdict)
    }

    @Test
    fun aNewStepStartsWithFreshTries() {
        val g = guard()
        g.start()
        g.beginStep()
        repeat(3) { i -> assertTrue(g.attempt("tap:$i", "s$i").allowed) }
        assertFalse(g.attempt("tap:x", "sx").allowed)
        g.stepDone()
        assertTrue(g.beginStep().allowed)
        assertTrue(g.attempt("tap:y", "sy").allowed)
    }

    @Test
    fun onlyTwoReplansAreAllowed() {
        val g = guard()
        g.start()
        assertTrue(g.replan("element gone").allowed)
        assertTrue(g.replan("still gone").allowed)
        val third = g.replan("again")
        assertFalse(third.allowed)
        assertEquals(StepGuard.Verdict.REPLANS, third.verdict)
        assertTrue(third.reason.contains("again"))
    }

    @Test
    fun theStepCapStopsTheTask() {
        val g = StepGuard(maxSteps = 3, clock = { now })
        g.start()
        repeat(3) { assertTrue(g.beginStep().allowed) }
        val over = g.beginStep()
        assertFalse(over.allowed)
        assertEquals(StepGuard.Verdict.STEPS, over.verdict)
    }

    @Test
    fun theTimeCapStopsTheTaskEvenMidStep() {
        val g = StepGuard(maxMillis = 60_000L, clock = { now })
        g.start()
        g.beginStep()
        now += 61_000L
        assertEquals(StepGuard.Verdict.TIME, g.beginStep().verdict)
        assertEquals(StepGuard.Verdict.TIME, g.attempt("tap:a", "s1").verdict)
    }

    @Test
    fun cancellingStopsEverythingImmediately() {
        val g = guard()
        g.start()
        g.beginStep()
        g.cancel()
        assertEquals(StepGuard.Verdict.CANCELLED, g.beginStep().verdict)
        assertEquals(StepGuard.Verdict.CANCELLED, g.attempt("tap:a", "s1").verdict)
        assertEquals(StepGuard.Verdict.CANCELLED, g.replan("x").verdict)
        assertTrue(g.isCancelled)
    }

    @Test
    fun everyRefusalCarriesAReasonForTheLog() {
        val g = guard()
        g.start()
        g.beginStep()
        g.attempt("tap:a", "s1")
        for (decision in listOf(
            g.attempt("tap:a", "s1"),
            g.replan("r"), g.replan("r"), g.replan("r"),
        )) {
            assertTrue("a refusal without a reason", decision.reason.isNotBlank())
        }
    }

    @Test
    fun elapsedTimeIsMeasuredFromTheStart() {
        val g = guard()
        assertEquals(0L, g.elapsedMs())
        g.start()
        now += 4_500L
        assertEquals(4_500L, g.elapsedMs())
    }
}
