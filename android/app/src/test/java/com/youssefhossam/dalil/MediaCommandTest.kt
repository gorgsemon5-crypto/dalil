package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The media verb is only useful if the grammar actually hands it to the executor. */
class MediaCommandTest {

    @Test
    fun theGrammarKnowsTheMediaVerb() {
        assertEquals(true, Grammar.known.contains("media"))
        assertEquals(true, Executor.VERBS.contains("media"))
    }

    @Test
    fun everyActionParsesToTheMediaVerb() {
        for (action in listOf("play", "pause", "toggle", "next", "prev", "stop", "now")) {
            val cmd = Grammar.parse("media $action")
            assertEquals("media $action", "media", cmd?.verb)
            assertEquals("media $action", action, cmd?.text)
        }
    }

    @Test
    fun aBareMediaLineIsNotACommand() {
        // The grammar only teaches `media <action>`, so a bare verb is refused instead of running blind.
        assertNull(Grammar.parse("media"))
    }

    @Test
    fun mediaIsNotSwallowedByAnotherVerb() {
        val cmd = Grammar.parse("media play")
        assertEquals("media", cmd?.verb)
        assertEquals("play", cmd?.text)
    }
}
