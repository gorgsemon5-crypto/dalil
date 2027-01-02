package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * The stars behind everything.
 *
 * At night the page is not a flat black: a slow field of stars turns behind the content, each one
 * drifting on its own orbit, a few of them drawing a short thread of light. Nothing here is loud —
 * the field is the ground the orb sits on, so it has to stay under the reading.
 *
 * On a light page the field gathers into the centre and goes out, and it stops animating entirely:
 * a still starfield on white is just dirt on the glass.
 */
class StarfieldView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private class Star(
        var angle: Float,
        var radius: Float,
        var speed: Float,
        var size: Float,
        var brightness: Float,
        var trail: Boolean,
    )

    private val stars = ArrayList<Star>(STARS)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val random = Random(7)
    private var lastFrame = 0L
    private var time = 0f

    /** 0 = gone, 1 = fully present. The switch animates this, the view does not decide it. */
    var presence = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        // A star sits somewhere between the middle and the edge, and orbits at its own rate.
        for (i in 0 until STARS) {
            val radius = 0.06f + random.nextFloat() * 0.94f
            stars.add(
                Star(
                    angle = random.nextFloat() * 6.2832f,
                    radius = radius,
                    // Inner stars turn faster, so the field swirls instead of rotating as one plate.
                    speed = (0.055f + 0.16f * (1f - radius)) * (0.7f + random.nextFloat() * 0.6f),
                    size = 0.5f + random.nextFloat() * 1.3f,
                    brightness = 0.25f + random.nextFloat() * 0.75f,
                    trail = random.nextFloat() < 0.12f,
                ),
            )
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        lastFrame = 0L
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || presence <= 0.01f) return

        val now = System.nanoTime()
        val dt = if (lastFrame == 0L) 0f else ((now - lastFrame) / 1_000_000_000f).coerceAtMost(0.05f)
        lastFrame = now
        time += dt

        val cx = w / 2f
        val cy = h * 0.42f
        val reach = maxOf(w, h) * 0.62f
        val d = resources.displayMetrics.density

        for (star in stars) {
            star.angle += star.speed * dt
            // The vortex: closer in, the star runs a little ahead, which is what makes it turn.
            val swirl = star.angle + star.radius * 1.6f
            val r = star.radius * reach * presence
            val x = cx + cos(swirl) * r
            val y = cy + sin(swirl) * r * 0.92f

            val a = (star.brightness * presence * (1f - 0.55f * star.radius)).coerceIn(0f, 1f)
            if (a <= 0.02f) continue

            if (star.trail) {
                val back = swirl - 0.09f
                val px = cx + cos(back) * r
                val py = cy + sin(back) * r * 0.92f
                paint.strokeWidth = star.size * d * 0.9f
                paint.color = withAlpha(0xFFFFFFFF.toInt(), a * 0.55f)
                canvas.drawLine(px, py, x, y, paint)
            }
            paint.color = withAlpha(0xFFFFFFFF.toInt(), a)
            canvas.drawCircle(x, y, star.size * d, paint)
        }

        postInvalidateOnAnimation()
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255).toInt()
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    private companion object {
        const val STARS = 190
    }
}
