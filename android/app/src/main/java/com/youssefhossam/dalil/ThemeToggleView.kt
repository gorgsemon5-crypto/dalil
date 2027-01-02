package com.youssefhossam.dalil

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.PathInterpolator
import kotlin.math.cos
import kotlin.math.sin

/**
 * The theme switch: a moon and a sun in one track, and the light travels between them.
 *
 * The track is a pill. The moon sits at one end, matte grey with its craters; the sun sits at the
 * other, warm and with a halo. Whichever is active is larger and brighter, the other is dimmer and a
 * little smaller, and the change is a single emphasised move — no bounce, no overshoot.
 *
 * It replaces the ready chip in the header, so it is the only thing up there that is not text.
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
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val track = RectF()
    private val sunRays = Path()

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
        val pad = 3f * d
        track.set(pad, pad, w - pad, h - pad)
        val radius = track.height() / 2f

        // The track: a light well by day, a dark slot with a hairline at night.
        paint.style = Paint.Style.FILL
        paint.color = if (dark) 0xFF101010.toInt() else 0xFFF2F2F2.toInt()
        canvas.drawRoundRect(track, radius, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f * d
        paint.color = if (dark) 0xFF2A2A2A.toInt() else 0x14000000
        canvas.drawRoundRect(track, radius, radius, paint)

        val moonCx = track.left + radius + 4f * d
        val sunCx = track.right - radius - 4f * d
        val cx = moonCx + (sunCx - moonCx) * travel
        val cy = track.centerY()

        // The one that is not chosen is smaller and dimmer; the chosen one is bigger and carries light.
        val moonActive = 1f - travel
        val sunActive = travel
        val moonR = (9f + 4f * moonActive) * d
        val sunR = (9f + 4f * sunActive) * d

        drawMoon(canvas, moonCx, cy, moonR, 0.35f + 0.65f * moonActive)
        drawSun(canvas, sunCx, cy, sunR, 0.35f + 0.65f * sunActive)
        drawKnobShadow(canvas, cx, cy, moonR + (sunR - moonR) * travel)
    }

    private fun drawMoon(canvas: Canvas, cx: Float, cy: Float, r: Float, alpha: Float) {
        paint.style = Paint.Style.FILL
        paint.color = withAlpha(0xFFBFBFBF.toInt(), alpha)
        canvas.drawCircle(cx, cy, r, paint)
        // Craters: matte, a shade darker, no shine.
        paint.color = withAlpha(0xFF8E8E8E.toInt(), alpha * 0.85f)
        canvas.drawCircle(cx - r * 0.30f, cy - r * 0.22f, r * 0.26f, paint)
        canvas.drawCircle(cx + r * 0.28f, cy + r * 0.10f, r * 0.19f, paint)
        canvas.drawCircle(cx - r * 0.05f, cy + r * 0.42f, r * 0.14f, paint)
    }

    private fun drawSun(canvas: Canvas, cx: Float, cy: Float, r: Float, alpha: Float) {
        // The halo: a warm disc of light that opens when the sun is the chosen one.
        glowPaint.shader = RadialGradient(
            cx, cy, r * 2.6f,
            intArrayOf(withAlpha(0xFFFFD79A.toInt(), 0.42f * alpha), withAlpha(0xFFFFD79A.toInt(), 0f)),
            null, Shader.TileMode.CLAMP,
        )
        glowPaint.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy, r * 2.6f, glowPaint)
        glowPaint.shader = null

        paint.style = Paint.Style.FILL
        paint.color = withAlpha(0xFFFFCE73.toInt(), alpha)
        canvas.drawCircle(cx, cy, r, paint)

        // Crystalline rays: eight short spokes, brighter on the chosen one.
        sunRays.reset()
        val inner = r * 1.25f
        val outer = r * (1.75f + 0.45f * alpha)
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val c = cos(a).toFloat()
            val s = sin(a).toFloat()
            sunRays.moveTo(cx + c * inner, cy + s * inner)
            sunRays.lineTo(cx + c * outer, cy + s * outer)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.4f * d
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = withAlpha(0xFFFFD79A.toInt(), 0.55f * alpha)
        canvas.drawPath(sunRays, paint)
    }

    /** A soft drop shadow under the moving light, so the knob sits in the track. */
    private fun drawKnobShadow(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        glowPaint.shader = RadialGradient(
            cx, cy + 2f * d, r * 1.5f,
            intArrayOf(withAlpha(Color.BLACK, if (dark) 0.55f else 0.18f), withAlpha(Color.BLACK, 0f)),
            null, Shader.TileMode.CLAMP,
        )
        glowPaint.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy + 2f * d, r * 1.5f, glowPaint)
        glowPaint.shader = null
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255).toInt()
        return (color and 0x00FFFFFF) or (a shl 24)
    }
}
