package com.youssefhossam.dalil

/**
 * The loop that carries a whole request through, one step at a time.
 *
 * It owns no Android code and no model: planning, acting, looking and asking the user all arrive as
 * functions, so the loop itself can be tested with fakes and the real ones can change without touching it.
 * What it does own is the discipline — try, look, check, recover, and stop cleanly when the limits or the
 * user say so.
 *
 * The rules it enforces:
 *  - a step that does nothing on the same screen is never repeated;
 *  - three tries per step, two replans per task, then it stops and says why;
 *  - every wait has a time limit, and a cancel is checked before every action;
 *  - progress is written to [TaskState] after every change, so a kill does not lose the request.
 */
class TaskEngine(
    private val state: TaskState,
    private val guard: StepGuard = StepGuard(),
    private val plan: suspend (TaskState.Point, TaskState) -> List<Step>,
    private val act: suspend (Step) -> StepResult,
    private val observe: suspend () -> Snap,
    private val confirm: suspend (String) -> Boolean,
    private val log: (String) -> Unit = {},
) {

    /** One thing to do on screen, and how we will know it worked. */
    data class Step(
        val goal: String,
        val action: String,
        val target: String = "",
        val input: String = "",
        val expect: String = "",
        /** True when this step sends something to a person or spends money: it stops for a yes first. */
        val needsConfirm: Boolean = false,
    )

    data class StepResult(val ok: Boolean, val note: String = "")

    enum class Ending { DONE, STOPPED, CANCELLED, FAILED }

    data class Outcome(val ending: Ending, val said: String)

    suspend fun run(): Outcome {
        guard.start()
        var last = observe()
        log("task ${state.id} started: ${state.request}")

        for (index in state.points.indices) {
            if (guard.isCancelled) return stop(Ending.CANCELLED)
            val point = state.points[index]
            if (point.status == TaskState.PointStatus.DONE || point.status == TaskState.PointStatus.SKIPPED) continue

            var planned: List<Step> = emptyList()
            var replanned = 0
            var stepIndex = 0

            while (stepIndex < planned.size || planned.isEmpty()) {
                if (guard.isCancelled) return stop(Ending.CANCELLED)
                if (planned.isEmpty()) {
                    val stepGate = guard.beginStep()
                    if (!stepGate.allowed) {
                        state.status = TaskState.Status.BLOCKED
                        state.fail(index, stepGate.reason)
                        return stop(Ending.STOPPED, stepGate.reason)
                    }
                    planned = plan(point, state)
                    if (planned.isEmpty()) {
                        state.fail(index, "no steps were planned for this point")
                        break
                    }
                    log("planned ${planned.size} step(s) for «${point.goal}»")
                    state.start(index)
                }

                val step = planned[stepIndex]
                val attempt = guard.attempt(actionKey(step), "s${last.hash()}")
                if (!attempt.allowed) {
                    val decision = guard.replan(attempt.reason)
                    if (!decision.allowed) {
                        state.status = TaskState.Status.BLOCKED
                        state.fail(index, decision.reason)
                        return stop(Ending.STOPPED, decision.reason)
                    }
                    replanned++
                    log("replan $replanned: ${attempt.reason}")
                    planned = plan(point, state)
                    stepIndex = 0
                    if (planned.isEmpty()) break
                    continue
                }

                if (step.needsConfirm) {
                    val yes = confirm(state.summary() + "\n\n" + step.goal)
                    if (!yes) {
                        state.status = TaskState.Status.PAUSED
                        return stop(Ending.STOPPED, "the user did not confirm: ${step.goal}")
                    }
                }

                val result = runCatching { act(step) }.getOrElse { StepResult(false, it.message ?: it.javaClass.simpleName) }
                val after = observe()
                val delta = last.diffTo(after)
                last = after
                log("step «${step.goal}» -> ${if (result.ok) "ok" else "failed"}: ${result.note} · ${delta.summary()}")

                if (result.ok && looksDone(step, delta)) {
                    stepIndex++
                    continue
                }
                if (delta.nothingHappened()) {
                    // The action changed nothing at all: repeating it is the one thing we never do.
                    val decision = guard.replan("«${step.goal}» changed nothing on screen")
                    if (!decision.allowed) {
                        state.status = TaskState.Status.BLOCKED
                        state.fail(index, decision.reason)
                        return stop(Ending.STOPPED, decision.reason)
                    }
                    replanned++
                    planned = plan(point, state)
                    stepIndex = 0
                    continue
                }
                // It moved something but not what we expected: the loop goes round again and the guard
                // at the top decides. The screen changed, so the same step may run once more; if it keeps
                // changing the screen without finishing, maxAttemptsPerStep stops it. The guard is asked
                // in exactly one place so a retry is never counted twice and never refused as a repeat.
            }

            state.finish(index)
        }

        state.status = TaskState.Status.DONE
        log("task ${state.id} done")
        return Outcome(Ending.DONE, state.summary())
    }

    private fun actionKey(step: Step) = "${step.action}|${step.target}|${step.input}"

    /** A step worked if its own expectation is on screen, or, with no expectation, if the screen moved. */
    private fun looksDone(step: Step, delta: Snap.Delta): Boolean {
        if (step.expect.isBlank()) return !delta.nothingHappened()
        val wanted = ElementMatcher.normalize(step.expect)
        if (wanted.isEmpty()) return !delta.nothingHappened()
        val seen = (delta.appeared + delta.changed.map { it.after })
        return seen.any { ElementMatcher.normalize(it.label).contains(wanted) || ElementMatcher.normalize(it.value).contains(wanted) }
    }

    private fun stop(ending: Ending, said: String = ""): Outcome {
        log("task ${state.id} stopped ($ending): $said")
        return Outcome(ending, said.ifBlank { state.summary() })
    }
}
