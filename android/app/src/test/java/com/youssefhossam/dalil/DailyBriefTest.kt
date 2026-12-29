package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyBriefTest {

    private val noon = 1_767_225_600_000L // any fixed instant; only differences matter here

    private fun msg(who: String, text: String, agoMin: Long, app: String = "com.whatsapp") =
        DayMessage(app = app, who = who, text = text, at = noon - agoMin * 60_000L)

    @Test
    fun aQuietDaySaysNothing() {
        assertEquals("", DailyBrief.build(DayInput(), now = noon))
    }

    @Test
    fun oneWaitingMessageIsNamed() {
        val text = DailyBrief.build(DayInput(messages = listOf(msg("محمد", "ينفع نتقابل النهاردة؟", 30))), now = noon)
        assertTrue(text, text.contains("محمد"))
        assertTrue(text.contains("مستنية رد"))
    }

    @Test
    fun oldNewsIsLeftOut() {
        val text = DailyBrief.build(
            DayInput(messages = listOf(msg("محمد", "ينفع نتقابل؟", 20 * 60))),
            now = noon,
        )
        assertEquals("", text)
    }

    @Test
    fun aPromotionIsNotAWaitingMessage() {
        val text = DailyBrief.build(
            DayInput(messages = listOf(DayMessage("com.shop", "متجر", "خصم ٥٠٪", noon - 60_000))),
            now = noon,
        )
        assertEquals("", text)
    }

    @Test
    fun finishedAndStuckAreBothCounted() {
        val text = DailyBrief.build(DayInput(done = 2, stuck = 1), now = noon)
        assertTrue(text, text.contains("2"))
        assertTrue(text.contains("محتاجة إيدك"))
    }

    @Test
    fun theWholeParagraphStaysShort() {
        val text = DailyBrief.build(
            DayInput(
                messages = listOf(msg("محمد", "متى؟", 10), msg("سارة", "فين؟", 20), msg("علي", "رد؟", 30)),
                done = 3,
                stuck = 1,
                topRoutine = "رسالة لمحمد",
            ),
            now = noon,
        )
        assertTrue(text, text.length < 220)
        assertTrue(text.endsWith("."))
    }

    @Test
    fun threeDaysAtTheSameHourIsAHabit() {
        val base = noon
        val uses = listOf(base, base - 86_400_000L, base - 2 * 86_400_000L)
        val hour = HabitFinder.habitHour(uses)
        assertTrue(hour != null)
    }

    @Test
    fun twoTimesIsACoincidence() {
        val base = noon
        assertNull(HabitFinder.habitHour(listOf(base, base - 86_400_000L)))
    }

    @Test
    fun aHabitSuggestsRatherThanActs() {
        val base = noon
        val routine = Routine(id = "r", name = "رسالة لمحمد")
        val suggestion = HabitFinder.suggest(routine, listOf(base, base - 86_400_000L, base - 2 * 86_400_000L))
        assertTrue(suggestion != null && suggestion.contains("تحب أعمله"))
    }
}
