package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StepNormalizerTest {

    private fun click(at: Long, label: String, pkg: String = "com.whatsapp", id: String = "", actionable: Boolean = true) =
        RecordedEvent(at = at, kind = RecordedEvent.Kind.CLICK, pkg = pkg, viewId = id, label = label, actionable = actionable)

    @Test
    fun openingAnAppIsOneStepNotAWindowEvent() {
        val steps = StepNormalizer.fromEvents(
            listOf(
                RecordedEvent(0, RecordedEvent.Kind.WINDOW, pkg = "com.whatsapp"),
                RecordedEvent(1, RecordedEvent.Kind.WINDOW, pkg = "com.whatsapp"),
                click(900, "محمد", id = "com.whatsapp:id/contact"),
            ),
        )
        assertEquals(2, steps.size)
        assertEquals("open", steps[0].role)
        assertEquals("com.whatsapp", steps[0].pkg)
        assertTrue(steps[0].goal.startsWith("افتح"))
    }

    @Test
    fun theSameTapTwiceIsOneTap() {
        val steps = StepNormalizer.fromEvents(
            listOf(
                click(1000, "إرسال", id = "send"),
                click(1050, "إرسال", id = "send"),
                click(1400, "رجوع", id = "back"),
            ),
        )
        assertEquals(2, steps.size)
    }

    @Test
    fun aTapOnALabelThatDoesNothingIsNotAStep() {
        val steps = StepNormalizer.fromEvents(listOf(click(1000, "عنوان المحادثة", actionable = false)))
        assertTrue(steps.isEmpty())
    }

    @Test
    fun aScrollThatRevealsNothingIsNotAStep() {
        val nothing = RecordedEvent(1000, RecordedEvent.Kind.SCROLL, revealsNewContent = false)
        val something = RecordedEvent(2000, RecordedEvent.Kind.SCROLL, revealsNewContent = true)
        assertEquals(1, StepNormalizer.fromEvents(listOf(nothing, something)).size)
    }

    @Test
    fun aPasswordFieldIsKeptAsABlockedStepAndTheTypedValueIsNeverStored() {
        val steps = StepNormalizer.fromEvents(
            listOf(
                RecordedEvent(
                    1000, RecordedEvent.Kind.TEXT, pkg = "com.app",
                    viewId = "password", password = true, typed = "hunter2",
                ),
            ),
        )
        assertEquals(1, steps.size)
        assertTrue(steps[0].blocked)
        assertEquals("", steps[0].input)
        assertFalse(steps[0].goal.contains("hunter2"))
    }

    @Test
    fun aBankingAppBecomesAHandItBackStep() {
        val steps = StepNormalizer.fromEvents(listOf(click(1000, "تحويل", pkg = "com.bank.misr")))
        assertEquals(1, steps.size)
        assertTrue(steps[0].blocked)
        assertTrue(steps[0].goal.contains("سيبها"))
    }

    @Test
    fun aSendButtonIsFlaggedAsNeedingAYes() {
        val send = StepNormalizer.fromEvents(listOf(click(1000, "إرسال", id = "com.whatsapp:id/send")))
        val back = StepNormalizer.fromEvents(listOf(click(1000, "رجوع", id = "back")))
        assertTrue(send[0].needsConfirm)
        assertFalse(back[0].needsConfirm)
    }

    @Test
    fun typedTextBecomesTheStepInputAndTheGoalIsReadable() {
        val steps = StepNormalizer.fromEvents(
            listOf(
                RecordedEvent(
                    1000, RecordedEvent.Kind.TEXT, viewId = "com.whatsapp:id/entry",
                    label = "اكتب رسالة", typed = "هتأخر نص ساعة",
                ),
            ),
        )
        assertEquals("هتأخر نص ساعة", steps[0].input)
        assertTrue(steps[0].goal.startsWith("اكتب:"))
    }
}
