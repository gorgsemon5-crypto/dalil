package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two-path rule, without a microphone: what stays on the phone and what is heard again by Google.
 */
class TinyAsrRoutingTest {

    private fun decide(
        text: String,
        eou: Float = 0.9f,
        speechMs: Long = 2000,
        online: Boolean = true,
        cloudReady: Boolean = true,
    ) = TinyAsrRouting.decide(text, eou, speechMs, online, cloudReady)

    @Test fun aShortEgyptianCommandStaysOnThePhone() {
        val d = decide("افتح واتساب")
        assertFalse(d.toCloud)
        assertEquals("", d.reason)
    }

    @Test fun numbersGoToTheCloud() {
        assertTrue(decide("نبهني الساعة 7").toCloud)
        // Arabic-Indic digits are digits too: the phone's Arabic keyboard writes ٧.
        assertTrue(decide("نبهني الساعة ٧").toCloud)
    }

    @Test fun latinNamesGoToTheCloud() {
        assertTrue(decide("افتح YouTube").toCloud)
        assertEquals("فيه كلمة بحروف لاتينية", decide("شغل Spotify").reason)
    }

    @Test fun anUnsureEndingGoesToTheCloud() {
        val d = decide("كلم محمد بكره الصبح", eou = 0.31f)
        assertTrue(d.toCloud)
        assertEquals("الموديل مش متأكد من آخر الجملة", d.reason)
    }

    @Test fun aSureEndingStaysLocal() {
        assertFalse(decide("كلم محمد بكره الصبح", eou = 0.93f).toCloud)
    }

    @Test fun oneWordFromALongUtteranceGoesToTheCloud() {
        assertTrue(decide("محمد", speechMs = 2400).toCloud)
        // The same word said quickly is an ordinary short command, not a name the model missed.
        assertFalse(decide("ارسم", speechMs = 700).toCloud)
    }

    @Test fun nothingHeardMeansNoSecondPass() {
        val d = decide("")
        assertFalse(d.toCloud)
        assertEquals("", d.reason)
    }

    @Test fun withoutAKeyOrANetworkTheLocalTextIsAllThereIs() {
        assertFalse(decide("نبهني الساعة 7", online = false).toCloud)
        assertFalse(decide("نبهني الساعة 7", cloudReady = false).toCloud)
        assertFalse(decide("افتح YouTube", online = false).toCloud)
    }

    @Test fun theRuleNeverAsksForBothPathsAtOnce() {
        // One decision, one engine. The old assertion counted two cloud passes for four sentences, which
        // stopped being true once the one-word rule and the digits rule both fired: three of these four
        // have a reason to go to the cloud, and the plain command does not.
        assertFalse(decide("افتح واتساب").toCloud)
        assertTrue(decide("نبهني 7").toCloud)
        assertTrue(decide("افتح YouTube").toCloud)
        assertTrue(decide("محمد", speechMs = 3000).toCloud)
    }
}
