package com.youssefhossam.dalil

/**
 * When to replace a live session before it goes bad.
 *
 * The live session works, then slowly stops: a reply comes back half-said, a tool call is ignored, and the
 * only cure was restarting the app. Nothing in the protocol announces that, so the session is replaced on
 * its own while it is quiet - old enough, or after enough exchanges - instead of waiting for the failure.
 */
object SessionRenewal {

    /** Long enough to be worth keeping, short enough to stay ahead of the rot. */
    const val MAX_AGE_MS = 9 * 60_000L

    /** A session that has answered this many turns has done its work. */
    const val MAX_TURNS = 60

    /**
     * The reason to renew, or null to keep going. Only a quiet session is renewed: replacing it while it is
     * speaking or running a tool is what would cut the user off mid-sentence.
     */
    fun due(ageMs: Long, turns: Int, quiet: Boolean): String? = when {
        !quiet -> null
        ageMs >= MAX_AGE_MS -> "age ${ageMs / 1000}s"
        turns >= MAX_TURNS -> "$turns turns"
        else -> null
    }
}
