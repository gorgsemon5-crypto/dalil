package com.youssefhossam.dalil.ink

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RenderNode
import android.view.View
import androidx.core.graphics.withSave
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

// Ported from Freedive (MIT, Copyright (c) 2026 Larry Wang): src/control/kotlin/dev/freedive/PipInkView.kt
// The timing, the pen lift between strokes and the cached dry ink are unchanged. The overlay-specific
// gesture path is not part of this port: Dalil draws on its own sheet, not into another app's canvas.

@SuppressLint("ViewConstructor")
internal class InkView(
    context: Context,
    drawing: InkDrawing?,
    private val page: RectF,
    private val paper: RectF?,
    controls: RectF? = null
) : View(context) {
    private val dp = resources.displayMetrics.density
    private val pen = InkPen(resources)
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paperShader = paper?.inkPaper()
    private val placement = Matrix()
    // Anything in this rectangle (Dalil's pill, an answer card) stays clear of the paper.
    private val stop: RectF = controls?.let { RectF(it) } ?: RectF()
    private val dryInk = paper?.let { sheet ->
        val margin = (20f * dp).roundToInt()
        RenderNode("Dalil paper").apply {
            setPosition(sheet.left.toInt() - margin, sheet.top.toInt() - margin,
                sheet.right.toInt() + margin, sheet.bottom.toInt() + margin)
            setUseCompositingLayer(true, null)
        }
    }
    private var recorded = -1
    private var playback: ValueAnimator? = null
    var detached: (() -> Unit)? = null
    private val ink = mutableListOf<InkLine>()
    val lines: List<InkLine> get() = ink
    private val starts = LongArray(InkDrawing.MAX_STROKES)
    private val tip = FloatArray(2)
    private var index = 0
    private var progress = 0f
    private var lift = 0f
    private var fade = 0f
    private var entrance = 0f
    private var streaming = drawing == null && paper != null
    private var completed: (() -> Unit)? = null
    private var played = 0L
    // Streamed ink starts as the paper arrives, even for a single dot.
    private val entranceTime = if (streaming) 120L else 170L
    private var endOfInk = if (streaming) 0L else entranceTime
    val duration get() = endOfInk + 300L

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        importantForContentCapture = IMPORTANT_FOR_CONTENT_CAPTURE_NO
        drawing?.strokes?.forEach(::addLine)
    }

    private fun addLine(stroke: InkStroke) {
        val line = InkLine(stroke, page)
        ink.add(line)
        val i = ink.lastIndex
        if (i > 0) endOfInk += travelTime(i)
        starts[i] = endOfInk
        endOfInk += line.duration
    }

    fun append(stroke: InkStroke): Boolean {
        if (!streaming || ink.size >= InkDrawing.MAX_STROKES) return false
        addLine(stroke)
        advance()
        return true
    }

    // Keep the current pen position only if the finished drawing agrees with every previewed line.
    fun complete(drawing: InkDrawing, finished: () -> Unit): Boolean {
        if (!streaming || ink.size > drawing.strokeCount) return false
        if (ink.indices.any { ink[it].stroke != drawing.strokes[it] }) return false
        for (i in ink.size until drawing.strokeCount) addLine(drawing.strokes[i])
        play(finished = finished)
        return true
    }

    /**
     * Replays the sheet from a different stroke set.
     *
     * Used once a finished drawing is re-composed: the pen draws it again centred and full-size instead of
     * leaving a small sketch in the corner of the page.
     */
    fun replace(drawing: InkDrawing, finished: () -> Unit): Boolean {
        if (drawing.strokeCount == 0) return false
        playback?.cancel()
        playback = null
        ink.clear()
        index = 0
        progress = 0f
        played = 0L
        recorded = -1
        endOfInk = 0L
        drawing.strokes.forEach(::addLine)
        streaming = false
        completed = finished
        seek(0)
        advance()
        return true
    }

    fun play(previousStrokes: Int = 0, finished: () -> Unit) {
        if (previousStrokes in 1 until ink.size) {
            played = starts[previousStrokes]
            seek(played)
        }
        streaming = false
        completed = finished
        advance()
    }

    // Drain available lines once. Wait without animating if the model falls behind.
    private fun advance() {
        if (playback != null || ink.isEmpty()) return
        val start = played
        val end = if (streaming) endOfInk else duration
        if (start >= end) return
        val queued = end - start
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            // Speed up long queues while preserving pauses between strokes.
            duration = minOf(queued, (queued + 1_000L) / 2L, 24_000L)
            interpolator = null
            addUpdateListener {
                if (playback !== it) return@addUpdateListener
                seek(start + (it.animatedFraction * queued).toLong())
                if (it.animatedFraction < 1f) return@addUpdateListener
                playback = null
                played = end
                if (played == this@InkView.duration) {
                    val finished = completed
                    completed = null
                    finished?.invoke()
                } else {
                    advance()
                }
            }
        }
        playback = animator
        animator.start()
    }

    fun cancel() {
        streaming = false
        completed = null
        val previous = playback
        playback = null
        previous?.cancel()
    }

    override fun onDetachedFromWindow() {
        cancel()
        dryInk?.discardDisplayList()
        detached?.invoke()
        super.onDetachedFromWindow()
    }

    // Move the sheet into a new frame when the layout changes, and keep it clear of the controls.
    fun avoid(controls: RectF?, fit: () -> RectF?) {
        controls?.let { stop.set(it) }
        if (paper != null) {
            val frame = fit()
            visibility = if (frame == null) INVISIBLE else VISIBLE
            if (frame != null) placement.setRectToRect(paper, frame, Matrix.ScaleToFit.CENTER)
        }
        invalidate()
    }

    fun travelTime(i: Int): Long {
        val previous = lines[i - 1]
        val next = lines[i]
        val gap = hypot(next.startX - previous.endX, next.startY - previous.endY)
        return (72f + gap / dp * 0.88f).toLong().coerceAtMost(240L)
    }

    fun seek(time: Long) {
        val i = lines.indices.firstOrNull { time < starts[it] + lines[it].duration } ?: lines.lastIndex
        val line = lines[i]
        entrance = (time.toFloat() / entranceTime).coerceIn(0f, 1f)
        fade = ((time - duration + 300L) / 300f).coerceIn(0f, 1f)
        if (time < starts[i] && i > 0) {
            approach(i, 1f - (starts[i] - time).toFloat() / travelTime(i))
        } else {
            val t = ((time - starts[i]).toFloat() / line.duration).coerceIn(0f, 1f)
            // Ease into and out of each line without pausing at every control point.
            touch(i, t - 0.084f * sin(2 * PI * t).toFloat())
        }
    }

    fun approach(i: Int, t: Float) {
        index = i
        progress = 0f
        lift = sin(t * PI).toFloat()
        val previous = lines[i - 1]
        val next = lines[i]
        val f = t * t * (3f - 2f * t)
        tip[0] = previous.endX + (next.startX - previous.endX) * f
        tip[1] = previous.endY + (next.startY - previous.endY) * f - 10f * dp * lift
        invalidate()
    }

    fun touch(i: Int, t: Float) {
        index = i
        progress = t
        lift = 0f
        lines[i].point(t, tip)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) = canvas.withSave {
        if (ink.isEmpty()) return@withSave
        canvas.clipOutRect(stop)
        paper?.let { sheet ->
            canvas.concat(placement)
            val scale = 1f - 0.04f * (1f - entrance) * (1f - entrance)
            canvas.scale(scale, scale, sheet.centerX(), sheet.centerY())
            drawPaper(canvas, sheet)
            lines[index].paint(canvas, brush, progress)
        }
        if (fade < 1f) {
            val alpha = if (paper == null) 1f else minOf(entrance, 1f - fade)
            val size = 0.79f + 0.14f * lift + 0.12f * fade
            if (alpha < 1f) {
                val pad = 36f * dp
                canvas.saveLayerAlpha(tip[0] - pad, tip[1] - pad, tip[0] + pad, tip[1] + pad, (255 * alpha).roundToInt())
            }
            pen.draw(canvas, tip[0], tip[1] - 5f * dp * fade, size, -5f - 13f * lift)
        }
    }

    // Cache the paper, shadow and dry strokes between pen lifts.
    private fun drawPaper(canvas: Canvas, sheet: RectF) {
        val layer = dryInk
        if (!canvas.isHardwareAccelerated || layer == null) return drawDryInk(canvas, sheet)
        if (recorded != index || !layer.hasDisplayList()) {
            val recording = layer.beginRecording()
            try {
                recording.translate(-layer.left.toFloat(), -layer.top.toFloat())
                drawDryInk(recording, sheet)
            } finally {
                layer.endRecording()
            }
            recorded = index
        }
        canvas.drawRenderNode(layer)
    }

    private fun drawDryInk(canvas: Canvas, sheet: RectF) {
        brush.style = Paint.Style.FILL
        brush.color = 0xFFFFFFFF.toInt()
        brush.shader = paperShader
        brush.setShadowLayer(9f * dp, 0f, 4f * dp, 0x3D351625)
        canvas.drawRoundRect(sheet, 22f * dp, 22f * dp, brush)
        brush.clearShadowLayer()
        brush.shader = null
        brush.style = Paint.Style.STROKE
        brush.strokeWidth = dp
        brush.color = 0x24A85B36
        canvas.drawRoundRect(sheet, 22f * dp, 22f * dp, brush)
        for (i in 0 until index) lines[i].paint(canvas, brush, 1f)
    }
}
