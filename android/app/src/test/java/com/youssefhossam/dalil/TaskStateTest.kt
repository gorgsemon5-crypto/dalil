package com.youssefhossam.dalil

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** A task must survive the app being killed, so its state is tested as a file, not as an object. */
class TaskStateTest {

    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = File.createTempFile("tasks", "").let { it.delete(); it.mkdirs(); it }
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun task(vararg goals: String) = TaskState(
        id = "t1",
        request = "افتح واتساب ورد على محمد واعملي منبه",
        points = goals.map { TaskState.Point(it) }.toMutableList(),
    )

    @Test
    fun aLongRequestKeepsItsPointsInOrder() {
        val t = task("افتح واتساب", "لاقي آخر رسالة من محمد", "رد عليه", "افتح المنبه")
        assertEquals(4, t.points.size)
        assertEquals(0, t.done)
        assertEquals(4, t.remaining.size)
    }

    @Test
    fun finishingAPointMovesTheCounter() {
        val t = task("أ", "ب", "ج")
        t.start(0)
        t.finish(0)
        assertEquals(1, t.done)
        assertEquals(2, t.remaining.size)
        assertFalse(t.isFinished)
    }

    @Test
    fun finishingEveryPointFinishesTheTask() {
        val t = task("أ", "ب")
        t.start(0); t.finish(0)
        t.start(1); t.finish(1)
        assertTrue(t.isFinished)
        assertEquals(TaskState.Status.DONE, t.status)
    }

    @Test
    fun skippingCountsAsDoneSoTheTaskCanEnd() {
        val t = task("أ", "ب")
        t.skip(0, "already open")
        t.finish(1)
        assertTrue(t.isFinished)
        assertEquals(2, t.done)
    }

    @Test
    fun theSummarySaysWhatIsDoneAndWhatIsLeft() {
        val t = task("افتح واتساب", "لاقي محمد", "رد عليه")
        t.start(0); t.finish(0)
        t.start(1)
        val s = t.summary()
        assertTrue(s.contains("1"))
        assertTrue(s.contains("لاقي محمد"))
        assertTrue(s.contains("رد عليه"))
    }

    @Test
    fun theResumeLineNamesWhereItStopped() {
        val t = task("افتح واتساب", "لاقي محمد", "رد عليه")
        t.start(0); t.finish(0)
        t.start(1)
        val line = t.resumeLine()
        assertTrue(line.contains("كنت بعمل"))
        assertTrue(line.contains("افتح واتساب"))
        assertTrue(line.contains("أكمّل؟"))
    }

    @Test
    fun aTaskSurvivesBeingWrittenAndReadBack() {
        val t = task("أ", "ب", "ج")
        t.start(0); t.finish(0, "done")
        t.start(1); t.fail(1, "element gone")
        assertTrue(t.save(dir))

        val back = TaskState.load(File(dir, "t1.task"))
        assertNotNull(back)
        assertEquals("افتح واتساب ورد على محمد واعملي منبه", back!!.request)
        assertEquals(3, back.points.size)
        assertEquals(TaskState.PointStatus.DONE, back.points[0].status)
        assertEquals(TaskState.PointStatus.FAILED, back.points[1].status)
        assertEquals("element gone", back.points[1].note)
        assertEquals(TaskState.PointStatus.PENDING, back.points[2].status)
    }

    @Test
    fun unfinishedTasksAreOfferedBackAfterARestart() {
        task("أ").also { it.start(0); it.save(dir) }
        TaskState("t2", "خلصت خلاص", mutableListOf(TaskState.Point("أ", TaskState.PointStatus.DONE)),
            TaskState.Status.DONE).save(dir)
        val open = TaskState.unfinished(dir)
        assertEquals(1, open.size)
        assertEquals("t1", open[0].id)
    }

    @Test
    fun aCorruptFileReadsAsNothingInsteadOfCrashing() {
        File(dir, "bad.task").writeText("garbage\npoint\tNOT_A_STATUS\t\t\n")
        val loaded = TaskState.load(File(dir, "bad.task"))
        assertNotNull(loaded)
        assertEquals(TaskState.PointStatus.PENDING, loaded!!.points[0].status)
        assertNull(TaskState.load(File(dir, "missing.task")))
    }

    @Test
    fun tabsAndNewlinesInTheRequestDoNotBreakTheFile() {
        val t = TaskState("t3", "سطر\nجديد\tبتاب", mutableListOf(TaskState.Point("أ")))
        t.save(dir)
        val back = TaskState.load(File(dir, "t3.task"))!!
        assertTrue(back.request.contains("سطر"))
        assertEquals(1, back.points.size)
    }
}
