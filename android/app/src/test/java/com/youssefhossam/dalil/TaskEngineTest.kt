package com.youssefhossam.dalil

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The loop, tested with fakes: no Android, no model, just the discipline it promises. */
class TaskEngineTest {

    private fun task(vararg points: String) = TaskState(
        id = "t",
        request = "طلب",
        points = points.map { TaskState.Point(it) }.toMutableList(),
    )

    private fun screen(n: Int) = Snap("app", listOf(SnapItem("شاشة $n", viewId = "s$n")))

    private fun engine(
        state: TaskState,
        steps: List<TaskEngine.Step>,
        guard: StepGuard = StepGuard(),
        actResult: (TaskEngine.Step) -> TaskEngine.StepResult = { TaskEngine.StepResult(true) },
        confirm: Boolean = true,
        onLog: (String) -> Unit = {},
    ): Pair<TaskEngine, MutableList<String>> {
        val logs = ArrayList<String>()
        var screenNo = 0
        val engine = TaskEngine(
            state = state,
            guard = guard,
            plan = { _, _ -> steps },
            act = { step ->
                screenNo++
                actResult(step)
            },
            observe = { screen(screenNo) },
            confirm = { confirm },
            log = { logs += it; onLog(it) },
        )
        return engine to logs
    }

    @Test
    fun oneStepThatWorksFinishesTheTask() = runBlocking {
        val state = task("افتح الإعدادات")
        val (engine, _) = engine(state, listOf(TaskEngine.Step("افتح الإعدادات", "open", target = "settings")))
        val outcome = engine.run()
        assertEquals(TaskEngine.Ending.DONE, outcome.ending)
        assertEquals(TaskState.Status.DONE, state.status)
        assertEquals(1, state.done)
    }

    @Test
    fun aStepThatChangesNothingIsNeverRepeated() = runBlocking {
        val state = task("دوس إرسال")
        val step = TaskEngine.Step("دوس إرسال", "tap", target = "إرسال")
        val (engine, logs) = engine(
            state,
            listOf(step),
            actResult = { TaskEngine.StepResult(true) },
        )
        // The fake observe never changes the screen, so the diff is always empty.
        val fixedEngine = TaskEngine(
            state = state,
            plan = { _, _ -> listOf(step) },
            act = { TaskEngine.StepResult(true) },
            observe = { Snap("app", listOf(SnapItem("نفس الشاشة", viewId = "same"))) },
            confirm = { true },
            log = { logs += it },
        )
        val outcome = fixedEngine.run()
        assertEquals(TaskEngine.Ending.STOPPED, outcome.ending)
        assertTrue("logs: $logs", logs.any { it.contains("nothing changed") })
        assertEquals(TaskState.Status.BLOCKED, state.status)
    }

    @Test
    fun aSendingStepWaitsForTheUsersYes() = runBlocking {
        val state = task("رد على محمد")
        val step = TaskEngine.Step("رد على محمد", "notif_reply", input = "هتأخر", needsConfirm = true)
        val (engine, _) = engine(state, listOf(step), confirm = false)
        val outcome = engine.run()
        assertEquals(TaskEngine.Ending.STOPPED, outcome.ending)
        assertTrue(outcome.said.contains("did not confirm"))
        assertEquals(TaskState.Status.PAUSED, state.status)
    }

    @Test
    fun aCancelledTaskStopsBeforeDoingAnything() = runBlocking {
        val state = task("أي حاجة")
        val guard = StepGuard()
        guard.cancel()
        val (engine, _) = engine(state, listOf(TaskEngine.Step("أي حاجة", "tap")), guard = guard)
        val outcome = engine.run()
        assertEquals(TaskEngine.Ending.CANCELLED, outcome.ending)
    }

    @Test
    fun everyPointIsFinishedAndCounted() = runBlocking {
        val state = task("افتح واتساب", "رد على محمد")
        val (engine, _) = engine(state, listOf(TaskEngine.Step("خطوة", "tap")))
        val outcome = engine.run()
        assertEquals(TaskEngine.Ending.DONE, outcome.ending)
        assertEquals(2, state.done)
        assertTrue(state.isFinished)
    }

    @Test
    fun aStepThatFailsButMovesTheScreenGetsAnotherTry() = runBlocking {
        val state = task("دوس إرسال")
        var calls = 0
        var n = 0
        val logs = ArrayList<String>()
        val engine = TaskEngine(
            state = state,
            plan = { _, _ -> listOf(TaskEngine.Step("دوس إرسال", "tap", target = "إرسال")) },
            act = { calls++; TaskEngine.StepResult(calls > 1) },
            observe = { n++; Snap("app", listOf(SnapItem("شاشة $n", viewId = "s$n"))) },
            confirm = { true },
            log = { logs += it },
        )
        val outcome = engine.run()
        assertEquals("logs: $logs", TaskEngine.Ending.DONE, outcome.ending)
        assertTrue(calls >= 2)
    }

    @Test
    fun theReplanLimitStopsTheTaskInsteadOfLooping() = runBlocking {
        val state = task("مستحيل")
        var n = 0
        val engine = TaskEngine(
            state = state,
            guard = StepGuard(maxReplans = 2),
            plan = { _, _ -> listOf(TaskEngine.Step("محاولة ${n++}", "tap", target = "x$n")) },
            act = { TaskEngine.StepResult(false, "no") },
            observe = { Snap("app", listOf(SnapItem("ثابت", viewId = "same"))) },
            confirm = { true },
        )
        val outcome = engine.run()
        assertEquals(TaskEngine.Ending.STOPPED, outcome.ending)
        assertTrue("said: ${outcome.said}", outcome.said.isNotBlank())
    }

    @Test
    fun anExceptionInsideAStepDoesNotEscapeTheLoop() = runBlocking {
        val state = task("تطبيق واقع")
        val engine = TaskEngine(
            state = state,
            plan = { _, _ -> listOf(TaskEngine.Step("دوس", "tap")) },
            act = { throw IllegalStateException("boom") },
            observe = { Snap("app", listOf(SnapItem("x", viewId = "x"))) },
            confirm = { true },
        )
        val outcome = engine.run()
        // It stops, but it stops with an answer instead of crashing the app.
        assertTrue(outcome.ending == TaskEngine.Ending.STOPPED || outcome.ending == TaskEngine.Ending.FAILED)
    }
}
