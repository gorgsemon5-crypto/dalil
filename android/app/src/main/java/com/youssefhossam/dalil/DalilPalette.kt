package com.youssefhossam.dalil

/**
 * Dalil's design tokens for Android, from identity kit v2 (31 December 2026).
 *
 * Every constant mirrors a token in res/values/colors.xml, the source of truth; the token name is
 * in the comment. DalilTokensTest fails the build if a value drifts from the XML.
 *
 * The identity: warm ivory paper, deep ink, one loud emerald, brass for touch only.
 */
/**
 * Dalil's design tokens for Android, from identity kit v2 (31 December 2026).
 *
 * Every constant mirrors a token in res/values/colors.xml, the source of truth; the token name is
 * in the comment. DalilTokensTest fails the build if a value drifts from the XML. The helpers below
 * build views from those tokens: a card, a field, a pill, a badge, the page canvas and the orb.
 *
 * The identity: warm ivory paper, deep ink, one loud emerald, brass for touch only.
 */
object DalilPalette {
    // Ink: deep, not black.
    const val INK = 0xFF1A1410.toInt()            // text_primary
    const val DETAIL = 0xFF4A423A.toInt()         // text_secondary
    const val MUTED = 0xFF877A6B.toInt()          // text_muted, for text that is not body copy
    /** Hint text on the cream surface: warm and dark enough to read, not a grey wash. */
    const val HINT = 0xFF5A5148.toInt()
    const val FAINT = 0xFFD4C9B9.toInt()          // text_faint
    const val LINE = 0x140B0F14                   // border_hairline
    const val LINE_STRONG = 0x260B0F14            // border_strong

    // Paper: ivory canvas, one pure white surface.
    const val CANVAS = 0xFFF7F5F0.toInt()         // surface_page
    const val SUNKEN = 0xFFEEEBE2.toInt()         // surface_page_top
    const val SURFACE = 0xFFFBF7F0.toInt()        // surface_page_bottom
    const val CARD_FILL = 0xFFFBF7F0.toInt()      // surface_card
    const val FIELD_FILL = 0xFFEEEBE2.toInt()     // surface_field

    // Brand: one copper, taken from the mark. The emerald names stay where the resource names do,
    // so nothing that reads them breaks; the values are the copper.
    const val BRAND = 0xFFB4692A.toInt()          // brand_primary
    const val BRAND_STRONG = 0xFF8F5520.toInt()   // brand_primary_strong
    const val BRAND_DEEP = 0xFF3B2414.toInt()     // brand_primary_deep, the dark end of the copper
    const val BRAND_LIGHT = 0xFFC87F3A.toInt()    // brand_accent
    const val BRASS = 0xFFB4692A.toInt()          // brand_warm
    /** The pressed and highlighted copper, taken from the mark. */
    const val BRASS_LIGHT = 0xFFC87F3A.toInt()
    const val BRASS_DEEP = 0xFF8F5520.toInt()     // brass_deep
    const val BRASS_SOFT = 0xFFE4D3B4.toInt()     // brass_soft

    // Status: muted, never neon. Success is the copper too — the identity has no second colour.
    const val SUCCESS = 0xFFB4692A.toInt()        // status_success
    const val SUCCESS_LIGHT = 0xFFC87F3A.toInt()  // status_success, the light-on-dark value
    const val WARNING = 0xFFB57614.toInt()        // status_warning
    const val DANGER = 0xFFC0392B.toInt()         // status_error
    const val DANGER_DEEP = 0xFF8F2A1F.toInt()    // status_error darkened for the alert keel
    const val INFO = 0xFF5C4B3B.toInt()           // status_info

    enum class Hue(val start: Int, val end: Int) {
        SKY(0xFFF3E9DA.toInt(), 0xFFC87F3A.toInt()),
        SUN(0xFFE4D3B4.toInt(), 0xFFB08A4F.toInt()),
        CORAL(0xFFF0D3CE.toInt(), 0xFFC0392B.toInt()),
        CLOUD(0xFFF7F5F0.toInt(), 0xFFD4C9B9.toInt()),
        TEAL(0xFFF3E9DA.toInt(), 0xFFB4692A.toInt()),
    }
}
