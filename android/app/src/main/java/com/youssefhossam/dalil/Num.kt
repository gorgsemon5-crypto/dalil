package com.youssefhossam.dalil

/**
 * One number system for the whole app.
 *
 * The Arabic interface writes its numbers in Arabic-Indic digits, the English one in Latin digits, and
 * nothing mixes the two on a screen. Every place that shows a number goes through here.
 */
object Num {
    private const val ARABIC = "٠١٢٣٤٥٦٧٨٩"

    /** Latin digits to Arabic-Indic, leaving every other character exactly as it was. */
    fun arabic(text: String): String {
        var needed = false
        for (c in text) if (c in '0'..'9') { needed = true; break }
        if (!needed) return text
        val out = StringBuilder(text.length)
        for (c in text) out.append(if (c in '0'..'9') ARABIC[c - '0'] else c)
        return out.toString()
    }

    /** The digit style of the interface language. */
    fun localize(text: String, arabicUi: Boolean): String = if (arabicUi) arabic(text) else text

    /** A version like `1.0.27` written the way the interface writes numbers. */
    fun version(name: String, arabicUi: Boolean): String = localize(name, arabicUi)
}
