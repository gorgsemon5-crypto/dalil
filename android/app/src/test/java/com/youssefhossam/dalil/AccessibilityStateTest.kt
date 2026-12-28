package com.youssefhossam.dalil

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The setup screen must stop asking for accessibility the moment the user turns it on, and it must not
 * be fooled by the short form the system writes or by letter case.
 */
class AccessibilityStateTest {
    private val pkg = "com.youssefhossam.dalil"
    private val full = "$pkg/$pkg.AgentService"

    @Test
    fun theFullComponentNameMatches() {
        assertTrue(AccessibilityState.matches("$pkg/$pkg.AgentService", full))
    }

    @Test
    fun theShortFormMatches() {
        assertTrue(AccessibilityState.matches("$pkg/.AgentService", full))
        assertTrue(AccessibilityState.matches(full, "$pkg/.AgentService"))
    }

    @Test
    fun letterCaseDoesNotMatter() {
        assertTrue(AccessibilityState.matches("COM.YoussefHossam.Dalil/.agentservice", full))
    }

    @Test
    fun otherServicesInTheListDoNotHideOurs() {
        val list = "com.android.talkback/com.android.talkback.TalkBackService:$pkg/.AgentService:com.other/.Other"
        assertTrue(AccessibilityState.matches(list, full))
    }

    @Test
    fun aDifferentPackageIsNotOurs() {
        assertFalse(AccessibilityState.matches("com.other.app/com.other.app.AgentService", full))
        assertFalse(AccessibilityState.matches("$pkg/$pkg.OtherService", full))
    }

    @Test
    fun nothingEnabledIsFalse() {
        assertFalse(AccessibilityState.matches(null, full))
        assertFalse(AccessibilityState.matches("", full))
        assertFalse(AccessibilityState.matches("   ", full))
    }

    @Test
    fun aMalformedEntryIsIgnored() {
        assertFalse(AccessibilityState.matches("$pkg/", full))
        assertFalse(AccessibilityState.matches("nonsense", full))
    }
}
