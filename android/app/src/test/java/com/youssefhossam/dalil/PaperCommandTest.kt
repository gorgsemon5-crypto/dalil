package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The paper verbs are the glue between the model's line stream and the ink engine. */
class PaperCommandTest {

    @Test fun opensEndsAndAddsStrokes() {
        assertEquals("paper", Grammar.parse("paper")?.verb)
        assertEquals("paper_end", Grammar.parse("paper end")?.verb)
        assertEquals("paper_end", Grammar.parse("paper END")?.verb)
        val add = requireNotNull(Grammar.parse("paper add 0 3 120 340 560 780 800 900"))
        assertEquals("paper_add", add.verb)
        assertEquals(listOf(0, 3, 120, 340, 560, 780, 800, 900), add.nums)
    }

    @Test fun aWholeDrawingSplitsIntoOneStrokePerLine() {
        val batch = "paper\npaper add 0 3 100 100 500 500\npaper add 2 2 200 200 800 800\npaper end"
        val verbs = Grammar.splitCommands(batch).mapNotNull { Grammar.parse(it)?.verb }
        assertEquals(listOf("paper", "paper_add", "paper_add", "paper_end"), verbs)
    }

    @Test fun rejectsRowsThatAreNotAStroke() {
        assertNull(Grammar.parse("paper add 0 3 120 340"))
        assertNull(Grammar.parse("paper add 0 3 120 340 560"))
        assertNull(Grammar.parse("paper add 0 3 " + List(132) { "10" }.joinToString(" ")))
        assertNull(Grammar.parse("paper add red 3 120 340 560 780"))
        assertNull(Grammar.parse("paper open"))
    }

    @Test fun aDrawingLineIsNeverAScreenAction() {
        assertNotNull(Grammar.parse("paper add 0 3 120 340 560 780"))
        assertEquals(false, Grammar.parse("paper add 0 3 120 340 560 780")?.mutating)
        assertEquals(false, Grammar.parse("paper")?.mutating)
        assertEquals(false, Grammar.parse("paper end")?.mutating)
    }
}
