package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

/** «فكرني بكرة ٨» is a real moment, not a question back. */
class RemindersTest {

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            set(year, month, day, hour, minute, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test fun tomorrowAtEight() {
        val now = at(2026, Calendar.DECEMBER, 30, 21, 0)
        val when1 = Reminders.at("بكرة 8 الصبح", now)
        assertNotNull(when1)
        val cal = Calendar.getInstance().apply { timeInMillis = when1!! }
        assertEquals(31, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, cal.get(Calendar.HOUR_OF_DAY))
    }

    @Test fun eightInTheEveningIsTonight() {
        val now = at(2026, Calendar.DECEMBER, 30, 15, 0)
        val when1 = Reminders.at("8 بالليل", now)!!
        val cal = Calendar.getInstance().apply { timeInMillis = when1 }
        assertEquals(20, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, cal.get(Calendar.DAY_OF_MONTH))
    }

    @Test fun inTwoHours() {
        val now = at(2026, Calendar.DECEMBER, 30, 15, 0)
        assertEquals(now + 2 * 60 * 60_000L, Reminders.at("بعد ساعتين", now))
    }

    @Test fun halfAnHour() {
        val now = at(2026, Calendar.DECEMBER, 30, 15, 0)
        assertEquals(now + 30 * 60_000L, Reminders.at("بعد نص ساعة", now))
    }

    @Test fun aSentenceWithoutATimeIsNotAReminder() {
        assertNull(Reminders.at("حاجة مهمة", at(2026, Calendar.DECEMBER, 30, 15, 0)))
    }
}
