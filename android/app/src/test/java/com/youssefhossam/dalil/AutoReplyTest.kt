package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * «لو محمد بعت على الواتساب رد عليه تلقائي» - the sentence that used to save nothing usable.
 *
 * The name is the person, never the verb or the app; and «تلقائي» is how they asked for the behaviour,
 * not the words to send, so the rule waits for real words.
 */
class AutoReplyTest {

    @get:Rule val tmp = TemporaryFolder()
    private val now = 1_767_225_600_000L
    private val said = "لو محمد بعت على الواتساب رد عليه تلقائي"

    @Test fun theNameIsThePersonNotTheVerbOrTheApp() {
        assertEquals("محمد", PersonName.from(" محمد بعت علي الواتساب "))
        assertEquals("محمد", PersonName.from(" محمد يبعت "))
        assertEquals("ساره", PersonName.from(" ساره كلمتك "))
        assertEquals("محمد", PersonName.from(" محمد علي واتس "))
        assertNull(PersonName.from(" علي الواتساب "))
    }

    @Test fun theSentenceBecomesAStandingTaskForMohamed() {
        val task = StandingGoal.parse(said, now)
        assertNotNull(task)
        assertEquals("message:محمد", task!!.trigger)
        assertEquals("reply:", task.action)
    }

    @Test fun withRealWordsTheTaskCarriesThem() {
        val task = StandingGoal.parse("لو محمد بعت على الواتساب رد عليه: مشغول هكلمك", now)
        assertNotNull(task)
        assertEquals("message:محمد", task!!.trigger)
        assertEquals("reply:مشغول هكلمك", task.action)
    }

    @Test fun theRuleParserAlsoFindsThePersonAndWaitsForWords() {
        val rule = AutoReplyRules.parse(said)
        assertNotNull(rule)
        assertEquals("محمد", rule!!.who)
        assertTrue("no words yet", rule.text.isBlank())
    }

    @Test fun aRuleWithWordsSavesAndMatchesWhatsApp() {
        val rule = AutoReplyRules.parse("لو محمد بعت على الواتساب رد عليه: مشغول هكلمك")
        assertNotNull(rule)
        val saved = AutoReplyStore(java.io.File(tmp.newFolder(), "auto_replies.txt")).save(rule!!)
        assertTrue(saved)
        assertTrue(AutoReplyRules.matches(rule, "محمد", "تمام"))
    }
}
