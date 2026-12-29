package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ActionLogTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun log(cap: Int = 2000) = ActionLog(java.io.File(tmp.newFolder(), "log.tsv"), cap)

    @Test fun aLineSurvivesARestart() {
        val dir = tmp.newFolder()
        val file = java.io.File(dir, "log.tsv")
        ActionLog(file).add(LogEntry(1000, "task", "افتح واتساب", true))
        val reloaded = ActionLog(file).all()
        assertEquals(1, reloaded.size)
        assertEquals("افتح واتساب", reloaded[0].text)
        assertTrue(reloaded[0].ok)
    }

    @Test fun doneAndStoppedAreCountedSeparately() {
        val log = log()
        log.add(LogEntry(1000, "task", "أ", true))
        log.add(LogEntry(2000, "task", "ب", false))
        log.add(LogEntry(3000, "task", "ج", true))
        assertEquals(2 to 1, log.stats(0))
        assertEquals(1 to 0, log.stats(2500))
    }

    @Test fun failuresKeepTheirReason() {
        val log = log()
        log.add(LogEntry(1000, "task", "الخطوة ٢ مش لاقيها، الشاشة اتغيّرت؟", false))
        assertEquals(1, log.recentFailures().size)
        assertTrue(log.recentFailures()[0].text.contains("مش لاقيها"))
    }

    @Test fun theFileCannotGrowForEver() {
        val log = log(cap = 5)
        for (i in 1..12) log.add(LogEntry(i.toLong(), "task", "خطوة $i", true))
        assertEquals(5, log.all().size)
        assertTrue(log.all().last().text.contains("12"))
    }

    @Test fun aTabInTheTextDoesNotBreakTheLine() {
        val log = log()
        log.add(LogEntry(1000, "task", "نص\tفيه تاب", true))
        assertEquals(1, log.all().size)
        assertFalse(log.all()[0].text.contains("\t"))
    }

    @Test fun clearingReallyClears() {
        val log = log()
        log.add(LogEntry(1000, "task", "أ", true))
        assertTrue(log.clear())
        assertTrue(log.all().isEmpty())
    }
}
