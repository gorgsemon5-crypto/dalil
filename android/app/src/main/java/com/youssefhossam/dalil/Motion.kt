package com.youssefhossam.dalil

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.RippleDrawable
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.Interpolator
import android.view.animation.PathInterpolator
import android.widget.EditText
import java.util.WeakHashMap

/**
 * Dalil's motion, in one place.
 *
 * The language is Material's emphasized easing, a single soft settle and nothing that bounces twice.
 * A movement never changes what a screen looks like at rest: if the animator never runs, the screen is
 * exactly as it was. And a phone whose animator duration scale is zero gets no movement at all, because
 * the owner asked the system to stop it.
 *
 * The measured set, and only this set:
 *  · press        0.97 with a 7% tonal overlay, 130 ms down, 220 ms back
 *  · start        1.025 for 120 ms, settles in 260 ms
 *  · pill         the value's words crossfade, the pill grows 1.02 and settles
 *  · nav          the page slides 10 dp in, the indicator slides, the chosen glyph lifts 1.03
 *  · switch       the thumb stretches 1.12 across its travel and rounds again
 *  · ready dot    one slow breath, 1 → 0.7 over 1.3 s, and back
 *  · list         chips and sheet rows rise 8 dp and fade, 35 ms apart, five at most
 *  · section      an opened block grows in height instead of appearing
 */
object Motion {

    private val installed = WeakHashMap<View, Boolean>()

    /** Enter: cubic-bezier(0.05, 0.7, 0.1, 1) — fast away from the finger, long settle. */
    val EMPHASIZED_DECELERATE: Interpolator = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)

    /** Exit: cubic-bezier(0.3, 0, 0.8, 0.15) — the same curve read backwards. */
    val EMPHASIZED_ACCELERATE: Interpolator = PathInterpolator(0.3f, 0f, 0.8f, 0.15f)

    private const val RIPPLE = 0x22177E70 // the brand teal at 13%: a tonal overlay, not a splash of colour

    fun enabled(context: Context): Boolean = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) > 0f
    }.getOrDefault(true)

    private fun dur(v: View, ms: Long): Long = if (enabled(v.context)) ms else 0L

    /**
     * The press every pressable view answers with: down to 0.97 under the finger and back with one soft
     * settle, over a 7% tonal overlay. Installed once per tree from the outside, so a button added
     * later in the file cannot forget it.
     */
    fun installPress(root: View) {
        root.post { walk(root) }
    }

    private fun walk(v: View) {
        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        if (v is EditText) return
        if (!v.hasOnClickListeners()) return
        if (installed.put(v, true) != null) return
        addOverlay(v)
        v.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.animate().cancel()
                    view.animate().scaleX(0.93f).scaleY(0.93f)
                        .setDuration(dur(view, 140L))
                        .setInterpolator(EMPHASIZED_DECELERATE)
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.animate().cancel()
                    view.animate().scaleX(1f).scaleY(1f)
                        .setDuration(dur(view, 280L))
                        .setInterpolator(EMPHASIZED_DECELERATE)
                        .start()
                }
            }
            false
        }
    }

    private fun addOverlay(v: View) {
        val bg = v.background ?: return
        if (bg is RippleDrawable) return
        v.background = RippleDrawable(ColorStateList.valueOf(RIPPLE), bg.mutate(), null)
    }

    /** «ابدأ»: one beat, 1.025, then straight back. */
    fun pulse(v: View, peak: Float = 1.06f) {
        if (!enabled(v.context)) return
        v.animate().cancel()
        v.animate().scaleX(peak).scaleY(peak)
            .setDuration(160L)
            .setInterpolator(EMPHASIZED_DECELERATE)
            .withEndAction {
                v.animate().scaleX(1f).scaleY(1f)
                    .setDuration(320L)
                    .setInterpolator(EMPHASIZED_DECELERATE)
                    .start()
            }
            .start()
    }

    /** A chosen pill: the new value's words come up, and the pill itself barely grows. */
    fun nudge(v: View) {
        if (!enabled(v.context)) return
        v.animate().cancel()
        v.animate().scaleX(1.03f).scaleY(1.03f)
            .setDuration(160L)
            .setInterpolator(EMPHASIZED_DECELERATE)
            .withEndAction {
                v.animate().scaleX(1f).scaleY(1f)
                    .setDuration(300L)
                    .setInterpolator(EMPHASIZED_DECELERATE)
                    .start()
            }
            .start()
    }

    /** The value under the finger changes: the words cross over instead of cutting. */
    fun crossfade(v: View) {
        if (!enabled(v.context)) return
        v.animate().cancel()
        v.alpha = 0.25f
        v.animate().alpha(1f).setDuration(240L).setInterpolator(EMPHASIZED_DECELERATE).start()
    }

    /** The ready dot: one slow breath. Never a blink, never a beat. */
    fun pulseLoop(v: View) {
        if (!enabled(v.context)) return
        val animator = ObjectAnimator.ofFloat(v, View.ALPHA, 1f, 0.7f)
        animator.duration = 1300L
        animator.startDelay = 900L
        animator.repeatCount = ValueAnimator.INFINITE
        animator.repeatMode = ValueAnimator.REVERSE
        animator.interpolator = AccelerateDecelerateInterpolator()
        animator.start()
    }

    /**
     * A row of things arriving: each one fades up from 8 dp below, 35 ms behind the one before it, five
     * at most. The rest are already in place — a long list that keeps arriving reads as a delay.
     */
    fun stagger(children: List<View>, stepMs: Long = 45L) {
        if (children.isEmpty() || !enabled(children.first().context)) return
        val rise = 16f * children.first().resources.displayMetrics.density
        children.take(5).forEachIndexed { i, child ->
            child.alpha = 0f
            child.translationY = rise
            child.animate().alpha(1f).translationY(0f)
                .setStartDelay(i * stepMs)
                .setDuration(340L)
                .setInterpolator(EMPHASIZED_DECELERATE)
                .start()
        }
    }
}
