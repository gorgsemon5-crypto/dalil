package com.youssefhossam.dalil

import java.io.File

/**
 * «وضع المذاكرة»: a stretch of time where Dalil stays out of the way and then says how it went.
 *
 * While it runs: no nudges, no watches firing at the user, no morning line. What it does keep doing is what
 * was asked of it directly — a request spoken during study is still answered. At the end it says how long
 * the session was, and nothing more.
 *
 * Pure Kotlin over a file with the clock passed in, so the timing and the quiet rule are unit tests.
 */
data class StudySession(val startedAt: Long, val minutes: Int, val ended: Boolean = false) {
    fun encode(): String = "$startedAt\t$minutes\t${if (ended) 1 else 0}"

    val endsAt: Long get() = startedAt + minutes * 60_000L

    companion object {
        fun decode(raw: String): StudySession? {
            val p = raw.split('\t')
            val start = p.getOrNull(0)?.toLongOrNull() ?: return null
            val minutes = p.getOrNull(1)?.toIntOrNull() ?: return null
            return StudySession(start, minutes, p.getOrNull(2) == "1")
        }
    }
}

class StudyMode(private val file: File) {

    fun current(): StudySession? = runCatching {
        if (!file.exists()) null else StudySession.decode(file.readText().trim())
    }.getOrNull()

    fun start(now: Long = System.currentTimeMillis(), minutes: Int = 25): StudySession {
        val session = StudySession(now, minutes.coerceIn(5, 180))
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(session.encode())
        }
        return session
    }

    fun stop(): StudySession? {
        val session = current() ?: return null
        runCatching { file.writeText(session.copy(ended = true).encode()) }
        return session
    }

    /** True while a session is running and has not run out. */
    fun active(now: Long = System.currentTimeMillis()): Boolean {
        val s = current() ?: return false
        return !s.ended && now < s.endsAt
    }

    fun remainingMinutes(now: Long = System.currentTimeMillis()): Int {
        val s = current() ?: return 0
        if (s.ended) return 0
        return ((s.endsAt - now) / 60_000L).toInt().coerceAtLeast(0)
    }

    /** The line said when the session ends. */
    fun finishedLine(session: StudySession): String =
        "خلصت ${session.minutes} دقيقة مذاكرة. لو حابب نكمّل قول «ذاكرة تاني»."

    companion object {
        fun of(context: android.content.Context) = StudyMode(File(context.filesDir, "study.txt"))

        /** «ذاكرة ٢٥ دقيقة» / «خلص المذاكرة» → minutes to start, or null when it is a stop. */
        fun parse(spoken: String): Int? {
            val t = Words.norm(spoken)
            if (!t.contains("ذاكره") && !t.contains("مذاكره") && !t.contains("study")) return null
            val digits = t.map { ch -> if (ch in '\u0660'..'\u0669') '0' + (ch - '\u0660') else ch }.joinToString("")
            val number = Regex("\\d{1,3}").find(digits)?.value?.toIntOrNull()
            return number ?: 25
        }

        fun isStop(spoken: String): Boolean {
            val t = Words.norm(spoken)
            return (t.contains("خلص") || t.contains("وقف") || t.contains("انهي") || t.contains("stop")) &&
                (t.contains("ذاكره") || t.contains("مذاكره") || t.contains("study"))
        }
    }
}
