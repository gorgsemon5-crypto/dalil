package com.youssefhossam.dalil.motion

import android.animation.TimeInterpolator
import android.content.Context
import android.provider.Settings
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator

/**
 * Dalil's motion vocabulary: one place for how long anything moves, how it curves, how far it travels
 * and how much it shrinks when touched.
 *
 * Nothing in the app should carry its own duration or interpolator again. A movement that needs a new
 * number gets a new token here, with the reason written next to it in MOTION.md, so two screens never
 * drift into looking like two different apps.
 *
 * The numbers are not arbitrary. They follow the same shape Material uses for its own motion, because
 * that is the shape the phone's own transitions use and Dalil has to sit inside them without looking
 * foreign: short moves stay under a fifth of a second, a normal entrance lands in about a fifth, and
 * anything the eye is meant to follow across the screen gets a third to a half second.
 */
object Motion {

    /** How long a movement takes. */
    object ms {
        /** A reply to a finger: press, ripple, small settle. Longer than this and touch feels laggy. */
        const val micro = 90L

        /** A small element arriving or leaving in place. */
        const val short = 150L

        /** The default entrance, state change or sheet move. */
        const val standard = 220L

        /** Something the eye has to follow across the screen: a screen change, a hero entrance. */
        const val emphasized = 420L

        /** A loop that never ends: the orb's breathing, a shimmer sweep. Slow on purpose. */
        const val ambient = 3200L

        /** A slow shimmer sweep across a loading block, one pass. */
        const val shimmer = 1400L

        /** One turn of the loading orbit. */
        const val spin = 1100L
    }

    /**
     * How it curves.
     *
     * All of these are cubic beziers with the control points named in MOTION.md. The rule behind them:
     * things that arrive slow down at the end (they are landing), things that leave speed up (they are
     * going), and a touch that springs back overshoots by a hair so the surface feels alive rather than
     * mechanical.
     */
    object ease {
        /** Entrances and moves that stay on screen. The house curve. */
        val standard: TimeInterpolator = PathInterpolator(0.2f, 0f, 0f, 1f)

        /** Landing: fast first, gentle last. Used for anything arriving from off-screen. */
        val decelerate: TimeInterpolator = PathInterpolator(0f, 0f, 0f, 1f)

        /** Leaving: gentle first, fast last. Only for exits, never for something the user must read. */
        val accelerate: TimeInterpolator = PathInterpolator(0.3f, 0f, 1f, 1f)

        /** A large surface arriving: a sheet, a screen. Slightly slower to settle than [decelerate]. */
        val emphasizedDecelerate: TimeInterpolator = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)

        /** A large surface leaving. */
        val emphasizedAccelerate: TimeInterpolator = PathInterpolator(0.3f, 0f, 0.8f, 0.15f)

        /** A finger's spring back: overshoots 30% past the target and settles. */
        val overshoot: TimeInterpolator = PathInterpolator(0.34f, 1.3f, 0.64f, 1f)

        /** Only for clocks and loops: constant speed, because an eased loop reads as a stutter. */
        val linear: TimeInterpolator = LinearInterpolator()
    }

    /**
     * How far it travels, in dp. Distances are small on purpose: a card that flies a third of the screen
     * reads as a slide show, and a card that moves 8dp reads as the surface settling.
     */
    object distance {
        /** A nudge: the settle after a value changes. */
        const val xs = 4f

        /** A small chip or label arriving. */
        const val sm = 8f

        /** The default entrance distance for a card, row or bubble. */
        const val md = 16f

        /** A whole panel or empty-state block arriving. */
        const val lg = 24f

        /** A sheet or a screen: it starts off-screen, this is only the shadow of travel used in previews. */
        const val xl = 32f
    }

    /**
     * How far apart a list's items arrive. Small enough that a ten-row list is done in under half a
     * second, and capped so row eleven does not wait a second for its turn.
     */
    object stagger {
        const val stepMs = 40L
        const val limit = 6
    }

    /** How much things scale. */
    object scale {
        /** A pressed button. More than 3% looks broken on a phone, less is invisible. */
        const val press = 0.97f

        /** An element arriving: it grows the last 2% into place. */
        const val enter = 0.98f

        /** A pulse that draws the eye without moving the layout. */
        const val emphasis = 1.03f
    }

    /** Converts the tokens above into pixels for the view's own density. */
    fun px(view: View, dp: Float): Float = dp * view.resources.displayMetrics.density

    fun px(context: Context, dp: Float): Float = dp * context.resources.displayMetrics.density
}

/**
 * Whether movement is allowed right now.
 *
 * Android lets a person switch animations off, and the developer options can set the scale to zero.
 * Dalil has to respect that: a transition that would normally run jumps to its end state instead of
 * playing, so nothing depends on a clock that is not running. The animations that are not decoration
 * (the orb's breathing, a loading orbit) keep running, because switching them off would leave a dead
 * looking button where the person expects to see that the assistant is alive and working.
 */
object MotionPolicy {

    /** The setting a person changes in developer options or accessibility to slow the phone down. */
    private const val SCALE_KEY = Settings.Global.ANIMATOR_DURATION_SCALE

    fun animatorScale(context: Context): Float = runCatching {
        Settings.Global.getFloat(context.contentResolver, SCALE_KEY, 1f)
    }.getOrDefault(1f)

    /** True when transitions and entrances may play. */
    fun enabled(context: Context?): Boolean = context == null || animatorScale(context) > 0f

    /**
     * The duration to actually use for a one-shot movement. Respects a slowed-down phone (a scale above
     * one stretches everything), and collapses to zero when animations are off.
     */
    fun duration(context: Context?, baseMs: Long): Long {
        val scale = context?.let(::animatorScale) ?: 1f
        if (scale <= 0f) return 0L
        return (baseMs * scale).toLong().coerceAtLeast(1L)
    }

    /**
     * Ambient loops are the exception: they are the only thing that says "still working". They keep
     * running when animations are off, at their normal speed, because a frozen spinner reads as a hang.
     */
    fun ambientDuration(context: Context?, baseMs: Long): Long {
        val scale = context?.let(::animatorScale) ?: 1f
        return if (scale <= 0f) baseMs else (baseMs * scale).toLong().coerceAtLeast(1L)
    }
}

/**
 * One movement, written as a pure function of progress.
 *
 * [apply] receives the view and an eased fraction from 0 to 1 and sets properties on it; it never reads
 * the clock, never starts anything and never depends on what ran before. That is what makes a movement
 * testable: the screenshot tests call [frame] with 0, 0.5 and 1 and photograph exactly what the person
 * would see at those moments.
 */
class MotionSpec(
    val name: String,
    val durationMs: Long,
    val ease: TimeInterpolator,
    val apply: (View, Float) -> Unit,
) {
    /** Applies this movement at [fraction] of its way through, eased. */
    fun frame(view: View, fraction: Float) {
        apply(view, ease.getInterpolation(fraction.coerceIn(0f, 1f)))
    }

    /** The same movement at a fraction, for tests and previews. */
    fun at(view: View, fraction: Float): View {
        frame(view, fraction)
        return view
    }

    override fun toString(): String = "MotionSpec($name, ${durationMs}ms)"
}
