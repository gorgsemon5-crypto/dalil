package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The diff is what saves the tokens, so it is tested on screens built by hand. */
class ScreenDeltaTest {

    private fun item(label: String, value: String = "", id: String = "", editable: Boolean = false) =
        SnapItem(label = label, value = value, viewId = id, editable = editable)

    @Test
    fun theSameScreenReportsNothing() {
        val a = Snap("com.whatsapp", listOf(item("إرسال"), item("رجوع")))
        val b = Snap("com.whatsapp", listOf(item("إرسال"), item("رجوع")))
        val d = a.diffTo(b)
        assertTrue(d.nothingHappened())
        assertEquals("nothing changed on screen", d.summary())
        assertEquals(a.hash(), b.hash())
    }

    @Test
    fun aNewButtonShowsUpAsAppeared() {
        val a = Snap("app", listOf(item("رجوع")))
        val b = Snap("app", listOf(item("رجوع"), item("إرسال")))
        val d = a.diffTo(b)
        assertEquals(1, d.appeared.size)
        assertEquals("إرسال", d.appeared[0].label)
        assertTrue(d.summary().startsWith("appeared: إرسال"))
    }

    @Test
    fun aDismissedDialogShowsUpAsGone() {
        val a = Snap("app", listOf(item("موافق"), item("إلغاء"), item("العنوان")))
        val b = Snap("app", listOf(item("العنوان")))
        val d = a.diffTo(b)
        assertEquals(2, d.gone.size)
        assertTrue(d.summary().contains("gone:"))
    }

    @Test
    fun typingShowsUpAsAChangedField() {
        val a = Snap("app", listOf(item("الرسالة", value = "", id = "et_msg", editable = true)))
        val b = Snap("app", listOf(item("الرسالة", value = "هتأخر", id = "et_msg", editable = true)))
        val d = a.diffTo(b)
        assertEquals(1, d.changed.size)
        assertTrue(d.summary().contains("هتأخر"))
        assertTrue(d.summary().contains("->"))
    }

    @Test
    fun movingToAnotherAppIsSaidPlainly() {
        val a = Snap("com.whatsapp", listOf(item("إرسال")))
        val b = Snap("com.android.settings", listOf(item("واي فاي")))
        val d = a.diffTo(b)
        assertTrue(d.appChanged)
        assertEquals("the screen moved to another app", d.summary())
        assertFalse(d.nothingHappened())
    }

    @Test
    fun theSameControlIsFollowedByIdEvenWhenItsTextChanges() {
        val a = Snap("app", listOf(item("إرسال", id = "btn_send"), item("رجوع", id = "btn_back")))
        val b = Snap("app", listOf(item("Send", id = "btn_send"), item("رجوع", id = "btn_back")))
        val d = a.diffTo(b)
        assertEquals(1, d.changed.size)
        assertEquals("btn_send", d.changed[0].after.viewId)
        assertTrue(d.appeared.isEmpty() && d.gone.isEmpty())
    }

    @Test
    fun aReorderedListIsNotAnError() {
        val a = Snap("app", listOf(item("أ"), item("ب")))
        val b = Snap("app", listOf(item("ب"), item("أ")))
        val d = a.diffTo(b)
        assertTrue(d.appeared.isEmpty())
        assertTrue(d.gone.isEmpty())
    }

    @Test
    fun theDiffIsAlwaysShorterThanTheScreenItDescribes() {
        val big = (1..60).map { item("زرار $it", id = "b$it") }
        val a = Snap("app", big)
        val b = Snap("app", big.mapIndexed { i, it -> if (i == 30) it.copy(label = "زرار جديد") else it })
        val d = a.diffTo(b)
        assertTrue("diff said: ${d.summary()}", d.summary().length < 120)
    }

    @Test
    fun emptyLabelsAndBlankRowsAreDroppedFromTheSnapshot() {
        val snap = Snap.of("app", listOf(item(""), item("حفظ"), item("", value = "نص"), item("  ")))
        assertEquals(2, snap.items.size)
    }

    @Test
    fun aSnapshotIsCappedSoAPathologicalScreenCannotFloodThePrompt() {
        val snap = Snap.of("app", (1..500).map { item("عنصر $it") }, limit = 60)
        assertEquals(60, snap.items.size)
    }
}
