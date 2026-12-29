package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StudyModeTest {

    @get:Rule val tmp = TemporaryFolder()
    private val now = 1_767_225_600_000L
    private val minute = 60_000L

    private fun store() = StudyMode(java.io.File(tmp.newFolder(), "study.txt"))

    @Test fun aSessionRunsForItsMinutes() {
        val s = store()
        s.start(now, 25)
        assertTrue(s.active(now + 5 * minute))
        assertFalse(s.active(now + 26 * minute))
        assertEquals(20, s.remainingMinutes(now + 5 * minute))
    }

    @Test fun stoppingEndsItEarly() {
        val s = store()
        s.start(now, 25)
        assertTrue(s.stop() != null)
        assertFalse(s.active(now + minute))
    }

    @Test fun theMinutesAreSane() {
        val s = store()
        assertEquals(5, s.start(now, 1).minutes)
        assertEquals(180, s.start(now, 900).minutes)
    }

    @Test fun theSentenceStartsASession() {
        assertEquals(25, StudyMode.parse("ذاكرة ٢٥ دقيقة"))
        assertEquals(40, StudyMode.parse("مذاكرة 40 دقيقة"))
        assertEquals(25, StudyMode.parse("ذاكرة"))
        assertNull(StudyMode.parse("افتح واتساب"))
    }

    @Test fun stoppingIsRecognised() {
        assertTrue(StudyMode.isStop("خلص المذاكرة"))
        assertTrue(StudyMode.isStop("وقف المذاكرة"))
        assertFalse(StudyMode.isStop("ذاكرة ٢٥ دقيقة"))
    }

    @Test fun theEndingLineSaysTheLength() {
        assertTrue(store().finishedLine(StudySession(now, 30)).contains("30"))
    }
}
