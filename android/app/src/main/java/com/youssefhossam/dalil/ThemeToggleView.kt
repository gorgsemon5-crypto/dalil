package com.youssefhossam.dalil

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.PathInterpolator

/**
 * The theme switch: a moon and a sun in one track, and the light travels between them.
 *
 * The track is a pill and everything the switch draws is clipped to it, so the sun's halo stops at
 * the rim instead of spilling into the header. Both bodies are made of light and shade, not of
 * outlines: the moon is a sphere with a highlight in the upper left and three shallow craters, the
 * sun is a disc that runs from cream to amber inside a warm halo. Whichever side the switch is on is
 * the larger, brighter one — the moon at night, the sun by day.
 */
class ThemeToggleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    /** Called with true when the switch lands on dark. */
    var onThemeChosen: ((dark: Boolean) -> Unit)? = null

    private val d = resources.displayMetrics.density
    private val emphasised = PathInterpolator(0.2f, 0f, 0f, 1f)

    private var dark = DalilPalette.isDarkNight(context.resources.configuration.uiMode)

    /** 0 = the moon end, 1 = the sun end. Animated, never set by hand. */
    private var travel = if (dark) 0f else 1f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val track = RectF()
    private val clip = Path()

    private var animator: ValueAnimator? = null

    private val trackW = 96f * d
    private val trackH = 40f * d

    init {
        isClickable = true
        isFocusable = true
        contentDescription = context.getString(R.string.appearance_switch)
        setOnClickListener {
            dark = !dark
            animateTo(if (dark) 0f else 1f)
            onThemeChosen?.invoke(dark)
        }
    }

    fun setDark(darkNow: Boolean, animate: Boolean) {
        if (dark == darkNow && travel == (if (darkNow) 0f else 1f)) return
        dark = darkNow
        if (animate) animateTo(if (dark) 0f else 1f) else { travel = if (dark) 0f else 1f; invalidate() }
    }

    private fun animateTo(target: Float) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(travel, target).apply {
            duration = 420
            interpolator = emphasised
            addUpdateListener {
                travel = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize(trackW.toInt(), widthMeasureSpec),
            resolveSize(trackH.toInt(), heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val pad = 2f * d
        track.set(pad, pad, w - pad, h - pad)
        val radius = track.height() / 2f

        // The track: a quiet well, and a hairline that only suggests an edge.
        paint.style = Paint.Style.FILL
        paint.color = if (dark) 0xFF101010.toInt() else 0xFFF2F2F2.toInt()
        canvas.drawRoundRect(track, radius, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.5f * d
        paint.color = if (dark) 0x14FFFFFF else 0x14000000
        canvas.drawRoundRect(track, radius, radius, paint)

        // Nothing leaves the pill: the halo, the knob's shadow and both bodies stop at the rim.
        clip.reset()
        clip.addRoundRect(track, radius, radius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)

        val moonCx = track.left + radius
        val sunCx = track.right - radius
        val cy = track.centerY()

        // The chosen body is larger and fully lit; the other is a little smaller and dimmed back.
        val moonActive = 1f - travel
        val sunActive = travel
        val moonR = (9f + 3.5f * moonActive) * d
        val sunR = (9f + 3.5f * sunActive) * d

        // The hairline left the paint's own alpha at 8%: shader colours are multiplied by it, so the
        // bodies would be drawn nearly invisible. Put it back before either body is drawn.
        paint.alpha = 255
        shadePaint.alpha = 255
        drawMoon(canvas, moonCx, cy, moonR, 0.55f + 0.45f * moonActive)
        drawSun(canvas, sunCx, cy, sunR, 0.50f + 0.50f * sunActive)

        canvas.restore()
    }

    /** A sphere, not a dot: lit from the upper left, turning into shadow at the lower right. */
    private fun drawMoon(canvas: Canvas, cx: Float, cy: Float, r: Float, alpha: Float) {
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx - r * 0.38f, cy - r * 0.42f, r * 1.85f,
            intArrayOf(
                withAlpha(0xFFF2F2F2.toInt(), alpha),
                withAlpha(0xFFB9B9B9.toInt(), alpha),
                withAlpha(0xFF5E5E5E.toInt(), alpha),
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null

        // Three shallow craters: a soft inner shadow at the rim, nothing drawn on top of it.
        crater(canvas, cx - r * 0.30f, cy - r * 0.20f, r * 0.30f, alpha)
        crater(canvas, cx + r * 0.26f, cy + r * 0.12f, r * 0.22f, alpha)
        crater(canvas, cx - r * 0.04f, cy + r * 0.40f, r * 0.16f, alpha)
    }

    private fun crater(canvas: Canvas, cx: Float, cy: Float, r: Float, alpha: Float) {
        shadePaint.shader = RadialGradient(
            cx, cy, r,
            intArrayOf(
                withAlpha(0xFF000000.toInt(), 0f),
                withAlpha(0xFF000000.toInt(), 0f),
                withAlpha(0xFF000000.toInt(), 0.10f * alpha),
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        shadePaint.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy, r, shadePaint)
        shadePaint.shader = null
    }

    /** A warm disc inside a halo: cream in the middle, amber at the edge, no drawn rays. */
    private fun drawSun(canvas: Canvas, cx: Float, cy: Float, r: Float, alpha: Float) {
        shadePaint.shader = RadialGradient(
            cx, cy, r * 2.2f,
            intArrayOf(
                withAlpha(0xFFFFE7B0.toInt(), 0.34f * alpha),
                withAlpha(0xFFFFD79A.toInt(), 0.12f * alpha),
                withAlpha(0xFFFFD79A.toInt(), 0f),
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        shadePaint.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy, r * 2.2f, shadePaint)
        shadePaint.shader = null

        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx - r * 0.25f, cy - r * 0.28f, r * 1.02f,
            intArrayOf(
                withAlpha(0xFFFFF3C4.toInt(), alpha),
                withAlpha(0xFFFFDC8E.toInt(), alpha),
                withAlpha(0xFFF5B93A.toInt(), alpha),
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255).toInt()
        return (color and 0x00FFFFFF) or (a shl 24)
    }
}
