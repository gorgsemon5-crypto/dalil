package com.youssefhossam.dalil

/**
 * What Dalil listens for, spelled out for the recogniser.
 *
 * tinyasr takes the phrases it should expect and gives them a bonus while it decides between words that sound
 * alike; the library keeps at most [LIMIT] of them, so this list is the Egyptian commands the app actually runs,
 * written the way they are said, not a dictionary. Short words that the model already knows are dropped by the
 * library itself, which is why the list is made of whole commands ("كام الساعة", "ابعت واتساب") rather than
 * single letters of intent.
 */
object TinyAsrBias {

    /** The library's own cap on biased phrases. Anything past it is ignored, so the list is cut here, not there. */
    const val LIMIT = 32

    /** Dalil's own commands, in Egyptian Arabic, most used first. */
    val COMMANDS: List<String> = listOf(
        "افتح يوتيوب",
        "افتح واتساب",
        "افتح الكاميرا",
        "اقفل التطبيق",
        "ابعت رسالة",
        "ابعت واتساب",
        "نبهني",
        "فكرني",
        "كام الساعة",
        "صوّر الشاشة",
        "ارسم",
        "اكتب",
        "شغل الموسيقى",
        "وقف الموسيقى",
        "وريني",
        "اقرا الشاشة",
        "سجل الشاشة",
        "كلم",
        "واتساب",
        "تليجرام",
        "يوتيوب",
        "جوجل",
        "انستجرام",
        "فيسبوك",
        "تيك توك",
        "سبوتيفاي",
        "نتفليكس",
    )

    /**
     * The list handed to the library: the commands, then the app names installed on this phone while there is
     * room. Order is kept, repeats are dropped, and nothing past [LIMIT] is sent.
     */
    fun phrases(appNames: List<String> = emptyList()): List<String> {
        val out = ArrayList<String>(LIMIT)
        val seen = HashSet<String>()
        for (raw in COMMANDS + appNames) {
            val phrase = raw.trim().replace(Regex("\\s+"), " ")
            if (phrase.isEmpty()) continue
            val key = phrase.lowercase()
            if (!seen.add(key)) continue
            out += phrase
            if (out.size == LIMIT) break
        }
        return out
    }
}
