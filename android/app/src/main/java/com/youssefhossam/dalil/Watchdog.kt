package com.youssefhossam.dalil

/**
 * Time limits that keep a heavy request from hanging the assistant forever.
 *
 * A provider stream that stops sending used to leave the task busy with no way back except restarting
 * the app. These limits turn that into a cancelled turn, a spoken line, and an idle assistant.
 */
object Watchdog {
    /** One model turn: long enough for a slow model with tools, short enough to notice a stall. */
    const val TURN_TIMEOUT_MS = 45_000L

    /** The whole task, however many turns it takes. */
    const val TASK_TIMEOUT_MS = 180_000L

    fun turnExpired(startedAt: Long, now: Long): Boolean = now - startedAt >= TURN_TIMEOUT_MS

    fun taskExpired(startedAt: Long, now: Long): Boolean = now - startedAt >= TASK_TIMEOUT_MS
}
