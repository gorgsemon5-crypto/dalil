package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProactiveTest {

    private val noon = 12 * 3_600_000L

    private fun engine(
        cap: Int = 3,
        cooldown: Long = 15 * 60_000L,
        hour: Int = 12,
    ) = ProactiveEngine(
        capPerDay = cap,
        cooldownMs = cooldown,
        clock = { noon },
        hourOf = { hour },
    )

    private fun nudge(text: String = "محمد سأل عن الاجتماع، ترد؟") = Nudge(NudgeKind.NOTIF, text)

    @Test
    fun theFirstNudgeOfTheDayIsAllowed() {
        assertTrue(engine().offer(nudge()).show)
    }

    @Test
    fun onlyThreeGoOutInADay() {
        val e = engine(cooldown = 0L)
        val results = (1..4).map { e.offer(nudge()).show }
        assertEquals(listOf(true, true, true, false), results)
        assertEquals(3, e.shownToday())
    }

    @Test
    fun twoInARowAreTooSoon() {
        val e = engine(cooldown = 15 * 60_000L)
        assertTrue(e.offer(nudge(), now = noon).show)
        val second = e.offer(nudge(), now = noon + 60_000L)
        assertFalse(second.show)
        assertTrue(second.reason.contains("too soon"))
    }

    @Test
    fun quietHoursAreRespected() {
        val late = engine(hour = 23)
        val early = engine(hour = 7)
        val morning = engine(hour = 9)
        assertFalse(late.offer(nudge()).show)
        assertFalse(early.offer(nudge()).show)
        assertTrue(morning.offer(nudge()).show)
    }

    @Test
    fun aKindRefusedThreeTimesStopsComingBack() {
        val e = engine(cooldown = 0L, cap = 100)
        assertFalse(e.refused(NudgeKind.STUCK))
        assertFalse(e.refused(NudgeKind.STUCK))
        assertTrue(e.refused(NudgeKind.STUCK))
        assertTrue(e.isMuted(NudgeKind.STUCK))
        val decision = e.offer(Nudge(NudgeKind.STUCK, "محتاج مساعدة؟"))
        assertFalse(decision.show)
        assertTrue(decision.reason.contains("turned this kind off"))
    }

    @Test
    fun mutingOneKindLeavesTheOthersAlone() {
        val e = engine(cooldown = 0L)
        repeat(3) { e.refused(NudgeKind.STUCK) }
        assertTrue(e.offer(nudge()).show)
    }

    @Test
    fun anEmptyNudgeIsNeverShown() {
        assertFalse(engine().offer(Nudge(NudgeKind.NOTIF, "   ")).show)
    }

    @Test
    fun anImportantQuestionFromARealAppIsWorthANudge() {
        assertTrue(
            NotificationScorer.worthNudging(
                "com.whatsapp", "محمد", "ينفع نتقابل الساعة ٦؟", 4,
            ),
        )
        assertTrue(NotificationScorer.worthNudging("com.whatsapp", "Mohamed", "can you send the file?", 3))
    }

    @Test
    fun aPromotionFromAShopIsNot() {
        assertFalse(NotificationScorer.worthNudging("com.shop.app", "خصم ٥٠٪", "اشتري دلوقتي", 4))
        assertFalse(NotificationScorer.worthNudging("com.whatsapp", "محمد", "تمام", 4))
        assertFalse(NotificationScorer.worthNudging("com.whatsapp", "محمد", "ينفع نتقابل؟", 1))
    }

    @Test
    fun theScoreNeverPretendsToBeCertain() {
        val score = NotificationScorer.score("com.whatsapp", "سؤال", "متى؟ فين؟ إيه؟", 5)
        assertTrue(score <= 0.95)
        assertTrue(score >= 0.6)
    }
}
