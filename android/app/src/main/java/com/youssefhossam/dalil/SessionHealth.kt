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

    enum class Action { NONE, STOP_TTS, RESET_VOICE, CLEAR_BUSY }

    const val SPEAKING_LIMIT_MS = 90_000L
    const val LISTENING_LIMIT_MS = 150_000L
    const val BUSY_LIMIT_MS = 90_000L

    /** The single most useful repair for this snapshot. */
    fun actionFor(s: Snapshot): Action = when {
        s.speaking && s.msSinceActivity > SPEAKING_LIMIT_MS -> Action.STOP_TTS
        s.busy && s.msSinceActivity > BUSY_LIMIT_MS -> Action.CLEAR_BUSY
        s.listening && s.msSinceActivity > LISTENING_LIMIT_MS -> Action.RESET_VOICE
        else -> Action.NONE
    }

    /** One line for the log, so a stuck state can be recognised later. */
    fun describe(s: Snapshot): String =
        "busy=${s.busy} listening=${s.listening} speaking=${s.speaking} quiet=${s.msSinceActivity}ms"
}
