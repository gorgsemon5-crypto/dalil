package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DayRoutinesTest {

    private val day = 86_400_000L

    private fun at(hour: Int, dayOffset: Long = 0): Long =
        java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.JANUARY, 10, hour, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis + dayOffset * day

    @Test fun aMorningLineIsDueInTheMorning() {
        assertEquals(DayRoutines.Kind.MORNING, DayRoutines.due(at(8), lastMorning = 0, lastNight = 0))
        assertEquals(DayRoutines.Kind.MORNING, DayRoutines.due(at(10), lastMorning = 0, lastNight = 0))
    }

    @Test fun theAfternoonIsNotMorningAnyMore() {
        assertNull(DayRoutines.due(at(14), lastMorning = 0, lastNight = 0))
    }

    @Test fun aNightLineIsDueLate() {
        assertEquals(DayRoutines.Kind.NIGHT, DayRoutines.due(at(22), lastMorning = 0, lastNight = 0))
    }

    @Test fun onceADayMeansOnceADay() {
        assertNull(DayRoutines.due(at(9), lastMorning = at(8), lastNight = 0))
        assertEquals(DayRoutines.Kind.MORNING, DayRoutines.due(at(9, 1), lastMorning = at(8), lastNight = 0))
    }

    @Test fun theMorningLineIsShortWhenNothingIsHappening() {
        val text = DayRoutines.morning("")
        assertTrue(text.contains("صباح الخير"))
        assertTrue(text.length < 60)
    }

    @Test fun theNightLineCountsTheDay() {
        val text = DayRoutines.night(done = 2, stuck = 1)
        assertTrue(text, text.contains("2"))
        assertTrue(text.contains("1"))
    }

    @Test fun aQuietNightSaysSo() {
        assertTrue(DayRoutines.night(0, 0).contains("هادي"))
    }
}
