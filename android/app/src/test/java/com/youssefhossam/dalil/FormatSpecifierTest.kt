package com.youssefhossam.dalil

import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A guard over every string that carries format specifiers.
 *
 * The report screen crashed on the phone with `IllegalFormatConversionException: f != java.lang.Integer`.
 * The cause was one string: four positional `%1$d..%4$d` followed by an ordinary `%.2f`. Java's formatter
 * keeps two counters, so the ordinary specifier took argument one, an Int, and the screen died. No test
 * looked at the specifiers at all. This one does, for both languages, so the same class of bug cannot
 * reach a phone again.
 */
class FormatSpecifierTest {

    private fun resources(): List<File> = listOf(
        File("src/main/res/values/strings.xml"),
        File("src/main/res/values-ar/strings.xml"),
    ).filter { it.exists() }

    private val specifier = Regex("""%(?:(\d+)\$)?[-#+ 0,(]*\d*(?:\.\d+)?([a-zA-Z%])""")

    private fun entries(file: File): List<Pair<String, String>> =
        Regex("""<string name="([^"]+)">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(file.readText())
            .map { it.groupValues[1] to it.groupValues[2] }
            .toList()

    @Test fun everyStringUsesOneKindOfSpecifierAndInOrder() {
        val problems = mutableListOf<String>()
        for (file in resources()) {
            for ((name, text) in entries(file)) {
                val specs = specifier.findAll(text).filter { it.value != "%%" }.toList()
                if (specs.isEmpty()) continue
                val indexed = specs.filter { it.groupValues[1].isNotEmpty() }
                val plain = specs.filter { it.groupValues[1].isEmpty() }
                if (indexed.isNotEmpty() && plain.isNotEmpty()) {
                    problems += "${file.name}:$name mixes positional and plain specifiers (${plain.joinToString { it.value }})"
                    continue
                }
                if (indexed.isNotEmpty()) {
                    // Repeating an index is fine ("%1$s ... %1$s"); skipping one is a missing argument.
                    val numbers = indexed.map { it.groupValues[1].toInt() }.toSet()
                    if (numbers != (1..numbers.max()).toSet()) {
                        problems += "${file.name}:$name uses positional indexes ${numbers.sorted()}"
                    }
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test fun theWakeCountsLineFormatsWithFourIntsAndAFloat() {
        // The exact shape that crashed: four integers, then the mean confidence as the fifth argument.
        val line = "today %1\$d · total %2\$d · %3\$d with a request · %4\$d with none · mean confidence %5\$.2f"
        val out = String.format(Locale.US, line, 3, 9, 7, 2, 0.94f)
        assertTrue(out.contains("mean confidence 0.94"))
        assertTrue(out.contains("today 3"))
    }
}
