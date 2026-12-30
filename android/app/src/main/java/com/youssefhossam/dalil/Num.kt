package com.youssefhossam.dalil

/**
 * One number system for the whole app: Latin digits, 0-9, in both languages.
 *
 * The owner asked for English numerals in the Arabic interface too, so nothing converts to Arabic-Indic
 * digits any more. The helpers stay as the single place a number is formatted, so a future change lands
 * here instead of in a hundred call sites.
 */
object Num {

    /** Kept for callers that still name the Arabic form: the answer is the same text. */
    fun arabic(text: String): String = text

    /** The digits of the interface: Latin, whatever the language. */
    fun localize(text: String, arabicUi: Boolean): String = text

    fun version(name: String, arabicUi: Boolean): String = name

    /**
     * Any text that came out of a formatter, with Arabic-Indic digits turned back into 0-9. A safety net
     * under the app's Latin-digit locale, for formatters built before the app started.
     */
    fun digits(text: String): String {
        if (text.isEmpty()) return text
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(
                when (ch) {
                    in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
                    in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
                    else -> ch
                }
            )
        }
        return sb.toString()
    }
}
