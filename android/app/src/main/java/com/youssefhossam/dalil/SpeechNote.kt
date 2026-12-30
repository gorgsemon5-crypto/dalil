package com.youssefhossam.dalil

import android.content.Context
import android.speech.SpeechRecognizer

/**
 * One line that says, in words, which language Dalil listens in and whether this phone can actually do it.
 *
 * The owner's complaint was concrete: the recogniser was running in English while he spoke Arabic. The
 * language is now Egyptian Arabic everywhere, and when the phone cannot recognise it the screen says so
 * instead of quietly listening in the wrong language.
 */
object SpeechNote {

    /** The language the recogniser is asked for, `ar-EG` first and `ar` as the fallback. */
    fun listeningLanguage(prefs: Prefs): String {
        val list = prefs.languageList
        return list.firstOrNull { it.startsWith("ar-EG", true) }
            ?: list.firstOrNull { it.startsWith("ar", true) }
            ?: VoiceLanguages.ARABIC
    }

    fun line(context: Context, prefs: Prefs): String {
        val lang = listeningLanguage(prefs)
        val recogniser = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
        if (!recogniser) {
            return "الجهاز مفيهوش تعرّف على الكلام — نزّل Speech Services من Play Store، والسمع هيرجع عربي."
        }
        val status = LocalSpeech.status()
        val installedArabic = status.installed.any { it.startsWith("ar", true) }
        val canDownloadArabic = status.downloadable.any { it.startsWith("ar", true) }
        return when {
            installedArabic -> "السمع بالعربي المصري ($lang) — على الجهاز."
            canDownloadArabic -> "السمع بالعربي المصري ($lang) — محتاج تنزّل حزمة العربي من قسم السمع المحلي."
            status.checked && status.supported && status.installed.isNotEmpty() ->
                "الجهاز مش فيه عربي للسمع على الجهاز — السمع بالعربي ($lang) من السحاب، ومحتاج نت."
            else -> "السمع بالعربي المصري ($lang)."
        }
    }
}
