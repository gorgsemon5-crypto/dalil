package com.youssefhossam.dalil

/**
 * Dalil AI design tokens for Android. Every constant mirrors res/values/colors.xml (source of truth);
 * DalilTokensTest fails the build if a value drifts.
 *
 * Identity "Nebula": deep navy ink, violet primary, cyan accent. Dark-first, light mirror.
 * The mark is a glowing "د" orb with sound waves — the assistant that hears and guides.
 */
object DalilPalette {
    const val INK = 0xFF0B1020.toInt()            // text_primary
    const val DETAIL = 0xFF3F4763.toInt()         // text_secondary
    const val MUTED = 0xFF7A8299.toInt()          // text_muted
    const val HINT = 0xFF5B6478.toInt()
    const val FAINT = 0xFFCBD5E1.toInt()          // text_faint
    const val LINE = 0x140B1020                   // border_hairline
    const val LINE_STRONG = 0x260B1020            // border_strong

    const val CANVAS = 0xFFF6F7FB.toInt()         // surface_page
    const val SUNKEN = 0xFFEEF2FF.toInt()         // surface_page_top
    const val SURFACE = 0xFFFFFFFF.toInt()        // surface_page_bottom
    const val CARD_FILL = 0xFFFFFFFF.toInt()      // surface_card
    const val FIELD_FILL = 0xFFEEF2FF.toInt()     // surface_field

    const val BRAND = 0xFF7C3AED.toInt()          // brand_primary
    const val BRAND_STRONG = 0xFF6D28D9.toInt()   // brand_primary_strong
    const val BRAND_DEEP = 0xFF1E1B4B.toInt()     // brand_primary_deep
    const val BRAND_LIGHT = 0xFF06B6D4.toInt()    // brand_accent (cyan)
    const val BRASS = 0xFF7C3AED.toInt()          // brand_warm (kept name, violet value)
    const val BRASS_LIGHT = 0xFF06B6D4.toInt()
    const val BRASS_DEEP = 0xFF0891B2.toInt()     // brass_deep
    const val BRASS_SOFT = 0xFFCFFAFE.toInt()     // brass_soft

    const val SUCCESS = 0xFF059669.toInt()        // status_success
    const val SUCCESS_LIGHT = 0xFF34D399.toInt()
    const val WARNING = 0xFFD97706.toInt()        // status_warning
    const val DANGER = 0xFFDC2626.toInt()         // status_error
    const val DANGER_DEEP = 0xFF991B1B.toInt()
    const val INFO = 0xFF2563EB.toInt()           // status_info

    // Gradient helpers for the AI identity: violet -> cyan.
    const val AI_VIOLET = 0xFF7C3AED.toInt()
    const val AI_VIOLET_DEEP = 0xFF4C1D95.toInt()
    const val AI_CYAN = 0xFF06B6D4.toInt()
    const val AI_CYAN_LIGHT = 0xFF67E8F9.toInt()
    const val AI_PINK = 0xFFEC4899.toInt()

    enum class Hue(val start: Int, val end: Int) {
        SKY(0xFF7C3AED.toInt(), 0xFF06B6D4.toInt()),
        SUN(0xFF8B5CF6.toInt(), 0xFF22D3EE.toInt()),
        CORAL(0xFFEC4899.toInt(), 0xFF7C3AED.toInt()),
        CLOUD(0xFFEEF2FF.toInt(), 0xFFCBD5E1.toInt()),
        TEAL(0xFF06B6D4.toInt(), 0xFF2563EB.toInt()),
    }
}
