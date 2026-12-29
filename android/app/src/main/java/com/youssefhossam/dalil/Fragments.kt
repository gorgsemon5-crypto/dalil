package com.youssefhossam.dalil

/**
 * «واتساب… محمد… قوله هتأخر»: one request said in pieces.
 *
 * A person speaking to their phone pauses, and a speech recogniser hands back a list of fragments instead
 * of one sentence. Joining them with a space is not enough — «واتساب محمد قوله هتأخر» reads like a single
 * odd sentence. This turns the fragments into the request they meant, and refuses to invent anything the
 * fragments do not contain.
 *
 * Pure Kotlin, so what counts as one request is a unit test.
 */
object Fragments {

    private val openish = setOf("واتساب", "تلجرام", "whatsapp", "telegram", "الرسايل", "messages")
    private val sayish = setOf("قوله", "قولها", "قله", "ابعتله", "ابعتلها", "رد عليه", "tell him", "tell her", "reply")

    /** True when the fragments are a request that can be joined rather than a new sentence each. */
    fun isOneRequest(parts: List<String>): Boolean {
        val clean = parts.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.size < 2) return false
        val all = clean.joinToString(" ").lowercase()
        return clean.any { Words.norm(it) in openish } || clean.any { Words.norm(it) in sayish } || all.contains("قوله")
    }

    /**
     * The joined request: «افتح واتساب وابعت لـ محمد: هتأخر».
     * Anything the fragments did not say is left out rather than filled in.
     */
    fun join(parts: List<String>): String {
        val clean = parts.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return ""
        if (clean.size == 1) return clean[0]

        val app = clean.firstOrNull { Words.norm(it) in openish }
        val who = clean.drop(if (app != null) 1 else 0)
            .firstOrNull { fragment -> Words.norm(fragment) !in sayish && fragment.length <= 30 && !fragment.startsWith("قوله") }
        val said = clean.lastOrNull { fragment ->
            val n = Words.norm(fragment)
            sayish.any { n.startsWith(it) } || n.startsWith("قوله") || fragment.startsWith(":")
        }

        if (app != null && who != null && said != null && said != who) {
            val message = said
                .replace(Regex("^(?:قوله|قولها|قله|ابعتله|ابعتلها|رد عليه|tell him|tell her|reply)\\s*"), "")
                .removePrefix(":")
                .trim()
            val appName = when (Words.norm(app)) {
                "واتساب", "whatsapp" -> "واتساب"
                "تلجرام", "telegram" -> "تلجرام"
                else -> app
            }
            val whoName = if (who.startsWith("لـ") || who.startsWith("ل ")) who else "لـ $who"
            return "افتح $appName وابعت $whoName: $message"
        }
        return clean.joinToString(" ")
    }
}
