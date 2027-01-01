package com.youssefhossam.dalil

/**
 * One type scale for the whole app.
 *
 * Every screen used to pick its own sizes (10.5, 11, 11.5, 12, 12.5, 13, 13.5, 14, 14.5, 15, 16, 17,
 * 18, 19, 22). Two rows next to each other could differ by half a point for no reason, which is what
 * makes a page feel restless. These seven steps replace all of them:
 *
 *  - MICRO   11sp  overlines, footnotes, timestamps
 *  - SMALL   12.5  hints and subtitles under a label
 *  - BODY    14    body copy, dialog text, secondary buttons
 *  - LABEL   15    row labels and primary buttons
 *  - SUBTITLE 17   card and section titles
 *  - TITLE   19    screen titles
 *  - DISPLAY 28    the one hero line on the home screen
 *
 * Spacing follows one 4dp grid: 4, 8, 12, 16, 20, 24, 32. Row heights, icons and gutters are named
 * here too so a settings row cannot drift away from a report row.
 */
object DalilType {
    const val MICRO = 11f
    const val SMALL = 12.5f
    const val BODY = 14f
    const val LABEL = 15f
    const val SUBTITLE = 17f
    const val TITLE = 19f
    const val DISPLAY = 28f
}

object DalilSpace {
    const val XS = 4
    const val S = 8
    const val M = 12
    const val L = 16
    const val XL = 20
    const val XXL = 24
    const val XXXL = 32

    /** The one horizontal gutter every screen and card uses. */
    const val GUTTER = 20

    /** The one card corner radius. */
    const val CARD_RADIUS = 20f

    /** Icons are one size unless they are the primary action. */
    const val ICON = 22
    const val ICON_SMALL = 18
    const val ROW_MIN_HEIGHT = 56
}
