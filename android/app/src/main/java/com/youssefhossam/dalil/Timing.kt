package com.youssefhossam.dalil

import android.os.SystemClock

/**
 * One timing vocabulary for every turn, so a number in the log can be compared with a number in
 * docs/performance.md. Marks are milliseconds from the start of the current turn.
 */
internal object Timing {
    private val marks = LinkedHashMap<String, Long>()

    /** The last command that ran with no model at all, in milliseconds, or -1 before the first one. */
    @Volatile
    var lastInstantMs: Long = -1L
        private set

    fun noteInstant(ms: Long) {
        lastInstantMs = ms
    }

    /** When the recogniser gave us the user's last word, for the whole turn's latency. */
    @Volatile
    var heardAt: Long = 0L
        private set

    /** The whole turn: last word heard → the action actually ran, in milliseconds, or -1. */
    @Volatile
    var lastTurnMs: Long = -1L
        private set

    fun heard() {
        heardAt = SystemClock.uptimeMillis()
    }

    fun noteTurn(now: Long = SystemClock.uptimeMillis()) {
        if (heardAt == 0L) return
        lastTurnMs = (now - heardAt).coerceAtLeast(0L)
        heardAt = 0L
    }
    private var started = 0L

    fun begin() {
        marks.clear()
        started = SystemClock.uptimeMillis()
    }

    fun mark(name: String) {
        if (started == 0L) started = SystemClock.uptimeMillis()
        if (name !in marks) marks[name] = SystemClock.uptimeMillis() - started
    }

    fun value(name: String): Long = marks[name] ?: -1L

    /** `look=120 first_text=430 first_act=610 done=2400`, in the order the marks happened. */
    fun summary(): String = marks.entries.joinToString(" ") { "${it.key}=${it.value}" }

    fun clear() {
        marks.clear()
        started = 0L
    }
}
