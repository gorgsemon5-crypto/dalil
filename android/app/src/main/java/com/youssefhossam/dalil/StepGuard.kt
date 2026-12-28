package com.youssefhossam.dalil

/**
 * The hard limits around one task: how many times a step may be tried, how many replans are allowed,
 * how long the whole thing may take, and a refusal to repeat an action that already did nothing.
 *
 * It exists so the rules live in one tested place instead of being scattered through the engine, and so
 * a task can never hang: every question here is answered immediately with a reason that goes to the log.
 * Pure Kotlin — no Android, no clock of its own — so the limits are unit tested without a device.
 */
class StepGuard(
    private val maxAttemptsPerStep: Int = 3,
    private val maxReplans: Int = 2,
    private val maxSteps: Int = 40,
    private val maxMillis: Long = 5 * 60_000L,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {

    enum class Verdict { GO, REPEAT, STEP_ATTEMPTS, REPLANS, STEPS, TIME, CANCELLED }

    data class Decision(val verdict: Verdict, val reason: String) {
        val allowed: Boolean get() = verdict == Verdict.GO
    }

    private var startedAt = 0L
    private var steps = 0
    private var attemptsThisStep = 0
    private var replans = 0
    private var cancelled = false
    private val seen = HashSet<String>()

    val isCancelled: Boolean get() = cancelled

    fun start(now: Long = clock()) {
        startedAt = now
    }

    fun elapsedMs(now: Long = clock()): Long = if (startedAt == 0L) 0L else now - startedAt

    /** Stops everything: the engine checks this before every action and every network call. */
    fun cancel() {
        cancelled = true
    }

    fun beginStep(): Decision {
        if (cancelled) return Decision(Verdict.CANCELLED, "the user stopped the task")
        if (steps >= maxSteps) return Decision(Verdict.STEPS, "hit the $maxSteps step limit")
        if (startedAt != 0L && elapsedMs() > maxMillis) {
            return Decision(Verdict.TIME, "hit the ${maxMillis / 1000}s time limit")
        }
        steps++
        attemptsThisStep = 0
        return Decision(Verdict.GO, "step $steps")
    }

    /**
     * Asks whether this action may run on this screen. The same action on a screen that has not changed
     * since it last ran is refused: it did nothing the first time and would do nothing again.
     */
    fun attempt(actionKey: String, screenHash: String): Decision {
        if (cancelled) return Decision(Verdict.CANCELLED, "the user stopped the task")
        if (startedAt != 0L && elapsedMs() > maxMillis) {
            return Decision(Verdict.TIME, "hit the ${maxMillis / 1000}s time limit")
        }
        if (attemptsThisStep >= maxAttemptsPerStep) {
            return Decision(Verdict.STEP_ATTEMPTS, "gave this step $maxAttemptsPerStep tries")
        }
        val key = "$screenHash|$actionKey"
        if (!seen.add(key)) {
            return Decision(Verdict.REPEAT, "already tried «$actionKey» on this exact screen and nothing changed")
        }
        attemptsThisStep++
        return Decision(Verdict.GO, "attempt $attemptsThisStep")
    }

    /** A step succeeded: the same action becomes legal again on a different screen. */
    fun stepDone() {
        attemptsThisStep = 0
    }

    fun replan(reason: String): Decision {
        if (cancelled) return Decision(Verdict.CANCELLED, "the user stopped the task")
        if (replans >= maxReplans) return Decision(Verdict.REPLANS, "already replanned $maxReplans times: $reason")
        replans++
        attemptsThisStep = 0
        return Decision(Verdict.GO, "replan $replans: $reason")
    }

    val stepsTaken: Int get() = steps
    val replansTaken: Int get() = replans
}
