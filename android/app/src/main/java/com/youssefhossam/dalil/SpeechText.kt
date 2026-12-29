package com.youssefhossam.dalil

/**
 * What actually comes out of the speaker.
 *
 * Model output is written for a screen: bold markers, backticks, links, bullet points, code. Read aloud
 * that turns into noise — «نجمة نجمة» and a URL spelled letter by letter. This turns any reply into the
 * sentence a person would say, and says nothing at all when there is nothing worth saying.
 *
 * Pure Kotlin, so the rules are unit tests rather than a guess about how it sounds.
 */
object SpeechText {

    private val codeBlock = Regex("```[\\s\\S]*?```")
    private val inlineCode = Regex("`([^`]*)`")
    private val link = Regex("\\[([^\\]]{1,80})\\]\\(([^)]{1,200})\\)")
    private val bareUrl = Regex("(https?://|www\\.)\\S+")
    private val bullets = Regex("(?m)^\\s*(?:[-*•]|\\d+[.)])\\s+")
    private val headings = Regex("(?m)^\\s*#{1,6}\\s*")
    private val emphasis = Regex("[*_~]{1,3}")
    private val emoji = Regex("[\\u2190-\\u21FF\\u2600-\\u27BF\\uD83C-\\uDBFF\\uDC00-\\uDFFF\\uFE0F]")
    private val spaces = Regex("[ \\t]{2,}")
    private val blankLines = Regex("\\n{2,}")

    /**
     * The spoken form of [raw]: at most [maxChars] characters, ending on a sentence where possible.
     * An empty result means the caller should stay silent.
     */
    fun forVoice(raw: String, maxChars: Int = 240): String {
        var text = raw.replace(codeBlock, " ")
        text = text.replace(link, "$1")
        text = text.replace(bareUrl, " ")
        text = text.replace(inlineCode, "$1")
        text = text.replace(headings, "")
        text = text.replace(bullets, "، ")
        text = text.replace(emphasis, "")
        text = text.replace(emoji, "")
        text = text.replace(spaces, " ")
        text = text.replace(blankLines, "\n")
        text = text.lines().joinToString(" ") { it.trim() }.trim()
        text = text.trim(' ', ',', '،', '؛', '.', ':', '|')
        if (text.isEmpty()) return ""
        if (text.length <= maxChars) return text

        val cut = text.take(maxChars)
        val stop = cut.lastIndexOfAny(charArrayOf('،', '.', '؟', '!', '؛', ':'))
        return if (stop > maxChars / 2) cut.take(stop + 1).trim() else cut.substringBeforeLast(' ').trim() + "…"
    }

    /** True when the reply would be silent anyway: a tool result, a bare number, a marker. */
    fun saysNothing(raw: String): Boolean {
        val t = raw.trim()
        return t.isEmpty() || t.all { it.isDigit() || it in " .,،:/-" }
    }
}

/**
 * The few words Dalil says when it has nothing to report yet.
 *
 * Fixed, short, Egyptian, and never the same one twice in a row for the same situation: a person notices
 * repetition long before they notice variety.
 */
object Persona {

    enum class Moment { HEARD, WORKING, DONE, FAILED, NEEDS_YES }

    private val lines = mapOf(
        Moment.HEARD to listOf("تحت أمرك", "قول", "أيوه؟", "معاك"),
        Moment.WORKING to listOf("ثانية", "بشوف", "لحظة", "بطّلع"),
        Moment.DONE to listOf("خلص", "تم", "اتعمل", "جاهز"),
        Moment.FAILED to listOf("معرفتش", "مش عارف أوصلها", "الحكاية وقفت", "محتاج إيدك"),
        Moment.NEEDS_YES to listOf("أكمّل؟", "أعملها؟", "موافق؟"),
    )

    /** A short line for the moment; [seed] is usually a counter, so the same line does not repeat. */
    fun line(moment: Moment, seed: Int): String {
        val options = lines[moment] ?: return ""
        val index = ((seed % options.size) + options.size) % options.size
        return options[index]
    }
}
