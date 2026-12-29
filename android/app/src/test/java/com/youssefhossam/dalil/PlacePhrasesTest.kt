package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacePhrasesTest {

    @Test fun savingAPlaceIsUnderstood() {
        val p = PlacePhrases.parse("سجّل المكان ده اسمه البيت") as PlacePhrases.Phrase.Save
        assertEquals("البيت", p.name)
    }

    @Test fun arrivingWithAnActionIsUnderstood() {
        val p = PlacePhrases.parse("لما أوصل البيت شغّل الكشاف") as PlacePhrases.Phrase.Arrive
        assertEquals("البيت", p.name)
        assertTrue(p.action, p.action.contains("الكشاف"))
    }

    @Test fun leavingWithAnActionIsUnderstood() {
        val p = PlacePhrases.parse("لما أسيب الشغل اقفل الكشاف") as PlacePhrases.Phrase.Leave
        assertEquals("الشغل", p.name)
    }

    @Test fun anOrdinaryRequestIsNotAPlacePhrase() {
        assertNull(PlacePhrases.parse("افتح واتساب"))
        assertNull(PlacePhrases.parse("ابعت رسالة لمحمد"))
        assertNull(PlacePhrases.parse("لما أوصل"))
    }
}
