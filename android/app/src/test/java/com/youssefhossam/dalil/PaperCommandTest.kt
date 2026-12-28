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
        assertNull(Grammar.parse("paper add glitter 3 120 340 560 780"))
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

    @Test fun everyVerbTheGrammarTeachesIsAnswered() {
        // A verb the grammar teaches but nobody answers dies as "unknown command" and stops the rest of
        // the model's batch. That is exactly how a drawing turn once ended with no paper on screen.
        assertEquals(emptySet<String>(), Grammar.known - Executor.VERBS - Executor.HANDLED_UPSTREAM)
    }

    @Test fun theExecutorAnswersThePaperVerbs() {
        // The live voice providers hand every verb they do not handle inline to the executor, so these
        // four have to be answered there and not only in the agent loop.
        for (verb in listOf("paper", "paper_add", "paper_end", "paper_save")) {
            assertEquals("$verb must be answered by the executor", true, verb in Executor.VERBS)
        }
        for (verb in listOf("guide", "draw", "wait", "read_notifs", "read_clip")) {
            assertEquals("$verb must be answered by the executor", true, verb in Executor.VERBS)
        }
    }

    @Test fun aStrokeLineIsReadGenerously() {
        // A model writing a drawing under time pressure names colours, drops a coordinate and strays off
        // the 0-1000 grid. Each of those used to reject the row, and a rejected row threw the whole
        // drawing away, so the sheet never appeared at all.
        val named = requireNotNull(Grammar.parse("paper add red 5 120 340 560 780"))
        assertEquals("paper_add", named.verb)
        assertEquals(listOf(1, 5, 120, 340, 560, 780), named.nums)
        val odd = requireNotNull(Grammar.parse("paper add 0 3 120 340 560 780 800"))
        assertEquals(listOf(0, 3, 120, 340, 560, 780), odd.nums)
        val stray = requireNotNull(Grammar.parse("paper add 0 3 -40 340 1400 780"))
        assertEquals(listOf(0, 3, 0, 340, 1000, 780), stray.nums)
        // The palette keeps its numbering: a plain ink stroke is still colour 0.
        val ink = requireNotNull(Grammar.parse("paper add ink 4 100 100 900 900"))
        assertEquals(listOf(0, 4, 100, 100, 900, 900), ink.nums)
    }
}
