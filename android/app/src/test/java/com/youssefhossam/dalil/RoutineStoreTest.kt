package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RoutineStoreTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun store() = RoutineStore(tmp.newFolder())

    private fun routine(id: String, name: String = id, used: Long = 0L) = Routine(
        id = id,
        name = name,
        steps = listOf(RoutineStep("افتح واتساب", pkg = "com.whatsapp", role = "open")),
        lastUsed = used,
        createdAt = used,
    )

    @Test
    fun aSavedRoutineComesBackTheSameAfterARestart() {
        val dir = tmp.newFolder()
        val store = RoutineStore(dir)
        val original = routine("r1", "رسالة لمحمد", used = 100L).copy(
            steps = listOf(
                RoutineStep("افتح واتساب", pkg = "com.whatsapp", role = "open"),
                RoutineStep("دوس على محمد", pkg = "com.whatsapp", viewId = "com.whatsapp:id/contact", label = "محمد"),
                RoutineStep("اكتب: هتأخر", pkg = "com.whatsapp", input = "هتأخر {{المدة}}"),
                RoutineStep("دوس إرسال", pkg = "com.whatsapp", viewId = "send", needsConfirm = true),
            ),
        )
        assertTrue(store.save(original))

        // A fresh store on the same folder is what a restart looks like.
        val reloaded = RoutineStore(dir).get("r1")
        assertNotNull(reloaded)
        assertEquals(original, reloaded)
    }

    @Test
    fun theNewestRoutineIsFirst() {
        val store = store()
        store.save(routine("old", used = 10L))
        store.save(routine("new", used = 90L))
        store.save(routine("mid", used = 50L))
        assertEquals(listOf("new", "mid", "old"), store.all().map { it.id })
    }

    @Test
    fun theListStopsAtThirtyAndSaysWhichOneMadeWay() {
        val store = store()
        for (i in 1..RoutineStore.MAX) store.save(routine("r$i", used = i.toLong()))
        assertEquals(RoutineStore.MAX, store.count())

        store.save(routine("fresh", used = 999L))
        assertEquals(RoutineStore.MAX, store.count())
        assertEquals("r1", store.evicted)
        assertNull(store.get("r1"))
        assertNotNull(store.get("fresh"))
    }

    @Test
    fun deletingARoutineRemovesItsFileForGood() {
        val store = store()
        store.save(routine("gone"))
        assertTrue(store.delete("gone"))
        assertNull(store.get("gone"))
        assertEquals(0, store.count())
    }

    @Test
    fun usingARoutineMovesItToTheTop() {
        val store = store()
        store.save(routine("a", used = 1L))
        store.save(routine("b", used = 2L))
        store.markUsed("a", now = 5L)
        assertEquals(listOf("a", "b"), store.all().map { it.id })
    }

    @Test
    fun theBlanksInARoutineAreNamedOnceInOrder() {
        val routine = Routine(
            id = "x", name = "x",
            steps = listOf(
                RoutineStep("اكتب", input = "{{الرسالة}}"),
                RoutineStep("اكتب", input = "{{جهة الاتصال}} و{{الرسالة}}"),
            ),
        )
        assertEquals(listOf("الرسالة", "جهة الاتصال"), routine.placeholders())
    }

    @Test
    fun aBrokenFileDoesNotTakeTheListDownWithIt() {
        val dir = tmp.newFolder()
        java.io.File(dir, "bad.routine").writeText("not a routine at all")
        val store = RoutineStore(dir)
        assertTrue(store.all().isEmpty())
    }
}
