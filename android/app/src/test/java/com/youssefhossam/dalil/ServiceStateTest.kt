package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The status line says the truth about the service, including when the battery saver is the risk. */
class ServiceStateTest {

    @Test fun runningAndExemptIsJustRunning() {
        assertEquals(ServiceState.Shown.RUNNING, ServiceState.of(sessionOn = true, wanted = true, batteryUnrestricted = true))
        assertFalse(ServiceState.offersFix(ServiceState.Shown.RUNNING))
    }

    @Test fun runningWithoutTheExemptionIsOnBorrowedTime() {
        val shown = ServiceState.of(sessionOn = true, wanted = true, batteryUnrestricted = false)
        assertEquals(ServiceState.Shown.RUNNING_ON_BORROWED_TIME, shown)
        assertTrue(ServiceState.offersFix(shown))
    }

    @Test fun stoppedWhileWantedIsTheSystemsDoing() {
        assertEquals(ServiceState.Shown.STOPPED_BUT_WANTED, ServiceState.of(sessionOn = false, wanted = true, batteryUnrestricted = false))
    }

    @Test fun stoppedBecauseTheUserStoppedIt() {
        assertEquals(ServiceState.Shown.STOPPED, ServiceState.of(sessionOn = false, wanted = false, batteryUnrestricted = true))
    }

    @Test fun aStoppedServiceOffersToStartItAgain() {
        assertEquals(ServiceState.Fix.START, ServiceState.fixFor(ServiceState.Shown.STOPPED))
        assertEquals(ServiceState.Fix.START, ServiceState.fixFor(ServiceState.Shown.STOPPED_BUT_WANTED))
    }

    @Test fun onlyBorrowedTimeOffersTheBatteryFix() {
        assertEquals(ServiceState.Fix.BATTERY, ServiceState.fixFor(ServiceState.Shown.RUNNING_ON_BORROWED_TIME))
        assertEquals(ServiceState.Fix.NONE, ServiceState.fixFor(ServiceState.Shown.RUNNING))
    }
}
