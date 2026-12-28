package com.youssefhossam.dalil.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class InkGridTest {

    @Test fun roundsTheCommandGridOntoThePage() {
        assertEquals(0, InkGrid.toPage(0))
        assertEquals(50, InkGrid.toPage(500))
        assertEquals(100, InkGrid.toPage(1000))
        assertEquals(0, InkGrid.toPage(1))
        assertEquals(100, InkGrid.toPage(999))
        assertEquals(2, InkGrid.toPage(15))
    }

    @Test fun refusesAnythingOutsideTheCommandGrid() {
        assertNull(InkGrid.toPage(-1))
        assertNull(InkGrid.toPage(1001))
    }

    @Test fun keepsColorAndWidthAndConvertsEveryCoordinate() {
        assertEquals(listOf(3, 5, 0, 0, 100, 50),
            InkGrid.row(listOf(3, 5, 0, 0, 1000, 500)))
        assertEquals(listOf(0, 1, 50, 50, 50, 50),
            InkGrid.row(listOf(0, 1, 500, 500, 500, 500)))
    }

    @Test fun rejectsOddShortAndOutOfRangeRows() {
        assertNull(InkGrid.row(listOf(0, 1, 500, 500)))
        assertNull(InkGrid.row(listOf(0, 1, 500, 500, 600)))
        assertNull(InkGrid.row(listOf(0, 1, 500, 500, 1001, 500)))
        assertNull(InkGrid.row(emptyList()))
    }

    @Test fun aConvertedRowDrawsOneStroke() {
        val lines = InkLines()
        val stroke = requireNotNull(lines.accept(listOf(2, 4, 100, 100, 900, 900, 1000, 500)))
        assertEquals(1, lines.strokeCount)
        assertEquals(2, stroke.colorIndex)
        assertEquals(4, stroke.width)
        assertEquals(listOf(InkPoint(10, 10), InkPoint(90, 90), InkPoint(100, 50)), stroke.points)
        assertNotNull(lines.drawing())
    }
}
