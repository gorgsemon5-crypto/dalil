package com.youssefhossam.dalil

/**
 * What the last attempt at this taught us, in one line the next attempt can use.
 *
 * The point is not to remember every failure: it is to stop doing the same thing twice. When the same
 * request stopped before, the planner is told why and told to try a different way — and if it stopped for
 * the same reason twice, the hint says so plainly.
 *
 * Pure Kotlin, so what counts as "the same request" and "the same mistake" are unit tests.
 */
object RetryAdvice {

    private val stopWords = setOf(
        "الخطوة", "مش", "لاقيها", "الشاشة", "اتغيرت", "فشلت", "وقفت", "محتاجة", "إيدك", "معرفتش",
        "step", "not", "found", "failed", "stopped",
    )

    /** The reason the last attempt at a similar request stopped, or null when this is a new request. */
    fun hint(failures: List<LogEntry>, request: String): String? {
        val words = Words.norm(request).split(' ').filter { it.length > 2 && it !in stopWords }
        if (words.isEmpty()) return null
        val similar = failures.lastOrNull { entry ->
            if (entry.ok) return@lastOrNull false
            val text = Words.norm(entry.text)
            words.any { text.contains(it) }
        } ?: return null
        val reason = similar.text.trim().take(120)
        return if (reason.isBlank()) null else reason
    }

    /** The sentence handed to the planner, or "" when there is nothing to warn about. */
    fun prompt(failures: List<LogEntry>, request: String): String {
        val reason = hint(failures, request) ?: return ""
        val repeats = failures.count { !it.ok && Words.norm(it.text).contains(Words.norm(reason).take(30)) }
        return if (repeats >= 2) {
            "المرة اللي فاتت وقفت مرتين لنفس السبب: $reason — متعملش نفس الحاجة تاني، جرّب طريق مختلف."
        } else {
            "المرة اللي فاتت وقفت عند: $reason — جرّب طريق مختلف لو نفس الحاجة حصلت."
        }
    }
}
