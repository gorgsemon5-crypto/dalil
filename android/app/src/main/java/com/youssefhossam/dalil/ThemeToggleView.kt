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
import kotlin.math.cos
import kotlin.math.sin

/**
 * The appearance switch: one mark, and the mark is the mode you are in.
 *
 * At night it is the moon; by day it is the sun, with rays of its own so it is a sun and not a warm
 * circle. A press turns one into the other — a short turn and a cross-fade, both inside the button.
 * Nothing is drawn outside the button's own bounds.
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

    /** 0 = the moon is showing, 1 = the sun is. Animated, never set by hand. */
    private var morph = if (dark) 0f else 1f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clip = Path()
    private val bounds = RectF()

    private var animator: ValueAnimator? = null

    private val side = 44f * d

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

    /** True when the mark has finished turning: the switch itself is the only thing it waits on. */
    val settled: Boolean
        get() = animator?.isRunning != true

    fun setDark(darkNow: Boolean, animate: Boolean) {
        if (dark == darkNow && morph == (if (darkNow) 0f else 1f)) return
        dark = darkNow
        if (animate) animateTo(if (dark) 0f else 1f) else { morph = if (dark) 0f else 1f; invalidate() }
    }

    private fun animateTo(target: Float) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(morph, target).apply {
            duration = 380
            interpolator = emphasised
            addUpdateListener {
                morph = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize(side.toInt(), widthMeasureSpec),
            resolveSize(side.toInt(), heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        bounds.set(0f, 0f, w, h)

        // Nothing leaves the button: the rays are cut at its own edge, not at the header's.
        clip.reset()
        clip.addRoundRect(bounds, w / 2f, w / 2f, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)

        val cx = w / 2f
        val cy = h / 2f
        // The sun carries rays, so its disc is a little smaller: the whole mark has to fit the button.
        val moonR = minOf(w, h) * 0.25f
        val sunR = minOf(w, h) * 0.185f

        // The one that is leaving turns away and shrinks; the one that is arriving turns in.
        if (morph < 0.995f) {
            val a = (1f - morph).coerceIn(0f, 1f)
            canvas.save()
            canvas.rotate(-60f * morph, cx, cy)
            val s = 1f - 0.22f * morph
            canvas.scale(s, s, cx, cy)
            drawMoon(canvas, cx, cy, moonR, a)
            canvas.restore()
        }
        if (morph > 0.005f) {
            val a = morph.coerceIn(0f, 1f)
            canvas.save()
            canvas.rotate(60f * (1f - morph), cx, cy)
            val s = 0.78f + 0.22f * morph
            canvas.scale(s, s, cx, cy)
            drawSun(canvas, cx, cy, sunR, a)
            canvas.restore()
        }

        canvas.restore()
    }

    /** A sphere, not a dot: lit from the upper left, turning into shadow at the lower right. */
    private fun drawMoon(canvas: Canvas, cx: Float, cy: Float, r: Float, alpha: Float) {
        paint.alpha = 255
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx - r * 0.38f, cy - r * 0.42f, r * 1.85f,
            intArrayOf(
                withAlpha(0xFFF2F2F2.toInt(), alpha),
                withAlpha(0xFFB8B8B8.toInt(), alpha),
                withAlpha(0xFF5E5E5E.toInt(), alpha),
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null
        crater(canvas, cx - r * 0.30f, cy - r * 0.20f, r * 0.30f, alpha)
        crater(canvas, cx + r * 0.26f, cy + r * 0.12f, r * 0.22f, alpha)
        crater(canvas, cx - r * 0.04f, cy + r * 0.40f, r * 0.16f, alpha)
    }

    private fun crater(canvas: Canvas, cx: Float, cy: Float, r: Float, alpha: Float) {
        shadePaint.alpha = 255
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

    /**
     * The sun is its rays: eight tapered spokes around a disc, drawn shorter and fainter than the
     * disc's own light so the shape reads first and the colour second.
     */
    private fun drawSun(canvas: Canvas, cx: Float, cy: Float, r: Float, alpha: Float) {
        shadePaint.alpha = 255
        shadePaint.shader = RadialGradient(
            cx, cy, r * 2.4f,
            intArrayOf(
                withAlpha(0xFFE8E8E8.toInt(), 0.30f * alpha),
                withAlpha(0xFFDBDBDB.toInt(), 0.10f * alpha),
                withAlpha(0xFFDBDBDB.toInt(), 0f),
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        shadePaint.style = Paint.Style.FILL
        canvas.drawCircle(cx, cy, r * 2.4f, shadePaint)
        shadePaint.shader = null

        // The rays: eight spokes, each a line that starts clear of the disc and stops short of the
        // button's edge, so they read as light and not as a border.
        paint.alpha = 255
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 1.6f * d
        paint.color = withAlpha(0xFFCDCDCD.toInt(), 0.95f * alpha)
        val inner = r * 1.38f
        val outer = r * 1.95f
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val c = cos(a).toFloat()
            val s = sin(a).toFloat()
            canvas.drawLine(cx + c * inner, cy + s * inner, cx + c * outer, cy + s * outer, paint)
        }

        // The disc: cream in the middle, amber at the edge.
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            cx - r * 0.25f, cy - r * 0.28f, r * 1.02f,
            intArrayOf(
                withAlpha(0xFFF2F2F2.toInt(), alpha),
                withAlpha(0xFFDDDDDD.toInt(), alpha),
                withAlpha(0xFFBCBCBC.toInt(), alpha),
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
