package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards Dalil's colour tokens.
 *
 * res/values/colors.xml is the one place a colour is defined. [DalilPalette] mirrors it for code
 * that paints on a Canvas, where a resource lookup is not available. This test keeps the mirror
 * honest: change a colour in the XML and this fails until the Kotlin constant follows, so a screen
 * can never quietly drift away from the token it is supposed to use.
 */
class DalilTokensTest {

    private fun readColors(dir: String): Map<String, String> {
        val file = File("src/main/res/$dir/colors.xml")
        assertTrue("missing ${file.absolutePath}", file.exists())
        return Regex("<color name=\"([^\"]+)\">#([0-9A-Fa-f]{6,8})</color>")
            .findAll(file.readText())
            // A six-digit value is opaque: normalise it to the ARGB form the palette uses.
            .associate { it.groupValues[1] to it.groupValues[2].uppercase().padStart(8, 'F') }
    }

    private fun argb(value: Int) = String.format("%08X", value)

    /** Every token the Kotlin palette mirrors, as token name to the palette constant's ARGB. */
    private val mirrored = mapOf(
        "text_primary" to DalilPalette.INK,
        "text_secondary" to DalilPalette.DETAIL,
        "text_muted" to DalilPalette.MUTED,
        "border_hairline" to DalilPalette.HAIRLINE,
        "surface_page_top" to DalilPalette.SKY_TOP,
        "surface_page" to DalilPalette.SKY_CALM_TOP,
        "surface_page_bottom" to DalilPalette.SKY_SHEET,
        "surface_card" to DalilPalette.CARD_FILL,
        "surface_field" to DalilPalette.FIELD_FILL,
        "brand_primary" to DalilPalette.SKY_BLUE,
        "brand_blue_500" to DalilPalette.SKY_START,
        "brand_primary_strong" to DalilPalette.SKY_DEEP,
        "brand_accent" to DalilPalette.SKY_CYAN,
        "brand_warm" to DalilPalette.SUN_GOLD,
        "status_error" to DalilPalette.ERROR,
        "status_warning" to DalilPalette.WARN,
        "status_success" to DalilPalette.SEA,
    )

    @Test
    fun lightTokensMatchThePalette() {
        val xml = readColors("values")
        mirrored.forEach { (token, value) ->
            assertEquals("$token in values/colors.xml vs DalilPalette", xml[token], argb(value))
        }
    }

    @Test
    fun everyLightTokenHasADarkValue() {
        val light = readColors("values")
        val dark = readColors("values-night")
        assertEquals("token names differ between light and dark", light.keys.sorted(), dark.keys.sorted())
    }

    @Test
    fun theDarkSchemeIsDark() {
        val dark = readColors("values-night")
        // A dark scheme's page has to be darker than its own text, or it is not a dark scheme.
        val page = dark.getValue("surface_page").takeLast(6).toLong(16)
        val text = dark.getValue("text_primary").takeLast(6).toLong(16)
        assertTrue("surface_page must be darker than text_primary", luminance(page) < luminance(text))
        assertTrue("dark page is not dark enough", luminance(page) < 0.06)
    }

    @Test
    fun theBrandRampGetsLighterTowards50() {
        val light = readColors("values")
        val steps = listOf(950, 900, 800, 700, 600, 500, 400, 300, 200, 100, 50)
        var previous = -1.0
        steps.forEach { step ->
            val hex = light.getValue("brand_blue_$step").takeLast(6).toLong(16)
            val l = luminance(hex)
            assertTrue("brand_blue_$step is not lighter than the step below it", l > previous)
            previous = l
        }
    }

    private fun luminance(rgb: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((rgb shr shift) and 0xFF).toDouble() / 255.0
            return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
