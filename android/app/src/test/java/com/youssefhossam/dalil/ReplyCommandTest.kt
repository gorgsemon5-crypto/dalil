package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Replying is only safe if the grammar hands the exact words through untouched. */
class ReplyCommandTest {

    @Test
    fun theGrammarKnowsBothVerbs() {
        for (verb in listOf("notif_list", "notif_reply")) {
            assertTrue("grammar is missing $verb", Grammar.known.contains(verb))
            assertTrue("executor is missing $verb", Executor.VERBS.contains(verb))
        }
    }

    @Test
    fun theReplyKeepsTheWordsExactly() {
        val cmd = Grammar.parse("""notif_reply "هتأخر نص ساعة"""")
        assertNotNull(cmd)
        assertEquals("notif_reply", cmd!!.verb)
        assertEquals("هتأخر نص ساعة", cmd.text)
    }

    @Test
    fun aReplyWithPunctuationAndEmojiSurvives() {
        val text = "تمام، هكلمك بعدين 👍"
        val cmd = Grammar.parse("notif_reply \"$text\"")
        assertEquals(text, cmd?.text)
    }

    @Test
    fun anEmptyReplyIsNotACommand() {
        val cmd = Grammar.parse("""reply """"")
        assertTrue(cmd == null || cmd.text.isNullOrBlank())
    }

    @Test
    fun theListVerbNeedsNoWords() {
        val cmd = Grammar.parse("notif_list")
        assertEquals("notif_list", cmd?.verb)
    }
}
