package com.youssefhossam.dalil

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineRunnerTest {

    private val contact = SnapItem("محمد", viewId = "com.whatsapp:id/contact", role = "Button")
    private val send = SnapItem("إرسال", viewId = "com.whatsapp:id/send", role = "Button")
    private val entry = SnapItem("اكتب رسالة", viewId = "com.whatsapp:id/entry", role = "EditText", editable = true)

    private fun routine(vararg steps: RoutineStep, ask: Boolean = true) =
        Routine(id = "r", name = "رسالة لمحمد", steps = steps.toList(), askBeforeSend = ask)

    private fun runner(
        screen: () -> Snap,
        confirm: Boolean = true,
        ask: (String) -> String = { "" },
        scroll: () -> Boolean = { true },
        acted: MutableList<String> = ArrayList(),
        actResult: (RoutineStep) -> Boolean = { true },
    ) = RoutineRunner(
        act = { step, _ -> acted += step.goal; actResult(step) },
        observe = screen,
        confirm = { confirm },
        ask = ask,
        scroll = scroll,
        pause = 0L,
    )

    @Test
    fun aRoutinePlaysBackStepByStep() = runBlocking {
        val acted = ArrayList<String>()
        val runner = runner(
            screen = { Snap("com.whatsapp", listOf(contact, entry, send)) },
            acted = acted,
        )
        val outcome = runner.run(
            routine(
                RoutineStep("افتح واتساب", pkg = "com.whatsapp", role = "open"),
                RoutineStep("دوس على محمد", viewId = "com.whatsapp:id/contact", label = "محمد", role = "Button"),
                RoutineStep("اكتب", viewId = "com.whatsapp:id/entry", label = "اكتب رسالة", role = "EditText", input = "هتأخر"),
                RoutineStep("دوس إرسال", viewId = "com.whatsapp:id/send", label = "إرسال", role = "Button", needsConfirm = true),
            ),
        )
        assertTrue(outcome.said, outcome.ok)
        assertEquals(4, outcome.done)
        assertEquals(3, acted.size)
    }

    @Test
    fun theSendStepAsksEverySingleTime() = runBlocking {
        var asked = 0
        val runner = RoutineRunner(
            act = { _, _ -> true },
            observe = { Snap("com.whatsapp", listOf(send)) },
            confirm = { asked++; true },
            pause = 0L,
        )
        val r = routine(RoutineStep("دوس إرسال", viewId = "com.whatsapp:id/send", label = "إرسال", role = "Button", needsConfirm = true))
        runner.run(r)
        runner.run(r)
        assertEquals(2, asked)
    }

    @Test
    fun aNoBeforeSendingStopsTheRunRightThere() = runBlocking {
        val acted = ArrayList<String>()
        val runner = runner(screen = { Snap("com.whatsapp", listOf(send)) }, confirm = false, acted = acted)
        val outcome = runner.run(
            routine(RoutineStep("دوس إرسال", viewId = "com.whatsapp:id/send", label = "إرسال", role = "Button", needsConfirm = true)),
        )
        assertFalse(outcome.ok)
        assertEquals(0, outcome.done)
        assertTrue(acted.isEmpty())
        assertTrue(outcome.said.contains("وقفت قبل"))
    }

    @Test
    fun aStepThatIsNotOnScreenScrollsOnceThenStopsAndNamesTheStep() = runBlocking {
        var scrolls = 0
        val runner = runner(
            screen = { Snap("com.whatsapp", listOf(contact)) },
            scroll = { scrolls++; true },
        )
        val outcome = runner.run(
            routine(
                RoutineStep("دوس على محمد", viewId = "com.whatsapp:id/contact", label = "محمد", role = "Button"),
                RoutineStep("دوس إرسال", viewId = "com.whatsapp:id/send", label = "إرسال", role = "Button"),
            ),
        )
        assertFalse(outcome.ok)
        assertEquals(1, scrolls)
        assertEquals(1, outcome.done)
        assertTrue(outcome.said, outcome.said.contains("الخطوة 2"))
    }

    @Test
    fun aBlockedStepHandsThePhoneBackInsteadOfTyping() = runBlocking {
        val acted = ArrayList<String>()
        val runner = runner(screen = { Snap("com.bank", emptyList()) }, acted = acted)
        val outcome = runner.run(
            routine(RoutineStep("خطوة محجوبة: كلمة سر", pkg = "com.bank", blocked = true)),
        )
        assertFalse(outcome.ok)
        assertTrue(acted.isEmpty())
        assertTrue(outcome.said.contains("محتاجة إيدك"))
    }

    @Test
    fun theBlankIsFilledInBeforeTheFirstStepNotInTheMiddle() = runBlocking {
        val typed = ArrayList<String>()
        val runner = RoutineRunner(
            act = { step, _ -> typed += step.input; true },
            observe = { Snap("com.whatsapp", listOf(entry)) },
            confirm = { true },
            ask = { name -> if (name == "المدة") "نص ساعة" else "" },
            pause = 0L,
        )
        val outcome = runner.run(
            routine(RoutineStep("اكتب", viewId = "com.whatsapp:id/entry", label = "اكتب رسالة", role = "EditText", input = "هتأخر {{المدة}}")),
        )
        assertTrue(outcome.ok)
        assertEquals(listOf("هتأخر نص ساعة"), typed)
    }

    @Test
    fun anEmptyAnswerStopsBeforeDoingAnything() = runBlocking {
        val acted = ArrayList<String>()
        val runner = runner(screen = { Snap("com.whatsapp", listOf(entry)) }, ask = { "" }, acted = acted)
        val outcome = runner.run(
            routine(RoutineStep("اكتب", viewId = "com.whatsapp:id/entry", label = "اكتب رسالة", role = "EditText", input = "{{الرسالة}}")),
        )
        assertFalse(outcome.ok)
        assertTrue(acted.isEmpty())
    }

    @Test
    fun aStepThatFailsTwiceStopsTheRoutineInsteadOfRepeatingIt() = runBlocking {
        var calls = 0
        val runner = RoutineRunner(
            act = { _, _ -> calls++; false },
            observe = { Snap("com.whatsapp", listOf(send)) },
            confirm = { true },
            pause = 0L,
        )
        val outcome = runner.run(
            routine(RoutineStep("دوس إرسال", viewId = "com.whatsapp:id/send", label = "إرسال", role = "Button")),
        )
        assertFalse(outcome.ok)
        assertEquals(2, calls)
        assertTrue(outcome.said.contains("فشلت"))
    }

    @Test
    fun aCancelledRunDoesNothingAtAll() = runBlocking {
        val acted = ArrayList<String>()
        val guard = StepGuard()
        guard.cancel()
        val runner = RoutineRunner(
            act = { _, _ -> acted += "x"; true },
            observe = { Snap("com.whatsapp", listOf(send)) },
            confirm = { true },
            guard = guard,
            pause = 0L,
        )
        val outcome = runner.run(routine(RoutineStep("دوس إرسال", viewId = "com.whatsapp:id/send", label = "إرسال")))
        assertFalse(outcome.ok)
        assertTrue(acted.isEmpty())
    }
}
