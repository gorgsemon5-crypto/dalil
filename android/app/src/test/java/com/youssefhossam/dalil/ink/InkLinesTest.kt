package com.youssefhossam.dalil.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InkLinesTest {
    private val line = listOf(0, 3, 120, 340, 560, 780)
    private val other = listOf(7, 8, 0, 0, 1000, 1000)

    @Test fun everyAcceptedLineBecomesOneStroke() {
        val lines = InkLines()
        assertNotNull(lines.accept(line))
        assertEquals(1, lines.strokeCount)
        assertNotNull(lines.accept(other))
        assertEquals(2, lines.strokeCount)
        assertFalse(lines.failedNow)
        assertEquals(2, requireNotNull(lines.drawing()).strokeCount)
    }

    @Test fun oneBadStrokeEndsTheDrawingOnce() {
        for (bad in listOf(
            listOf(0, 3, 120, 340, 560),          // odd count
            listOf(0, 3, 120, 340),               // one point
            listOf(8, 3, 120, 340, 560, 780),     // colour
            listOf(0, 0, 120, 340, 560, 780),     // width
            listOf(0, 9, 120, 340, 560, 780),     // width
            listOf(0, 3, 120, 340, 1001, 780),    // off the grid
            listOf(0, 3, -1, 340, 560, 780)       // off the grid
        )) {
            val lines = InkLines()
            assertNotNull(lines.accept(line))
            assertNull(bad.toString(), lines.accept(bad))
            assertTrue(bad.toString(), lines.failedNow)
            // Nothing after the bad stroke is accepted, and the drawing cannot be saved.
            assertNull(lines.accept(other))
            assertEquals(bad.toString(), 1, lines.strokeCount)
            assertNull(lines.drawing())
        }
    }

    @Test fun aModelRepeatingOnePointIsRejected() {
        val lines = InkLines()
        assertNull(lines.accept(listOf(0, 3) + List(12) { listOf(450, 610) }.flatten()))
        assertTrue(lines.failedNow)
        assertNull(lines.drawing())
    }

    @Test fun aDotIsAllowed() {
        val lines = InkLines()
        assertNotNull(lines.accept(listOf(1, 4, 400, 600, 400, 600)))
        assertEquals(1, lines.strokeCount)
    }

    @Test fun limitsStrokesPointsAndStrokeLength() {
        val full = listOf(2, 3) + List(128) { it % 100 }      // 64 points
        val page = InkLines()
        repeat(62) { assertNotNull(page.accept(full)) }        // 3968 points, under the 4000 page limit
        assertNull(page.accept(full))                          // 4032 would cross it
        assertEquals(62, page.strokeCount)

        val many = InkLines()
        repeat(200) { assertNotNull(many.accept(line)) }
        assertNull(many.accept(line))
        assertEquals(200, many.strokeCount)

        val tooLong = InkLines()
        assertNull(tooLong.accept(listOf(0, 3) + List(130) { it % 100 }))
        assertTrue(tooLong.failedNow)
    }
}
