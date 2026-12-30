package com.youssefhossam.dalil

/**
 * What the settings screen is allowed to say about the service.
 *
 * Three different situations look identical from the outside: running, taken away by the system and coming
 * back, and running on borrowed time because the battery saver will stop it. Saying the wrong one is worse
 * than saying nothing, so the answer is computed here and tested.
 */
object ServiceState {

    enum class Shown { RUNNING, RUNNING_ON_BORROWED_TIME, STOPPED_BUT_WANTED, STOPPED }

    fun of(sessionOn: Boolean, wanted: Boolean, batteryUnrestricted: Boolean): Shown = when {
        sessionOn && batteryUnrestricted -> Shown.RUNNING
        sessionOn -> Shown.RUNNING_ON_BORROWED_TIME
        wanted -> Shown.STOPPED_BUT_WANTED
        else -> Shown.STOPPED
    }

    /** True when the screen should offer the battery exemption. */
    fun offersFix(shown: Shown): Boolean = shown == Shown.RUNNING_ON_BORROWED_TIME
}
