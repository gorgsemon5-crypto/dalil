package com.youssefhossam.dalil

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResultNotifierTest {

    @Test fun theScreenIsOffSoANotificationIsTheOnlyWay() {
        assertTrue(ResultNotifier.shouldNotify(screenOn = false, appInFront = false))
    }

    @Test fun theAppIsBehindAnotherApp() {
        assertTrue(ResultNotifier.shouldNotify(screenOn = true, appInFront = false))
    }

    @Test fun theUserIsLookingAtTheCardSoNoNotification() {
        assertFalse(ResultNotifier.shouldNotify(screenOn = true, appInFront = true))
    }
}
