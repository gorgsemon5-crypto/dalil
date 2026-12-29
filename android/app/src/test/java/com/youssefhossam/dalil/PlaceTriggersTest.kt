package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlaceTriggersTest {

    @get:Rule val tmp = TemporaryFolder()

    private val home = PlaceWatch(id = "home", label = "البيت", lat = 30.7865, lon = 31.0004, action = "torch off")
    private val day = 86_400_000L

    private fun store() = PlaceTriggers(java.io.File(tmp.newFolder(), "places.tsv"))

    @Test fun theDistanceIsMetresNotKilometres() {
        assertEquals(0.0, PlaceTriggers.distanceM(30.7865, 31.0004, 30.7865, 31.0004), 1.0)
        val near = PlaceTriggers.distanceM(30.7865, 31.0004, 30.7875, 31.0004)
        assertTrue(near in 100.0..120.0)
    }

    @Test fun arrivingFromOutsideFires() {
        assertTrue(PlaceTriggers.fires(home, 30.7865, 31.0004, 1000))
    }

    @Test fun standingThereDoesNotKeepFiring() {
        assertFalse(PlaceTriggers.fires(home.copy(lastInside = true), 30.7865, 31.0004, 1000))
    }

    @Test fun leavingFiresOnlyWhenAsked() {
        val inside = home.copy(lastInside = true)
        val leaving = inside.copy(onLeave = true, onArrive = false)
        assertFalse(PlaceTriggers.fires(inside, 30.9, 31.2, 1000))
        assertTrue(PlaceTriggers.fires(leaving, 30.9, 31.2, 1000))
    }

    @Test fun onceADayMeansOnceADay() {
        val fired = home.copy(lastFired = 1000, lastInside = false)
        assertFalse(PlaceTriggers.fires(fired, 30.7865, 31.0004, 2000))
        assertTrue(PlaceTriggers.fires(fired, 30.7865, 31.0004, 1000 + day))
    }

    @Test fun theStateIsRememberedAfterTheFix() {
        val after = PlaceTriggers.after(home, 30.7865, 31.0004, 1000)
        assertTrue(after.lastInside)
        assertEquals(1000L, after.lastFired)
    }

    @Test fun aWatchSurvivesARestart() {
        val dir = tmp.newFolder()
        val file = java.io.File(dir, "places.tsv")
        PlaceTriggers(file).save(home)
        assertEquals(home, PlaceTriggers(file).all().single())
    }

    @Test fun deletingAWatchRemovesIt() {
        val store = store()
        store.save(home)
        assertTrue(store.delete("home"))
        assertTrue(store.all().isEmpty())
    }
}
