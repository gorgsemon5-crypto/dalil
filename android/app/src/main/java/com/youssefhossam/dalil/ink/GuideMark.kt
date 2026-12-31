package com.youssefhossam.dalil.ink

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.view.View
import android.view.animation.DecelerateInterpolator

// Ported from Freedive (MIT, Copyright (c) 2026 Larry Wang): src/main/kotlin/dev/freedive/GuideInk.kt
// Same shapes and reveal, with Dalil's own nib instead of Freedive's cursor artwork.

internal enum class InkShape {
    CIRCLE, POINT, UNDERLINE, WAVE, STAR, HEART;

    companion object {
        fun from(name: String?): InkShape = when (name?.trim()?.lowercase()) {
            "point", "arrow", "tap" -> POINT
            "underline", "line" -> UNDERLINE
            "wave", "squiggle" -> WAVE
            "star" -> STAR
            "heart", "love" -> HEART
            else -> CIRCLE
        }
    }
}

/**
 * A hand-drawn mark that shows the user where to look: the ink is revealed under a moving pen instead
 * of appearing already drawn. It never touches the screen, so the app underneath keeps its focus.
 */
internal class GuideMark(context: Context) : View(context) {
    private val dp = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 5.4f * dp
        color = Color.argb(212, 34, 33, 54)
    }
    private val ink = Paint(halo).apply {
        color = Color.WHITE
        strokeWidth = 2.8f * dp
    }
    private val mark = Path()
    private val trace = Path()
    private val pen = InkPen(resources)
    private val tip = FloatArray(2)
    private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 13f * sp
        isFakeBoldText = true
    }
    private val labelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xF5111827.toInt() }
    private var labelText: String? = null
    private val labelAt = PointF()
    private var penDown = false
    private var reveal: ValueAnimator? = null

    init {
        visibility = GONE
        isClickable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        importantForContentCapture = IMPORTANT_FOR_CONTENT_CAPTURE_NO
    }

    fun drawMark(shape: InkShape, target: Rect?, safe: Rect, label: String? = null): Boolean {
        clear()
        val room = RectF(safe).apply { inset(4f * dp, 4f * dp) }
        if (room.isEmpty || target != null && (target.isEmpty || !safe.contains(target))) return false
        when (shape) {
            InkShape.CIRCLE -> circle(RectF(target ?: return false))
            InkShape.POINT -> if (!point(target ?: return false, room)) return false
            InkShape.UNDERLINE -> {
                if (target == null || target.width() < 8f * dp) return false
                val y = target.bottom + .5f * dp
                val x = target.left.toFloat()
                val w = target.width().toFloat()
                mark.moveTo(x, y)
                mark.cubicTo(x + .3f * w, y + dp, x + .7f * w, y - dp, x + w, y)
            }
            else -> if (target != null || !sketch(shape, room)) return false
        }
        val bounds = RectF()
        @Suppress("DEPRECATION") // The one-argument overload needs a newer SDK.
        mark.computeBounds(bounds, true)
        if (!room.contains(bounds)) return false
        labelText = label?.trim()?.takeIf { it.isNotEmpty() }
        labelText?.let {
            val height = labelPaint.textSize + 8f * dp
            val below = bounds.bottom + 6f * dp
            labelAt.set(bounds.centerX(), if (below + height > room.bottom) bounds.top - 6f * dp - height else below)
        }
        ink.shader = LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
            Color.rgb(255, 179, 175), Color.rgb(198, 185, 255), Shader.TileMode.CLAMP)
        visibility = VISIBLE
        if (ValueAnimator.areAnimatorsEnabled()) {
            val measure = PathMeasure(mark, false)
            reveal = ValueAnimator.ofFloat(0f, measure.length).apply {
                duration = (260f + 0.85f * measure.length / dp).toLong().coerceAtMost(900L)
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    trace.rewind()
                    val distance = it.animatedValue as Float
                    measure.getSegment(0f, distance, trace, true)
                    penDown = distance < measure.length && measure.getPosTan(distance, tip, null)
                    invalidate()
                }
                start()
            }
        } else {
            trace.set(mark)
            invalidate()
        }
        return true
    }

    // Bow the long edges without cutting across the text at the corners.
    private fun circle(box: RectF) = with(box) {
        inset(-10f * dp, 0f)
        top -= 3f * dp
        val x = minOf(width() * .4f, 30f * dp)
        val y = minOf(height() * .5f, 30f * dp)
        mark.moveTo(left + x, top + dp)
        mark.cubicTo(centerX(), top - 3f * dp, centerX(), top - 2f * dp, right - x, top)
        mark.cubicTo(right - .25f * x, top, right, top + .12f * y, right, top + y)
        mark.lineTo(right, bottom - y)
        mark.cubicTo(right, bottom - .16f * y, right - .2f * x, bottom, right - x, bottom)
        mark.cubicTo(centerX(), bottom + dp, centerX(), bottom + dp, left + x, bottom)
        mark.cubicTo(left + .25f * x, bottom, left, bottom - .15f * y, left, bottom - y)
        mark.lineTo(left, top + y)
        mark.cubicTo(left, top + .16f * y, left + .22f * x, top + dp, left + x, top + dp)
    }

    // Draw in the space extending out from the tip, then turn toward the label.
    private fun point(target: Rect, room: RectF): Boolean {
        val left = target.left - room.left
        val right = room.right - target.right
        val above = target.top - room.top
        val below = room.bottom - target.bottom
        val horizontal = maxOf(left, right)
        val vertical = horizontal < 70f * dp && maxOf(above, below) > horizontal
        val gap = 7f * dp
        val reach = minOf(78f * dp, (if (vertical) maxOf(above, below) else horizontal) - gap)
        if (reach < 40f * dp) return false
        val forward = if (vertical) below >= above else right >= left
        val side = if (forward) 1f else -1f
        val cx = target.exactCenterX()
        val cy = target.exactCenterY()
        val offset = if (vertical) cx - room.centerX() else room.centerY() - cy
        val spread = if (vertical) room.width() else room.height()
        val bend = minOf(reach * .46f, spread * .45f) * if (offset >= 0) 1f else -1f
        val head = minOf(12f * dp, reach * .23f)
        mark.moveTo(reach, bend)
        mark.cubicTo(reach * .92f, bend * .32f, reach * .68f, 0f, 0f, 0f)
        mark.lineTo(head, -head * .53f)
        mark.lineTo(0f, 0f)
        mark.lineTo(head, head * .53f)
        mark.transform(Matrix().apply {
            setScale(side, 1f)
            if (vertical) postRotate(90f)
            if (vertical) postTranslate(cx, cy + side * (target.height() * .5f + gap))
            else postTranslate(cx + side * (target.width() * .5f + gap), cy)
        })
        return true
    }

    private fun sketch(shape: InkShape, room: RectF): Boolean {
        val wave = shape == InkShape.WAVE
        val radius = minOf((if (wave) 136f else 94f) * dp, room.width() * .48f,
            room.height() * if (wave) 1.15f else .48f)
        if (radius < (if (wave) 52f else 34f) * dp) return false
        with(mark) {
            when (shape) {
                InkShape.WAVE -> {
                    moveTo(-1f, 0f)
                    cubicTo(-.76f, -.4f, -.57f, -.39f, -.34f, 0f)
                    cubicTo(-.11f, .39f, .11f, .39f, .34f, 0f)
                    cubicTo(.57f, -.39f, .8f, -.38f, 1f, 0f)
                }
                InkShape.STAR -> {
                    moveTo(0f, -.96f)
                    lineTo(.29f, -.33f)
                    lineTo(.98f, -.23f)
                    lineTo(.47f, .25f)
                    lineTo(.6f, .94f)
                    lineTo(0f, .6f)
                    lineTo(-.61f, .93f)
                    lineTo(-.48f, .24f)
                    lineTo(-.98f, -.25f)
                    lineTo(-.3f, -.34f)
                    close()
                }
                InkShape.HEART -> {
                    moveTo(0f, .88f)
                    cubicTo(-.2f, .67f, -1f, .16f, -1f, -.32f)
                    cubicTo(-1f, -.92f, -.36f, -1f, 0f, -.51f)
                    cubicTo(.35f, -.98f, 1f, -.93f, 1f, -.32f)
                    cubicTo(1f, .18f, .19f, .68f, 0f, .88f)
                }
                else -> return false
            }
            transform(Matrix().apply {
                setScale(radius, radius)
                postTranslate(room.centerX(), room.centerY())
            })
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawPath(trace, halo)
        canvas.drawPath(trace, ink)
        if (penDown) pen.draw(canvas, tip[0], tip[1], 0.5f)
        drawLabel(canvas)
    }

    // The same label the point command shows, so both ways of showing a control read the same.
    private fun drawLabel(canvas: Canvas) {
        val text = labelText ?: return
        val padH = 9f * dp
        val padV = 4f * dp
        val w = labelPaint.measureText(text) + padH * 2
        val h = labelPaint.textSize + padV * 2
        val x = (labelAt.x - w / 2).coerceIn(4f * dp, (width - w - 4f * dp).coerceAtLeast(4f * dp))
        val y = labelAt.y.coerceIn(4f * dp, (height - h - 4f * dp).coerceAtLeast(4f * dp))
        canvas.drawRoundRect(RectF(x, y, x + w, y + h), h / 2, h / 2, labelBg)
        canvas.drawText(text, x + padH, y + padV + labelPaint.textSize * 0.82f, labelPaint)
    }

    fun clear() {
        reveal?.cancel()
        reveal = null
        penDown = false
        labelText = null
        trace.rewind()
        mark.rewind()
        ink.shader = null
        visibility = GONE
    }

    override fun onDetachedFromWindow() {
        clear()
        super.onDetachedFromWindow()
    }
}
