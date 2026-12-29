package com.youssefhossam.dalil

import java.io.File

/**
 * What the user looked at, kept as words rather than pictures.
 *
 * «إيه اللي شفته في المتجر امبارح؟» is a question about content, not about pixels: the text on the screen
 * answers it, costs a line instead of a megabyte, and can be searched. Only screens the user asked about
 * are kept, only for a week, and never a password field — the digest comes from [ScreenText], which already
 * drops those.
 *
 * Pure Kotlin over a file with the clock passed in, so the search and the expiry are unit tests.
 */
data class SeenScreen(val at: Long, val app: String, val text: String) {
    fun encode(): String = "$at\t${app.replace('\t', ' ').take(60)}\t${text.replace('\t', ' ').replace("\n", " · ").take(600)}"

    companion object {
        fun decode(raw: String): SeenScreen? {
            val p = raw.split('\t')
            if (p.size < 3) return null
            val at = p[0].toLongOrNull() ?: return null
            if (p[2].isBlank()) return null
            return SeenScreen(at, p[1], p[2])
        }
    }
}

class VisualMemory(private val file: File, private val keep: Int = 60) {

    fun all(): List<SeenScreen> = runCatching {
        if (!file.exists()) emptyList() else file.readLines().mapNotNull { SeenScreen.decode(it) }
    }.getOrDefault(emptyList())

    fun remember(app: String, text: String, now: Long = System.currentTimeMillis()): Boolean = runCatching {
        if (text.isBlank()) return false
        val all = (all().filterNot { it.app == app && now - it.at < 60_000L } + SeenScreen(now, app, text)).takeLast(keep)
        file.parentFile?.mkdirs()
        file.writeText(all.joinToString("\n") { it.encode() })
        true
    }.getOrDefault(false)

    fun clear(): Boolean = runCatching { if (file.exists()) file.delete() else true }.getOrDefault(false)

    companion object {
        const val WEEK_MS = 7 * 86_400_000L

        fun of(context: android.content.Context) = VisualMemory(File(context.filesDir, "seen_screens.tsv"))

        /**
         * The screen the question is about: the newest one whose words cover what was asked, within a week.
         * Null when nothing matches — the assistant then says it has nothing rather than making one up.
         */
        fun find(memory: List<SeenScreen>, query: String, now: Long): SeenScreen? {
            val words = Words.norm(query).split(' ').filter { it.length > 2 }
            if (words.isEmpty()) return null
            return memory
                .filter { now - it.at <= WEEK_MS }
                .filter { entry ->
                    val hay = Words.norm(entry.app + " " + entry.text)
                    words.any { hay.contains(it) }
                }
                .maxByOrNull { entry ->
                    val hay = Words.norm(entry.app + " " + entry.text)
                    words.count { hay.contains(it) } * 1_000_000L + entry.at / 1_000_000L
                }
        }

        /** «فاكر حاجة عن كذا» / «إيه اللي شفته في كذا» → the words to look for. */
        fun query(spoken: String): String? {
            val t = Words.norm(spoken)
            val rx = Regex(
                "^(?:فاكر|افتكر|تفتكر|ايه اللي شفته|إيه اللي شفته|قولي اللي شفته|what did i see|remember)\\s*(?:حاجة|حاجه|اي حاجة)?\\s*(?:عن|في|بشأن|about|in)?\\s*(.{2,40})$",
            )
            val m = rx.matchEntire(t) ?: return null
            return m.groupValues[1].trim().takeIf { it.isNotBlank() }
        }
    }
}
