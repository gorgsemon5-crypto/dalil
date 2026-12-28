package com.youssefhossam.dalil.ink

/**
 * Dalil's commands use a 0..1000 screen grid. A drawing page is 0..100, because the page size on
 * screen is not the screen. This is the only place the two grids meet.
 */
internal object InkGrid {
    const val SCREEN = 1000
    const val PAGE = 100

    // Round to the nearest page unit, and refuse anything outside the command grid instead of clamping.
    fun toPage(value: Int): Int? {
        if (value < 0 || value > SCREEN) return null
        return (value * PAGE + SCREEN / 2) / SCREEN
    }

    /** One `paper add` line: color, width, then x/y pairs on the 0..1000 grid. */
    fun row(values: List<Int>): List<Int>? {
        if (values.size < 6 || values.size % 2 != 0) return null
        val row = ArrayList<Int>(values.size)
        row += values[0]
        row += values[1]
        for (i in 2 until values.size) row += toPage(values[i]) ?: return null
        return row
    }
}
