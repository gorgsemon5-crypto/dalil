package com.youssefhossam.dalil.ink

import android.content.Context
import android.graphics.RectF

/**
 * One sheet of paper and the strokes on it. The caller owns the window: it attaches [view], feeds
 * `paper add` values while the model streams, and decides whether a finished drawing is saved.
 *
 * The page (where strokes may land) is inset from the sheet, so nothing touches the paper edge.
 * Strokes are validated on the calling thread and drawn on the main thread, so a model that sends
 * lines faster than the phone can paint never blocks the command loop.
 */
internal class InkSession private constructor(val view: InkView, private val lines: InkLines) {

    val strokeCount get() = lines.strokeCount

    fun stroke(values: List<Int>): Boolean {
        val stroke = lines.accept(values) ?: return false
        view.post { view.append(stroke) }
        return true
    }

    fun end(finished: () -> Unit) = view.post { view.play(finished = finished) }

    /** Replays the drawing from a re-composed stroke set. */
    fun replace(drawing: InkDrawing, finished: () -> Unit) = view.post { view.replace(drawing, finished) }

    /** Re-fit the sheet after a rotation, or to move it clear of the answer card. */
    fun relayout(frame: RectF, controls: RectF?) = view.post { view.avoid(controls) { frame } }

    fun drawing(): InkDrawing? = lines.drawing()

    fun cancel() = view.post { view.cancel() }

    // PNG export touches storage, so it runs off the main thread and reports back on this view.
    // Every finished drawing is kept inside the app; the gallery is only written when asked.
    fun save(context: Context, gallery: Boolean, done: (Boolean) -> Unit) {
        val drawing = drawing() ?: return done(false)
        Thread {
            val ok = if (gallery) context.saveDrawing(drawing) { true }
            else context.saveDrawingPrivate(drawing) != null
            view.post { done(ok) }
        }.start()
    }

    companion object {
        /** A blank sheet for a drawing the model is about to stream. */
        fun start(context: Context, sheet: RectF, controls: RectF? = null): InkSession? {
            if (sheet.width() < 96f || sheet.height() < 96f) return null
            val page = sheet.inkPage()
            val view = InkView(context, null, page, sheet, controls)
            return InkSession(view, InkLines())
        }

        /** A live provider hands the whole stroke list over at once. */
        fun show(
            context: Context,
            drawing: InkDrawing,
            sheet: RectF,
            controls: RectF? = null,
            finished: () -> Unit
        ): InkSession? {
            if (drawing.strokeCount == 0 || sheet.width() < 96f || sheet.height() < 96f) return null
            val page = sheet.inkPage()
            val view = InkView(context, drawing, page, sheet, controls)
            view.play(finished = finished)
            return InkSession(view, InkLines())
        }
    }
}
