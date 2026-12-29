package com.youssefhossam.dalil

import kotlinx.coroutines.delay

/**
 * Plays a routine back: fixed steps, no planner, and every step checked before it runs.
 *
 * The rules it enforces are the ones a learned script needs to be safe on a real phone: the blanks are
 * filled in before the first step rather than in the middle, nothing is ever tapped by coordinate, a step
 * that cannot be found stops the whole run with the step number, a tie between two look-alike controls
 * stops too, and anything that sends, calls, pays or deletes waits for a yes — every time, not once.
 */
class RoutineRunner(
    private val act: (RoutineStep, SnapItem) -> Boolean,
    private val observe: () -> Snap,
    private val confirm: (String) -> Boolean,
    private val ask: (String) -> String = { "" },
    private val scroll: () -> Boolean = { false },
    private val guard: StepGuard = StepGuard(),
    private val log: (String) -> Unit = {},
    private val pause: Long = PAUSE,
) {

    data class Outcome(val ok: Boolean, val done: Int, val total: Int, val said: String)

    private val values = LinkedHashMap<String, String>()

    suspend fun run(routine: Routine): Outcome {
        guard.start()
        if (routine.steps.isEmpty()) return Outcome(false, 0, 0, "الروتين ده مفيهوش خطوات")
        if (guard.isCancelled) return Outcome(false, 0, routine.steps.size, "اتلغى")

        for (name in routine.placeholders()) {
            val answer = ask(name).trim()
            if (answer.isEmpty()) return Outcome(false, 0, routine.steps.size, "محتاج أعرف: $name")
            values[name] = answer
        }

        var done = 0
        for ((index, raw) in routine.steps.withIndex()) {
            if (guard.isCancelled) return Outcome(false, done, routine.steps.size, "اتلغى في الخطوة ${index + 1}")
            val step = fill(raw)
            val gate = guard.beginStep()
            if (!gate.allowed) {
                return Outcome(false, done, routine.steps.size, "وقفت عند الخطوة ${index + 1}: ${gate.reason}")
            }

            if (step.blocked) {
                return Outcome(false, done, routine.steps.size, "الخطوة ${index + 1} محتاجة إيدك: ${step.goal}")
            }
            if (routine.askBeforeSend && step.needsConfirm) {
                val yes = confirm("أكمّل «${routine.name}»؟ الخطوة ${index + 1}: ${step.goal}")
                if (!yes) return Outcome(false, done, routine.steps.size, "وقفت قبل الخطوة ${index + 1}")
            }

            if (step.role == "open") {
                done++
                continue
            }
            if (step.role == "scroll") {
                scroll()
                delay(pause)
                done++
                continue
            }

            var match = RoutineMatcher.find(step, observe())
            if (!match.ok && !match.ambiguous) {
                // Not on screen: one scroll, because the field is often just below the fold.
                log("step ${index + 1} not found, scrolling once")
                scroll()
                delay(pause)
                match = RoutineMatcher.find(step, observe())
            }
            if (match.ambiguous) {
                return Outcome(
                    false, done, routine.steps.size,
                    "الخطوة ${index + 1}: فيه أكتر من عنصر بيطابق «${step.goal}»، مش هدوس لوحدي",
                )
            }
            val hit = match.hit
                ?: return Outcome(false, done, routine.steps.size, "الخطوة ${index + 1} مش لاقيها، الشاشة اتغيّرت؟")

            val worked = runCatching { act(step, hit.item) }.getOrElse { false }
            delay(pause)
            if (!worked) {
                val retry = guard.attempt("act:${step.goal}", "s${observe().hash()}")
                if (!retry.allowed) {
                    return Outcome(false, done, routine.steps.size, "الخطوة ${index + 1} فشلت: ${retry.reason}")
                }
                val again = runCatching { act(step, hit.item) }.getOrElse { false }
                if (!again) {
                    return Outcome(false, done, routine.steps.size, "الخطوة ${index + 1} فشلت مرتين، وقفت")
                }
            }
            done++
            log("step ${index + 1} ok: ${step.goal}")
        }
        return Outcome(true, done, routine.steps.size, "خلص «${routine.name}» (${done} خطوة)")
    }

    /** Puts the user's answers into the step's text just before it runs. */
    private fun fill(step: RoutineStep): RoutineStep {
        if (step.input.isBlank() || values.isEmpty()) return step
        var text = step.input
        for ((name, value) in values) text = text.replace("{{$name}}", value)
        return step.copy(input = text, goal = if (step.goal.startsWith("اكتب")) "اكتب: ${text.take(40)}" else step.goal)
    }

    companion object {
        const val PAUSE = 250L
    }
}
