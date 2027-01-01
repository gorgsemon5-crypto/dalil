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
 *
 * The values come from identity kit v2 (31 December 2026): warm ivory paper, deep ink, one emerald,
 * brass for touch only.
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
        "text_faint" to DalilPalette.FAINT,
        "border_hairline" to DalilPalette.LINE,
        "border_strong" to DalilPalette.LINE_STRONG,
        "surface_page_top" to DalilPalette.SUNKEN,
        "surface_page" to DalilPalette.CANVAS,
        "surface_page_bottom" to DalilPalette.SURFACE,
        "surface_card" to DalilPalette.CARD_FILL,
        "surface_field" to DalilPalette.FIELD_FILL,
        "brand_primary" to DalilPalette.BRAND,
        "brand_emerald_500" to DalilPalette.BRAND,
        "brand_primary_strong" to DalilPalette.BRAND_STRONG,
        "brand_primary_deep" to DalilPalette.BRAND_DEEP,
        "brand_accent" to DalilPalette.BRAND_LIGHT,
        "brand_warm" to DalilPalette.BRASS,
        "brass_deep" to DalilPalette.BRASS_DEEP,
        "brass_soft" to DalilPalette.BRASS_SOFT,
        "status_success" to DalilPalette.SUCCESS,
        "status_warning" to DalilPalette.WARNING,
        "status_error" to DalilPalette.DANGER,
        "status_info" to DalilPalette.INFO,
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
        assertTrue("dark page is not dark enough", luminance(page) < 0.01)
    }

    @Test
    fun theEmeraldRampGetsLighterTowards50() {
        val light = readColors("values")
        val steps = listOf(900, 700, 500, 300, 50)
        var previous = -1.0
        steps.forEach { step ->
            val hex = light.getValue("brand_emerald_$step").takeLast(6).toLong(16)
            val l = luminance(hex)
            assertTrue("brand_emerald_$step is not lighter than the step below it", l > previous)
            previous = l
        }
    }

    /** The paper rule: warm ivory on the marble, and a warm white for anything raised on it. */
    @Test
    fun thePageIsWarmAndTheCardIsWarmWhite() {
        val light = readColors("values")
        assertEquals("surface_page must be the nebula canvas", "FFF7F6F2", light.getValue("surface_page"))
        assertEquals("surface_card must be the raised white", "FFFFFFFF", light.getValue("surface_card"))
    }

    private fun luminance(rgb: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((rgb shr shift) and 0xFF).toDouble() / 255.0
            return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
