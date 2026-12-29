package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A live session is replaced on its own before it goes bad, and never while it is being used. */
class SessionRenewalTest {

    @Test fun aYoungQuietSessionIsLeftAlone() {
        assertNull(SessionRenewal.due(ageMs = 60_000, turns = 3, quiet = true))
    }

    @Test fun anOldSessionIsReplaced() {
        assertEquals("age 540s", SessionRenewal.due(SessionRenewal.MAX_AGE_MS, 3, quiet = true))
    }

    @Test fun aSessionThatAnsweredManyTurnsIsReplaced() {
        assertEquals("60 turns", SessionRenewal.due(60_000, SessionRenewal.MAX_TURNS, quiet = true))
    }

    @Test fun aSessionInUseIsNeverReplaced() {
        assertNull(SessionRenewal.due(SessionRenewal.MAX_AGE_MS * 3, SessionRenewal.MAX_TURNS * 2, quiet = false))
    }
}
