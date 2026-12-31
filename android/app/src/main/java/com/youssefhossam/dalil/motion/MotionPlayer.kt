package com.youssefhossam.dalil.motion

import android.os.SystemClock
import android.view.Choreographer
import android.view.View

/**
 * Runs [MotionSpec]s on real views.
 *
 * It is a frame loop on [Choreographer] rather than a ValueAnimator, for one concrete reason: when the
 * phone's animator duration scale is zero, a ValueAnimator finishes on the spot and the view jumps to
 * its end state. Dalil also runs with the screen off and in kiosk-like setups where that setting is
 * common, and a movement that silently collapses there is worse than no movement at all. Driving the
 * frames ourselves keeps the same code behaving the same way on every phone, and lets a movement be
 * cancelled, replaced, or paused by simply not scheduling the next frame.
 *
 * One movement per view at a time: a new movement on the same view takes the view over, because two
 * animations fighting over translationY is the classic way a UI starts to jitter.
 */
object MotionPlayer {

    private class Running(
        val view: View,
        val spec: MotionSpec,
        val startAtMs: Long,
        val onEnd: (() -> Unit)?,
    )

    /** Live movements, one per view. Guarded by [lock] because views can be animated from any thread's post. */
    private val lock = Any()
    private val running = HashMap<View, Running>()

    private var frameScheduled = false

    private val frame = Choreographer.FrameCallback { frameTimeNanos ->
        synchronized(lock) { frameScheduled = false }
        step(frameTimeNanos / 1_000_000L)
    }

    /**
     * Plays [spec] on [view] after [delayMs].
     *
     * When animations are switched off on the phone the view is put straight into the movement's end
     * state: the person asked for no movement, not for a half-finished screen.
     */
    fun play(view: View, spec: MotionSpec, delayMs: Long = 0L, onEnd: (() -> Unit)? = null): MotionHandle {
        if (!MotionPolicy.enabled(view.context)) {
            spec.frame(view, 1f)
            onEnd?.invoke()
            return MotionHandle {}
        }
        val duration = MotionPolicy.duration(view.context, spec.durationMs)
        if (duration <= 0L) {
            spec.frame(view, 1f)
            onEnd?.invoke()
            return MotionHandle {}
        }
        val run = Running(view, spec, SystemClock.uptimeMillis() + delayMs.coerceAtLeast(0L), onEnd)
        // The first frame is drawn at zero, so a delayed entrance is invisible until its turn instead of
        // flashing at full size and then jumping back to start.
        spec.frame(view, 0f)
        synchronized(lock) {
            running[view] = run
            if (!frameScheduled) {
                frameScheduled = true
                Choreographer.getInstance().postFrameCallback(frame)
            }
        }
        return MotionHandle { cancel(view, run) }
    }

    /** Stops whatever is running on [view]. The view keeps the state it is in. */
    fun cancel(view: View) {
        synchronized(lock) { running.remove(view) }
    }

    private fun cancel(view: View, run: Running) {
        synchronized(lock) { if (running[view] === run) running.remove(view) }
    }

    /** True while [view] has a movement of its own in flight. */
    fun isRunning(view: View): Boolean = synchronized(lock) { running.containsKey(view) }

    private fun step(nowMs: Long) {
        val finished = ArrayList<Running>()
        val snapshot: List<Running>
        synchronized(lock) { snapshot = running.values.toList() }
        for (run in snapshot) {
            val elapsed = nowMs - run.startAtMs
            if (elapsed < 0L) continue // still waiting for its stagger slot
            val duration = MotionPolicy.duration(run.view.context, run.spec.durationMs).coerceAtLeast(1L)
            val fraction = (elapsed.toFloat() / duration).coerceIn(0f, 1f)
            run.spec.frame(run.view, fraction)
            if (fraction >= 1f) finished += run
        }
        if (finished.isNotEmpty()) {
            synchronized(lock) { for (run in finished) if (running[run.view] === run) running.remove(run.view) }
            for (run in finished) run.onEnd?.invoke()
        }
        val more = synchronized(lock) { running.isNotEmpty() }
        if (more) {
            synchronized(lock) {
                if (!frameScheduled) {
                    frameScheduled = true
                    Choreographer.getInstance().postFrameCallback(frame)
                }
            }
        }
    }
}

/** A handle on one running movement: cancelling leaves the view where it is. */
class MotionHandle internal constructor(private val onCancel: () -> Unit) {
    private var cancelled = false

    fun cancel() {
        if (cancelled) return
        cancelled = true
        onCancel()
    }
}
