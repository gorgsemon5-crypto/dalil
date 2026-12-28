package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Test

class StuckRuleTest {

    @Test fun anUnchangedTreeWithUnchangedPixelsCountsAsStuck() {
        assertEquals(1, StuckRule.next(previous = 0, treeStill = true, silentChange = false))
        assertEquals(4, StuckRule.next(previous = 3, treeStill = true, silentChange = false))
    }

    @Test fun aSilentChangeUnderTheControlDoesNotAddToTheCount() {
        assertEquals(0, StuckRule.next(previous = 0, treeStill = true, silentChange = true))
        assertEquals(3, StuckRule.next(previous = 3, treeStill = true, silentChange = true))
    }

    @Test fun aChangedTreeClearsTheCountEvenWithoutPixels() {
        assertEquals(0, StuckRule.next(previous = 5, treeStill = false, silentChange = false))
        assertEquals(0, StuckRule.next(previous = 5, treeStill = false, silentChange = true))
    }
}
