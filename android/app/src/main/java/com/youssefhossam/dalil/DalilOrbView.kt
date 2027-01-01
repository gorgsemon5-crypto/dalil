package com.youssefhossam.dalil

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.BlendMode
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The Dalil Orb — the signature presence of the assistant.
 *
 * A calm luminous sphere drawn with light, never with fake 3D: a soft body gradient, one quiet
 * highlight in the upper left, a gentle inner core, and a halo that belongs to the room around it.
 * Its states are real states of the agent, never simulated playback:
 *  - Idle: slow breathing.
 *  - Listening: the surface answers the live microphone level (the same rms the overlay uses).
 *  - Thinking: light travels slowly inside the sphere while the command is understood.
 *  - Acting: the orb focuses — a tighter, steadier light while a device operation runs.
 *  - Speaking: a smooth swell follows the assistant's real TTS state.
 *  - Done: one elegant confirmation pulse.
 *  - Alert: a muted, dignified tint; never an aggressive warning.
 *
 * The public surface deliberately matches the old mark view (live/thinking/acting/done/alert,
 * level(), pulse()) so every caller keeps working unchanged.
 */
open class DalilOrbView(context: Context) : View(context) {

    /** Listening: the microphone is open; the orb answers the voice. */
    var live: Boolean = false
        set(value) { if (field == value) return; field = value; invalidate() }

    /** Thinking: the command is being understood; light moves inside. */
    var thinking: Boolean = false
        set(value) { if (field == value) return; field = value; invalidate() }

    /** Acting: a real device operation is running; the orb focuses. */
    var acting: Boolean = false
        set(value) { if (field == value) return; field = value; invalidate() }

    /** Speaking: the assistant is speaking its reply; the orb swells gently. */
    var speaking: Boolean = false
        set(value) { if (field == value) return; field = value; invalidate() }

    /** Done: one calm confirmation pulse, then back to ready. */
    var done: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (value) pulseAt = SystemClock.elapsedRealtime()
            invalidate()
        }

    /** Alert: a real fault; a muted tint, never a flashing warning. */
    var alert: Boolean = false
        set(value) { if (field == value) return; field = value; invalidate() }

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; isDither = true }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; isDither = true }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arcBounds = RectF()
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimLensPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        isDither = true
    }
    private val lensRect = RectF()
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }

    private var level = 0f
    private var targetLevel = 0f
    private var lastFrame = 0L
    private var pulseAt = -1L
    private val born = SystemClock.elapsedRealtime()

    /** The live microphone level, the same 0..1 the overlay bars use. */
    fun level(rms: Float) {
        targetLevel = ((rms + 2f) / 12f).coerceIn(0f, 1f)
    }

    /** One ring of light out of the orb and back, on a tap. */
    fun pulse() {
        pulseAt = SystemClock.elapsedRealtime()
        invalidate()
    }

    private fun isDark(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.elapsedRealtime()
        val dt = if (lastFrame == 0L) 16f else (now - lastFrame).toFloat().coerceAtMost(64f)
        lastFrame = now
        val t = (now - born) / 1000f
        level += (targetLevel - level) * (dt / 90f).coerceIn(0f, 1f)
        if (!live) targetLevel = 0f

        val side = min(width, height).toFloat()
        if (side <= 0f) return
        val cx = width / 2f
        val cy = height / 2f
        val dark = isDark()

        // --- State energy: one number per state, every transition eased by the clock. ---
        val breathe = 0.5f + 0.5f * sin(2.0 * Math.PI * t / 4.2).toFloat()          // idle breath
        val listenEnergy = if (live) 0.35f + 0.65f * level else 0f                    // follows the voice
        val thinkSwirl = 0.5f + 0.5f * sin(2.0 * Math.PI * t / 1.8).toFloat()         // interior motion
        val speakSwell = if (speaking) 0.5f + 0.5f * sin(2.0 * Math.PI * t / 0.9).toFloat() else 0f
        val actFocus = if (acting) 0.5f + 0.5f * sin(2.0 * Math.PI * t / 2.6).toFloat() else 0f

        val radius = side * 0.30f
        val swell = 1f +
            0.012f * breathe +
            0.10f * listenEnergy +
            0.045f * speakSwell +
            0.02f * actFocus
        val r = radius * swell

        val success = done && !alert
        val clay = if (dark) 0xFFB0756B.toInt() else 0xFF9A5F55.toInt()
        val core = when {
            alert -> clay
            success -> DalilPalette.success(dark)
            else -> DalilPalette.brand(dark)
        }
        val coreLight = when {
            alert -> if (dark) 0xFFC79A92.toInt() else 0xFFB07A70.toInt()
            success -> DalilPalette.SUCCESS_LIGHT
            else -> DalilPalette.brandLight(dark)
        }
        val deep = when {
            alert -> if (dark) 0xFF5E3A34.toInt() else 0xFF6E3F38.toInt()
            success -> DalilPalette.SUCCESS
            else -> DalilPalette.brandDeep(dark)
        }

        // --- Halo: light belonging to the room, strongest when the orb is alive. ---
        val haloA = when {
            alert -> 0.08f
            live -> 0.30f + 0.30f * level
            speaking -> 0.28f
            acting -> 0.24f
            thinking -> 0.18f + 0.08f * thinkSwirl
            else -> 0.13f + 0.04f * breathe
        }
        val haloR = r * (if (acting) 2.15f else 2.5f)
        val haloBoost = if (dark) 1f else 2.1f
        haloPaint.shader = RadialGradient(
            cx, cy, haloR,
            intArrayOf(
                withAlpha(if (alert) core else VIOLET, (haloA * haloBoost * 255).toInt().coerceIn(0, 255)),
                withAlpha(if (alert) core else VIOLET, 0),
            ),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, haloR, haloPaint)

        // --- Press flare: a tap lights the core and opens the glass a hair. ---
        val flare = if (pulseAt >= 0) (1f - ((now - pulseAt) / 520f)).coerceIn(0f, 1f) else 0f

        // --- The glass: deep and near-black, so the light inside has something to burn against. ---
        basePaint.shader = RadialGradient(
            cx - r * 0.28f, cy - r * 0.34f, r * 1.25f,
            intArrayOf(0xFF1A2138.toInt(), 0xFF0A0E1A.toInt(), 0xFF04060C.toInt()),
            floatArrayOf(0f, 0.58f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, basePaint)

        // --- Three masses of coloured light, drifting at their own speed and their own direction, added
        // together rather than laid side by side: where they cross they burn brighter, which is what makes
        // the sphere read as a volume with something alive inside it. ---
        val layer = canvas.saveLayer(cx - r, cy - r, cx + r, cy + r, null)
        setAdditive(glowPaint, true)
        val open = 1f + 0.06f * flare
        drawMass(canvas, cx, cy, r, t, 0.00f, 0.30f, 0.62f, MAGENTA, 0.95f * open, alert)
        drawMass(canvas, cx, cy, r, t, 2.15f, 0.42f, 0.70f, CYAN, 0.95f * open, alert)
        drawMass(canvas, cx, cy, r, t, 4.30f, 0.22f, 0.56f, VIOLET, 0.90f * open, alert)

        // --- The white core: the light the masses fall into. ---
        val coreEnergy = when {
            alert -> 0.35f
            live -> 0.35f + 0.65f * level
            speaking -> 0.45f + 0.30f * speakSwell
            thinking -> 0.35f + 0.35f * thinkSwirl
            acting -> 0.55f + 0.20f * actFocus
            else -> 0.30f + 0.12f * breathe
        }
        val coreR = r * (0.30f + 0.10f * coreEnergy + 0.24f * flare)
        corePaint.shader = RadialGradient(
            cx, cy, coreR,
            intArrayOf(
                withAlpha(0xFFFFFFFF.toInt(), (225 * coreEnergy + 60).toInt().coerceIn(0, 255)),
                withAlpha(0xFFFFFFFF.toInt(), 110),
                withAlpha(0xFFFFFFFF.toInt(), 0),
            ),
            floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, coreR, corePaint)

        // --- Specular: one highlight high on the glass. ---
        val hx = cx - r * 0.34f
        val hy = cy - r * 0.38f
        corePaint.shader = RadialGradient(
            hx, hy, r * 0.38f,
            intArrayOf(withAlpha(0xFFFFFFFF.toInt(), 170), withAlpha(0xFFFFFFFF.toInt(), 0)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(hx, hy, r * 0.38f, corePaint)
        setAdditive(glowPaint, false)
        canvas.restoreToCount(layer)

        // --- Bloom: the light spills past the glass, so the sphere sits in the page instead of on it. ---
        val bloomR = r * 1.95f
        glowPaint.shader = RadialGradient(
            cx, cy, bloomR,
            intArrayOf(
                withAlpha(VIOLET, 0),
                withAlpha(VIOLET, ((if (dark) 165f else 95f) * (1f + 0.8f * flare)).toInt().coerceIn(0, 255)),
                withAlpha(VIOLET, 0),
            ),
            floatArrayOf(0f, 0.66f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, bloomR, glowPaint)

        // --- Rim: a hairline of light so the sphere holds its edge on any background. ---
        rimPaint.color = withAlpha(if (dark) 0xFFFFFFFF.toInt() else deep, if (dark) 46 else 60)
        rimPaint.strokeWidth = side * 0.004f
        canvas.drawCircle(cx, cy, r - rimPaint.strokeWidth / 2f, rimPaint)

        // --- Confirmation / tap pulse. ---
        if (pulseAt >= 0) {
            val age = (now - pulseAt) / 900f
            if (age >= 1f) {
                pulseAt = -1
            } else {
                val pr = r * (1f + 0.9f * age)
                pulsePaint.color = withAlpha(if (done && !alert) DalilPalette.success(dark) else core, (110 * (1f - age)).toInt().coerceIn(0, 255))
                pulsePaint.strokeWidth = side * 0.0045f
                canvas.drawCircle(cx, cy, pr, pulsePaint)
            }
        }

        if (isShown) postInvalidateOnAnimation()
    }

    /**
     * One lens of coloured light.
     *
     * It is an ellipse, not a puff: a wide soft body, a rim a shade brighter on its own edge so the
     * shape stays readable where two lenses cross, and its own slow orbit so the picture never repeats.
     */
    private fun drawMass(
        canvas: Canvas, cx: Float, cy: Float, r: Float, t: Float,
        phase: Float, speed: Float, size: Float, color: Int, alpha: Float, alert: Boolean,
    ) {
        val a = t * speed + phase
        val bx = cx + cos(a) * r * 0.30f
        val by = cy + sin(a * 0.83f + phase) * r * 0.26f
        val rr = r * size
        val c = if (alert) lerp(color, 0xFF8C3B33.toInt(), 0.55f) else color
        val tilt = a * 22f // the lens leans as it travels

        canvas.save()
        canvas.rotate(tilt, bx, by)
        lensRect.set(bx - rr * 1.06f, by - rr * 0.78f, bx + rr * 1.06f, by + rr * 0.78f)

        glowPaint.shader = RadialGradient(
            bx, by, rr * 1.06f,
            intArrayOf(
                withAlpha(c, (alpha * 255).toInt().coerceIn(0, 255)),
                withAlpha(c, (alpha * 190).toInt().coerceIn(0, 255)),
                withAlpha(c, (alpha * 40).toInt().coerceIn(0, 255)),
                withAlpha(c, 0),
            ),
            floatArrayOf(0f, 0.62f, 0.93f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawOval(lensRect, glowPaint)

        // The rim: one hairline of its own light, so the edge of the lens is visible against its neighbour.
        rimLensPaint.color = withAlpha(lerp(c, 0xFFFFFFFF.toInt(), 0.45f), (alpha * 120).toInt().coerceIn(0, 255))
        rimLensPaint.strokeWidth = r * 0.012f
        canvas.drawOval(lensRect, rimLensPaint)
        canvas.restore()
    }

    /** Additive where the platform has it, so the masses mix like light instead of stacking like paint. */
    private fun setAdditive(p: Paint, on: Boolean) {
        if (Build.VERSION.SDK_INT >= 29) {
            p.blendMode = if (on) BlendMode.PLUS else BlendMode.SRC_OVER
        } else {
            p.xfermode = if (on) PorterDuffXfermode(PorterDuff.Mode.ADD) else null
        }
    }

    private companion object {
        const val MAGENTA = 0xFFFF2F6E.toInt()
        const val CYAN = 0xFF1FD8E6.toInt()
        const val VIOLET = 0xFF7B5CFF.toInt()
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun lerp(from: Int, to: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(from) + (Color.red(to) - Color.red(from)) * f).toInt(),
            (Color.green(from) + (Color.green(to) - Color.green(from)) * f).toInt(),
            (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * f).toInt(),
        )
    }
}
