package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeeklyReportTest {

    private val day = 86_400_000L
    private val now = 1_767_225_600_000L

    @Test fun aWeekWithNothingInItSaysNothing() {
        assertEquals("", WeeklyReport.build(emptyList(), now = now))
        assertEquals("", WeeklyReport.build(listOf(WeeklyReport.Day(now, 0, 0)), now = now))
    }

    @Test fun theNumbersAreAddedUp() {
        val days = listOf(WeeklyReport.Day(now, 3, 1), WeeklyReport.Day(now - day, 2, 0))
        val text = WeeklyReport.build(days, now = now)
        assertTrue(text, text.contains("5"))
        assertTrue(text.contains("1 وقفة"))
    }

    @Test fun theWorstDayIsNamedOnlyWhenItMatters() {
        val calm = listOf(WeeklyReport.Day(now, 1, 0), WeeklyReport.Day(now - day, 1, 1))
        assertTrue(!WeeklyReport.build(calm, now = now).contains("أكتر يوم"))
        val rough = listOf(WeeklyReport.Day(now, 1, 3))
        assertTrue(WeeklyReport.build(rough, now = now).contains("أكتر يوم"))
    }

    @Test fun oldDaysDropOutOfTheWeek() {
        val days = listOf(WeeklyReport.Day(now - 10 * day, 9, 9))
        assertEquals("", WeeklyReport.build(days, now = now))
    }

    @Test fun theTopRoutineIsMentionedWhenKnown() {
        val text = WeeklyReport.build(listOf(WeeklyReport.Day(now, 2, 0)), topRoutine = "رسالة لمحمد", now = now)
        assertTrue(text, text.contains("رسالة لمحمد"))
    }
}
