package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The model's answer, read strictly: the person is a person, and no words means no rule yet. */
class UnderstandingTest {

    @Test fun readsAPlainAnswer() {
        val u = Understand.parse("""{"kind":"auto_reply","person":"محمد","app":"واتساب","reply":"مشغول هكلمك","time":"","task":""}""")
        assertNotNull(u)
        assertEquals("محمد", u!!.person)
        assertEquals("مشغول هكلمك", u.reply)
        assertEquals("", u.missing)
    }

    @Test fun toleratesWordsAroundTheObject() {
        val u = Understand.parse("""تمام، ده اللي فهمته: {"kind":"auto_reply","person":"سارة","reply":"هكلمك بعدين"} خلاص""")
        assertEquals("سارة", u!!.person)
    }

    @Test fun aRuleWithoutWordsIsNotSavedYet() {
        val u = Understand.parse("""{"kind":"auto_reply","person":"محمد","reply":""}""")
        assertEquals("reply", u!!.missing)
        assertNull(Understand.toRule(u))
    }

    @Test fun aRuleWithoutAPersonAsksWho() {
        val u = Understand.parse("""{"kind":"auto_reply","person":"","reply":"مشغول"}""")
        assertEquals("person", u!!.missing)
    }

    @Test fun garbageIsNotUnderstood() {
        assertNull(Understand.parse("مش فاهم"))
        assertNull(Understand.parse("""{"kind":""}"""))
    }

    @Test fun theConfirmationShowsTheWholeRule() {
        val u = Understanding("auto_reply", person = "محمد", app = "واتساب", reply = "مشغول هكلمك")
        assertEquals("لما محمد يبعت على واتساب، أرد: «مشغول هكلمك»", Understand.describe(u))
    }

    @Test fun aKnownCommandIsRunWithoutAskingTheModel() {
        assertTrue(!Understand.readFirst("افتح واتساب", knownCommand = true))
    }

    @Test fun aShortAnswerStaysLocal() {
        assertTrue(!Understand.readFirst("أيوه", knownCommand = false))
    }

    @Test fun aSentenceThatIsNotACommandGoesToTheModelFirst() {
        assertTrue(Understand.readFirst("لو محمد بعت على الواتساب رد عليه تلقائي", knownCommand = false))
        assertTrue(Understand.readFirst("خلي بالك من موضوع الشغل بكرة", knownCommand = false))
    }
}
