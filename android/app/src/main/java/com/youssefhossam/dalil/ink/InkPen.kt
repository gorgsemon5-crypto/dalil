package com.youssefhossam.dalil.ink

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.roundToInt

/**
 * The nib that travels between strokes. Freedive ships a rendered cursor bitmap for this; Dalil draws
 * its own teardrop so no third-party artwork lands in the app. The tip sits exactly on the point given.
 */
internal class InkPen(resources: Resources) {
    private val dp = resources.displayMetrics.density
    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 5f, 13f, 0x59000000, 0x00000000, Shader.TileMode.CLAMP)
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val nib = Path()

    init {
        // A teardrop whose tip is at the origin and whose body hangs behind it.
        nib.moveTo(0f, 0f)
        nib.cubicTo(4.4f, 5.2f, 6.8f, 8.6f, 6.8f, 11.6f)
        nib.cubicTo(6.8f, 15.6f, 3.7f, 18.6f, 0f, 18.6f)
        nib.cubicTo(-3.7f, 18.6f, -6.8f, 15.6f, -6.8f, 11.6f)
        nib.cubicTo(-6.8f, 8.6f, -4.4f, 5.2f, 0f, 0f)
        nib.close()
    }

    fun draw(
        canvas: Canvas, x: Float, y: Float, scale: Float = 1f, tilt: Float = 0f, pulse: Float = 0f,
        preferAbove: Boolean = false
    ) {
        val saved = canvas.save()
        canvas.translate(x, y)
        canvas.scale(dp, dp)
        if (pulse > 0f && pulse < 1f) {
            val opacity = minOf(pulse * 7f, 1f - pulse)
            ring.strokeWidth = 2.2f - pulse
            ring.color = 0xFF626262.toInt()
            ring.alpha = (opacity * 235).roundToInt()
            canvas.drawCircle(0f, 0f, 4f + 22f * pulse, ring)
            ring.color = 0xFFF5F5F5.toInt()
            ring.alpha = (opacity * 200).roundToInt()
            ring.strokeWidth = 1.3f
            canvas.drawCircle(0f, 0f, 3f + 17f * pulse, ring)
        }
        // Keep the body on screen when the pen reaches the bottom edge.
        val span = 20f * dp * scale
        val above = preferAbove && y >= span || y + span > canvas.height && y > canvas.height / 2f
        canvas.rotate(tilt)
        canvas.scale(scale, if (above) -scale else scale)
        canvas.drawCircle(0f, 11f, 11f, shadow)
        body.color = 0xFF262626.toInt()
        canvas.drawPath(nib, body)
        edge.strokeWidth = 1.1f
        edge.color = 0xFFFEFEFE.toInt()
        canvas.drawPath(nib, edge)
        body.color = 0xFFFEFEFE.toInt()
        canvas.drawCircle(-2.1f, 8.6f, 1.8f, body)
        canvas.restoreToCount(saved)
    }
}
