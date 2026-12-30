package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** The alarm for a reminder lands on the next time that clock shows, and rolls to tomorrow when past. */
class ReminderAlarmTest {

    private fun at(hour: Int, minute: Int): Long = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 30, hour, minute, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test fun laterToday() {
        val next = ReminderAlarm.nextOccurrence(20, 0, at(15, 0))
        val cal = Calendar.getInstance().apply { timeInMillis = next }
        assertEquals(20, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, cal.get(Calendar.DAY_OF_MONTH))
    }

    @Test fun alreadyPassedRollsToTomorrow() {
        val next = ReminderAlarm.nextOccurrence(8, 0, at(15, 0))
        val cal = Calendar.getInstance().apply { timeInMillis = next }
        assertEquals(31, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, cal.get(Calendar.HOUR_OF_DAY))
    }

    @Test fun theNextOccurrenceIsAlwaysInTheFuture() {
        val now = at(9, 30)
        assertTrue(ReminderAlarm.nextOccurrence(9, 30, now) > now)
    }
}
