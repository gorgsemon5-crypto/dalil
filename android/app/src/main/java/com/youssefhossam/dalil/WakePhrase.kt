package com.youssefhossam.dalil

/**
 * Recognises the Arabic wake word «دليل» in whatever text a speech recogniser hands back.
 *
 * There is no trained openWakeWord model for an Arabic keyword, so the «دليل» wake path listens with
 * the platform recogniser and matches its text here. The match is deliberately loose about spelling
 * (diacritics, tatweel, alef/ya/ta-marbuta forms, the recogniser splitting «دل يل») and deliberately
 * strict about position: the phrase has to open the utterance (optionally after «يا»), so ordinary
 * talk that merely contains the word «دليل» does not wake the assistant.
 */
object WakePhrase {

    private val DIACRITICS = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]")
    private val TATWEEL = Regex("\\u0640")
    private val NON_WORD = Regex("[^\\p{L}\\p{Nd}]+")

    /** The forms the recogniser actually returns for «دليل», Arabic and Latin. */
    private val ARABIC = setOf("دليل", "دلل")
    private val LATIN = setOf("dalil", "daleel", "daleal", "dalel", "dalleel", "dallil")

    private const val MAX_WORDS = 6

    fun normalize(raw: String): String {
        var s = raw.lowercase()
        s = DIACRITICS.replace(s, "")
        s = TATWEEL.replace(s, "")
        s = s.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا')
        s = s.replace('ى', 'ي').replace('ئ', 'ي').replace('ؤ', 'و').replace('ة', 'ه')
        s = NON_WORD.replace(s, " ")
        return s.trim().replace(Regex("\\s+"), " ")
    }

    /**
     * True when [raw] opens with the wake word: «دليل», «يا دليل», a recogniser split such as
     * «دل يل», or a Latin transliteration. Long sentences never match.
     */
    fun matches(raw: String): Boolean {
        val words = normalize(raw).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty() || words.size > MAX_WORDS) return false
        val first = words[0]
        val second = words.getOrNull(1)

        if (first == "يا" || first == "ya") return second != null && isWakeWord(second)
        if (isWakeWord(first)) return true
        // «دل يل» arrives as two tokens.
        return first == "دل" && second == "يل"
    }

    private fun isWakeWord(word: String): Boolean =
        word in ARABIC || word in LATIN || word.replace(" ", "") in ARABIC

    /** Arabic first token plus a Latin one the recogniser may produce when it hears English. */
    fun hintWords(): List<String> = listOf("دليل", "يا دليل")

    /** The reply must fire once per call, not on every partial result the recogniser repeats. */
    const val COOLDOWN_MS = 4000L

    fun fireAllowed(lastHitAt: Long, now: Long): Boolean = now - lastHitAt >= COOLDOWN_MS
}
