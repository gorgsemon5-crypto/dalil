package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The request survives the session: its words, its steps, and the fact that it was paused. */
class RequestStateTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun store() = RequestStore(java.io.File(tmp.newFolder(), "request_state.txt"))

    @Test fun aRequestRoundTripsWithItsSteps() {
        val state = RequestState("ابعت لمحمد إني هتأخر", steps = listOf("open واتساب", "tap محمد"))
        val back = RequestState.decode(state.encode())
        assertNotNull(back)
        assertEquals("ابعت لمحمد إني هتأخر", back!!.text)
        assertEquals(listOf("open واتساب", "tap محمد"), back.steps)
        assertEquals(false, back.paused)
    }

    @Test fun aPausedRequestSaysSo() {
        val back = RequestState.decode(RequestState("افتح يوتيوب وأشغل أغنية", paused = true).encode())
        assertTrue(back!!.paused)
    }

    @Test fun stepsAreRecordedAndCapped() {
        val s = store()
        s.save(RequestState("اعمل حاجة طويلة"))
        repeat(50) { s.step("step $it") }
        val now = s.current()!!
        assertEquals(RequestState.MAX_STEPS, now.steps.size)
        assertEquals("step 49", now.steps.last())
    }

    @Test fun pauseThenClear() {
        val s = store()
        s.save(RequestState("كمّل الطلب"))
        s.pause()
        assertTrue(s.current()!!.paused)
        s.clear()
        assertNull(s.current())
    }

    @Test fun anEmptyFileIsNoRequest() {
        assertNull(RequestState.decode(""))
        assertNull(RequestState.decode("R\n\n"))
    }
}
