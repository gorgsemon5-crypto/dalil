package com.youssefhossam.dalil

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.PathInterpolator
import kotlin.math.sin
import kotlin.random.Random

/**
 * The stars behind everything.
 *
 * They are stars and not decoration: scattered across the whole page, each one almost still, the
 * nearest ones drifting a hair faster than the far ones so the field has depth. Nothing twinkles at
 * random, and nothing rotates: a sky that moves on its own pulls the eye off the words.
 *
 * The field belongs to the dark page. When the switch goes to the light, every star falls inward to
 * one point and goes out; when it comes back, they spread out from that point again. On white there
 * are no stars at all.
 */
class StarfieldView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private class Star(
        val nx: Float,
        val ny: Float,
        val size: Float,
        val brightness: Float,
        val depth: Float,
        val phase: Float,
    )

    private val stars = ArrayList<Star>(STARS)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val random = Random(11)
    private var lastFrame = 0L
    private var time = 0f
    private var animator: ValueAnimator? = null

    /** 0 = fallen into the switch and gone, 1 = spread across the page. */
    var presence = 0f
        private set

    /** Where the stars come from and where they go back to, in this view's own coordinates. */
    private var originX = -1f
    private var originY = -1f

    fun setOrigin(x: Float, y: Float) {
        originX = x
        originY = y
        invalidate()
    }

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        for (i in 0 until STARS) {
            stars.add(
                Star(
                    nx = random.nextFloat(),
                    ny = random.nextFloat(),
                    size = 0.45f + random.nextFloat() * 1.15f,
                    brightness = 0.22f + random.nextFloat() * 0.72f,
                    // Depth 0 is far and nearly still, 1 is near and drifts a little more.
                    depth = random.nextFloat(),
                    phase = random.nextFloat() * 6.2832f,
                ),
            )
        }
    }

    /** Drives the gather and the spread. A duration of 0 lands on the value at once. */
    fun setPresence(target: Float, durationMs: Long) {
        val to = target.coerceIn(0f, 1f)
        animator?.cancel()
        if (durationMs <= 0L) {
            presence = to
            lastFrame = 0L
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(presence, to).apply {
            duration = durationMs
            interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
            addUpdateListener {
                presence = it.animatedValue as Float
                invalidate()
            }
            start()
        }
        lastFrame = 0L
        postInvalidateOnAnimation()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lastFrame = 0L
        if (presence > 0.01f) postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || presence <= 0.01f) return

        val now = System.nanoTime()
        val dt = if (lastFrame == 0L) 0f else ((now - lastFrame) / 1_000_000_000f).coerceAtMost(0.05f)
        lastFrame = now
        time += dt

        // The switch is the door the sky comes through, so the gather and the spread both happen there.
        val cx = if (originX >= 0f) originX else w / 2f
        val cy = if (originY >= 0f) originY else h * 0.44f
        val d = resources.displayMetrics.density
        // The gather: a star travels from where it belongs to the middle as the field goes out.
        val spread = presence

        for (star in stars) {
            val baseX = star.nx * w
            val baseY = star.ny * h
            // A very light parallax: a couple of dp over half a minute, per depth layer.
            val driftX = sin(time * (0.05f + 0.04f * star.depth) + star.phase) * (1.6f + 1.4f * star.depth) * d
            val driftY = sin(time * (0.04f + 0.03f * star.depth) + star.phase * 1.7f) * (1.2f + 1.0f * star.depth) * d
            val x = cx + (baseX + driftX - cx) * spread
            val y = cy + (baseY + driftY - cy) * spread

            // Falling in, the star also dims: the two together read as one move, not a fade plus a slide.
            val a = (star.brightness * (0.15f + 0.85f * spread) * spread).coerceIn(0f, 1f)
            if (a <= 0.02f) continue
            paint.color = withAlpha(0xFFFFFFFF.toInt(), a)
            canvas.drawCircle(x, y, star.size * d, paint)
        }

        if (presence > 0.01f) postInvalidateOnAnimation()
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255).toInt()
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    private companion object {
        const val STARS = 170
    }
}
