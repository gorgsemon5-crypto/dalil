package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OcclusionTest {
    private fun box(l: Int, t: Int, r: Int, b: Int) = Bounds(l, t, r, b)
    private fun occluder(id: Int, l: Int, t: Int, r: Int, b: Int, order: Int, actionable: Boolean = true) =
        Occluder(id, box(l, t, r, b), order, actionable)

    @Test fun aCardDrawnLaterOverAButtonTakesTheTap() {
        val button = occluder(1, 0, 0, 400, 120, order = 0)
        val card = occluder(2, 50, 10, 350, 110, order = 1)
        assertEquals(2, Occlusion.covering(button, listOf(button, card)))
    }

    @Test fun aControlDrawnBelowDoesNotCover() {
        val button = occluder(1, 0, 0, 400, 120, order = 2)
        val older = occluder(2, 50, 20, 350, 100, order = 1)
        assertNull(Occlusion.covering(button, listOf(button, older)))
    }

    @Test fun equalDrawingOrderIsNotEnoughToClaimACover() {
        val a = occluder(1, 0, 0, 400, 120, order = 1)
        val b = occluder(2, 0, 0, 400, 120, order = 1)
        assertNull(Occlusion.covering(a, listOf(a, b)))
    }

    @Test fun aSmallOverlapIsNotACover() {
        val button = occluder(1, 0, 0, 400, 120, order = 0)
        val corner = occluder(2, 360, 100, 400, 140, order = 5)
        assertNull(Occlusion.covering(button, listOf(button, corner)))
    }

    @Test fun theHighestCoveringControlWins() {
        val button = occluder(1, 0, 0, 400, 120, order = 0)
        val first = occluder(2, 20, 10, 380, 110, order = 1)
        val top = occluder(3, 30, 5, 370, 115, order = 7)
        assertEquals(3, Occlusion.covering(button, listOf(button, first, top)))
    }

    @Test fun textAndEmptyTargetsAreNeverCovered() {
        val label = occluder(1, 0, 0, 400, 120, order = 0, actionable = false)
        val card = occluder(2, 0, 0, 400, 120, order = 3)
        assertNull(Occlusion.covering(label, listOf(label, card)))
        val empty = occluder(3, 10, 10, 10, 10, order = 0)
        assertNull(Occlusion.covering(empty, listOf(empty, card)))
    }

    @Test fun overlapIsTheSharedAreaOnly() {
        assertEquals(10_000L, box(0, 0, 100, 100).overlap(box(0, 0, 100, 100)))
        assertEquals(2_500L, box(0, 0, 100, 100).overlap(box(50, 50, 150, 150)))
        assertEquals(0L, box(0, 0, 100, 100).overlap(box(100, 0, 200, 100)))
        assertEquals(0L, box(0, 0, 100, 100).overlap(box(0, 100, 100, 200)))
    }
}
