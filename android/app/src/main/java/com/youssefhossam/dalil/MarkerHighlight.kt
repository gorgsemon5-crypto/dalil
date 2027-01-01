package com.youssefhossam.dalil

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import kotlin.math.sin

/**
 * A highlighter pen, not a coloured rectangle.
 *
 * The band behind a heading is drawn the way a real marker lays ink: a slightly uneven top and bottom
 * edge, a wetter leading end, a faint second pass where the hand went back, and it stops a little short
 * of the text so the last letter keeps its air. Everything is drawn in the drawable's own bounds, so the
 * same pen works on any label at any size.
 */
class MarkerHighlight(
    private val color: Int = 0xFFCFFAFE.toInt(),
    private val seed: Int = 7,
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val path = Path()

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val h = b.height().toFloat()
        val w = b.width().toFloat()
        val left = b.left + w * 0.015f
        val right = b.right - w * 0.03f
        val top = b.top + h * 0.30f
        val bottom = b.bottom - h * 0.22f

        // The main pass: a band whose edges wobble a little, like a felt tip on paper.
        path.reset()
        path.moveTo(left, top + h * 0.06f)
        var x = left
        while (x <= right) {
            val t = (x - left) / (right - left)
            val wobble = (sin(t * 9.0 + seed) * h * 0.035).toFloat()
            path.lineTo(x, top + wobble)
            x += w / 14f
        }
        path.lineTo(right, bottom - h * 0.02f)
        x = right
        while (x >= left) {
            val t = (x - left) / (right - left)
            val wobble = (sin(t * 7.0 + seed + 1.6) * h * 0.045).toFloat()
            path.lineTo(x, bottom + wobble)
            x -= w / 14f
        }
        path.close()
        paint.color = color
        paint.alpha = 150
        canvas.drawPath(path, paint)

        // The second pass: the hand went back over the first half, so it is wetter there.
        paint.alpha = 90
        canvas.drawRoundRect(
            left + w * 0.02f, top + h * 0.10f,
            left + (right - left) * 0.62f, bottom - h * 0.06f,
            h * 0.18f, h * 0.18f, paint,
        )

        // The leading end keeps a little more ink.
        paint.alpha = 120
        canvas.drawRoundRect(
            right - w * 0.10f, top + h * 0.12f,
            right, bottom - h * 0.10f,
            h * 0.22f, h * 0.22f, paint,
        )
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    /** A slightly deeper tone of the same ink, for the label text that sits on the band. */
    fun inkOn(): Int = Color.rgb(
        (Color.red(color) * 0.42f).toInt(),
        (Color.green(color) * 0.40f).toInt(),
        (Color.blue(color) * 0.30f).toInt(),
    )
}
