package com.youssefhossam.dalil

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** The long memory is a plain file, so it is tested without Android: a temp file is the whole store. */
class LongMemoryTest {

    private lateinit var file: File
    private lateinit var memory: LongMemory

    @Before
    fun setUp() {
        file = File.createTempFile("long_memory", ".txt").also { it.delete() }
        memory = LongMemory(file)
    }

    @After
    fun tearDown() {
        file.delete()
    }

    @Test
    fun startsEmptyAndSaysNothingInThePrompt() {
        assertEquals(0, memory.all().size)
        assertEquals("", memory.block())
    }

    @Test
    fun keepsAFactAndSurvivesARestart() {
        assertTrue(memory.remember("بشتغل بالليل", now = 1000L))
        val reopened = LongMemory(file)
        assertEquals(1, reopened.all().size)
        assertEquals("بشتغل بالليل", reopened.all()[0].text)
        assertEquals(1000L, reopened.all()[0].at)
        assertEquals("- بشتغل بالليل", reopened.block())
    }

    @Test
    fun theSameFactNeverDoublesUp() {
        assertTrue(memory.remember("أختي اسمها نور"))
        assertFalse(memory.remember("أختي اسمها نور"))
        assertFalse(memory.remember("  أختي اسمها نور  "))
        assertFalse(memory.remember("أختي اسمها نور".uppercase()))
        assertEquals(1, memory.all().size)
    }

    @Test
    fun blankFactsAreRejected() {
        assertFalse(memory.remember(""))
        assertFalse(memory.remember("   \n\t  "))
        assertEquals(0, memory.all().size)
    }

    @Test
    fun newlinesAndRunsOfSpacesAreFlattenedSoTheFileStaysOneFactPerLine() {
        memory.remember("بشتغل\nمن   البيت\t\tكل يوم")
        assertEquals(1, memory.all().size)
        assertEquals("بشتغل من البيت كل يوم", memory.all()[0].text)
    }

    @Test
    fun forgetMatchesPartOfAFact() {
        memory.remember("أختي اسمها نور")
        memory.remember("بحب القهوة سادة")
        assertEquals(1, memory.forget("نور"))
        assertEquals(1, memory.all().size)
        assertEquals("بحب القهوة سادة", memory.all()[0].text)
        assertEquals(0, memory.forget("حاجة مش موجودة"))
    }

    @Test
    fun clearEmptiesTheFile() {
        memory.remember("حاجة")
        memory.clear()
        assertEquals(0, LongMemory(file).all().size)
    }

    @Test
    fun theOldestFactGoesFirstWhenTheStoreIsFull() {
        for (i in 1..LongMemory.MAX_FACTS + 5) memory.remember("fact $i", now = i.toLong())
        val facts = memory.all()
        assertEquals(LongMemory.MAX_FACTS, facts.size)
        assertEquals("fact 6", facts.first().text)
        assertEquals("fact ${LongMemory.MAX_FACTS + 5}", facts.last().text)
    }

    @Test
    fun thePromptBlockIsNewestFirstAndBounded() {
        for (i in 1..5) memory.remember("fact $i", now = i.toLong())
        val block = memory.block()
        assertTrue(block.startsWith("- fact 5"))
        assertTrue(block.contains("- fact 1"))
        assertTrue(block.length <= LongMemory.MAX_PROMPT_CHARS + 8)
    }

    @Test
    fun thePromptBlockStopsAtTheCharacterCeiling() {
        val long = "x".repeat(LongMemory.MAX_FACT_CHARS)
        for (i in 1..LongMemory.MAX_FACTS) memory.remember("$long $i", now = i.toLong())
        val block = memory.block()
        assertTrue("block was ${block.length} chars", block.length <= LongMemory.MAX_PROMPT_CHARS + LongMemory.MAX_FACT_CHARS)
    }

    @Test
    fun aCorruptFileReadsAsEmptyInsteadOfCrashing() {
        file.writeText("not a fact line\n\n000\t\n")
        assertEquals(0, memory.all().size)
        assertTrue(memory.remember("حاجة"))
        assertEquals(1, memory.all().size)
    }
}
