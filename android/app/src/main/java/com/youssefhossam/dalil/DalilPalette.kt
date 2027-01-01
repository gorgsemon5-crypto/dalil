package com.youssefhossam.dalil

/**
 * Dalil design tokens (premium neutral identity). Every constant mirrors res/values/colors.xml;
 * DalilTokensTest fails the build if a value drifts.
 *
 * Language: warm paper, deep ink, one calm teal accent. No neon, no decorative gradients.
 * The mark is the Dalil Compass: open ring + needle + hub.
 */
object DalilPalette {
    const val INK = 0xFF14181D.toInt()            // text_primary
    const val DETAIL = 0xFF454E59.toInt()         // text_secondary
    const val MUTED = 0xFF7D8794.toInt()          // text_muted
    const val HINT = 0xFF5A636E.toInt()
    const val FAINT = 0xFFC9D1D9.toInt()          // text_faint
    const val LINE = 0x1414181D                   // border_hairline
    const val LINE_STRONG = 0x2614181D            // border_strong

    const val CANVAS = 0xFFF7F6F2.toInt()         // surface_page
    const val SUNKEN = 0xFFF1EFE9.toInt()         // surface_page_top
    const val SURFACE = 0xFFFFFFFF.toInt()        // surface_page_bottom
    const val CARD_FILL = 0xFFFFFFFF.toInt()      // surface_card
    const val FIELD_FILL = 0xFFF1EFE9.toInt()     // surface_field

    const val BRAND = 0xFF177E70.toInt()          // brand_primary
    const val BRAND_STRONG = 0xFF14655C.toInt()   // brand_primary_strong
    const val BRAND_DEEP = 0xFF122E2B.toInt()     // brand_primary_deep
    const val BRAND_LIGHT = 0xFF3FA08F.toInt()    // brand_accent
    const val BRASS = 0xFF177E70.toInt()          // brand_warm (legacy name, accent value)
    const val BRASS_LIGHT = 0xFF3FA08F.toInt()
    const val BRASS_DEEP = 0xFF14655C.toInt()     // brass_deep
    const val BRASS_SOFT = 0xFFD9E8E3.toInt()     // brass_soft

    const val SUCCESS = 0xFF1E7A46.toInt()        // status_success
    const val SUCCESS_LIGHT = 0xFF4CC38A.toInt()
    const val WARNING = 0xFF9A6A14.toInt()        // status_warning
    const val DANGER = 0xFFB3261E.toInt()         // status_error
    const val DANGER_DEEP = 0xFF8C1D18.toInt()
    const val INFO = 0xFF4A5A66.toInt()           // status_info

    const val AI_VIOLET = 0xFF14655C.toInt()
    const val AI_VIOLET_DEEP = 0xFF122E2B.toInt()
    const val AI_CYAN = 0xFF177E70.toInt()
    const val AI_CYAN_LIGHT = 0xFF6FBFA9.toInt()
    const val AI_PINK = 0xFF177E70.toInt()

    enum class Hue(val start: Int, val end: Int) {
        SKY(0xFF177E70.toInt(), 0xFF14655C.toInt()),
        SUN(0xFF3FA08F.toInt(), 0xFF177E70.toInt()),
        CORAL(0xFFB3261E.toInt(), 0xFF8C1D18.toInt()),
        CLOUD(0xFFF1EFE9.toInt(), 0xFFC9D1D9.toInt()),
        TEAL(0xFF177E70.toInt(), 0xFF122E2B.toInt()),
    }

    // ---- Appearance (system | light | dark) ----
    // The constants above are the light scheme and the source of truth for the token test.
    // These getters resolve the active scheme from the app's own uiMode, so the orb, the cards
    // and the page all agree with the Appearance setting — and with the system when it says so.

    fun isDarkNight(uiMode: Int): Boolean =
        (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    private fun pick(dark: Boolean, light: Int, darkValue: Int): Int = if (dark) darkValue else light

    fun textPrimary(dark: Boolean) = pick(dark, INK, 0xFFF2F3F5.toInt())
    fun textSecondary(dark: Boolean) = pick(dark, DETAIL, 0xFFAEB6BE.toInt())
    fun textMuted(dark: Boolean) = pick(dark, MUTED, 0xFF8B949E.toInt())
    fun textFaint(dark: Boolean) = pick(dark, FAINT, 0xFF4A525B.toInt())
    fun line(dark: Boolean) = pick(dark, LINE, 0x2EF2F3F5)
    fun lineStrong(dark: Boolean) = pick(dark, LINE_STRONG, 0x4DF2F3F5)

    fun page(dark: Boolean) = pick(dark, CANVAS, 0xFF0B0E12.toInt())
    fun pageTop(dark: Boolean) = pick(dark, SUNKEN, 0xFF171B20.toInt())
    fun pageBottom(dark: Boolean) = pick(dark, SURFACE, 0xFF11151A.toInt())
    // The dark cards are glass: a thin sheet of light over the near-black page, never a solid slab.
    fun cardFill(dark: Boolean) = pick(dark, CARD_FILL, 0x12F2F3F5)
    fun fieldFill(dark: Boolean) = pick(dark, FIELD_FILL, 0x1AF2F3F5)

    fun brand(dark: Boolean) = pick(dark, BRAND, 0xFF3FA08F.toInt())
    fun brandStrong(dark: Boolean) = pick(dark, BRAND_STRONG, 0xFF6FBFA9.toInt())
    fun brandDeep(dark: Boolean) = pick(dark, BRAND_DEEP, 0xFF0E2A26.toInt())
    fun brandLight(dark: Boolean) = pick(dark, BRAND_LIGHT, 0xFF6FBFA9.toInt())
    fun brassSoft(dark: Boolean) = pick(dark, BRASS_SOFT, 0xFF1C3A34.toInt())

    fun success(dark: Boolean) = pick(dark, SUCCESS, 0xFF4CC38A.toInt())
    fun warning(dark: Boolean) = pick(dark, WARNING, 0xFFE0A83C.toInt())
    fun danger(dark: Boolean) = pick(dark, DANGER, 0xFFE0655A.toInt())
    fun dangerDeep(dark: Boolean) = pick(dark, DANGER_DEEP, 0xFFE0655A.toInt())
    fun info(dark: Boolean) = pick(dark, INFO, 0xFF9DB2C1.toInt())

    /** The one dark value per token, mirrored from values-night/colors.xml (test-guarded). */
    fun surfaceDark(dark: Boolean) = page(dark)
}
