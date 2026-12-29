package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotifSummaryTest {

    private val noon = 1_767_225_600_000L

    private fun m(who: String, text: String, agoMin: Long, app: String = "com.whatsapp") =
        DayMessage(app = app, who = who, text = text, at = noon - agoMin * 60_000L)

    @Test fun anEmptyPileSaysNothing() {
        assertEquals("", NotifSummary.text(emptyList(), noon))
    }

    @Test fun theSamePersonIsOneLineNotTen() {
        val items = (1..10).map { m("محمد", "تمام", it.toLong()) }
        val text = NotifSummary.text(items, noon)
        assertTrue(text, text.contains("10"))
        assertEquals(1, NotifSummary.lines(items, noon).size)
    }

    @Test fun aQuestionOutranksNoise() {
        val items = listOf(
            m("متجر", "خصم ٥٠٪", 1),
            m("متجر", "اشتري دلوقتي", 2),
            m("متجر", "عرض جديد", 3),
            m("سارة", "ينفع نتقابل النهاردة؟", 40),
        )
        val first = NotifSummary.lines(items, noon).first()
        assertEquals("سارة", first.who)
        assertTrue(first.urgent)
    }

    @Test fun neverMoreThanThreeLines() {
        val items = (1..12).map { m("شخص$it", "رسالة $it", it.toLong()) }
        assertEquals(3, NotifSummary.lines(items, noon).size)
    }

    @Test fun oldNotificationsDropOut() {
        val items = listOf(m("محمد", "ينفع؟", 20 * 60))
        assertEquals("", NotifSummary.text(items, noon))
    }
}
