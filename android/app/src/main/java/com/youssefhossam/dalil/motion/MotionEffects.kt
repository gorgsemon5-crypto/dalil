package com.youssefhossam.dalil.motion

import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup

/**
 * The small library every screen uses instead of hand-rolled animators.
 *
 * Each entry is one named movement with a reason: an entrance settles, a press answers the finger, a
 * pulse draws the eye, a state change replaces content without a flash. They are all built on
 * [MotionSpec], so a screen can play them ([View.motionEnter]) and a test can photograph them mid-way
 * ([MotionSpec.at]).
 */
object MotionEffects {

    /**
     * An element arriving: it rises [distanceDp], grows the last couple of percent and fades in.
     *
     * The three together are what make an entrance feel like a surface settling rather than an element
     * being switched on. Fade alone looks cheap; travel alone looks like a slide deck.
     */
    fun enter(
        distanceDp: Float = Motion.distance.md,
        fromScale: Float = Motion.scale.enter,
        fade: Boolean = true,
        durationMs: Long = Motion.ms.standard,
        ease: android.animation.TimeInterpolator = Motion.ease.decelerate,
        fromX: Float = 0f,
    ): MotionSpec = MotionSpec("enter", durationMs, ease) { view, f ->
        val lift = 1f - f
        view.translationY = Motion.px(view, distanceDp) * lift
        view.translationX = Motion.px(view, fromX) * lift
        val scale = fromScale + (1f - fromScale) * f
        view.scaleX = scale
        view.scaleY = scale
        if (fade) view.alpha = f.coerceIn(0f, 1f)
        if (f >= 1f) {
            view.translationY = 0f
            view.translationX = 0f
            view.scaleX = 1f
            view.scaleY = 1f
            view.alpha = 1f
        }
    }

    /**
     * An element leaving: the same movement backwards, but faster and eased the other way round, because
     * the eye has already read what is going and only needs to see it go.
     */
    fun exit(
        distanceDp: Float = Motion.distance.sm,
        toScale: Float = Motion.scale.enter,
        fade: Boolean = true,
        durationMs: Long = Motion.ms.short,
        ease: android.animation.TimeInterpolator = Motion.ease.accelerate,
    ): MotionSpec = MotionSpec("exit", durationMs, ease) { view, f ->
        view.translationY = Motion.px(view, distanceDp) * f
        val scale = 1f - (1f - toScale) * f
        view.scaleX = scale
        view.scaleY = scale
        if (fade) view.alpha = 1f - f
    }

    /**
     * A whole surface arriving from off-screen: a sheet from the bottom, a screen from the side. The
     * distance is the surface's own height or width, so the movement is proportional on every phone.
     */
    fun sheetIn(durationMs: Long = Motion.ms.emphasized): MotionSpec =
        MotionSpec("sheetIn", durationMs, Motion.ease.emphasizedDecelerate) { view, f ->
            view.translationY = view.height.coerceAtLeast(view.measuredHeight).toFloat() * (1f - f)
            view.alpha = (0.35f + 0.65f * f).coerceIn(0f, 1f)
            if (f >= 1f) {
                view.translationY = 0f
                view.alpha = 1f
            }
        }

    /** The sheet going away. */
    fun sheetOut(durationMs: Long = Motion.ms.standard): MotionSpec =
        MotionSpec("sheetOut", durationMs, Motion.ease.emphasizedAccelerate) { view, f ->
            view.translationY = view.height.coerceAtLeast(view.measuredHeight).toFloat() * f
            view.alpha = 1f - 0.65f * f
        }

    /**
     * A screen change: the new screen fades up from slightly small while the old one fades away. One
     * movement on each side, no shared-element gymnastics, so it cannot be broken by a layout the
     * transition does not know about.
     */
    fun screenIn(durationMs: Long = Motion.ms.emphasized): MotionSpec =
        MotionSpec("screenIn", durationMs, Motion.ease.standard) { view, f ->
            view.alpha = f.coerceIn(0f, 1f)
            val scale = 0.985f + 0.015f * f
            view.scaleX = scale
            view.scaleY = scale
            if (f >= 1f) {
                view.alpha = 1f
                view.scaleX = 1f
                view.scaleY = 1f
            }
        }

    fun screenOut(durationMs: Long = Motion.ms.standard): MotionSpec =
        MotionSpec("screenOut", durationMs, Motion.ease.standard) { view, f ->
            view.alpha = 1f - f
        }

    /**
     * The finger going down: a 3% squeeze in [Motion.ms.micro]. Anything slower than this and the button
     * feels like it is thinking about the tap instead of answering it.
     */
    fun pressDown(): MotionSpec = MotionSpec("pressDown", Motion.ms.micro, Motion.ease.standard) { view, f ->
        val scale = 1f - (1f - Motion.scale.press) * f
        view.scaleX = scale
        view.scaleY = scale
    }

    /**
     * The finger lifting: back to full size with a small overshoot. This is the whole difference between
     * a button that looks alive and one that looks like a picture of a button.
     */
    fun pressUp(): MotionSpec = MotionSpec("pressUp", Motion.ms.short, Motion.ease.overshoot) { view, f ->
        val scale = Motion.scale.press + (1f - Motion.scale.press) * f
        view.scaleX = scale
        view.scaleY = scale
        if (f >= 1f) {
            view.scaleX = 1f
            view.scaleY = 1f
        }
    }

    /**
     * A pulse that says "here": the assistant's orb when it starts listening, a badge when something
     * arrives. It grows and comes back, and never moves the layout, so it can run on a row inside a list.
     */
    fun pulse(peak: Float = Motion.scale.emphasis, durationMs: Long = Motion.ms.emphasized): MotionSpec =
        MotionSpec("pulse", durationMs, Motion.ease.linear) { view, f ->
            // Out on the decelerating half, back on the accelerating half: the shape of a breath.
            val scale = if (f <= 0.45f) {
                val out = Motion.ease.decelerate.getInterpolation(f / 0.45f)
                1f + (peak - 1f) * out
            } else {
                val back = Motion.ease.standard.getInterpolation((f - 0.45f) / 0.55f)
                peak + (1f - peak) * back
            }
            view.scaleX = scale
            view.scaleY = scale
            if (f >= 1f) {
                view.scaleX = 1f
                view.scaleY = 1f
            }
        }

    /**
     * Content changing inside a view that stays put: the value dips and settles back. This is the honest
     * alternative to swapping a number instantly, which reads as a glitch when it happens under the eye.
     */
    fun stateChange(durationMs: Long = Motion.ms.short): MotionSpec =
        MotionSpec("stateChange", durationMs, Motion.ease.standard) { view, f ->
            val dip = 1f - kotlin.math.sin(f * Math.PI).toFloat() * 0.18f
            view.alpha = dip
            val scale = 0.995f + 0.005f * (1f - kotlin.math.sin(f * Math.PI).toFloat())
            view.scaleX = scale
            view.scaleY = scale
            if (f >= 1f) {
                view.alpha = 1f
                view.scaleX = 1f
                view.scaleY = 1f
            }
        }

    /**
     * A tap: a ring leaving the point that was touched. This is the touch mark for the new Dalil cursor,
     * which replaces the old paper plane. The plane left a trail and sparkles; a ring says the same thing
     * with one shape, it points at exactly where the tap landed, and it does not need a bitmap.
     *
     * The ring starts small and faint and leaves the screen at [peak] size, decelerating, so the eye reads
     * it as something spreading outwards from the finger rather than a shape growing in place.
     */
    fun tapPulse(
        peak: Float = 1.6f,
        startAlpha: Float = 0.55f,
        durationMs: Long = Motion.ms.emphasized,
    ): MotionSpec = MotionSpec("tapPulse", durationMs, Motion.ease.decelerate) { view, f ->
        val scale = 0.6f + (peak - 0.6f) * f
        view.scaleX = scale
        view.scaleY = scale
        view.alpha = (startAlpha * (1f - f)).coerceIn(0f, 1f)
        if (f >= 1f) {
            view.alpha = 0f
            view.scaleX = peak
            view.scaleY = peak
        }
    }

    /**
     * The delay for item [index] of a list that arrives together. Capped by [Motion.stagger.limit] so the
     * last row of a long list does not wait for its turn.
     */
    fun staggerDelay(index: Int): Long =
        (index.coerceIn(0, Motion.stagger.limit) * Motion.stagger.stepMs)
}

// ---------------------------------------------------------------------------------------------
// The calls a screen actually makes.
// ---------------------------------------------------------------------------------------------

/**
 * Brings this view in. Sets the starting state before the first frame, so the view must already be
 * visible and laid out; call it from `doOnLayout`, `onViewAdded` or right after adding it to a parent.
 */
fun View.motionEnter(
    spec: MotionSpec = MotionEffects.enter(),
    delayMs: Long = 0L,
    onEnd: (() -> Unit)? = null,
): MotionHandle {
    alpha = if (spec.name == "enter") 0f else alpha
    return MotionPlayer.play(this, spec, delayMs, onEnd)
}

/** Takes this view out. [onEnd] is where `visibility = GONE` belongs. */
fun View.motionExit(
    spec: MotionSpec = MotionEffects.exit(),
    delayMs: Long = 0L,
    onEnd: (() -> Unit)? = null,
): MotionHandle = MotionPlayer.play(this, spec, delayMs, onEnd)

/** Runs [update] and settles the view around the new content. */
fun View.motionStateChange(update: () -> Unit) {
    update()
    MotionPlayer.play(this, MotionEffects.stateChange())
}

/** The touch mark: call it on the small ring view placed where the assistant just tapped. */
fun View.motionTapPulse(spec: MotionSpec = MotionEffects.tapPulse()) {
    alpha = 1f
    MotionPlayer.play(this, spec)
}

/** A pulse, for "look here" without moving anything around it. */
fun View.motionPulse(spec: MotionSpec = MotionEffects.pulse()) {
    MotionPlayer.play(this, spec)
}

/**
 * Press feedback: the view squeezes under the finger and springs back. It returns false from the touch
 * listener, so click listeners, ripples and long presses keep working exactly as before.
 */
fun View.motionPressFeedback() {
    if (pressBound[this] == true) return
    pressBound[this] = true
    setOnTouchListener { view, event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> MotionPlayer.play(view, MotionEffects.pressDown())
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> MotionPlayer.play(view, MotionEffects.pressUp())
        }
        false
    }
}

/**
 * The rows of a list arriving one after another. The parent must already contain them; each child gets
 * its own slot from [MotionEffects.staggerDelay].
 */
fun ViewGroup.motionStaggerEnter(
    spec: MotionSpec = MotionEffects.enter(),
    skip: Int = 0,
) {
    for (index in 0 until childCount) {
        val child = getChildAt(index)
        if (child.visibility != View.VISIBLE) continue
        child.motionEnter(spec, MotionEffects.staggerDelay(index - skip))
    }
}

/**
 * Which views already answer the finger. A weak map, not a tag: keyed tags need a resource id, and a
 * plain tag would collide with whatever a screen stores on the same view.
 */
private val pressBound = java.util.WeakHashMap<View, Boolean>()
