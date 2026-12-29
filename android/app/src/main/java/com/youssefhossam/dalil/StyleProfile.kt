package com.youssefhossam.dalil

import java.io.File

/**
 * How the user writes, learned from the messages they actually sent — not from a description of them.
 *
 * A drafted reply that sounds like a stranger is worse than no draft: the user has to rewrite it anyway.
 * This keeps a small profile of the messages they approved and turned into a hint the drafting model gets:
 * how long they write, whether they use emoji, whether they greet, and whether they are formal or casual.
 *
 * Pure Kotlin over a file, so the reading of a style is a unit test. Nothing here invents a sample: it only
 * counts what was really sent.
 */
data class StyleProfile(
    val samples: Int = 0,
    val avgChars: Int = 0,
    val usesEmoji: Boolean = false,
    val greets: Boolean = false,
    val formal: Boolean = false,
    val lines: Int = 1,
) {
    fun encode(): String = listOf(samples, avgChars, if (usesEmoji) 1 else 0, if (greets) 1 else 0, if (formal) 1 else 0, lines)
        .joinToString("\t")

    /** The line a drafting prompt gets. Empty until there is enough to be true. */
    fun hint(): String {
        if (samples < MIN_SAMPLES) return ""
        val parts = ArrayList<String>()
        parts += when {
            avgChars < 30 -> "بيكتب قصير جدًا (أقل من ٣٠ حرف)"
            avgChars < 70 -> "بيكتب قصير"
            avgChars < 140 -> "بيكتب متوسط الطول"
            else -> "بيكتب مطوّل شوية"
        }
        if (!usesEmoji) parts += "من غير إيموجي"
        if (greets) parts += "بيبدأ بسلام" else parts += "بيدخل في الموضوع على طول"
        parts += if (formal) "بصيغة رسمية" else "بصيغة عامية"
        return "أسلوب صاحب التطبيق: " + parts.joinToString("، ") + ". اكتب بنفس الأسلوب."
    }

    companion object {
        const val MIN_SAMPLES = 3

        fun analyze(texts: List<String>): StyleProfile {
            val clean = texts.map { it.trim() }.filter { it.length >= 2 }
            if (clean.isEmpty()) return StyleProfile()
            val emoji = Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF\\u2600-\\u27BF]")
            val greet = Regex("(?i)^(السلام|سلام|صباح|مساء|اهلا|أهلا|hi|hello|hey|good morning)")
            val formalWords = Regex("(حضرتك|سيادتك|من فضلك|لو سمحت|أرجو|ارجو|please|kindly)")
            return StyleProfile(
                samples = clean.size,
                avgChars = clean.sumOf { it.length } / clean.size,
                usesEmoji = clean.any { emoji.containsMatchIn(it) },
                greets = clean.count { greet.containsMatchIn(it) } * 2 >= clean.size,
                formal = clean.count { formalWords.containsMatchIn(it) } * 2 >= clean.size,
                lines = (clean.sumOf { it.lines().size } / clean.size).coerceAtLeast(1),
            )
        }
    }
}

class StyleStore(private val file: File, private val keep: Int = 40) {

    fun texts(): List<String> = runCatching {
        if (!file.exists()) emptyList() else file.readLines().filter { it.isNotBlank() }
    }.getOrDefault(emptyList())

    /** Records a message the user approved and sent, so the profile is built from their own words. */
    fun record(text: String): Boolean = runCatching {
        val clean = text.replace("\n", " ").trim()
        if (clean.length < 2) return false
        val all = (texts() + clean).takeLast(keep)
        file.parentFile?.mkdirs()
        file.writeText(all.joinToString("\n"))
        true
    }.getOrDefault(false)

    fun profile(): StyleProfile = StyleProfile.analyze(texts())

    fun clear(): Boolean = runCatching { if (file.exists()) file.delete() else true }.getOrDefault(false)

    companion object {
        fun of(context: android.content.Context) = StyleStore(File(context.filesDir, "style_samples.txt"))
    }
}
