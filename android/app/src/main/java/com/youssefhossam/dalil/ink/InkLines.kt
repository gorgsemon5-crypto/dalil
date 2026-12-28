package com.youssefhossam.dalil.ink

/**
 * The streaming half of the drawing: Dalil's command stream arrives one line at a time, and every
 * accepted line becomes one stroke that starts drawing immediately.
 *
 * One malformed stroke ends the drawing. A model that drifts mid-drawing must not leave a half
 * figure on the sheet, so the first bad row is reported once and nothing after it is accepted.
 *
 * [accept] only builds and validates; the caller decides when the view may be touched.
 */
internal class InkLines {
    private val builder = InkDrawing.Builder()
    private val strokes = mutableListOf<InkStroke>()
    private var failed = false

    val strokeCount get() = strokes.size
    val failedNow get() = failed

    /** `paper add` values: color, width, then x/y pairs on the 0..1000 command grid. */
    fun accept(values: List<Int>): InkStroke? {
        if (failed) return null
        val row = InkGrid.row(values) ?: return fail()
        val stroke = builder.add(row) ?: return fail()
        strokes += stroke
        return stroke
    }

    // A drawing that failed part way through is never offered for saving.
    fun drawing(): InkDrawing? = if (failed) null else builder.finish()

    private fun fail(): InkStroke? {
        failed = true
        return null
    }
}
