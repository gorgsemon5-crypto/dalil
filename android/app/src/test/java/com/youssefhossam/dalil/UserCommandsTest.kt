package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UserCommandsTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun store() = UserCommands(java.io.File(tmp.newFolder(), "cmds.txt"))

    @Test fun aTaughtPhraseIsUnderstood() {
        val parsed = UserCommands.parse("لما أقول يلا ننام شغل وضع النوم")
        assertTrue(parsed != null)
        assertEquals("يلا ننام", parsed!!.phrase)
        assertEquals("وضع النوم", parsed.line)
    }

    @Test fun theTeachingSentenceNeedsBothHalves() {
        assertNull(UserCommands.parse("لما أقول يلا ننام"))
        assertNull(UserCommands.parse("افتح واتساب"))
    }

    @Test fun aTaughtPhraseRunsItsLine() {
        val store = store()
        assertTrue(store.save(UserCommand("يلا ننام", "volume mute")))
        assertEquals("volume mute", store.match("يلا ننام"))
    }

    @Test fun spellingVariantsStillMatch() {
        val store = store()
        store.save(UserCommand("يلا ننام", "volume mute"))
        assertEquals("volume mute", store.match("يلا نِنام"))
        assertEquals("volume mute", store.match("يلا  ننام "))
    }

    @Test fun aPhraseInsideALongerSentenceDoesNotFire() {
        val store = store()
        store.save(UserCommand("ننام", "volume mute"))
        assertNull(store.match("مش عايز ننام"))
    }

    @Test fun savingTheSamePhraseTwiceReplacesIt() {
        val store = store()
        store.save(UserCommand("يلا ننام", "volume mute"))
        store.save(UserCommand("يلا ننام", "torch off"))
        assertEquals(1, store.all().size)
        assertEquals("torch off", store.match("يلا ننام"))
    }

    @Test fun deletingACommandReallyRemovesIt() {
        val store = store()
        store.save(UserCommand("يلا ننام", "volume mute"))
        assertTrue(store.delete("يلا ننام"))
        assertNull(store.match("يلا ننام"))
        assertFalse(store.all().isNotEmpty())
    }
}
