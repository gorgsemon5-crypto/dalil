package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VisualMemoryTest {

    @get:Rule val tmp = TemporaryFolder()
    private val now = 1_767_225_600_000L
    private val day = 86_400_000L

    private fun store() = VisualMemory(java.io.File(tmp.newFolder(), "seen.tsv"))

    @Test fun aScreenThatWasAskedAboutIsRemembered() {
        val s = store()
        assertTrue(s.remember("com.shop", "سعر اللابتوب ٢٥٠٠٠ جنيه", now))
        assertEquals(1, s.all().size)
    }

    @Test fun theQuestionFindsTheScreenItIsAbout() {
        val memory = listOf(
            SeenScreen(now - day, "com.shop", "سعر اللابتوب ٢٥٠٠٠ جنيه"),
            SeenScreen(now, "com.whatsapp", "محمد بيقول هتأخر"),
        )
        val hit = VisualMemory.find(memory, "اللابتوب", now)
        assertTrue(hit != null && hit.text.contains("اللابتوب"))
    }

    @Test fun theNewestMatchWins() {
        val memory = listOf(
            SeenScreen(now - 2 * day, "com.a", "فاتورة يناير"),
            SeenScreen(now, "com.b", "فاتورة فبراير"),
        )
        assertEquals("com.b", VisualMemory.find(memory, "فاتورة", now)?.app)
    }

    @Test fun aWeekOldScreenIsGone() {
        assertNull(VisualMemory.find(listOf(SeenScreen(now - 8 * day, "com.shop", "سعر اللابتوب")), "اللابتوب", now))
    }

    @Test fun nothingMatchesMeansNoAnswer() {
        assertNull(VisualMemory.find(listOf(SeenScreen(now, "com.a", "حاجة تانية")), "اللابتوب", now))
        assertNull(VisualMemory.find(emptyList(), "اللابتوب", now))
    }

    @Test fun theQuestionIsRecognised() {
        assertEquals("اللابتوب", VisualMemory.query("فاكر حاجة عن اللابتوب"))
        assertNull(VisualMemory.query("افتح واتساب"))
    }

    @Test fun theStoreSurvivesARestart() {
        val dir = tmp.newFolder()
        val file = java.io.File(dir, "seen.tsv")
        VisualMemory(file).remember("com.shop", "سعر اللابتوب", now)
        assertEquals(1, VisualMemory(file).all().size)
    }
}
