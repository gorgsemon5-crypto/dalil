package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FragmentsTest {

    @Test fun threePiecesBecomeOneRequest() {
        val parts = listOf("واتساب", "محمد", "قوله هتأخر نص ساعة")
        assertTrue(Fragments.isOneRequest(parts))
        val joined = Fragments.join(parts)
        assertTrue(joined, joined.contains("واتساب"))
        assertTrue(joined.contains("محمد"))
        assertTrue(joined.contains("هتأخر نص ساعة"))
    }

    @Test fun aSingleFragmentIsLeftAlone() {
        assertEquals("افتح واتساب", Fragments.join(listOf("افتح واتساب")))
    }

    @Test fun unrelatedSentencesAreNotOneRequest() {
        assertFalse(Fragments.isOneRequest(listOf("الجو حر", "النهاردة")))
    }

    @Test fun nothingIsInventedWhenTheFragmentsAreThin() {
        val joined = Fragments.join(listOf("واتساب", "محمد"))
        assertFalse(joined.contains(":"))
    }

    @Test fun englishFragmentsWorkToo() {
        val joined = Fragments.join(listOf("whatsapp", "Sami", "tell him I am late"))
        assertTrue(joined, joined.contains("Sami"))
        assertTrue(joined.contains("I am late"))
    }
}
