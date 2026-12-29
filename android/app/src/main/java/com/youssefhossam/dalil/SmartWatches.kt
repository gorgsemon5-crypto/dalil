package com.youssefhossam.dalil

import java.io.File

/**
 * «قوللي لما محمد يبعت» — a phrase to wait for, and how long to wait.
 *
 * It watches the notifications the phone already shows, and when one contains what the user asked about it
 * says so once. It never opens, answers or clears anything; and it stops itself when its time is up, so a
 * forgotten watch does not nag for weeks.
 *
 * Pure Kotlin over a directory with the clock passed in, so matching and expiry are unit tests.
 */
data class Watch(val id: String, val phrase: String, val app: String = "", val until: Long = 0L, val fired: Boolean = false) {
    fun encode(): String = listOf(
        id, phrase.replace('\t', ' ').take(60), app.replace('\t', ' ').take(40), until.toString(), if (fired) "1" else "0",
    ).joinToString("\t")

    companion object {
        fun decode(raw: String): Watch? {
            val p = raw.split('\t')
            if (p.size < 3 || p[1].isBlank()) return null
            return Watch(p[0], p[1], p[2], p.getOrNull(3)?.toLongOrNull() ?: 0L, p.getOrNull(4) == "1")
        }
    }
}

class SmartWatches(private val file: File) {

    fun all(): List<Watch> = runCatching {
        if (!file.exists()) emptyList() else file.readLines().mapNotNull { Watch.decode(it) }
    }.getOrDefault(emptyList())

    fun save(watch: Watch): Boolean = runCatching {
        val kept = all().filterNot { it.id == watch.id }
        file.parentFile?.mkdirs()
        file.writeText((kept + watch).joinToString("\n") { it.encode() })
        true
    }.getOrDefault(false)

    fun delete(id: String): Boolean = runCatching {
        file.writeText(all().filterNot { it.id == id }.joinToString("\n") { it.encode() })
        true
    }.getOrDefault(false)

    companion object {
        /** A watch with no stated end lives a day: long enough to be useful, short enough to forget safely. */
        const val DEFAULT_MS = 86_400_000L

        fun of(context: android.content.Context) = SmartWatches(File(context.filesDir, "smart_watches.tsv"))

        /** The watch this notification satisfies, or null. Phrase match is on words, not exact text. */
        fun hit(watches: List<Watch>, app: String, title: String, body: String, now: Long): Watch? {
            val hay = Words.norm("$title $body")
            if (hay.isBlank()) return null
            return watches.firstOrNull { watch ->
                if (watch.fired) return@firstOrNull false
                if (watch.until != 0L && now > watch.until) return@firstOrNull false
                if (watch.app.isNotBlank() && watch.app != app) return@firstOrNull false
                val needle = Words.norm(watch.phrase)
                needle.isNotBlank() && needle.split(' ').all { hay.contains(it) }
            }
        }

        /** Drops the watches that have run out, so the list does not grow with forgotten ones. */
        fun prune(watches: List<Watch>, now: Long): List<Watch> =
            watches.filterNot { it.until != 0L && now > it.until && !it.fired }

        /** «قوللي لما محمد يبعت» → a watch on «محمد». */
        fun parse(spoken: String, now: Long): Watch? {
            val t = Words.norm(spoken)
            val rx = Regex(
                "^(?:قوللي|بلغني|خبرني|عرفني|tell me|let me know)\\s+(?:لما|لو|when)\\s+(.{2,40}?)(?:\\s+(?:يبعت|يرد|يكتب|يعمل|sends|replies|writes))?$",
            )
            val m = rx.matchEntire(t) ?: return null
            val phrase = m.groupValues[1].trim()
            if (phrase.isBlank()) return null
            return Watch(
                id = "w" + now,
                phrase = phrase,
                until = now + DEFAULT_MS,
            )
        }
    }
}
