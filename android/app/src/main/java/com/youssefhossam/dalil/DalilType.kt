package com.youssefhossam.dalil

/**
 * One scale for the whole app: type, space, size, radius, weight.
 *
 * Every screen used to pick its own numbers (10.5, 11, 11.5, 12, 12.5, 13, 13.5, 14, 14.5, 15, 16, 17,
 * 18, 19, 21, 22; paddings of 2, 5, 10, 11, 13, 14, 18, 22). Two rows next to each other could differ
 * by a point or two for no reason, which is what makes a page feel restless.
 *
 * Type - six steps, nothing between them:
 *  - MICRO    11  overlines, footnotes, timestamps
 *  - SMALL    13  hints and subtitles under a label
 *  - BODY     15  body copy, row labels, secondary buttons, secondary pills
 *  - SUBTITLE 17  card and section titles
 *  - TITLE    22  screen titles
 *  - DISPLAY  28  the one hero line on the home screen
 *
 * Space - one 4dp grid: 4, 8, 12, 16, 24. Every padding and margin is one of these.
 * Size  - one height per kind of control, on every screen.
 * Radius- one corner per kind of surface.
 */
object DalilType {
    const val MICRO = 11f
    const val SMALL = 13f
    const val BODY = 15f
    /** Row labels sit on the body step: they are told apart by weight and colour, not by size. */
    const val LABEL = BODY
    const val SUBTITLE = 17f
    const val TITLE = 22f
    const val DISPLAY = 28f
}

object DalilSpace {
    const val XS = 4
    const val S = 8
    const val M = 12
    const val L = 16
    const val XXL = 24

    /** The one horizontal gutter every screen and card uses. */
    const val GUTTER = 20

    /** Kept so older call sites keep reading from this scale. */
    const val CARD_RADIUS = 20f
    const val ROW_MIN_HEIGHT = 56
}

object DalilSize {
    /** The primary action of a screen («ابدأ», «حفظ»). */
    const val BUTTON = 54
    /** Any other button. */
    const val BUTTON_SECONDARY = 44
    /** A chip on a scrolling row. */
    const val CHIP = 38
    /** A quiet pill that opens something (the model and listening sections). */
    const val PILL = 40
    /** The command field. */
    const val FIELD = 56
    /** One row inside a card or a list. */
    const val ROW = 56
    /** The bottom bar. */
    const val NAV = 64

    const val ICON = 22
    const val ICON_SMALL = 18
}

object DalilRadius {
    const val CARD = 20f
    const val SHEET = 28f
    const val DIALOG = 24f
    const val PILL = 999f
}
