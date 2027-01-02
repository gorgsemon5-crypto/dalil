package com.youssefhossam.dalil

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.animation.PathInterpolator
import kotlin.math.min

/**
 * The one switch in the app.
 *
 * The platform switch draws a thumb larger than its own track at every density, so the thumb spills
 * over the edge and the whole control reads as a ball resting on a bar. This one is drawn to the
 * scale: a 48x28 track with a 24dp thumb that always sits 2dp inside it, a neutral track when it is
 * off and the brand colour when it is on, and no shadow at all.
 */
class DalilSwitch(context: Context) : View(context) {

    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumb = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var progress = 0f
    private var animator: ValueAnimator? = null

    var checked: Boolean = false
        private set
    var onChange: ((Boolean) -> Unit)? = null

    private val dark get() = dalilIsDark(context)
    private val trackOff get() = if (dark) 0xFF3E3E3E.toInt() else 0xFFD2D2D2.toInt()
    private val trackOn get() = if (dark) DalilPalette.BRAND_LIGHT else DalilPalette.BRAND
    private val thumbColor get() = if (dark) 0xFFF3F3F3.toInt() else 0xFFFEFEFE.toInt()

    init {
        isClickable = true
        isFocusable = true
        contentDescription = null
    }

    fun setCheckedSilently(value: Boolean) {
        checked = value
        progress = if (value) 1f else 0f
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(dp(48f), dp(28f))
    }

    private fun dp(v: Float) = (v * resources.displayMetrics.density + 0.5f).toInt()

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val w = width.toFloat()
        val r = h / 2f
        track.color = blend(trackOff, trackOn, progress)
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, r, r, track)

        val inset = dp(2f).toFloat()
        val knobR = (h - inset * 2f) / 2f
        val travel = w - knobR * 2f - inset * 2f
        val cx = inset + knobR + travel * progress
        thumb.color = thumbColor
        // The thumb stretches along its travel and settles round again: a squash, not a slide.
        val squash = 1f + 0.25f * kotlin.math.sin(progress * Math.PI).toFloat()
        canvas.drawOval(
            cx - knobR * squash, h / 2f - knobR,
            cx + knobR * squash, h / 2f + knobR,
            thumb,
        )
    }

    override fun performClick(): Boolean {
        super.performClick()
        checked = !checked
        animateTo(if (checked) 1f else 0f)
        onChange?.invoke(checked)
        return true
    }

    private fun animateTo(target: Float) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(progress, target).apply {
            duration = 200L
            interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    private fun blend(from: Int, to: Int, t: Float): Int {
        val a = Color.alpha(from) + ((Color.alpha(to) - Color.alpha(from)) * t).toInt()
        val r = Color.red(from) + ((Color.red(to) - Color.red(from)) * t).toInt()
        val g = Color.green(from) + ((Color.green(to) - Color.green(from)) * t).toInt()
        val b = Color.blue(from) + ((Color.blue(to) - Color.blue(from)) * t).toInt()
        return Color.argb(a, r, g, b)
    }
}
