package com.youssefhossam.dalil

import java.io.File

/**
 * What actually happened, in one line each.
 *
 * Every request, every routine run and every stop is written down with the reason it stopped, so the night
 * line, the weekly report and «تعلّم من الخطأ» all count real events instead of guessing. It is a plain file
 * in the app's own folder, capped so it can never grow without limit, and nothing leaves the phone.
 */
data class LogEntry(val at: Long, val kind: String, val text: String, val ok: Boolean) {
    fun encode(): String = "$at\t${clean(kind)}\t${if (ok) "1" else "0"}\t${clean(text)}"

    companion object {
        fun clean(s: String) = s.replace("\t", " ").replace("\n", " ").take(300)
        fun decode(raw: String): LogEntry? {
            val parts = raw.split("\t")
            if (parts.size < 4) return null
            val at = parts[0].toLongOrNull() ?: return null
            return LogEntry(at, parts[1], parts[3], parts[2] == "1")
        }
    }
}

class ActionLog(private val file: File, private val cap: Int = 2000) {

    fun add(entry: LogEntry): Boolean = runCatching {
        file.parentFile?.mkdirs()
        file.appendText(entry.encode() + "\n")
        trim()
        true
    }.getOrDefault(false)

    fun all(): List<LogEntry> = runCatching {
        if (!file.exists()) emptyList() else file.readLines().mapNotNull { LogEntry.decode(it) }
    }.getOrDefault(emptyList())

    fun since(from: Long): List<LogEntry> = all().filter { it.at >= from }

    /** Done and stopped counts over a window — the numbers the night line and the weekly report use. */
    fun stats(from: Long, to: Long = Long.MAX_VALUE): Pair<Int, Int> {
        val window = all().filter { it.at in from..to }
        return window.count { it.ok } to window.count { !it.ok }
    }

    /** The last few failures with their reasons, which is what a next attempt should learn from. */
    fun recentFailures(limit: Int = 5): List<LogEntry> = all().filter { !it.ok }.takeLast(limit)

    fun clear(): Boolean = runCatching { if (file.exists()) file.delete() else true }.getOrDefault(false)

    private fun trim() {
        val lines = file.readLines()
        if (lines.size <= cap) return
        file.writeText(lines.takeLast(cap).joinToString("\n") + "\n")
    }

    companion object {
        fun of(context: android.content.Context) = ActionLog(File(context.filesDir, "action_log.tsv"))
    }
}
