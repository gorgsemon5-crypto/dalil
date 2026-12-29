package com.youssefhossam.dalil

/**
 * What the screen says, as words — for «اشرح ده» and «ترجم ده».
 *
 * Sending a screenshot to the model for a question about text is the expensive way: an image costs many
 * times the tokens of the few lines it contains. This reads the same screen as text, keeps the order the
 * user sees, drops the furniture (buttons that repeat, counters, empty labels), and caps the length so a
 * long feed does not cost more than the answer is worth.
 *
 * Pure Kotlin, so what counts as "the words on the screen" is a unit test.
 */
object ScreenText {

    /** The screen's readable content, top to bottom, one line each. */
    fun digest(snap: Snap, maxLines: Int = 24, maxChars: Int = 1400): String {
        val seen = HashSet<String>()
        val lines = ArrayList<String>()
        for (item in snap.items) {
            val text = (item.label.ifBlank { item.value }).trim()
            if (text.length < 2) continue
            if (text.all { it.isDigit() || it in " .,:%+-/" }) continue
            val key = ElementMatcher.normalize(text)
            if (key.isBlank() || !seen.add(key)) continue
            lines += text.take(120)
            if (lines.size >= maxLines) break
        }
        var out = lines.joinToString("\n")
        if (out.length > maxChars) out = out.take(maxChars).substringBeforeLast(' ')
        return out
    }

    /** True when the request is about the screen in front of the user. */
    fun isScreenRequest(spoken: String): Boolean {
        val t = Words.norm(spoken)
        if (t.isBlank()) return false
        val words = listOf(
            "الشاشه", "الشاشة", "ده", "دي", "اللي قدامي", "اللي امامي", "الصفحه", "الصفحه",
            "this screen", "the screen", "this page", "what is this", "what's this",
        )
        val asks = listOf(
            "اشرح", "اشرحي", "فسر", "فسرلي", "يعني ايه", "ايه ده", "ترجم", "ترجملي",
            "explain", "translate", "what does", "what is", "mean",
        )
        return words.any { t.contains(it) } && asks.any { t.contains(it) }
    }

    /** Which of the two the user asked for. */
    fun mode(spoken: String): Mode {
        val t = Words.norm(spoken)
        return if (t.contains("ترجم") || t.contains("translate")) Mode.TRANSLATE else Mode.EXPLAIN
    }

    enum class Mode { EXPLAIN, TRANSLATE }

    /** The instruction handed to the model together with the screen text. */
    fun prompt(mode: Mode, arabic: Boolean): String = when (mode) {
        Mode.TRANSLATE ->
            if (arabic) "ترجم النص اللي جاي للعربي في سطرين بالكتير، من غير شرح."
            else "Translate the text below to English in at most two lines, no commentary."
        Mode.EXPLAIN ->
            if (arabic) "اشرح النص اللي جاي في ٣ سطور بالكتير: هو إيه، وإيه المطلوب من المستخدم لو فيه."
            else "Explain the text below in at most three lines: what it is and what the user has to do, if anything."
    }
}
