package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The library's event stream, turned into text the way the library documents it: `commit` appends, `replace`
 * rewrites, `partial` replaces the open words, and `join` means the word is written without a space.
 */
class TinyAsrEventsTest {

    private fun turn(vararg json: String): TinyAsrEvents.Turn {
        val t = TinyAsrEvents.Turn()
        json.forEach { TinyAsrEvents.apply(t, it) }
        return t
    }

    @Test fun commitsAreFinalAndAppended() {
        val t = turn(
            """[{"type":"commit","words":[{"text":"افتح","start":0.2,"end":0.6}]}]""",
            """[{"type":"commit","words":[{"text":"واتساب","start":0.7,"end":1.1}]}]""",
        )
        assertEquals("افتح واتساب", t.finalText)
        assertEquals("افتح واتساب", t.text)
    }

    @Test fun aPartialIsShownButNotActedOn() {
        val t = turn(
            """[{"type":"commit","words":[{"text":"نبهني","start":0.1,"end":0.4}]}]""",
            """[{"type":"partial","open":[{"text":"الساعة"}],"tail":[{"text":"سبعة"}]}]""",
        )
        assertEquals("نبهني", t.finalText)
        assertEquals("نبهني الساعة سبعة", t.text)
    }

    @Test fun aNewPartialReplacesTheOldOne() {
        val t = turn(
            """[{"type":"partial","open":[{"text":"كام"}],"tail":[]}]""",
            """[{"type":"partial","open":[{"text":"كام"},{"text":"الساعة"}],"tail":[]}]""",
        )
        assertEquals("كام الساعة", t.partial)
        assertEquals("كام الساعة", t.text)
    }

    @Test fun theFullContextPassRewritesTheSentence() {
        val t = turn(
            """[{"type":"commit","words":[{"text":"كام"},{"text":"الساعه"}]}]""",
            """[{"type":"replace","words":[{"text":"كام"},{"text":"الساعة","join":false}]}]""",
        )
        assertEquals("كام الساعة", t.finalText)
    }

    @Test fun joinWritesWithoutASpace() {
        val t = turn("""[{"type":"commit","words":[{"text":"تمام"},{"text":"!","join":true}]}]""")
        assertEquals("تمام!", t.finalText)
    }

    @Test fun theEndOfTurnProbabilityIsKept() {
        val t = turn("""[{"type":"eou","at":3.1,"p":0.93}]""")
        assertEquals(0.93f, t.eou, 0.001f)
    }

    @Test fun anEmptyAnswerChangesNothing() {
        val t = turn("", "[]")
        assertEquals("", t.text)
        assertEquals(0f, t.eou, 0.001f)
    }

    @Test fun rubbishIsIgnoredInsteadOfCrashing() {
        val t = turn("not json at all", """[{"type":"something-new","x":1}]""")
        assertEquals("", t.text)
    }

    @Test fun aWholeUtteranceArrivesInPieces() {
        // What a real listen looks like: partials while he speaks, then the commit and the end-of-turn head.
        val t = turn(
            """[{"type":"partial","open":[{"text":"افتح"}],"tail":[]}]""",
            """[{"type":"partial","open":[{"text":"افتح"},{"text":"يو"}],"tail":[]}]""",
            """[{"type":"commit","words":[{"text":"افتح"},{"text":"يوتيوب"}]},{"type":"partial","open":[],"tail":[]}]""",
            """[{"type":"eou","at":1.8,"p":0.88}]""",
        )
        assertEquals("افتح يوتيوب", t.finalText)
        assertTrue(t.eou > 0.5f)
    }
}
