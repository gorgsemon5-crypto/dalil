package com.youssefhossam.dalil

import android.content.Context
import java.io.File

/**
 * What Dalil keeps about its user from one session to the next.
 *
 * [ConversationMemory] only lives for a session and [Memory] holds what the user typed in by hand
 * (app notes and routines). This is the part the assistant writes itself when the user says something
 * worth keeping — «أنا بشتغل بالليل», «أختي اسمها نور», «بحب القهوة سادة». It is a plain text file of
 * `when<TAB>fact` lines so it stays readable and easy to delete, and it is off until the user turns it
 * on in Settings: nothing is remembered behind their back.
 */
class LongMemory(private val file: File) {

    data class Fact(val at: Long, val text: String)

    fun all(): List<Fact> = read()

    /** Keeps one fact. False when it was blank or already known, so a repeat never doubles up. */
    fun remember(text: String, now: Long = System.currentTimeMillis()): Boolean {
        val clean = tidy(text)
        if (clean.isEmpty()) return false
        val facts = read()
        if (facts.any { it.text.equals(clean, ignoreCase = true) }) return false
        write((facts + Fact(now, clean)).takeLast(MAX_FACTS))
        return true
    }

    /** Drops every fact that contains [query]. Returns how many went. */
    fun forget(query: String): Int {
        val q = query.trim()
        if (q.isEmpty()) return 0
        val facts = read()
        val kept = facts.filterNot { it.text.contains(q, ignoreCase = true) }
        if (kept.size != facts.size) write(kept)
        return facts.size - kept.size
    }

    fun clear() {
        runCatching { file.delete() }
    }

    /** The block that goes into the system prompt: newest first, cut at [MAX_PROMPT_CHARS]. */
    fun block(): String {
        val facts = read()
        if (facts.isEmpty()) return ""
        val out = StringBuilder()
        for (f in facts.asReversed()) {
            if (out.isNotEmpty() && out.length + f.text.length > MAX_PROMPT_CHARS) break
            out.append("- ").append(f.text).append('\n')
        }
        return out.toString().trimEnd()
    }

    private fun tidy(s: String) = s.replace('\n', ' ').replace('\t', ' ')
        .replace(Regex("\\s+"), " ").trim().take(MAX_FACT_CHARS)

    private fun read(): List<Fact> = runCatching {
        if (!file.exists()) return emptyList()
        file.readLines().mapNotNull { line ->
            val tab = line.indexOf('\t')
            if (tab <= 0) null else Fact(line.substring(0, tab).toLongOrNull() ?: 0L, line.substring(tab + 1))
        }.filter { it.text.isNotBlank() }
    }.getOrDefault(emptyList())

    private fun write(facts: List<Fact>) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(facts.joinToString("\n") { "${it.at}\t${it.text}" })
        }
    }

    companion object {
        /** Enough for a person's life without the file, or the prompt, ever growing without a ceiling. */
        const val MAX_FACTS = 60
        const val MAX_FACT_CHARS = 200
        const val MAX_PROMPT_CHARS = 1200

        fun of(ctx: Context) = LongMemory(File(ctx.filesDir, "long_memory.txt"))
    }
}
