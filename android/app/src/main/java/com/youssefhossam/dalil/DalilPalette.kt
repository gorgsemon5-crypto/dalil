package com.youssefhossam.dalil

/**
 * Dalil design tokens (premium neutral identity). Every constant mirrors res/values/colors.xml;
 * DalilTokensTest fails the build if a value drifts.
 *
 * Language: warm paper, deep ink, one calm teal accent. No neon, no decorative gradients.
 * The mark is the Dalil Compass: open ring + needle + hub.
 */
object DalilPalette {
    const val INK = 0xFF171717.toInt()            // text_primary
    const val DETAIL = 0xFF4C4C4C.toInt()         // text_secondary
    const val MUTED = 0xFF858585.toInt()          // text_muted
    const val HINT = 0xFF616161.toInt()
    const val FAINT = 0xFFCFCFCF.toInt()          // text_faint
    const val LINE = 0x1414181D                   // border_hairline
    const val LINE_STRONG = 0x2614181D            // border_strong

    const val CANVAS = 0xFFF5F5F5.toInt()         // surface_page
    const val SUNKEN = 0xFFEEEEEE.toInt()         // surface_page_top
    const val SURFACE = 0xFFFEFEFE.toInt()        // surface_page_bottom
    const val CARD_FILL = 0xFFFEFEFE.toInt()      // surface_card
    const val FIELD_FILL = 0xFFEEEEEE.toInt()     // surface_field

    const val BRAND = 0xFF6B6B6B.toInt()          // the accent, on a light page
    const val BRAND_STRONG = 0xFF555555.toInt()   // the accent, pressed

    /**
     * The one colour that is not black, white or a grey. Warm gold, in two weights: dark enough to be
     * read as text on white, bright enough to shine on black. Same identity, readable in both.
     */
    fun accent(dark: Boolean): Int = if (dark) 0xFFFFFFFF.toInt() else 0xFF111111.toInt()

    /** What sits on top of the accent when it is filled. */
    fun onAccent(dark: Boolean): Int = if (dark) 0xFF111111.toInt() else 0xFFFFFFFF.toInt()

    const val BRAND_DEEP = 0xFF272727.toInt()     // brand_primary_deep
    const val BRAND_LIGHT = 0xFF8A8A8A.toInt()    // brand_accent
    const val BRASS = 0xFF6B6B6B.toInt()          // brand_warm (legacy name, accent value)
    const val BRASS_LIGHT = 0xFF8A8A8A.toInt()
    const val BRASS_DEEP = 0xFF555555.toInt()     // brass_deep
    const val BRASS_SOFT = 0xFFE4E4E4.toInt()     // brass_soft

    const val SUCCESS = 0xFF6B6B6B.toInt()        // status_success, in the accent
    const val SUCCESS_LIGHT = 0xFFB4B4B4.toInt()
    const val WARNING = 0xFF6D6D6D.toInt()        // status_warning
    const val DANGER = 0xFF434343.toInt()         // status_error
    const val DANGER_DEEP = 0xFF343434.toInt()
    const val INFO = 0xFF575757.toInt()           // status_info

    const val AI_VIOLET = 0xFF555555.toInt()
    const val AI_VIOLET_DEEP = 0xFF272727.toInt()
    const val AI_CYAN = 0xFF6B6B6B.toInt()
    const val AI_CYAN_LIGHT = 0xFFACACAC.toInt()
    const val AI_PINK = 0xFF6B6B6B.toInt()

    // ---- Material 3 scheme, generated from one seed: the mark teal 0xFF6B6B6B ----
    // Tonal palettes in LCh(ab): tone is L*, hue and chroma come from the seed. Every colour the
    // app draws comes from here, so there is one accent on the page and nothing hand-picked.
    object Scheme {
        // primary
        const val P40 = 0xFF535353.toInt()
        const val P80 = 0xFFC2C2C2.toInt()
        const val P90 = 0xFFDEDEDE.toInt()
        const val P10 = 0xFF1C1C1C.toInt()
        const val P20 = 0xFF2D2D2D.toInt()
        const val P60 = 0xFF8A8A8A.toInt()
        const val P30 = 0xFF404040.toInt()
        const val P100 = 0xFFFEFEFE.toInt()
        // neutral (surfaces, text)
        const val N4 = 0xFF0D0D0D.toInt()
        const val N6 = 0xFF121212.toInt()
        const val N10 = 0xFF1B1B1B.toInt()
        const val N12 = 0xFF1F1F1F.toInt()
        const val N17 = 0xFF292929.toInt()
        const val N20 = 0xFF303030.toInt()
        const val N22 = 0xFF343434.toInt()
        const val N24 = 0xFF383838.toInt()
        const val N30 = 0xFF464646.toInt()
        const val N35 = 0xFF515151.toInt()
        const val N40 = 0xFF5D5D5D.toInt()
        const val N50 = 0xFF767676.toInt()
        const val N60 = 0xFF909090.toInt()
        const val N70 = 0xFFAAAAAA.toInt()
        const val N80 = 0xFFC6C6C6.toInt()
        const val N87 = 0xFFD9D9D9.toInt()
        const val N90 = 0xFFE2E2E2.toInt()
        const val N92 = 0xFFE7E7E7.toInt()
        const val N94 = 0xFFEDEDED.toInt()
        const val N95 = 0xFFF0F0F0.toInt()
        const val N96 = 0xFFF3F3F3.toInt()
        const val N98 = 0xFFF9F9F9.toInt()
        const val N99 = 0xFFFCFCFC.toInt()
        // neutral variant (outlines, muted text)
        const val V10 = 0xFF1A1A1A.toInt()
        const val V20 = 0xFF2F2F2F.toInt()
        const val V30 = 0xFF454545.toInt()
        const val V40 = 0xFF5D5D5D.toInt()
        const val V50 = 0xFF767676.toInt()
        const val V60 = 0xFF909090.toInt()
        const val V70 = 0xFFABABAB.toInt()
        const val V80 = 0xFFC6C6C6.toInt()
        const val V87 = 0xFFD9D9D9.toInt()
        const val V90 = 0xFFE1E1E1.toInt()
        const val V92 = 0xFFE7E7E7.toInt()
        const val V95 = 0xFFF0F0F0.toInt()
        // error
        const val E10 = 0xFF151515.toInt()
        const val E20 = 0xFF1B1B1B.toInt()
        const val E30 = 0xFF222222.toInt()
        const val E40 = 0xFF2F2F2F.toInt()
        const val E80 = 0xFFA4A4A4.toInt()
        const val E90 = 0xFFBBBBBB.toInt()
    }

    enum class Hue(val start: Int, val end: Int) {
        SKY(0xFF6B6B6B.toInt(), 0xFF555555.toInt()),
        SUN(0xFF8A8A8A.toInt(), 0xFF6B6B6B.toInt()),
        CORAL(0xFF434343.toInt(), 0xFF343434.toInt()),
        CLOUD(0xFFEEEEEE.toInt(), 0xFFCFCFCF.toInt()),
        TEAL(0xFF6B6B6B.toInt(), 0xFF272727.toInt()),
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
    fun textMuted(dark: Boolean) = pick(dark, 0xFF6A6A6A.toInt(), 0xFF9A9A9A.toInt())
    fun textFaint(dark: Boolean) = pick(dark, 0xFF9A9A9A.toInt(), 0xFF6A6A6A.toInt())
    private fun alpha(color: Int, a: Int): Int = (color and 0x00FFFFFF) or (a shl 24)
    fun line(dark: Boolean) = alpha(pick(dark, 0xFF000000.toInt(), 0xFFFEFEFE.toInt()), 0x1F)
    fun lineStrong(dark: Boolean) = alpha(pick(dark, 0xFF000000.toInt(), 0xFFFEFEFE.toInt()), 0x38)
    /** The hairline that sits on the top edge of every raised surface. */
    fun edgeHighlight(dark: Boolean) = alpha(pick(dark, 0xFF000000.toInt(), 0xFFFEFEFE.toInt()), if (dark) 0x0F else 0x0A)

    fun page(dark: Boolean) = pick(dark, 0xFFFEFEFE.toInt(), 0xFF090909.toInt())
    fun pageTop(dark: Boolean) = pick(dark, 0xFFF4F4F4.toInt(), 0xFF161616.toInt())
    fun pageBottom(dark: Boolean) = pick(dark, 0xFFFEFEFE.toInt(), 0xFF1F1F1F.toInt())
    fun cardFill(dark: Boolean) = pick(dark, 0xFFFEFEFE.toInt(), 0xFF161616.toInt())
    fun fieldFill(dark: Boolean) = pick(dark, 0xFFF4F4F4.toInt(), 0xFF131313.toInt())
    /** The one action: white on black at night, black on white by day. */
    fun actionFill(dark: Boolean) = pick(dark, 0xFF111111.toInt(), 0xFFF2F2F2.toInt())
    fun onAction(dark: Boolean) = pick(dark, 0xFFF7F7F7.toInt(), 0xFF090909.toInt())

    // The brand is the accent: there is one colour that is not a grey, and this is it.
    fun brand(dark: Boolean) = accent(dark)
    fun brandStrong(dark: Boolean) = accent(dark)
    fun brandDeep(dark: Boolean) = pick(dark, Scheme.P20, Scheme.P30)
    fun brandLight(dark: Boolean) = pick(dark, Scheme.P60, Scheme.P90)
    fun brassSoft(dark: Boolean) = pick(dark, Scheme.P90, Scheme.P30)

    fun success(dark: Boolean) = accent(dark)
    fun warning(dark: Boolean) = pick(dark, 0xFF6D6D6D.toInt(), 0xFFACACAC.toInt())
    fun danger(dark: Boolean) = pick(dark, Scheme.E40, Scheme.E80)
    fun dangerDeep(dark: Boolean) = pick(dark, Scheme.E30, Scheme.E90)
    fun info(dark: Boolean) = pick(dark, Scheme.V40, Scheme.V80)

    /** The one dark value per token, mirrored from values-night/colors.xml (test-guarded). */
    fun surfaceDark(dark: Boolean) = page(dark)
}
