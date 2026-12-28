package com.youssefhossam.dalil

/**
 * Picks the element the user meant on the current screen, without asking a model.
 *
 * This is the cheap half of grounding: the screen tree is already on the device, so matching a spoken
 * order like «دوس على إرسال» or «افتح الإعدادات» against the elements on screen costs nothing and saves
 * a whole model round. It is pure Kotlin — no Android types — so the scoring is unit tested on its own,
 * and the task engine is the only thing that calls it.
 *
 * Arabic is normalised before comparing: diacritics, alef/hamza forms, teh marbuta, yeh/alef maqsura,
 * tatweel and Arabic-Indic digits all collapse to one form, so «إرسال» and «ارسال» are the same word.
 */
object ElementMatcher {

    /** The little the matcher needs to know about an element on screen. */
    data class Element(
        val id: Int,
        val text: String = "",
        val desc: String = "",
        val className: String = "",
        val parent: String = "",
    )

    data class Match(val element: Element, val score: Double)

    data class Result(
        /** Best element, or null when nothing scored above [MIN_SCORE]. */
        val best: Match?,
        /** Second best, used to tell «this one» from «one of these two». */
        val runnerUp: Match? = null,
        /** True when the top two are close enough that the user should choose. */
        val ambiguous: Boolean = false,
    ) {
        val element get() = best?.element
    }

    /** Words that mean the same button in the two languages the user actually mixes. */
    private val SYNONYM_GROUPS: List<List<String>> = listOf(
        listOf("send", "إرسال", "ارسال", "ابعت", "ارسل", "بعت", "submit"),
        listOf("search", "بحث", "ابحث", "دور", "find"),
        listOf("back", "رجوع", "ارجع", "return"),
        listOf("settings", "اعدادات", "الاعدادات", "setting"),
        listOf("whatsapp", "واتساب", "وتس"),
        listOf("call", "اتصال", "اتصل", "كلم", "dial"),
        listOf("message", "رسالة", "رساله", "مسج", "sms"),
        listOf("cancel", "إلغاء", "الغاء", "الغي", "الغا"),
        listOf("ok", "موافق", "تمام", "حسنا", "okay", "done"),
        listOf("next", "التالي", "بعدين", "continue", "متابعة"),
        listOf("close", "اقفل", "اغلق", "إغلاق", "dismiss"),
        listOf("play", "شغل", "تشغيل"),
        listOf("pause", "وقف", "ايقاف", "إيقاف", "stop"),
        listOf("delete", "مسح", "حذف", "امسح", "remove"),
        listOf("share", "مشاركة", "شارك"),
        listOf("reply", "رد", "ردود"),
        listOf("home", "الرئيسية", "الرئيسيه"),
        listOf("camera", "كاميرا", "الكاميرا"),
        listOf("photos", "صور", "الصور", "معرض", "gallery"),
    )

    /** Built from the normalised forms, so a hamza the user typed never misses the synonym table. */
    private val SYNONYMS: Map<String, String> by lazy {
        buildMap {
            for (group in SYNONYM_GROUPS) {
                val key = normalize(group.first())
                for (word in group) put(normalize(word), key)
            }
        }
    }

    private const val MIN_SCORE = 0.55
    private const val AMBIGUOUS_MARGIN = 0.08

    /** The normalised form used for every comparison: Arabic folded, digits latin, punctuation gone. */
    fun normalize(raw: String): String {
        val noTashkeel = buildString {
            for (ch in raw) {
                if (ch.code in 0x064B..0x0652 || ch.code == 0x0670 || ch.code == 0x0640) continue
                append(ch)
            }
        }
        val folded = buildString {
            for (ch in noTashkeel) {
                val c = when (ch) {
                    'أ', 'إ', 'آ', 'ٱ', 'ٲ', 'ٳ' -> 'ا'
                    'ى', 'ﻯ', 'ﻰ' -> 'ي'
                    'ة' -> 'ه'
                    'ؤ' -> 'و'
                    'ئ' -> 'ي'
                    'ء' -> '\u0000'
                    '٠' -> '0'; '١' -> '1'; '٢' -> '2'; '٣' -> '3'; '٤' -> '4'
                    '٥' -> '5'; '٦' -> '6'; '٧' -> '7'; '٨' -> '8'; '٩' -> '9'
                    else -> ch
                }
                if (c == '\u0000') continue
                append(c)
            }
        }.lowercase()
        val words = folded.replace(Regex("[\\p{Punct}«»،؛؟…]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return words
    }

    /** One word folded to its synonym key, so «ابعت» and «send» compare equal. */
    private fun key(word: String): String = SYNONYMS[word] ?: word

    private fun keys(text: String): List<String> = normalize(text).split(' ').filter { it.isNotEmpty() }.map(::key)

    /**
     * Scores how well [query] names [element]. 1.0 is a word-for-word match of the visible text; the
     * score drops as the wording drifts, and a description match counts slightly less than the label.
     */
    fun score(query: String, element: Element): Double {
        val q = keys(query)
        if (q.isEmpty()) return 0.0
        val label = keys(element.text)
        val desc = keys(element.desc)
        val best = maxOf(pairScore(q, label), pairScore(q, desc) * 0.92)
        if (best == 0.0) return 0.0
        // A button that also carries a class we recognise is a slightly safer bet than a bare label.
        val classBonus = if (element.className.isNotEmpty() && isButtonLike(element.className)) 0.03 else 0.0
        return (best + classBonus).coerceAtMost(1.0)
    }

    private fun isButtonLike(cls: String): Boolean {
        val c = cls.lowercase()
        return c.contains("button") || c.contains("imagebutton") ||
            c.contains("edittext") || c.contains("tab") || c.contains("checkbox") || c.contains("switch")
    }

    private fun pairScore(query: List<String>, candidate: List<String>): Double {
        if (candidate.isEmpty()) return 0.0
        val q = query.joinToString(" ")
        val c = candidate.joinToString(" ")
        if (q == c) return 0.97
        if (c.startsWith(q) || q.startsWith(c)) return 0.86
        if (c.contains(q)) return 0.78
        // Every word the user said appears somewhere in the element: «محمد واتساب» finds «محمد».
        val hit = query.count { it in candidate }
        if (hit == query.size) return 0.72
        // The element is a subset of what was said, the usual case for short button labels.
        val back = candidate.count { it in query }
        if (back == candidate.size) return 0.66
        return hit.toDouble() / query.size * 0.5
    }

    /** The best element for [query], with a second opinion when the top two are too close to call. */
    fun best(query: String, elements: List<Element>): Result {
        val scored = elements.mapNotNull { el ->
            val s = score(query, el)
            if (s >= MIN_SCORE) Match(el, s) else null
        }.sortedByDescending { it.score }
        if (scored.isEmpty()) return Result(null)
        val first = scored[0]
        val second = scored.getOrNull(1)
        val ambiguous = second != null && first.score - second.score < AMBIGUOUS_MARGIN
        return Result(first, second, ambiguous)
    }
}
