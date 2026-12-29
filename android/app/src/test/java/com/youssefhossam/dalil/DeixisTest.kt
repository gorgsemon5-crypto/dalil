package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeixisTest {

    private val search = SnapItem("بحث", viewId = "search", bounds = "0,100")
    private val field = SnapItem("اكتب رسالة", viewId = "entry", editable = true, bounds = "0,200")
    private val send = SnapItem("إرسال", viewId = "send", bounds = "0,300")
    private val snap = Snap("com.whatsapp", listOf(search, field, send))

    @Test fun thisMeansTheThingWeWereTalkingAbout() {
        assertEquals(field, Deixis.resolve("اكتب فيه ده", snap, anchor = field))
    }

    @Test fun thisFallsBackToTheOnlyFieldOnScreen() {
        assertEquals(field, Deixis.resolve("ده", snap))
    }

    @Test fun twoFieldsMeansWeAsk() {
        val two = Snap("app", listOf(field, field.copy(viewId = "entry2", bounds = "0,400")))
        assertNull(Deixis.resolve("ده", two))
    }

    @Test fun aboveAndBelowAreNeighboursNotGuesses() {
        assertEquals(search, Deixis.resolve("اللي فوق", snap, anchor = field))
        assertEquals(send, Deixis.resolve("اللي تحت", snap, anchor = field))
    }

    @Test fun anOrdinalCountsDownTheScreen() {
        assertEquals(field, Deixis.resolve("التاني", snap))
        assertEquals(send, Deixis.resolve("التالت", snap))
        assertEquals(search, Deixis.resolve("الأول", snap))
    }

    @Test fun theLastOneIsTheLastOne() {
        assertEquals(send, Deixis.resolve("الأخير", snap))
    }

    @Test fun wordsThatPointAtNothingReturnNothing() {
        assertNull(Deixis.resolve("افتح واتساب", snap))
        assertNull(Deixis.resolve("", snap))
        assertNull(Deixis.resolve("ده", Snap("app", emptyList())))
    }
}
