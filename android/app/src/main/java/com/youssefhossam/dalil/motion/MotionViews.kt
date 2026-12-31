package com.youssefhossam.dalil.motion

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import kotlin.math.cos
import kotlin.math.sin

/**
 * A block that is still loading: the shape sits there and a light band crosses it once every
 * [Motion.ms.shimmer]. It is a shape rather than a spinner because a spinner says "wait", and a shape
 * the size of the content says "this is where your content will be", which is the calmer message.
 *
 * The band's position is a plain property, [phase], so a screenshot test can photograph the sweep
 * half-way across instead of waiting for it.
 */
class ShimmerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    /** 0 to 1 across one sweep. */
    var phase: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    /** The block's own colour, and the colour of the light crossing it. */
    var baseColor: Int = 0x1A0C1E38
    var lightColor: Int = 0x66FFFFFF

    /** Corner radius in dp; 0 gives a plain rectangle. */
    var radiusDp: Float = 12f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private var handle: MotionHandle? = null

    /** Starts the sweep, and keeps it going for as long as this view is attached and visible. */
    fun start() {
        if (!isAttachedToWindow) return
        stop()
        val spec = MotionSpec("shimmer", MotionPolicy.ambientDuration(context, Motion.ms.shimmer), Motion.ease.linear) { view, f ->
            (view as? ShimmerView)?.phase = f
        }
        handle = MotionPlayer.play(this, spec, onEnd = { if (isAttachedToWindow && visibility == VISIBLE) start() })
    }

    fun stop() {
        handle?.cancel()
        handle = null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        start()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) start() else stop()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = Motion.px(this, radiusDp)
        box.set(0f, 0f, w, h)
        paint.shader = null
        paint.color = baseColor
        canvas.drawRoundRect(box, r, r, paint)

        // The band travels from fully off the left edge to fully off the right, so the sweep has no
        // visible start or stop: it is already moving when it enters and still moving when it leaves.
        val band = w * 0.45f
        val travel = -band + (w + band * 2f) * phase
        paint.shader = LinearGradient(
            travel - band, 0f, travel + band, h,
            intArrayOf(Color.TRANSPARENT, lightColor, Color.TRANSPARENT),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(box, r, r, paint)
        paint.shader = null
    }
}

/**
 * The loading mark: three dots orbiting a small circle, one turn every [Motion.ms.spin].
 *
 * A dot that is behind the centre is drawn smaller and dimmer, which is what gives the ring its depth
 * without a 3D transform. As with [ShimmerView], [phase] is a plain property so a test can photograph
 * any moment of the turn.
 */
class LoadingOrbit @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    /** 0 to 1 through one turn. */
    var phase: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    var dotColor: Int = 0xFF1D7DFA.toInt()
    var dotRadiusDp: Float = 3.5f
    var orbitRadiusDp: Float = 11f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var handle: MotionHandle? = null

    fun start() {
        if (!isAttachedToWindow) return
        stop()
        val spec = MotionSpec("loading", MotionPolicy.ambientDuration(context, Motion.ms.spin), Motion.ease.linear) { view, f ->
            (view as? LoadingOrbit)?.phase = f
        }
        handle = MotionPlayer.play(this, spec, onEnd = { if (isAttachedToWindow && visibility == VISIBLE) start() })
    }

    fun stop() {
        handle?.cancel()
        handle = null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        start()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) start() else stop()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val cy = h / 2f
        val orbit = Motion.px(this, orbitRadiusDp)
        val dot = Motion.px(this, dotRadiusDp)
        for (i in 0 until 3) {
            val angle = (phase + i / 3f) * (Math.PI * 2.0)
            val x = cx + (cos(angle) * orbit).toFloat()
            val y = cy + (sin(angle) * orbit).toFloat()
            // Depth: a dot at the back of the ring is smaller and fainter.
            val depth = (0.55f + 0.45f * ((sin(angle) + 1.0) / 2.0)).toFloat()
            paint.color = dotColor
            paint.alpha = (255 * depth).toInt()
            canvas.drawCircle(x, y, dot * depth, paint)
        }
    }
}

/**
 * Moving between two pieces of content in the same container: the old one leaves, the new one arrives.
 *
 * Written on top of the same player as everything else rather than with the transition framework, for a
 * practical reason: this app builds its screens in code, many of them inside windows that the transition
 * framework does not own (an accessibility overlay, a system dialog). A movement we drive ourselves works
 * in all of them.
 */
object MotionTransitions {

    /** Replaces everything in [container] with [incoming], fading the old content out. */
    fun fadeThrough(container: ViewGroup, incoming: View) {
        val outgoing = ArrayList<View>()
        for (index in 0 until container.childCount) {
            val child = container.getChildAt(index)
            if (child !== incoming) outgoing += child
        }
        for (child in outgoing) {
            MotionPlayer.play(child, MotionEffects.exit(distanceDp = Motion.distance.xs, durationMs = Motion.ms.short)) {
                if (child.parent === container) container.removeView(child)
            }
        }
        if (incoming.parent == null) container.addView(incoming)
        incoming.alpha = 0f
        incoming.motionEnter(
            MotionEffects.enter(distanceDp = Motion.distance.sm, durationMs = Motion.ms.standard),
            delayMs = Motion.ms.short / 2L,
        )
    }
}
