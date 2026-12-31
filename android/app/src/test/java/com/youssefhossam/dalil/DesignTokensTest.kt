package com.youssefhossam.dalil

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The design tokens cannot drift.
 *
 * DESIGN.md is the source of truth; `tools/gen_tokens.py` writes colors.xml and DalilPalette.kt from it.
 * This test reads all three and fails when one of them was edited by hand, when a colour exists in only
 * one place, or when a value changed in one file and not the others. That is what keeps a single palette
 * instead of the two that used to live in DiveTheme.kt and notif_colors.xml.
 */
class DesignTokensTest {

    /**
     * The unit tests run with the module directory (`android/app`) as the working directory, so the
     * repository root is two levels up. Walked instead of assumed, because the Gradle task can be started
     * from either the module or the root.
     */
    private val root: File = run {
        var dir: File? = File("").canonicalFile
        while (dir != null && !File(dir, "DESIGN.md").exists()) dir = dir.parentFile
        dir ?: error("DESIGN.md not found above ${File("").canonicalFile}")
    }
    private val design = File(root, "DESIGN.md")
    private val colorsXml = File(root, "android/app/src/main/res/values/colors.xml")
    private val paletteKt = File(root, "android/app/src/main/java/com/youssefhossam/dalil/DalilPalette.kt")

    private fun designColours(section: String = "color"): Map<String, String> {
        val text = design.readText()
        val block = Regex("```yaml\\n(.*?)```", RegexOption.DOT_MATCHES_ALL).find(text)?.groupValues?.get(1)
            ?: error("DESIGN.md has no yaml block")
        val out = mutableMapOf<String, String>()
        var inside = false
        for (line in block.lines()) {
            if (line.trim() == "$section:") { inside = true; continue }
            if (inside && line.isNotEmpty() && !line.startsWith(" ")) break
            if (!inside) continue
            val m = Regex("""^\s{2}([a-z0-9-]+):\s*"(#[0-9A-Fa-f]+)"""").find(line) ?: continue
            // Kotlin holds ARGB; DESIGN.md writes RGB when the colour is opaque. Compare in ARGB.
            val hex = m.groupValues[2].uppercase()
            out[m.groupValues[1]] = if (hex.length == 7) "#FF" + hex.substring(1) else hex
        }
        return out
    }

    private fun xmlColours(): Map<String, String> =
        Regex("""<color name="dalil_([a-z0-9_]+)">(#[0-9A-Fa-f]+)</color>""")
            .findAll(colorsXml.readText())
            .associate {
                val hex = it.groupValues[2].uppercase()
                it.groupValues[1].replace('_', '-') to (if (hex.length == 7) "#FF" + hex.substring(1) else hex)
            }

    private fun kotlinColours(): Map<String, String> =
        Regex("""const val ([A-Z0-9_]+) = 0x([0-9A-Fa-f]{8})\.toInt\(\)""")
            .findAll(paletteKt.readText())
            .associate { it.groupValues[1].lowercase().replace('_', '-') to "#" + it.groupValues[2].uppercase() }

    @Test fun theThreeFilesAgree() {
        val design = designColours()
        assertTrue("DESIGN.md has no colours", design.isNotEmpty())
        assertEquals("colors.xml does not match DESIGN.md", design, xmlColours())
        assertEquals("DalilPalette.kt does not match DESIGN.md", design, kotlinColours())
    }

    @Test fun theNightValuesMatchToo() {
        val night = File(root, "android/app/src/main/res/values-night/colors.xml")
        assertTrue("the night palette is missing", night.exists())
        val design = designColours("color-night")
        val xml = Regex("""<color name="dalil_([a-z0-9_]+)">(#[0-9A-Fa-f]+)</color>""")
            .findAll(night.readText())
            .associate {
                val hex = it.groupValues[2].uppercase()
                it.groupValues[1].replace('_', '-') to (if (hex.length == 7) "#FF" + hex.substring(1) else hex)
            }
        assertEquals(design, xml)
    }

    @Test fun noColourIsDeclaredTwiceInTheApp() {
        // The old notif_colors.xml duplicated eight values by hand. It is gone; nothing else may hold colours.
        val stray = File(root, "android/app/src/main/res/values/notif_colors.xml")
        assertTrue("notif_colors.xml is back; colours belong in DESIGN.md", !stray.exists())
    }
}
