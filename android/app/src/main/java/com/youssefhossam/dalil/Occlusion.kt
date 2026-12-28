package com.youssefhossam.dalil

/**
 * Screen geometry and overlap, kept free of Android types so it can be unit tested on the JVM.
 *
 * A tap lands on whatever is drawn on top at that point, which is not always the control the model
 * picked. Android reports the sibling drawing order for every node, so the cover is the platform's own
 * z-order rather than a guess from list position.
 */
internal data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = (right - left).coerceAtLeast(0)
    val height get() = (bottom - top).coerceAtLeast(0)
    val area get() = width.toLong() * height
    val isEmpty get() = width <= 0 || height <= 0

    fun overlap(other: Bounds): Long {
        val w = minOf(right, other.right) - maxOf(left, other.left)
        val h = minOf(bottom, other.bottom) - maxOf(top, other.top)
        return if (w <= 0 || h <= 0) 0L else w.toLong() * h
    }

    fun contains(x: Int, y: Int) = x in left until right && y in top until bottom
}

/** One control, with the order Android draws it in among its siblings. */
internal class Occluder(val id: Int, val bounds: Bounds, val order: Int, val actionable: Boolean)

internal object Occlusion {
    /** How much of a control must sit under another before a tap is no longer aimed at it. */
    const val MIN_SHARE = 0.55f

    /** The control a tap would actually reach, or null when nothing drawn later covers this one. */
    fun covering(target: Occluder, all: List<Occluder>, minShare: Float = MIN_SHARE): Int? {
        if (target.bounds.isEmpty || !target.actionable) return null
        var cover: Int? = null
        var coverOrder = target.order
        for (other in all) {
            if (other.id == target.id || !other.actionable || other.order <= coverOrder) continue
            if (other.bounds.isEmpty) continue
            val share = other.bounds.overlap(target.bounds).toFloat() / target.bounds.area
            if (share >= minShare) {
                cover = other.id
                coverOrder = other.order
            }
        }
        return cover
    }
}
