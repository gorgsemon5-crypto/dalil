package com.youssefhossam.dalil

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** «دليل» wake-phrase matching: loose about spelling, strict about position, fires once per call. */
class WakePhraseTest {

    @Test
    fun matchesThePlainWord() {
        assertTrue(WakePhrase.matches("دليل"))
        assertTrue(WakePhrase.matches("دليل."))
        assertTrue(WakePhrase.matches("  دليل  "))
    }

    @Test
    fun matchesWithTheCallingPrefix() {
        assertTrue(WakePhrase.matches("يا دليل"))
        assertTrue(WakePhrase.matches("يا دليل، افتح يوتيوب"))
    }

    @Test
    fun matchesTheRecogniserSplitForm() {
        assertTrue(WakePhrase.matches("دل يل"))
        assertTrue(WakePhrase.matches("دل يل افتح الكاميرا"))
    }

    @Test
    fun ignoresDiacriticsAndTatweel() {
        assertTrue(WakePhrase.matches("دَلِيل"))
        assertTrue(WakePhrase.matches("دلـيل"))
        assertTrue(WakePhrase.matches("دَلـِيلْ"))
    }

    @Test
    fun matchesLatinTransliteration() {
        assertTrue(WakePhrase.matches("Dalil"))
        assertTrue(WakePhrase.matches("daleel"))
        assertTrue(WakePhrase.matches("ya dalil"))
    }

    @Test
    fun doesNotMatchTheWordInsideASentence() {
        assertFalse(WakePhrase.matches("انا عايز دليل على كده"))
        assertFalse(WakePhrase.matches("هات الدليل"))
        assertFalse(WakePhrase.matches("الدليل موجود"))
    }

    @Test
    fun doesNotMatchUnrelatedSpeech() {
        assertFalse(WakePhrase.matches(""))
        assertFalse(WakePhrase.matches("   "))
        assertFalse(WakePhrase.matches("شغال"))
        assertFalse(WakePhrase.matches("طيب يا صاحبي"))
        assertFalse(WakePhrase.matches("دلي"))
    }

    @Test
    fun doesNotMatchLongRambleThatStartsWithTheWord() {
        assertFalse(WakePhrase.matches("دليل انا كنت بقول لك امبارح ان المشروع ده محتاج شغل تاني"))
    }

    @Test
    fun replyFiresOncePerCall() {
        val first = 10_000L
        assertTrue(WakePhrase.fireAllowed(0L, first))
        // partial results repeat the same phrase within a second — no second reply
        assertFalse(WakePhrase.fireAllowed(first, first + 900L))
        assertFalse(WakePhrase.fireAllowed(first, first + WakePhrase.COOLDOWN_MS - 1))
        assertTrue(WakePhrase.fireAllowed(first, first + WakePhrase.COOLDOWN_MS))
    }
}
