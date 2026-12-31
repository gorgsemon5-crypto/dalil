package com.youssefhossam.dalil

/**
 * The one decision the two-path hearing makes: does this sentence stay on the phone, or does Google hear it again?
 *
 * tinyasr is the engine that always answers, and it is the right one for the short Egyptian commands Dalil runs
 * most of the time. Google's transcriber is better at the things a small on-device model is worst at: numbers,
 * names written in Latin letters, and a sentence whose ending the local model was not sure about. So the local
 * text is used unless one of those shows up, and the cloud pass is skipped entirely when there is no key or no
 * connection — a worse transcript is still better than a sentence that was lost.
 *
 * This is a pure function on purpose: the rule is tested without a microphone, a phone or a network.
 */
object TinyAsrRouting {

    /** Below this, the model's end-of-turn head is not saying the sentence ended; the tail is a guess. */
    const val SURE = 0.5f

    /** A single word that took this long to say is usually a name the model did not know. */
    const val LONG_UTTERANCE_MS = 1500L

    private val LATIN = Regex("[A-Za-z]")

    /** [reason] is the words the log and the settings screen use, or empty when the sentence stayed local. */
    data class Decision(val toCloud: Boolean, val reason: String)

    /**
     * @param text what tinyasr heard, already trimmed
     * @param eou the model's end-of-turn probability for the last sentence (0 when it did not say)
     * @param speechMs how long the utterance took, in milliseconds
     * @param online a network is up right now
     * @param cloudReady a Gemini key is set, so a cloud pass is possible at all
     */
    fun decide(text: String, eou: Float, speechMs: Long, online: Boolean, cloudReady: Boolean): Decision {
        val clean = text.trim()
        if (clean.isEmpty()) return Decision(false, "")
        if (!cloudReady) return Decision(false, "")
        if (!online) return Decision(false, "")
        if (clean.any { it.isDigit() }) return Decision(true, "فيه أرقام")
        if (LATIN.containsMatchIn(clean)) return Decision(true, "فيه كلمة بحروف لاتينية")
        if (eou > 0f && eou < SURE) return Decision(true, "الموديل مش متأكد من آخر الجملة")
        val words = clean.split(Regex("\\s+")).count { it.isNotBlank() }
        if (words <= 1 && speechMs >= LONG_UTTERANCE_MS) return Decision(true, "كلمة واحدة من كلام طويل")
        if (clean.length <= 2) return Decision(true, "قصير أوي")
        return Decision(false, "")
    }
}
