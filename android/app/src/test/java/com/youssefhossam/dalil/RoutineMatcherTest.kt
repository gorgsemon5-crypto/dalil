package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineMatcherTest {

    private fun step(
        label: String = "",
        viewId: String = "",
        role: String = "",
        path: String = "",
    ) = RoutineStep(goal = "دوس", pkg = "com.whatsapp", viewId = viewId, label = label, role = role, path = path)

    private fun screen(vararg items: SnapItem) = Snap("com.whatsapp", items.toList())

    @Test
    fun theSameIdOnAScreenThatMovedStillMatches() {
        val result = RoutineMatcher.find(
            step(label = "إرسال", viewId = "com.whatsapp:id/send"),
            screen(SnapItem("إرسال", viewId = "com.whatsapp:id/send", role = "Button")),
        )
        assertTrue(result.ok)
        assertTrue(result.tie.isEmpty())
    }

    @Test
    fun aRenamedButtonIsStillFoundByItsPlaceInTheTree() {
        val result = RoutineMatcher.find(
            step(label = "Send", viewId = "com.whatsapp:id/send_button", path = "Frame > Linear > send_button"),
            screen(
                SnapItem("إرسال", viewId = "com.whatsapp:id/send_button", role = "Button", path = "Frame > Linear > send_button"),
            ),
        )
        assertTrue(result.ok)
        assertTrue(result.hit!!.score >= RoutineMatcher.MIN_SCORE)
    }

    @Test
    fun oneWeakSignalAloneIsNotEnough() {
        // Only the role matches: a whole class of buttons would qualify, so this must not match.
        val result = RoutineMatcher.find(
            step(role = "Button"),
            screen(SnapItem("إرسال", viewId = "x", role = "Button")),
        )
        assertFalse(result.ok)
    }

    @Test
    fun twoLookAlikeControlsAreAQuestionNotAGuess() {
        val result = RoutineMatcher.find(
            step(label = "محمد", viewId = "com.whatsapp:id/contact"),
            screen(
                SnapItem("محمد", viewId = "com.whatsapp:id/contact", role = "Button"),
                SnapItem("محمد", viewId = "com.whatsapp:id/contact", role = "Button"),
            ),
        )
        assertTrue(result.ambiguous)
        assertFalse(result.ok)
    }

    @Test
    fun aControlThatIsNotOnThisScreenSaysSo() {
        val result = RoutineMatcher.find(
            step(label = "إرسال", viewId = "com.whatsapp:id/send"),
            screen(SnapItem("رجوع", viewId = "back")),
        )
        assertFalse(result.ok)
        assertTrue(result.reason.contains("مفيش عنصر"))
    }

    @Test
    fun theStrongestCandidateWins() {
        val result = RoutineMatcher.find(
            step(label = "إرسال", viewId = "com.whatsapp:id/send", role = "Button"),
            screen(
                SnapItem("إرسال", viewId = "other:id/send_other", role = "Button"),
                SnapItem("إرسال", viewId = "com.whatsapp:id/send", role = "Button"),
            ),
        )
        assertTrue(result.ok)
        assertEquals("com.whatsapp:id/send", result.hit!!.item.viewId)
    }
}
