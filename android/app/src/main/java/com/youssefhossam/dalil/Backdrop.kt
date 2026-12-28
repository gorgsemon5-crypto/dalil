package com.youssefhossam.dalil

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/**
 * The quiet identity pattern that sits on the settings sheet, so it is not a plain white page.
 *
 * Every motif is drawn with plain Canvas paths — no bitmaps, no bitmaps to decode, nothing that
 * scales with the screen — and every colour is a low-alpha tint of Dalil's own palette, so text on
 * the frosted cards stays exactly as readable as it was on white.
 */
enum class DiveBackdrop(val labelAr: String) {
    /** Voice: three ripples leaving a mic dot, the way a listening assistant breathes. */
    RIPPLES("موجات صوت"),

    /** Guidance: orbits around a still centre, the assistant circling the question until it lands. */
    ORBITS("مدارات"),

    /** Precision: a dot lattice that fades out toward the middle, folded corners at the edges. */
    LATTICE("شبكة نقاط"),
    ;

    companion object {
        /** The motif the owner picked for the app. Change this one line to switch the whole sheet. */
        val ACTIVE = LATTICE
    }
}

internal object DiveBackdropPainter {

    fun draw(canvas: Canvas, w: Float, h: Float, mode: DiveBackdrop, calm: Boolean) {
        if (w <= 0f || h <= 0f) return
        val k = if (calm) 1f else 0.55f
        when (mode) {
            DiveBackdrop.RIPPLES -> ripples(canvas, w, h, k)
            DiveBackdrop.ORBITS -> orbits(canvas, w, h, k)
            DiveBackdrop.LATTICE -> lattice(canvas, w, h, k)
        }
    }

    private fun paint(color: Int, stroke: Float = 0f, alpha: Float = 1f): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.alpha = (Color.alpha(color) * alpha).toInt().coerceIn(0, 255)
            if (stroke > 0f) {
                style = Paint.Style.STROKE
                strokeWidth = stroke
            }
        }

    /** Three arcs opening from a mic dot near the bottom-left, fading as they widen. */
    private fun ripples(canvas: Canvas, w: Float, h: Float, k: Float) {
        val cx = w * 0.18f
        val cy = h * 0.93f
        val p = paint(DivePalette.SKY_BLUE)
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        for (i in 1..3) {
            val r = w * (0.34f * i)
            p.strokeWidth = w * 0.010f * (1.25f - i * 0.22f)
            p.alpha = ((if (i == 1) 40 else 30 - i * 6) * k).toInt().coerceIn(0, 255)
            canvas.drawArc(cx - r, cy - r, cx + r, cy + r, 250f, 100f, false, p)
        }
        // The dot the ripples come from, plus a second, warmer one for the answer coming back.
        p.style = Paint.Style.FILL
        p.alpha = (58 * k).toInt()
        canvas.drawCircle(cx, cy, w * 0.020f, p)
        p.color = DivePalette.SUN_GOLD
        p.alpha = (70 * k).toInt()
        canvas.drawCircle(w * 0.86f, h * 0.06f, w * 0.012f, p)
    }

    /** Two orbit rings around a still centre in the upper right, one with a satellite on it. */
    private fun orbits(canvas: Canvas, w: Float, h: Float, k: Float) {
        val cx = w * 0.82f
        val cy = h * 0.16f
        val p = paint(DivePalette.SKY_BLUE)
        p.style = Paint.Style.STROKE
        val radii = floatArrayOf(w * 0.30f, w * 0.50f)
        for ((i, r) in radii.withIndex()) {
            p.strokeWidth = w * 0.007f
            p.alpha = ((if (i == 0) 34 else 24) * k).toInt().coerceIn(0, 255)
            canvas.drawCircle(cx, cy, r, p)
        }
        p.style = Paint.Style.FILL
        p.alpha = (52 * k).toInt()
        canvas.drawCircle(cx, cy, w * 0.016f, p)
        p.color = DivePalette.SUN_GOLD
        p.alpha = (78 * k).toInt()
        val a = Math.toRadians(-38.0)
        canvas.drawCircle(cx + (w * 0.50f * cos(a)).toFloat(), cy + (w * 0.50f * sin(a)).toFloat(), w * 0.011f, p)
        // A whisper of a counter-orbit down the page so the lower half is not bare.
        p.color = DivePalette.SKY_CYAN
        p.alpha = (22 * k).toInt()
        p.style = Paint.Style.STROKE
        p.strokeWidth = w * 0.006f
        canvas.drawCircle(w * 0.10f, h * 0.62f, w * 0.42f, p)
    }

    /** A dot lattice fading toward the middle, with one folded corner shard top-left and bottom-right. */
    private fun lattice(canvas: Canvas, w: Float, h: Float, k: Float) {
        val step = w * 0.082f
        val p = paint(DivePalette.SKY_BLUE)
        p.style = Paint.Style.FILL
        var y = step
        while (y < h) {
            var x = step * 0.5f
            while (x < w) {
                // Fade with distance from the nearest edge: the middle of the page stays clean.
                val dx = minOf(x, w - x) / (w * 0.5f)
                val dy = minOf(y, h - y) / (h * 0.5f)
                val near = minOf(dx, dy)
                val a = (34f * (1f - near).let { it * it } * k).toInt()
                if (a > 3) {
                    p.alpha = a.coerceIn(0, 255)
                    canvas.drawCircle(x, y, w * 0.0052f, p)
                }
                x += step
            }
            y += step
        }
        val path = Path()
        val shard = paint(0x00000000)
        shard.style = Paint.Style.FILL
        shard.color = DivePalette.SKY_CYAN
        shard.alpha = (20 * k).toInt()
        path.moveTo(0f, 0f)
        path.lineTo(w * 0.34f, 0f)
        path.lineTo(0f, h * 0.10f)
        path.close()
        canvas.drawPath(path, shard)
        path.reset()
        path.moveTo(w, h)
        path.lineTo(w * 0.66f, h)
        path.lineTo(w, h * 0.90f)
        path.close()
        shard.color = DivePalette.SUN_GOLD
        canvas.drawPath(path, shard)
    }

    /** Kept so the sky can soften the motif behind the cockpit as well as the sheet. */
    fun glow(w: Float, h: Float): Shader = RadialGradient(
        w * 0.5f, h * 0.5f, w * 0.7f,
        intArrayOf(0x14FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP,
    )
}
