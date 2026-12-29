package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StyleProfileTest {

    @get:Rule val tmp = TemporaryFolder()

    @Test fun aProfileNeedsEnoughSamplesToSpeak() {
        assertEquals("", StyleProfile.analyze(listOf("تمام")).hint())
        assertEquals("", StyleProfile.analyze(listOf("تمام", "ماشي")).hint())
    }

    @Test fun shortCasualMessagesAreRecognised() {
        val hint = StyleProfile.analyze(listOf("تمام", "هوصل بعد شوية", "ماشي يا صاحبي")).hint()
        assertTrue(hint, hint.contains("قصير"))
        assertTrue(hint.contains("عامية"))
        assertTrue(hint.contains("من غير إيموجي"))
    }

    @Test fun greetingIsOnlyAHabitWhenItIsMostOfTheSamples() {
        val greeting = StyleProfile.analyze(listOf("السلام عليكم", "صباح الخير يا فندم", "أهلا بيك")).hint()
        val noGreeting = StyleProfile.analyze(listOf("ابعت الملف", "الاجتماع اتأجل", "تمام")).hint()
        assertTrue(greeting, greeting.contains("سلام"))
        assertTrue(noGreeting.contains("على طول"))
    }

    @Test fun formalityIsMeasuredNotAssumed() {
        val formal = StyleProfile.analyze(listOf("لو سمحت ابعت الملف", "أرجو التأكيد", "من فضلك راجع")).hint()
        assertTrue(formal, formal.contains("رسمية"))
    }

    @Test fun emojiUseIsNoticed() {
        val hint = StyleProfile.analyze(listOf("تمام 😄", "هوصل 😂", "ماشي 👍")).hint()
        assertFalse(hint, hint.contains("من غير إيموجي"))
    }

    @Test fun theStoreRemembersWhatWasSent() {
        val dir = tmp.newFolder()
        val file = java.io.File(dir, "style.txt")
        val store = StyleStore(file)
        store.record("تمام")
        store.record("هوصل بعد شوية")
        store.record("ماشي")
        val back = StyleStore(file)
        assertEquals(3, back.texts().size)
        assertTrue(back.profile().hint().isNotEmpty())
    }

    @Test fun clearingReallyClears() {
        val store = StyleStore(java.io.File(tmp.newFolder(), "style.txt"))
        store.record("تمام")
        assertTrue(store.clear())
        assertTrue(store.texts().isEmpty())
    }
}
