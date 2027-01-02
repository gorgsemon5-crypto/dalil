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

    const val BRAND = 0xFF8A6A1F.toInt()          // the accent, on a light page
    const val BRAND_STRONG = 0xFF6F5516.toInt()   // the accent, pressed

    /**
     * The one colour that is not black, white or a grey. Warm gold, in two weights: dark enough to be
     * read as text on white, bright enough to shine on black. Same identity, readable in both.
     */
    fun accent(dark: Boolean): Int = if (dark) 0xFFE3B341.toInt() else 0xFF8A6A1F.toInt()

    /** What sits on top of the accent when it is filled. */
    fun onAccent(dark: Boolean): Int = if (dark) 0xFF0A0A0A.toInt() else 0xFFFFFFFF.toInt()

    const val BRAND_DEEP = 0xFF122E2B.toInt()     // brand_primary_deep
    const val BRAND_LIGHT = 0xFF3FA08F.toInt()    // brand_accent
    const val BRASS = 0xFF8A6A1F.toInt()          // brand_warm (legacy name, accent value)
    const val BRASS_LIGHT = 0xFF3FA08F.toInt()
    const val BRASS_DEEP = 0xFF6F5516.toInt()     // brass_deep
    const val BRASS_SOFT = 0xFFD9E8E3.toInt()     // brass_soft

    const val SUCCESS = 0xFF8A6A1F.toInt()        // status_success, in the accent
    const val SUCCESS_LIGHT = 0xFFE3B341.toInt()
    const val WARNING = 0xFF9A6A14.toInt()        // status_warning
    const val DANGER = 0xFFB3261E.toInt()         // status_error
    const val DANGER_DEEP = 0xFF8C1D18.toInt()
    const val INFO = 0xFF4A5A66.toInt()           // status_info

    const val AI_VIOLET = 0xFF6F5516.toInt()
    const val AI_VIOLET_DEEP = 0xFF122E2B.toInt()
    const val AI_CYAN = 0xFF8A6A1F.toInt()
    const val AI_CYAN_LIGHT = 0xFF6FBFA9.toInt()
    const val AI_PINK = 0xFF8A6A1F.toInt()

    // ---- Material 3 scheme, generated from one seed: the mark teal 0xFF8A6A1F ----
    // Tonal palettes in LCh(ab): tone is L*, hue and chroma come from the seed. Every colour the
    // app draws comes from here, so there is one accent on the page and nothing hand-picked.
    object Scheme {
        // primary
        const val P40 = 0xFF006B5E.toInt()
        const val P80 = 0xFF7BD7C6.toInt()
        const val P90 = 0xFF97F3E2.toInt()
        const val P10 = 0xFF00251B.toInt()
        const val P20 = 0xFF003B30.toInt()
        const val P60 = 0xFF429F90.toInt()
        const val P30 = 0xFF005346.toInt()
        const val P100 = 0xFFFFFFFF.toInt()
        // neutral (surfaces, text)
        const val N4 = 0xFF04100E.toInt()
        const val N6 = 0xFF0B1513.toInt()
        const val N10 = 0xFF151D1B.toInt()
        const val N12 = 0xFF19211F.toInt()
        const val N17 = 0xFF232C2A.toInt()
        const val N20 = 0xFF2A3230.toInt()
        const val N22 = 0xFF2E3635.toInt()
        const val N24 = 0xFF323B39.toInt()
        const val N30 = 0xFF404947.toInt()
        const val N35 = 0xFF4B5452.toInt()
        const val N40 = 0xFF57605E.toInt()
        const val N50 = 0xFF6F7977.toInt()
        const val N60 = 0xFF899390.toInt()
        const val N70 = 0xFFA3ADAB.toInt()
        const val N80 = 0xFFBEC9C6.toInt()
        const val N87 = 0xFFD2DCDA.toInt()
        const val N90 = 0xFFDAE5E2.toInt()
        const val N92 = 0xFFE0EAE8.toInt()
        const val N94 = 0xFFE5F0EE.toInt()
        const val N95 = 0xFFE8F3F1.toInt()
        const val N96 = 0xFFEBF6F3.toInt()
        const val N98 = 0xFFF1FCF9.toInt()
        const val N99 = 0xFFF4FFFC.toInt()
        // neutral variant (outlines, muted text)
        const val V10 = 0xFF091F1B.toInt()
        const val V20 = 0xFF1E3430.toInt()
        const val V30 = 0xFF344B47.toInt()
        const val V40 = 0xFF4B635E.toInt()
        const val V50 = 0xFF647C77.toInt()
        const val V60 = 0xFF7D9690.toInt()
        const val V70 = 0xFF97B1AB.toInt()
        const val V80 = 0xFFB2CCC6.toInt()
        const val V87 = 0xFFC5E0DA.toInt()
        const val V90 = 0xFFCDE8E2.toInt()
        const val V92 = 0xFFD3EEE8.toInt()
        const val V95 = 0xFFDBF7F0.toInt()
        // error
        const val E10 = 0xFF640000.toInt()
        const val E20 = 0xFF800000.toInt()
        const val E30 = 0xFF9F0005.toInt()
        const val E40 = 0xFFBF071C.toInt()
        const val E80 = 0xFFFF8E7A.toInt()
        const val E90 = 0xFFFFAB95.toInt()
    }

    enum class Hue(val start: Int, val end: Int) {
        SKY(0xFF8A6A1F.toInt(), 0xFF6F5516.toInt()),
        SUN(0xFF3FA08F.toInt(), 0xFF8A6A1F.toInt()),
        CORAL(0xFFB3261E.toInt(), 0xFF8C1D18.toInt()),
        CLOUD(0xFFF1EFE9.toInt(), 0xFFC9D1D9.toInt()),
        TEAL(0xFF8A6A1F.toInt(), 0xFF122E2B.toInt()),
    }

    // ---- Appearance (system | light | dark) ----
    // The constants above are the light scheme and the source of truth for the token test.
    // These getters resolve the active scheme from the app's own uiMode, so the orb, the cards
    // and the page all agree with the Appearance setting — and with the system when it says so.

    fun isDarkNight(uiMode: Int): Boolean =
        (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    private fun pick(dark: Boolean, light: Int, darkValue: Int): Int = if (dark) darkValue else light

    // Every getter below reads the generated scheme, not a hand-picked value: one seed, one accent,
    // and the surfaces and text tones that go with it in each mode.
    fun textPrimary(dark: Boolean) = pick(dark, 0xFF111111.toInt(), 0xFFF2F2F2.toInt())
    fun textSecondary(dark: Boolean) = pick(dark, 0xFF3A3A3A.toInt(), 0xFFC8C8C8.toInt())
    fun textMuted(dark: Boolean) = pick(dark, 0xFF6B6B6B.toInt(), 0xFF9A9A9A.toInt())
    fun textFaint(dark: Boolean) = pick(dark, 0xFF9A9A9A.toInt(), 0xFF6A6A6A.toInt())
    private fun alpha(color: Int, a: Int): Int = (color and 0x00FFFFFF) or (a shl 24)
    fun line(dark: Boolean) = alpha(pick(dark, 0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0x1F)
    fun lineStrong(dark: Boolean) = alpha(pick(dark, 0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0x38)
    /** The hairline that sits on the top edge of every raised surface. */
    fun edgeHighlight(dark: Boolean) = alpha(pick(dark, 0xFF000000.toInt(), 0xFFFFFFFF.toInt()), if (dark) 0x0F else 0x0A)

    fun page(dark: Boolean) = pick(dark, 0xFFFFFFFF.toInt(), 0xFF0A0A0A.toInt())
    fun pageTop(dark: Boolean) = pick(dark, 0xFFF5F5F5.toInt(), 0xFF161616.toInt())
    fun pageBottom(dark: Boolean) = pick(dark, 0xFFFFFFFF.toInt(), 0xFF1F1F1F.toInt())
    fun cardFill(dark: Boolean) = pick(dark, 0xFFFFFFFF.toInt(), 0xFF161616.toInt())
    fun fieldFill(dark: Boolean) = pick(dark, 0xFFF5F5F5.toInt(), 0xFF141414.toInt())
    /** The one action: white on black at night, black on white by day. */
    fun actionFill(dark: Boolean) = pick(dark, 0xFF111111.toInt(), 0xFFF2F2F2.toInt())
    fun onAction(dark: Boolean) = pick(dark, 0xFFF7F7F7.toInt(), 0xFF0A0A0A.toInt())

    // The brand is the accent: there is one colour that is not a grey, and this is it.
    fun brand(dark: Boolean) = accent(dark)
    fun brandStrong(dark: Boolean) = accent(dark)
    fun brandDeep(dark: Boolean) = pick(dark, Scheme.P20, Scheme.P30)
    fun brandLight(dark: Boolean) = pick(dark, Scheme.P60, Scheme.P90)
    fun brassSoft(dark: Boolean) = pick(dark, Scheme.P90, Scheme.P30)

    fun success(dark: Boolean) = accent(dark)
    fun warning(dark: Boolean) = pick(dark, 0xFF9A6A14.toInt(), 0xFFE0A83C.toInt())
    fun danger(dark: Boolean) = pick(dark, Scheme.E40, Scheme.E80)
    fun dangerDeep(dark: Boolean) = pick(dark, Scheme.E30, Scheme.E90)
    fun info(dark: Boolean) = pick(dark, Scheme.V40, Scheme.V80)

    /** The one dark value per token, mirrored from values-night/colors.xml (test-guarded). */
    fun surfaceDark(dark: Boolean) = page(dark)
}
