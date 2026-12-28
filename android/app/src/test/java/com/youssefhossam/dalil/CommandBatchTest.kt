package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The agent runs a model batch line by line. [Grammar.step] is the decision the loop makes for each
 * line, so these tests cover the rule the loop actually uses: run a command, skip prose, stop at a
 * command the model broke.
 */
class CommandBatchTest {

    private fun run(batch: List<String>): Pair<List<String>, Boolean> {
        val executed = mutableListOf<String>()
        var stopped = false
        for (line in batch) {
            val (step, cmd) = Grammar.step(line)
            if (step == Grammar.LineStep.STOP) {
                stopped = true
                break
            }
            if (cmd == null) continue
            executed += cmd.verb
        }
        return executed to stopped
    }

    @Test fun aBrokenCommandStopsTheBatchWhereItStands() {
        val (executed, stopped) = run(
            listOf("tap #4", "paper add 0 3 100 100 900 900", "tap #", "tap #5")
        )
        assertEquals(listOf("tap", "paper_add"), executed)
        assertTrue(stopped)
    }

    @Test fun proseBetweenCommandsIsSkippedAndTheBatchGoesOn() {
        val (executed, stopped) = run(
            listOf("I will open Settings now.", "open \"Settings\"", "then tap Save", "tap #2")
        )
        assertEquals(listOf("open", "tap"), executed)
        assertFalse(stopped)
    }

    @Test fun aCleanBatchNeverStops() {
        val (executed, stopped) = run(
            listOf("paper", "paper add 0 3 100 100 900 900", "paper end")
        )
        assertEquals(listOf("paper", "paper_add", "paper_end"), executed)
        assertFalse(stopped)
    }

    @Test fun anEmptyOrFencedLineIsIgnoredNotStopped() {
        for (line in listOf("", "   ", "```", "```kotlin")) {
            val (step, cmd) = Grammar.step(line)
            assertEquals(line, Grammar.LineStep.SKIP, step)
            assertNull(cmd)
        }
    }
}
