package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The wake rule, tested with numbers instead of a phone.
 *
 * Each case is a situation the owner described: a clear word, a whisper, a voice from across the room, half
 * a word, a knock, a keyboard holding the microphone, and two wakes in a row.
 */
class WakeGateTest {

    private fun scores(vararg v: Float) = List(WakeGate.WINDOW) { v.getOrElse(it) { 0.02f } }

    private fun loud(vararg v: Double) = List(WakeGate.WINDOW) { v.getOrElse(it) { 60.0 } }

    private fun clearWord() = scores(0.95f, 0.97f, 0.94f, 0.91f, 0.88f, 0.84f, 0.80f, 0.72f, 0.66f, 0.61f, 0.4f, 0.2f)

    private fun nearVoice() = loud(900.0, 1400.0, 1600.0, 1500.0, 1300.0, 1100.0, 1000.0, 900.0, 800.0, 700.0, 300.0, 120.0)

    @Test fun aClearWordCloseToThePhoneFires() {
        val v = WakeGate.decide(clearWord(), nearVoice(), sinceLastFireMs = 60_000)
        assertTrue(v.why, v.fire)
        assertTrue(v.confidence >= WakeGate.THRESHOLD)
    }

    @Test fun aWhisperNeverFires() {
        val whisper = loud(180.0, 220.0, 250.0, 240.0, 210.0, 190.0, 175.0, 160.0, 150.0, 140.0)
        val v = WakeGate.decide(clearWord(), whisper, sinceLastFireMs = 60_000)
        assertFalse(v.fire)
    }

    @Test fun aVoiceAcrossTheRoomNeverFires() {
        val far = loud(180.0, 260.0, 330.0, 300.0, 280.0, 250.0, 230.0, 210.0, 190.0, 170.0)
        val v = WakeGate.decide(clearWord(), far, sinceLastFireMs = 60_000)
        assertFalse(v.fire)
    }

    @Test fun aCalibratedFloorAcceptsAQuieterVoice() {
        // After a day of samples the floor follows his own voice, so an ordinary speaking level is enough.
        val quiet = loud(300.0, 380.0, 420.0, 400.0, 360.0, 330.0, 310.0, 300.0, 280.0, 260.0)
        val strict = WakeGate.decide(clearWord(), quiet, sinceLastFireMs = 60_000)
        val calibrated = WakeGate.decide(clearWord(), quiet, sinceLastFireMs = 60_000, peakFloor = 300.0, meanFloor = 200.0)
        assertFalse(strict.fire)
        assertTrue(calibrated.why, calibrated.fire)
    }

    @Test fun aQuietRoomWithOneKnockNeverFires() {
        val knock = loud(90.0, 95.0, 900.0, 120.0, 80.0, 70.0)
        val v = WakeGate.decide(clearWord(), knock, sinceLastFireMs = 60_000)
        assertFalse(v.fire)
    }

    @Test fun halfTheWordIsNotTheWord() {
        val partial = scores(0.95f, 0.96f, 0.5f, 0.4f, 0.3f)
        val v = WakeGate.decide(partial, nearVoice(), sinceLastFireMs = 60_000)
        assertFalse(v.fire)
    }

    @Test fun aKeyboardHoldingTheMicrophoneBlocksTheWake() {
        val v = WakeGate.decide(clearWord(), nearVoice(), sinceLastFireMs = 60_000, micBusy = "keyboard")
        assertFalse(v.fire)
        assertTrue(v.why.contains("keyboard"))
    }

    @Test fun twoWakesInARowAreOneWake() {
        val v = WakeGate.decide(clearWord(), nearVoice(), sinceLastFireMs = 200)
        assertFalse(v.fire)
    }

    @Test fun aNearMissScoreNeverFires() {
        val almost = scores(0.86f, 0.85f, 0.84f, 0.83f, 0.82f, 0.81f, 0.80f, 0.79f, 0.78f, 0.77f)
        val v = WakeGate.decide(almost, nearVoice(), sinceLastFireMs = 60_000)
        assertFalse(v.fire)
        assertEquals(true, v.confidence < WakeGate.THRESHOLD)
    }
}
