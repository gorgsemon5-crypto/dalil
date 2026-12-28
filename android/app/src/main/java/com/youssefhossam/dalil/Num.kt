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
}
