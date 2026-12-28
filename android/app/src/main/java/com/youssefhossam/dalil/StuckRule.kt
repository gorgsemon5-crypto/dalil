package com.youssefhossam.dalil

/**
 * How many turns in a row have ended without visible progress. Used only to decide when to look again
 * and when to slow down, so the rule stays deliberately small.
 */
internal object StuckRule {
    /**
     * @param previous the count before this turn
     * @param treeStill the accessibility tree did not change after the action
     * @param silentChange the pixels under the tapped control did change
     */
    fun next(previous: Int, treeStill: Boolean, silentChange: Boolean): Int = when {
        // Something in the tree moved: progress, whatever the pixels say.
        !treeStill -> 0
        // The app drew its change without telling accessibility. It is working, not stuck.
        silentChange -> previous
        else -> previous + 1
    }
}
