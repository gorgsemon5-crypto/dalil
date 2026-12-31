package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The phrase list the recogniser is given: it must fit the library's cap, keep the commands he actually says, and
 * stay stable when the phone's own app names are added.
 */
class TinyAsrBiasTest {

    @Test fun theListFitsTheLibraryCap() {
        assertTrue(TinyAsrBias.phrases().size <= TinyAsrBias.LIMIT)
        assertTrue(TinyAsrBias.phrases(List(40) { "تطبيق$it" }).size <= TinyAsrBias.LIMIT)
    }

    @Test fun theCommonEgyptianCommandsAreThere() {
        val phrases = TinyAsrBias.phrases()
        for (command in listOf("افتح يوتيوب", "كام الساعة", "نبهني", "ارسم", "ابعت واتساب", "صوّر الشاشة")) {
            assertTrue("missing $command", command in phrases)
        }
    }

    @Test fun noPhraseIsSentTwice() {
        val phrases = TinyAsrBias.phrases(listOf("واتساب", "  واتساب  ", "YouTube"))
        assertEquals(phrases.size, phrases.distinctBy { it.lowercase() }.size)
    }

    @Test fun installedAppsFillTheRoomThatIsLeft() {
        val withApps = TinyAsrBias.phrases(listOf("تيك توك", "سبوتيفاي", "أنغامي"))
        assertTrue("أنغامي" in withApps)
        // An app already named in the command list is not repeated.
        assertEquals(withApps.size, withApps.distinctBy { it.lowercase() }.size)
    }

    @Test fun blankEntriesAreDropped() {
        val phrases = TinyAsrBias.phrases(listOf("", "   ", "\n"))
        assertTrue(phrases.none { it.isBlank() })
    }
}
