package com.youssefhossam.dalil

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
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
        haloPaint.shader = RadialGradient(
            cx, cy, haloR,
            intArrayOf(withAlpha(core, (haloA * 255).toInt()), withAlpha(core, 0)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, haloR, haloPaint)

        // --- Body: a translucent sphere lit from the upper left. ---
        val bodyTop = if (dark) lerp(0xFF2A3F3A.toInt(), coreLight, 0.45f) else lerp(0xFFFFFFFF.toInt(), coreLight, 0.35f)
        val bodyMid = lerp(core, coreLight, if (dark) 0.35f else 0.15f)
        bodyPaint.shader = RadialGradient(
            cx - r * 0.38f, cy - r * 0.42f, r * 1.35f,
            intArrayOf(bodyTop, bodyMid, deep),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, bodyPaint)

        // --- Inner core: the living light inside the glass. ---
        val coreEnergy = when {
            alert -> 0.35f
            live -> 0.35f + 0.65f * level
            speaking -> 0.45f + 0.30f * speakSwell
            thinking -> 0.35f + 0.35f * thinkSwirl
            acting -> 0.55f + 0.20f * actFocus
            else -> 0.30f + 0.12f * breathe
        }
        val coreR = r * (0.34f + 0.20f * coreEnergy)
        corePaint.shader = RadialGradient(
            cx, cy, coreR,
            intArrayOf(withAlpha(0xFFFFFFFF.toInt(), (200 * coreEnergy).toInt().coerceIn(0, 255)), withAlpha(coreLight, 0)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, coreR, corePaint)

        // --- Travelling light while thinking: one soft glint circling inside. ---
        if (thinking && !alert) {
            val a = 2.0 * Math.PI * t / 2.4
            val gx = cx + (r * 0.45f * cos(a)).toFloat()
            val gy = cy + (r * 0.45f * sin(a)).toFloat()
            corePaint.shader = RadialGradient(
                gx, gy, r * 0.55f,
                intArrayOf(withAlpha(coreLight, 90), withAlpha(coreLight, 0)),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(gx, gy, r * 0.55f, corePaint)
        }

        // --- The state's own language. Every mark here is driven by the real agent state. ---
        arcBounds.set(cx - r * 1.16f, cy - r * 1.16f, cx + r * 1.16f, cy + r * 1.16f)
        when {
            // Failed: the ring is broken, the sphere goes quiet and red. No flashing, no alarm.
            alert -> {
                arcPaint.color = withAlpha(clay, 120)
                arcPaint.strokeWidth = side * 0.007f
                canvas.drawArc(arcBounds, 26f, 44f, false, arcPaint)
                canvas.drawArc(arcBounds, 206f, 44f, false, arcPaint)
            }
            // Listening: the voice pushes real rings out of the sphere, as wide as the level.
            live -> {
                for (i in 0 until 2) {
                    val phase = ((t / 1.9f) + i / 2f) % 1f
                    val rr = r * (1.04f + 0.50f * phase)
                    ringPaint.color = withAlpha(coreLight, ((1f - phase) * (0.12f + 0.42f * level) * 255f).toInt())
                    ringPaint.strokeWidth = side * (0.002f + 0.004f * level)
                    canvas.drawCircle(cx, cy, rr, ringPaint)
                }
            }
            // Speaking: the same rings, but they leave on the rhythm of the voice.
            speaking -> {
                for (i in 0 until 2) {
                    val phase = ((t / 1.1f) + i / 2f) % 1f
                    val rr = r * (1.03f + 0.34f * phase)
                    ringPaint.color = withAlpha(coreLight, ((1f - phase) * (70 + 55 * speakSwell)).toInt().coerceIn(0, 255))
                    ringPaint.strokeWidth = side * 0.0035f
                    canvas.drawCircle(cx, cy, rr, ringPaint)
                }
            }
            // Thinking: one arc of light circles the sphere while the command is understood.
            thinking -> {
                val start = (t / 2.4f * 360f) % 360f
                arcPaint.color = withAlpha(coreLight, 150)
                arcPaint.strokeWidth = side * 0.009f
                canvas.drawArc(arcBounds, start, 78f, false, arcPaint)
            }
            // Acting: the same ring, in three steps, so the work visibly advances.
            acting -> {
                val step = (t / 0.55f).toInt() % 3
                for (i in 0..2) {
                    val lit = i <= step
                    arcPaint.color = withAlpha(coreLight, if (lit) 190 else 45)
                    arcPaint.strokeWidth = side * if (lit) 0.010f else 0.006f
                    canvas.drawArc(arcBounds, -90f + i * 120f, 74f, false, arcPaint)
                }
            }
        }

        // --- Specular highlight: the quiet signature of glass. ---
        val hx = cx - r * 0.36f
        val hy = cy - r * 0.40f
        corePaint.shader = RadialGradient(
            hx, hy, r * 0.42f,
            intArrayOf(withAlpha(0xFFFFFFFF.toInt(), if (dark) 150 else 210), withAlpha(0xFFFFFFFF.toInt(), 0)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(hx, hy, r * 0.42f, corePaint)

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
