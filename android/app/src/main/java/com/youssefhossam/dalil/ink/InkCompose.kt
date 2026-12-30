package com.youssefhossam.dalil.ink

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Where the drawing sits on the page.
 *
 * The strokes come from a model, and a model that is thinking about a cat is not thinking about margins:
 * the drawing arrives small, low, or off to one side, which is what makes a good sketch look bad. This
 * measures the drawing's own box and re-places it: centred, and large enough to fill the page without
 * touching the edge. The pen width is untouched, so the drawing keeps one scale.
 */
internal object InkCompose {

    /** How much of the page's smaller side a finished drawing should cover. */
    const val TARGET = 0.78f

    /** Below this, the drawing reads as a small sketch in the corner. */
    const val MIN_FILL = 0.55f

    /** How far the drawing's centre may sit from the page's centre before it is moved. */
    const val MAX_OFFSET = 8f

    /** Fewer strokes than this and the drawing is an icon, not a picture. */
    const val MIN_STROKES = 12

    /** Colour has to mean something: at least this many non-black colours, plus the outline. */
    const val MIN_COLOURS = 2

    enum class Problem { NONE, TOO_SMALL, OFF_CENTRE }

    /** What makes a drawing read as poor rather than simple: too few strokes, one colour, no shading. */
    enum class Thin { NONE, FEW_STROKES, ONE_COLOUR }

    /** A drawing needs enough strokes to be a picture, and colour that carries meaning. */
    fun thinness(drawing: InkDrawing): Thin {
        if (drawing.strokeCount < MIN_STROKES) return Thin.FEW_STROKES
        val colours = drawing.strokes.map { it.colorIndex }.distinct().count { it != 0 }
        if (colours < MIN_COLOURS) return Thin.ONE_COLOUR
        return Thin.NONE
    }

    /** The drawing's box on the 100 x 100 page, or null when there is nothing to measure. */
    fun box(drawing: InkDrawing): FloatArray? {
        val points = drawing.strokes.flatMap { it.points }
        if (points.isEmpty()) return null
        return floatArrayOf(
            points.minOf { it.x }.toFloat(),
            points.minOf { it.y }.toFloat(),
            points.maxOf { it.x }.toFloat(),
            points.maxOf { it.y }.toFloat(),
        )
    }

    fun verdict(drawing: InkDrawing): Problem {
        val b = box(drawing) ?: return Problem.NONE
        val fill = max(b[2] - b[0], b[3] - b[1]) / 100f
        if (fill < MIN_FILL) return Problem.TOO_SMALL
        val dx = abs((b[0] + b[2]) / 2f - 50f)
        val dy = abs((b[1] + b[3]) / 2f - 50f)
        if (dx > MAX_OFFSET || dy > MAX_OFFSET) return Problem.OFF_CENTRE
        return Problem.NONE
    }

    /** The drawing, centred and scaled to [TARGET] of the page. Widths and colours are kept. */
    fun normalize(drawing: InkDrawing): InkDrawing {
        val b = box(drawing) ?: return drawing
        val w = b[2] - b[0]
        val h = b[3] - b[1]
        if (w <= 0f || h <= 0f) return drawing
        val scale = min(TARGET * 100f / w, TARGET * 100f / h)
        val cx = (b[0] + b[2]) / 2f
        val cy = (b[1] + b[3]) / 2f
        return drawing.rebuilt { stroke ->
            stroke.copy(
                points = stroke.points.map { p ->
                    InkPoint(
                        (50f + (p.x - cx) * scale).roundToInt().coerceIn(0, 100),
                        (50f + (p.y - cy) * scale).roundToInt().coerceIn(0, 100),
                    )
                },
            )
        }
    }

    /** The drawing to replay, or null when the one on screen is already placed well. */
    fun corrected(drawing: InkDrawing): InkDrawing? =
        if (verdict(drawing) == Problem.NONE) null else normalize(drawing)
}
