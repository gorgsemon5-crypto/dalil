package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Test

/** A stuck state must be repaired on its own instead of needing an app restart. */
class SessionHealthTest {

    @Test
    fun aHealthySessionIsLeftAlone() {
        val s = SessionHealth.Snapshot(busy = true, listening = true, speaking = false, msSinceActivity = 3_000)
        assertEquals(SessionHealth.Action.NONE, SessionHealth.actionFor(s))
    }

    @Test
    fun speechThatNeverEndsIsStopped() {
        val s = SessionHealth.Snapshot(busy = false, listening = false, speaking = true,
            msSinceActivity = SessionHealth.SPEAKING_LIMIT_MS + 1)
        assertEquals(SessionHealth.Action.STOP_TTS, SessionHealth.actionFor(s))
    }

    @Test
    fun aBusyTaskThatStoppedMovingIsCleared() {
        val s = SessionHealth.Snapshot(busy = true, listening = false, speaking = false,
            msSinceActivity = SessionHealth.BUSY_LIMIT_MS + 1)
        assertEquals(SessionHealth.Action.CLEAR_BUSY, SessionHealth.actionFor(s))
    }

    @Test
    fun aMicrophoneLeftOpenWithNothingHappeningIsReset() {
        val s = SessionHealth.Snapshot(busy = false, listening = true, speaking = false,
            msSinceActivity = SessionHealth.LISTENING_LIMIT_MS + 1)
        assertEquals(SessionHealth.Action.RESET_VOICE, SessionHealth.actionFor(s))
    }

    @Test
    fun speakingIsRepairedBeforeBusy() {
        val s = SessionHealth.Snapshot(busy = true, listening = true, speaking = true,
            msSinceActivity = SessionHealth.BUSY_LIMIT_MS + 1)
        assertEquals(SessionHealth.Action.STOP_TTS, SessionHealth.actionFor(s))
    }

    @Test
    fun aSessionThatWentQuietOnItsOwnOpensTheMicrophoneAgain() {
        val s = SessionHealth.Snapshot(busy = false, listening = false, speaking = false,
            msSinceActivity = SessionHealth.IDLE_LIMIT_MS + 1)
        assertEquals(SessionHealth.Action.RESUME_LISTENING, SessionHealth.actionFor(s, wantsListening = true))
    }

    @Test
    fun aModeThatDoesNotKeepTheMicrophoneOpenIsLeftAlone() {
        val s = SessionHealth.Snapshot(busy = false, listening = false, speaking = false,
            msSinceActivity = SessionHealth.IDLE_LIMIT_MS + 1)
        assertEquals(SessionHealth.Action.NONE, SessionHealth.actionFor(s, wantsListening = false))
    }

    @Test
    fun aBusySessionIsNotReopenedUnderTheTask() {
        val s = SessionHealth.Snapshot(busy = true, listening = false, speaking = false,
            msSinceActivity = SessionHealth.IDLE_LIMIT_MS + 1)
        assertEquals(SessionHealth.Action.NONE, SessionHealth.actionFor(s, wantsListening = true))
    }

    @Test
    fun speechInProgressIsNeverInterruptedByAResume() {
        val s = SessionHealth.Snapshot(busy = false, listening = false, speaking = true,
            msSinceActivity = SessionHealth.IDLE_LIMIT_MS + 1)
        assertEquals(SessionHealth.Action.NONE, SessionHealth.actionFor(s, wantsListening = true))
    }
}
