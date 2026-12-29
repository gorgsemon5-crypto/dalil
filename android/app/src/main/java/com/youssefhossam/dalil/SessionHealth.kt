package com.youssefhossam.dalil

/**
 * Notices a session that has stopped moving and says what to do about it.
 *
 * The failure it exists for: the assistant looks busy or keeps "listening", nothing happens, and only a
 * restart helps. The rule is simple — if a state has not moved for longer than its limit, break that one
 * state instead of the whole session, and log what it was.
 */
object SessionHealth {

    /** How the session looks right now. */
    data class Snapshot(
        val busy: Boolean,
        val listening: Boolean,
        val speaking: Boolean,
        val msSinceActivity: Long,
    )

    enum class Action { NONE, STOP_TTS, RESET_VOICE, CLEAR_BUSY, RESUME_LISTENING }

    const val SPEAKING_LIMIT_MS = 90_000L
    const val LISTENING_LIMIT_MS = 150_000L
    const val BUSY_LIMIT_MS = 90_000L

    /** Nothing said, nothing running, nothing being spoken: the microphone should be open by now. */
    const val IDLE_LIMIT_MS = 8_000L

    /**
     * The single most useful repair for this snapshot.
     *
     * [wantsListening] is the mode's own answer to "should the microphone be open right now": in live and
     * smart modes it should. When it should and it is not, the session has gone quiet on its own - the
     * case where the user had to say the wake word again to get it back.
     */
    fun actionFor(s: Snapshot, wantsListening: Boolean = false): Action = when {
        s.speaking && s.msSinceActivity > SPEAKING_LIMIT_MS -> Action.STOP_TTS
        s.busy && s.msSinceActivity > BUSY_LIMIT_MS -> Action.CLEAR_BUSY
        s.listening && s.msSinceActivity > LISTENING_LIMIT_MS -> Action.RESET_VOICE
        wantsListening && !s.busy && !s.speaking && !s.listening && s.msSinceActivity > IDLE_LIMIT_MS ->
            Action.RESUME_LISTENING
        else -> Action.NONE
    }

    /** One line for the log, so a stuck state can be recognised later. */
    fun describe(s: Snapshot): String =
        "busy=${s.busy} listening=${s.listening} speaking=${s.speaking} quiet=${s.msSinceActivity}ms"
}
