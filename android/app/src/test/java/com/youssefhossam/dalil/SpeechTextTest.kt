package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTextTest {

    @Test
    fun boldAndCodeMarkersAreNotReadOutLoud() {
        val spoken = SpeechText.forVoice("**خلصت** التقرير، الملف `report.pdf` جاهز")
        assertFalse(spoken.contains("*"))
        assertFalse(spoken.contains("`"))
        assertEquals("خلصت التقرير، الملف report.pdf جاهز", spoken)
    }

    @Test
    fun aCodeBlockIsDroppedWhole() {
        val spoken = SpeechText.forVoice("جرّب ده:\n```kotlin\nval x = 1\n```\nوبعدها قولي")
        assertFalse(spoken.contains("val x"))
        assertTrue(spoken.contains("جرّب ده"))
        assertTrue(spoken.contains("وبعدها قولي"))
    }

    @Test
    fun aLinkIsSpokenAsItsNameNotItsAddress() {
        val spoken = SpeechText.forVoice("الرابط [التقرير](https://example.com/a/very/long/path?x=1) جاهز")
        assertTrue(spoken, spoken.contains("التقرير"))
        assertFalse(spoken.contains("http"))
    }

    @Test
    fun bulletsBecomeOneFlowingSentence() {
        val spoken = SpeechText.forVoice("- الأول\n- التاني\n- التالت")
        assertFalse(spoken.contains("-"))
        assertTrue(spoken.contains("الأول"))
        assertTrue(spoken.contains("التالت"))
    }

    @Test
    fun emojiAndStrayMarksDisappear() {
        assertEquals("تم", SpeechText.forVoice("تم ✅ 🎉"))
    }

    @Test
    fun aLongReplyStopsOnASentence() {
        val long = "دي جملة أولى طويلة شوية عن الحاجة اللي حصلت. " + "وكمان جملة تانية بتكمل الكلام. ".repeat(10)
        val spoken = SpeechText.forVoice(long, maxChars = 80)
        assertTrue(spoken.length <= 81)
        assertTrue(spoken.endsWith(".") || spoken.endsWith("…"))
    }

    @Test
    fun aShortAnswerIsLeftExactlyAsItIs() {
        assertEquals("تمام، عملتها", SpeechText.forVoice("تمام، عملتها"))
    }

    @Test
    fun nothingWorthSayingComesBackEmpty() {
        assertEquals("", SpeechText.forVoice("   "))
        assertEquals("", SpeechText.forVoice("```\ncode only\n```"))
        assertTrue(SpeechText.saysNothing("42"))
        assertTrue(SpeechText.saysNothing(" - "))
        assertFalse(SpeechText.saysNothing("وصلت"))
    }

    @Test
    fun theSameMomentDoesNotSayTheSameWordTwiceInARow() {
        val first = Persona.line(Persona.Moment.DONE, 0)
        val second = Persona.line(Persona.Moment.DONE, 1)
        assertTrue(first.isNotEmpty())
        assertFalse(first == second)
        assertEquals(first, Persona.line(Persona.Moment.DONE, 4))
    }

    @Test
    fun everyMomentHasSomethingToSay() {
        Persona.Moment.values().forEach { moment ->
            assertTrue("empty for $moment", Persona.line(moment, 0).isNotEmpty())
        }
    }
}
