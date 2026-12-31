package com.youssefhossam.dalil

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator

/**
 * The send button drawn as Dalil's own logo: the icon's blue orb, the warm bloom in its corner and the
 * white paper plane, all in paths so it stays crisp at any size.
 *
 * Two effects: a glow that breathes while the button waits, and a pulse that runs out of the orb when it
 * sends. No bitmap is used anywhere, so the same drawing works in the composer, in a sheet or in a widget.
 */
class LogoOrb(context: Context) : View(context) {

    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bloom = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x4DFFFFFF
    }
    private val planePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val foldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xCCF7F5F0.toInt()
    }
    private val plane = Path()
    private val fold = Path()
    private val disc = Path()
    /**
     * The plane artwork. A model-drawn PNG lives at res/drawable-nodpi/logo_plane.png; when it is there it
     * is drawn inside the orb, and when it is missing the code path below draws the plane instead.
     */
    private val planeImage: Bitmap? by lazy {
        // The button is at most ~64dp wide, so a 256px copy of the artwork is plenty and keeps the
        // 1024px original out of the heap.
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(resources, R.drawable.logo_plane, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 256) sample *= 2
            BitmapFactory.decodeResource(resources, R.drawable.logo_plane, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()
    }
    private val planeMatrix = Matrix()
    private val planeBox = RectF()
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    /** 0 while idle, 1 at the peak of a send pulse. */
    private var pulse = 0f

    /** Breathing glow, so the button is never completely still. */
    private var breathe = 0f

    private val breatheAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 3_400L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = LinearInterpolator()
        addUpdateListener {
            breathe = it.animatedValue as Float
            invalidate()
        }
    }

    /** A single pulse out of the orb: the moment the button sends. */
    fun pulse() {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 700L
            interpolator = LinearInterpolator()
            addUpdateListener {
                pulse = it.animatedValue as Float
                invalidate()
            }
        }.start()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!breatheAnimator.isStarted) breatheAnimator.start()
    }

    override fun onDetachedFromWindow() {
        breatheAnimator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) / 2f * 0.86f

        // Outer glow: the logo's light spilling past its edge, breathing slowly.
        val glowR = r * (1.30f + 0.06f * breathe + 0.45f * pulse)
        glow.shader = RadialGradient(
            cx, cy, glowR,
            intArrayOf(
                (0x40 + (0x30 * pulse).toInt()) shl 24 or 0x5FCFA8,
                0x1A5FCFA8,
                0x005FCFA8,
            ),
            floatArrayOf(0.42f, 0.62f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, glowR, glow)

        // The orb: deep blue at the bottom right, cyan at the top left, exactly like the icon.
        body.shader = RadialGradient(
            cx - r * 0.34f, cy - r * 0.42f, r * 1.55f,
            intArrayOf(0xFFD79E5E.toInt(), 0xFFB08A4F.toInt(), 0xFF8A6A38.toInt(), 0xFF5C4522.toInt()),
            floatArrayOf(0f, 0.42f, 0.78f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, body)

        // The warm bloom the icon carries in its lower corner.
        bloom.shader = RadialGradient(
            cx + r * 0.62f, cy + r * 0.66f, r * 0.95f,
            intArrayOf(0x8CB08A4F.toInt(), 0x4DFF8FA3.toInt(), 0x00FF8FA3),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        disc.reset()
        disc.addCircle(cx, cy, r, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(disc)
        canvas.drawCircle(cx, cy, r, bloom)
        canvas.restore()

        // Rim light on the top-left edge.
        rim.strokeWidth = r * 0.042f
        canvas.drawArc(cx - r, cy - r, cx + r, cy + r, 196f, 120f, false, rim)

        // The paper plane, drawn at 58% of the orb and turned the way the icon has it.
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(-12f)
        val s = r * 0.66f
        val art = planeImage
        if (art != null && !art.isRecycled) {
            // The model's own plane, fitted to the same box the code path uses.
            planeBox.set(-s * 0.55f, -s * 0.55f, s * 0.55f, s * 0.55f)
            planeMatrix.setRectToRect(
                RectF(0f, 0f, art.width.toFloat(), art.height.toFloat()),
                planeBox,
                Matrix.ScaleToFit.CENTER,
            )
            planePaint.setShadowLayer(r * 0.10f, 0f, r * 0.05f, 0x330B0F14)
            canvas.drawBitmap(art, planeMatrix, planePaint)
            planePaint.clearShadowLayer()
        } else {
            buildPlane(s)
            planePaint.setShadowLayer(r * 0.10f, 0f, r * 0.05f, 0x330B0F14)
            canvas.drawPath(plane, planePaint)
            planePaint.clearShadowLayer()
            canvas.drawPath(fold, foldPaint)
        }
        canvas.restore()

        // The pulse ring, only while a send is in flight.
        if (pulse > 0f && pulse < 1f) {
            ring.strokeWidth = r * 0.10f * (1f - pulse)
            ring.color = ((0x99 * (1f - pulse)).toInt() shl 24) or 0x5FCFA8
            canvas.drawCircle(cx, cy, r * (1.02f + 0.55f * pulse), ring)
        }
    }

    /** A paper plane in the shape the logo uses: nose up-right, a folded wing and the notch at the tail. */
    private fun buildPlane(s: Float) {
        plane.reset()
        plane.moveTo(0.52f * s, -0.44f * s)
        plane.lineTo(-0.06f * s, 0.50f * s)
        plane.lineTo(-0.01f * s, 0.06f * s)
        plane.lineTo(-0.50f * s, -0.16f * s)
        plane.close()
        fold.reset()
        fold.moveTo(0.52f * s, -0.44f * s)
        fold.lineTo(-0.01f * s, 0.06f * s)
        fold.lineTo(-0.06f * s, 0.50f * s)
        fold.close()
    }
}
