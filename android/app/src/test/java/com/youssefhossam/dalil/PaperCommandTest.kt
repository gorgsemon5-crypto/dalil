package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The paper verbs are the glue between the model's line stream and the ink engine. */
class PaperCommandTest {

    @Test fun opensEndsAddsAndSaves() {
        assertEquals("paper", Grammar.parse("paper")?.verb)
        assertEquals("paper_end", Grammar.parse("paper end")?.verb)
        assertEquals("paper_end", Grammar.parse("paper END")?.verb)
        assertEquals("paper_save", Grammar.parse("paper save")?.verb)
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

    @Test fun aGuideMarkTakesAShapeAndATarget() {
        val byId = requireNotNull(Grammar.parse("guide circle #3"))
        assertEquals("guide", byId.verb)
        assertEquals(3, byId.ref)
        assertEquals("circle", byId.word)
        val byLabel = requireNotNull(Grammar.parse("guide underline \"Save\""))
        assertEquals("Save", byLabel.text)
        assertEquals("underline", byLabel.word)
        val byPoint = requireNotNull(Grammar.parse("guide star 100 200 800 400"))
        assertEquals(listOf(100, 200, 800, 400), byPoint.nums)
        assertEquals("star", byPoint.word)
        assertNull(Grammar.parse("guide"))
    }

    @Test fun aBrokenCommandIsRecognisedButProseIsNot() {
        // A line the model meant as a command: stop the batch.
        assertEquals(true, Grammar.looksLikeCommand("tap #"))
        assertEquals(true, Grammar.looksLikeCommand("paper add 0 3 100"))
        assertEquals(true, Grammar.looksLikeCommand("guide"))
        // Plain prose around the commands: skip it, as before.
        assertEquals(false, Grammar.looksLikeCommand("Here is the plan."))
        assertEquals(false, Grammar.looksLikeCommand("I will open the app next."))
        assertEquals(false, Grammar.looksLikeCommand("```"))
        assertEquals(false, Grammar.looksLikeCommand(""))
    }

    @Test fun aDrawingLineIsNeverAScreenAction() {
        assertNotNull(Grammar.parse("paper add 0 3 120 340 560 780"))
        assertEquals(false, Grammar.parse("paper add 0 3 120 340 560 780")?.mutating)
        assertEquals(false, Grammar.parse("paper")?.mutating)
        assertEquals(false, Grammar.parse("paper end")?.mutating)
    }
}
