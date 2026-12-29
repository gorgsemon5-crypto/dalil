package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SmartWatchesTest {

    @get:Rule val tmp = TemporaryFolder()
    private val now = 1_767_225_600_000L

    private fun store() = SmartWatches(java.io.File(tmp.newFolder(), "w.tsv"))

    @Test fun thePhraseIsCaughtInANotification() {
        assertNotNull(SmartWatches.hit(listOf(Watch("1", "محمد", until = now + 1000)), "com.whatsapp", "محمد", "ينفع نتقابل؟", now))
    }

    @Test fun anotherPersonIsNotACatch() {
        assertNull(SmartWatches.hit(listOf(Watch("1", "محمد", until = now + 1000)), "com.whatsapp", "سارة", "تمام", now))
    }

    @Test fun anExpiredWatchStopsWatching() {
        assertNull(SmartWatches.hit(listOf(Watch("1", "محمد", until = now - 1)), "com.whatsapp", "محمد", "أيوه", now))
    }

    @Test fun aWatchFiresOnceNotEveryTime() {
        assertNull(SmartWatches.hit(listOf(Watch("1", "محمد", until = now + 1000, fired = true)), "com.whatsapp", "محمد", "أيوه", now))
    }

    @Test fun anAppFilterIsRespected() {
        val w = Watch("1", "محمد", app = "com.whatsapp", until = now + 1000)
        assertNull(SmartWatches.hit(listOf(w), "com.telegram", "محمد", "أيوه", now))
        assertNotNull(SmartWatches.hit(listOf(w), "com.whatsapp", "محمد", "أيوه", now))
    }

    @Test fun theSentenceCreatesAWatch() {
        val w = SmartWatches.parse("قوللي لما محمد يبعت", now)
        assertNotNull(w)
        assertTrue(w!!.phrase.contains("محمد"))
        assertEquals(now + SmartWatches.DEFAULT_MS, w.until)
    }

    @Test fun anOrdinaryRequestIsNotAWatch() {
        assertNull(SmartWatches.parse("ابعت رسالة لمحمد", now))
        assertNull(SmartWatches.parse("افتح واتساب", now))
    }

    @Test fun expiredWatchesAreDropped() {
        val alive = Watch("1", "محمد", until = now + 1000)
        val dead = Watch("2", "سارة", until = now - 1000)
        assertEquals(listOf(alive), SmartWatches.prune(listOf(alive, dead), now))
    }

    @Test fun aWatchSurvivesARestart() {
        val dir = tmp.newFolder()
        val file = java.io.File(dir, "w.tsv")
        val w = Watch("1", "محمد", until = now + 5000)
        SmartWatches(file).save(w)
        assertEquals(w, SmartWatches(file).all().single())
    }
}
