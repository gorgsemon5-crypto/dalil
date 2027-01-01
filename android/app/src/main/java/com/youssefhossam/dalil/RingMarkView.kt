package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.view.View
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/**
 * The mark, drawn from the artwork itself.
 *
 * The picture never moves: no rotation, no scale, no offset. What moves is light. A soft highlight
 * travels once around the copper every ten seconds, the whole glow breathes between 4% and 6% every
 * six seconds, and a tap sends one ring of light out from the opening and back.
 *
 * While the microphone is open the mark steps back to 30% and thirteen bars take its place in the same
 * space, on the same centre, so the screen does not jump between the two states.
 */
class RingMarkView(context: Context) : View(context) {

    /** Listening: the bars replace the mark, both fade across in 300ms. */
    var live: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** A fault tints the bars and the pulse; the artwork itself is untouched. */
    var alert: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val mark: Bitmap? = runCatching {
        BitmapFactory.decodeResource(context.resources, R.drawable.ring_mark)
    }.getOrNull()

    /** Where the copper is: a luminance cut of the artwork, so the shine only lands on metal. */
    private val copper: Bitmap? = mark?.let { cutCopper(it) }

    /** Where the ring really is inside the artwork: the PNG has transparent margins, and the bars
     *  have to measure themselves against the ring, not against the file's square. */
    private val ringFraction: Float = mark?.let { visibleFraction(it) } ?: 1f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val shinePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private val layerPaint = Paint().apply {
        if (Build.VERSION.SDK_INT >= 29) blendMode = BlendMode.PLUS
        else xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }
    private val dst = RectF()
    private val shineMatrix = Matrix()

    private var level = 0f
    private var targetLevel = 0f
    private var listen = 0f
    private var lastFrame = 0L
    private var pulseAt = -1L
    private val born = SystemClock.elapsedRealtime()

    /** The live microphone level, the same 0..1 the overlay's bars use. */
    fun level(rms: Float) {
        targetLevel = ((rms + 2f) / 12f).coerceIn(0f, 1f)
    }

    /** One ring of light out of the opening and back, on a tap. */
    fun pulse() {
        pulseAt = SystemClock.elapsedRealtime()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.elapsedRealtime()
        val dt = if (lastFrame == 0L) 16f else (now - lastFrame).toFloat().coerceAtMost(64f)
        lastFrame = now
        val t = (now - born) / 1000f

        // Cross-fade, the level and the pulse all follow the clock, never a jump.
        val want = if (live) 1f else 0f
        listen += (want - listen) * (dt / 300f).coerceIn(0f, 1f)
        level += (targetLevel - level) * (dt / 90f).coerceIn(0f, 1f)

        val side = min(width, height).toFloat()
        if (side <= 0f) return
        dst.set(
            (width - side) / 2f,
            (height - side) / 2f,
            (width + side) / 2f,
            (height + side) / 2f,
        )

        // Living breath: a slow, tiny scale pulse (0.98..1.02) so the mark feels awake, never jumpy.
        val breathScale = 1f + 0.02f * sin(2.0 * Math.PI * t / 3.8).toFloat()
        val saveScale = canvas.save()
        canvas.scale(breathScale, breathScale, width / 2f, height / 2f)
        drawMark(canvas, t, dt)
        canvas.restoreToCount(saveScale)
        if (listen > 0.01f) drawBars(canvas, side)
        drawPulse(canvas, now, side)

        if (isShown) postInvalidateOnAnimation()
    }

    private fun drawMark(canvas: Canvas, t: Float, dt: Float) {
        val bmp = mark ?: return
        // The artwork is drawn exactly as it is; only its alpha answers the microphone.
        paint.alpha = (255 * (1f - 0.6f * listen)).toInt().coerceIn(0, 255)
        canvas.drawBitmap(bmp, null, dst, paint)
        if (listen > 0.98f) return

        val mask = copper ?: return
        // One slow turn of the light every ten seconds, and a breath between 4% and 6% every six.
        val breath = 0.10f + 0.04f * sin(2.0 * Math.PI * t / 4.0).toFloat()
        val angle = (t / 6f) * 360f
        val glow = breath * (1f - listen)
        if (glow <= 0.002f) return

        val cx = dst.centerX()
        val cy = dst.centerY()
        shineMatrix.reset()
        shineMatrix.postRotate(angle, cx, cy)
        shinePaint.shader = LinearGradient(
            cx - dst.width() / 2f, cy,
            cx + dst.width() / 2f, cy,
            intArrayOf(0x00E9D5FF, 0x66C4B5FD.toInt(), 0x00E9D5FF),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        shinePaint.shader.setLocalMatrix(shineMatrix)
        shinePaint.alpha = (255 * glow).toInt().coerceIn(0, 255)

        // The highlight is cut to the copper, then added to the picture: light, not paint.
        val save = canvas.saveLayer(dst, layerPaint)
        canvas.drawRect(dst, shinePaint)
        canvas.drawBitmap(mask, null, dst, maskPaint)
        canvas.restoreToCount(save)
    }

    private fun drawBars(canvas: Canvas, side: Float) {
        val bars = 13
        // 66% of the ring's own diameter: inside the ring's inner face, so at the size the mark takes
        // on the home screen the bars stay within the artwork instead of crossing its band.
        val span = side * ringFraction * 0.66f
        val gap = span / (bars * 1.9f)
        val step = (span - gap) / (bars - 1)
        val left = width / 2f - span / 2f
        val centreY = height / 2f
        val maxH = side * ringFraction * 0.34f
        val copper = 0xFF67E8F9.toInt()
        val amber = 0xFF0891B2.toInt()
        barPaint.strokeWidth = gap
        for (i in 0 until bars) {
            val middle = (bars - 1) / 2f
            val distance = abs(i - middle) / middle
            val wave = sin(((i * 37) % 100) / 100.0 * 6.28).toFloat() * 0.25f + 0.75f
            val energy = level * (1f - 0.45f * distance) * wave
            val h = gap * 1.2f + maxH * energy
            barPaint.color = if (alert) 0xFFDC2626.toInt() else lerp(copper, amber, distance)
            barPaint.alpha = (255 * listen).toInt().coerceIn(0, 255)
            val x = left + i * step
            canvas.drawLine(x, centreY - h / 2f, x, centreY + h / 2f, barPaint)
        }
    }

    private fun drawPulse(canvas: Canvas, now: Long, side: Float) {
        if (pulseAt < 0) return
        val age = (now - pulseAt) / 700f
        if (age >= 1f) {
            pulseAt = -1
            return
        }
        val r = side * (0.18f + 0.42f * age)
        paint.alpha = (150 * (1f - age)).toInt().coerceIn(0, 255)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = side * 0.012f
        paint.color = 0xFF67E8F9.toInt()
        paint.shader = null
        canvas.drawCircle(width / 2f, height / 2f, r, paint)
        paint.style = Paint.Style.FILL
        paint.alpha = 255
    }

    private fun lerp(from: Int, to: Int, t: Float): Int {
        val a = Color.red(from) + ((Color.red(to) - Color.red(from)) * t).toInt()
        val b = Color.green(from) + ((Color.green(to) - Color.green(from)) * t).toInt()
        val c = Color.blue(from) + ((Color.blue(to) - Color.blue(from)) * t).toInt()
        return Color.rgb(a, b, c)
    }

    /** The side of the square that the visible artwork actually fills. */
    private fun visibleFraction(source: Bitmap): Float {
        val step = (source.width / 64).coerceAtLeast(1)
        var minX = source.width
        var maxX = -1
        var minY = source.height
        var maxY = -1
        var y = 0
        while (y < source.height) {
            var x = 0
            while (x < source.width) {
                if (android.graphics.Color.alpha(source.getPixel(x, y)) > 24) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
                x += step
            }
            y += step
        }
        if (maxX < 0) return 1f
        return (maxOf(maxX - minX, maxY - minY).toFloat() / source.width).coerceIn(0.2f, 1f)
    }

    /** The copper, as an alpha cut: warm pixels keep their brightness, everything else goes clear. */
    private fun cutCopper(source: Bitmap): Bitmap {
        val scaled = if (source.width > 512) {
            Bitmap.createScaledBitmap(source, 512, 512, true)
        } else {
            source
        }
        val out = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(scaled.width * scaled.height)
        scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val warm = r > b + 18 && r > 90
            val luma = (0.299f * r + 0.587f * g + 0.114f * b).toInt().coerceIn(0, 255)
            pixels[i] = if (warm) Color.argb((luma * 0.85f).toInt().coerceIn(0, 255), 255, 233, 196) else 0
        }
        out.setPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
        return out
    }
}
