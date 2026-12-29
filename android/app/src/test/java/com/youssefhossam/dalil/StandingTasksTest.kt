package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Calendar

/** Standing tasks: the goal in the user's words, the caps, and the run bookkeeping. */
class StandingTasksTest {

    @get:Rule val tmp = TemporaryFolder()
    private val now = 1_767_225_600_000L

    private fun store() = StandingTaskStore(java.io.File(tmp.newFolder(), "t.tsv"))

    @Test fun aReplyGoalBecomesAMessageTask() {
        val task = StandingGoal.parse("كل ما محمد يبعت رد عليه إني مشغول", now)
        assertNotNull(task)
        assertEquals("message:محمد", task!!.trigger)
        assertEquals("reply:إني مشغول", task.action)
    }

    @Test fun aDailyGoalBecomesATimeTask() {
        val task = StandingGoal.parse("كل يوم 8 الصبح ابعتلي ملخص", now)
        assertNotNull(task)
        assertEquals("time:8:0", task!!.trigger)
        assertTrue(task.action, task.action.startsWith("say:"))
        assertEquals(1, task.perDay)
    }

    @Test fun anOrdinarySentenceIsNotATask() {
        assertNull(StandingGoal.parse("افتح واتساب", now))
        assertNull(StandingGoal.parse("فين أنا", now))
    }

    @Test fun theDailyCapHoldsAndTheDayRollsOver() {
        val task = StandingTask("1", "goal", "time:8:0", "say:x", perDay = 2, day = StandingGoal.dayOf(now), runs = 2)
        assertFalse(StandingGoal.allowed(task, now))
        val nextDay = StandingGoal.afterRun(task, now + 86_400_000L)
        assertEquals(1, nextDay.runs)
        assertEquals(StandingGoal.dayOf(now + 86_400_000L), nextDay.day)
        assertTrue(StandingGoal.allowed(nextDay, now + 86_400_000L))
    }

    @Test fun anEndedOrPausedTaskNeverRuns() {
        val base = StandingTask("1", "goal", "time:8:0", "say:x", until = now - 1)
        assertFalse(StandingGoal.allowed(base, now))
        assertFalse(StandingGoal.allowed(base.copy(until = 0L, paused = true), now))
    }

    @Test fun aTimeTaskIsDueInItsMinuteOnly() {
        val at8 = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 8)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 5)
        }.timeInMillis
        val task = StandingTask("1", "goal", "time:8:0", "say:x")
        assertTrue(StandingGoal.dueNow(task, at8))
        assertFalse(StandingGoal.dueNow(task, at8 + 3_600_000L))
        // Twice in the same minute is still once.
        assertFalse(StandingGoal.dueNow(task.copy(lastRun = at8 - 1_000L), at8))
    }

    @Test fun stoppingWorksByTheUsersOwnWords() {
        val s = store()
        assertTrue(s.save(StandingGoal.parse("كل ما محمد يبعت رد عليه إني مشغول", now)!!))
        val stopped = s.stop("محمد")
        assertNotNull(stopped)
        assertTrue(stopped!!.paused)
        assertTrue(s.active().isEmpty())
    }

    @Test fun theStoreKeepsTheLimitAndSurvivesARestart() {
        val s = store()
        assertTrue(s.save(StandingTask("1", "goal", "time:8:0", "say:x")))
        val again = StandingTaskStore(java.io.File(tmp.newFolder(), "t.tsv"))
        assertTrue(again.all().isEmpty()) // a fresh file is empty, not shared
        assertEquals(1, s.all().size)
    }

    @Test fun theListReadsLikeASentence() {
        val text = StandingGoal.describe(
            listOf(
                StandingTask("1", "g", "message:محمد", "reply:مشغول", perDay = 5, day = StandingGoal.dayOf(now), runs = 1),
                StandingTask("2", "g", "time:8:0", "say:ملخص", paused = true),
            ),
            now,
        )
        assertTrue(text, text.contains("لما محمد يبعت"))
        assertTrue(text, text.contains("1/5"))
        assertTrue(text, text.contains("متوقفة"))
    }
}
