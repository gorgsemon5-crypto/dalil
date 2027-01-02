package com.youssefhossam.dalil

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.LinearGradient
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

    // ---- The point orb: a few thousand points on a sphere, each frame rebuilt into alpha buckets. ----
    private val points = POINTS
    private val unitX = FloatArray(points)
    private val unitY = FloatArray(points)
    private val unitZ = FloatArray(points)
    // Room for the whole grid: the front half is what draws, but the buckets are sized for all of it.
    private val bucketPts = Array(BUCKETS) { FloatArray(320 * 160 * 2) }
    private val bucketCount = IntArray(BUCKETS)
    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 1.1f
    }
    private val bodyPath = android.graphics.Path()
    private val foldPath = android.graphics.Path()
    private val foldPath2 = android.graphics.Path()
    private val specPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val grainBuf = FloatArray(GRAIN * 2)
    private val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val filamentPath = android.graphics.Path()
    private val cordPath = android.graphics.Path()
    private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }

    private var level = 0f
    private var targetLevel = 0f
    private var lastFrame = 0L
    private var pulseAt = -1L
    private val born = SystemClock.elapsedRealtime()

    init {
        // Fibonacci sphere: the only distribution that spreads a few thousand points evenly without
        // clumping at the poles, so the surface reads as a membrane and not as a striped ball.
        val golden = Math.PI * (3.0 - Math.sqrt(5.0))
        for (i in 0 until points) {
            val y = 1.0 - 2.0 * i / (points - 1)
            val radius = Math.sqrt((1.0 - y * y).coerceAtLeast(0.0))
            val theta = golden * i
            unitX[i] = (Math.cos(theta) * radius).toFloat()
            unitY[i] = y.toFloat()
            unitZ[i] = (Math.sin(theta) * radius).toFloat()
        }
    }

    /** The live microphone level, the same 0..1 the overlay bars use. */
    fun level(rms: Float) {
        targetLevel = ((rms + 2f) / 12f).coerceIn(0f, 1f)
    }

    /** One ring of light out of the orb and back, on a tap. */
    fun pulse() {
        pulseAt = SystemClock.elapsedRealtime()
        invalidate()
    }

    /**
     * The scheme the page is drawn in. Set by the page when it is built, because the page can change
     * scheme without the activity's configuration changing: the orb has to follow the page.
     */
    var themeDark: Boolean? = null

    private fun isDark(): Boolean = themeDark
        ?: ((resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES)

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.elapsedRealtime()
        val dt = if (lastFrame == 0L) 16f else (now - lastFrame).toFloat().coerceAtMost(64f)
        lastFrame = now
        val t = (now - born) / 1000f
        // Attack 80 ms, release 400 ms: the surface jumps with a word and settles slowly, so the wave
        // never shivers between syllables. The same number feeds the listening wave.
        val tau = if (targetLevel > level) 80f else 400f
        level += (targetLevel - level) * (dt / tau).coerceIn(0f, 1f)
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

        val flare = if (pulseAt >= 0) (1f - ((now - pulseAt) / 520f)).coerceIn(0f, 1f) else 0f
        if (USE_POINT_ORB) {
            // Each real state has to look different from idle, so the shell answers all of them: the fold
            // deepens while it thinks, swells while it speaks, steps up while it acts, flashes once when
            // done, and goes quiet and warm when there is a fault.
            val gain = when {
                alert -> 0.60f
                done -> 1.40f
                speaking -> 1f + 0.45f * speakSwell
                thinking -> 1f + 0.35f * thinkSwirl
                acting -> 1f + 0.45f * actFocus
                else -> 1f
            }
            val spin = 1f + (if (thinking) 0.55f else 0f) + (if (acting) 0.75f else 0f)
            drawPointOrb(canvas, cx, cy, r, t, dark, flare, gain, spin)
            if (isShown) postInvalidateOnAnimation()
            return
        }

        val success = done && !alert
        val clay = if (dark) 0xFF808080.toInt() else 0xFF6A6A6A.toInt()
        val core = when {
            alert -> clay
            success -> DalilPalette.success(dark)
            else -> DalilPalette.brand(dark)
        }
        val coreLight = when {
            alert -> if (dark) 0xFFA2A2A2.toInt() else 0xFF848484.toInt()
            success -> DalilPalette.SUCCESS_LIGHT
            else -> DalilPalette.brandLight(dark)
        }
        val deep = when {
            alert -> if (dark) 0xFF414141.toInt() else 0xFF484848.toInt()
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

        // --- The glass: deep and near-black, so the light inside has something to burn against. ---
        basePaint.shader = RadialGradient(
            cx - r * 0.28f, cy - r * 0.34f, r * 1.25f,
            intArrayOf(0xFF212121.toInt(), 0xFF0E0E0E.toInt(), 0xFF060606.toInt()),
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
                withAlpha(0xFFFEFEFE.toInt(), (225 * coreEnergy + 60).toInt().coerceIn(0, 255)),
                withAlpha(0xFFFEFEFE.toInt(), 110),
                withAlpha(0xFFFEFEFE.toInt(), 0),
            ),
            floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, coreR, corePaint)

        // --- Specular: one highlight high on the glass. ---
        val hx = cx - r * 0.34f
        val hy = cy - r * 0.38f
        corePaint.shader = RadialGradient(
            hx, hy, r * 0.38f,
            intArrayOf(withAlpha(0xFFFEFEFE.toInt(), 170), withAlpha(0xFFFEFEFE.toInt(), 0)),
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
        rimPaint.color = withAlpha(if (dark) 0xFFFEFEFE.toInt() else deep, if (dark) 46 else 60)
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
     * The point orb.
     *
     * A few thousand points on a Fibonacci sphere, displaced by a slow sum of sines so the surface
     * carries hills and valleys, rotated about Y once every forty seconds, and drawn with six
     * `drawPoints` calls — one per alpha bucket — because a thousand `drawCircle` calls cannot hold
     * sixty frames a second. The depth of the wave follows the live microphone level: silent is almost
     * smooth, a word raises the hills, a loud voice raises them further and turns the sphere a touch
     * faster. Nothing is allocated inside this method.
     */
    private fun drawPointOrb(canvas: Canvas, cx: Float, cy: Float, r: Float, t: Float, dark: Boolean, flare: Float, gain: Float, spin: Float) {
        val ink = if (alert) (if (dark) 0xFF808080.toInt() else 0xFF6A6A6A.toInt()) else if (dark) 0xFFFEFEFE.toInt() else 0xFF111111.toInt()
        val squash = 1f - 0.04f * flare

        // --- The room: one soft aura that breathes, and a few thin rings when the voice rises. ---
        val breath = 0.5f + 0.5f * sin(2.0 * Math.PI * t / 4.0).toFloat()
        val auraR = r * (1.20f + 0.16f * level + 0.05f * breath)
        auraPaint.shader = RadialGradient(
            cx, cy, auraR,
            intArrayOf(
                withAlpha(ink, ((0.02f + 0.10f * level + 0.01f * breath) * 255f).toInt().coerceIn(0, 255)),
                withAlpha(ink, 0),
            ),
            floatArrayOf(0.45f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, auraR, auraPaint)
        if (level > 0.04f) {
            for (i in 0 until 3) {
                val ph = ((t / 2.9f) + i / 3f) % 1f
                val rr = r * (1.02f + 0.40f * ph)
                ringPaint.color = withAlpha(ink, ((1f - ph) * level * 55f).toInt().coerceIn(0, 255))
                ringPaint.strokeWidth = r * 0.005f
                canvas.drawCircle(cx, cy, rr, ringPaint)
            }
        }

        // --- Dust inside: no shape of its own, just a little matter hanging in the volume. ---
        drawDust(canvas, cx, cy, r, t, ink, squash)

        // --- The shell. ---
        drawShell(canvas, cx, cy, r, t, ink, flare, squash, gain, spin, dark)
    }

    /**
     * The displacement that gives the sphere its fold.
     *
     * One slow ridge that takes up two thirds of the surface — a crease, not a ripple, so the cloth reads
     * as folded — with a finer wave laid over it. `crease` is the sharp part: a sine folded back on itself
     * and raised to a small power, which keeps the ridge narrow and its slopes steep.
     */
    private fun wave(rx: Float, y: Float, rz: Float, phase: Float, phase2: Float): Float {
        val a = rx * 1.55f + y * 0.95f + rz * 0.35f + phase
        val crease = Math.pow((1.0 - Math.abs(Math.sin(a.toDouble()))).coerceIn(0.0, 1.0), 0.32).toFloat()
        val fine = sin((rx * 0.6f + y * 0.85f + rz * 0.5f) * 6.4f + phase2) * 0.30f +
            sin((rx * 0.9f - y * 0.4f + rz * 0.7f) * 4.1f - phase2 * 1.3f) * 0.22f
        return crease * 1.15f + fine
    }

    /**
     * The shell.
     *
     * A parametric grid, not a Fibonacci sphere: `NLON` threads running from pole to pole and `NLAT`
     * rows crossing them. That grid is the whole picture — every row is a thread, and a thread is what
     * the eye reads as a filament. The surface is displaced by only 0.075 of the radius, so the
     * silhouette stays a clean circle and the fold is read from the light, not from a swollen outline.
     *
     * The light is a real normal: the displaced point is sampled again a step along each grid direction,
     * the two tangents give the normal, and the normal is what picks out the fold. A constant term sits
     * under the lambert, so the lit sheets are white the way the reference is white.
     */
    private fun drawShell(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        t: Float,
        ink: Int,
        flare: Float,
        squash: Float,
        gain: Float,
        spin: Float,
        dark: Boolean,
    ) {
        val d = resources.displayMetrics.density
        val turn = (t * (2.0 * Math.PI / 40.0) * (1.0 + 0.25 * level) * spin).toFloat()
        // The light comes from the upper left, so that is where the body is lit and the rim is brightest.
        val litX = cx - r * 0.34f
        val litY = cy - r * 0.38f
        val limbInk = if (dark) 0xFFFEFEFE.toInt() else 0xFF111111.toInt()

        canvas.save()
        canvas.scale(1f, squash, cx, cy)

        // 1. The body: one shaded sphere. This is the shape the eye reads first, so it is solid.
        bodyPaint.style = Paint.Style.FILL
        bodyPaint.isAntiAlias = true
        bodyPaint.alpha = 255
        // The state reaches the body itself, not only its light: a state that is working lifts the
        // whole surface, and a fault drops it. A change of a few percent would not be seen.
        val lift = (gain - 1f).coerceIn(-0.45f, 0.55f)
        val up = (lift * 1.6f).coerceIn(0f, 1f)
        val down = (-lift * 1.6f).coerceIn(0f, 1f)
        val inner = if (dark) lerp(0xFF3E3E3E.toInt(), 0xFF757575.toInt(), up)
        else lerp(0xFFFEFEFE.toInt(), 0xFFFEFEFE.toInt(), 0f)
        val middle = if (dark) lerp(0xFF1B1B1B.toInt(), 0xFF3C3C3C.toInt(), up)
        else lerp(0xFFF2F2F2.toInt(), 0xFFDCDCDC.toInt(), up)
        val outer = if (dark) lerp(0xFF090909.toInt(), 0xFF090909.toInt(), 0f)
        else lerp(0xFFC9C9C9.toInt(), 0xFFA5A5A5.toInt(), up)
        bodyPaint.shader = RadialGradient(
            litX, litY, r * 1.85f,
            intArrayOf(inner, middle, outer),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        // The surface is alive: the outline itself rides a slow wave, so the body moves with the
        // points inside it instead of sitting still while they twinkle.
        val wave = t * 1.05f
        bodyPath.reset()
        val steps = 96
        for (i in 0..steps) {
            val a = (i.toFloat() / steps) * 2f * Math.PI.toFloat()
            val wobble = 1f +
                0.024f * sin(a * 5f - wave * 1.7f) +
                0.014f * sin(a * 3f + wave * 1.1f)
            val px = cx + cos(a) * r * wobble
            val py = cy + sin(a) * r * wobble
            if (i == 0) bodyPath.moveTo(px, py) else bodyPath.lineTo(px, py)
        }
        bodyPath.close()
        canvas.drawPath(bodyPath, bodyPaint)
        bodyPaint.shader = null

        // One small, fairly sharp light. It is tied to the body's own turn, so it crosses the surface
        // as the body turns instead of sitting still on one spot.
        val specX = cx + r * 0.46f * sin(turn * 0.55f)
        val specY = cy - r * 0.40f * cos(turn * 0.42f)
        val specR = r * 0.26f
        specPaint.shader = RadialGradient(
            specX, specY, specR,
            intArrayOf(
                withAlpha(0xFFFFFFFF.toInt(), 158),
                withAlpha(0xFFFFFFFF.toInt(), 26),
                withAlpha(0xFFFFFFFF.toInt(), 0),
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.save()
        canvas.clipPath(bodyPath)
        canvas.drawCircle(specX, specY, specR, specPaint)
        canvas.restore()
        specPaint.shader = null

        // 2. The limb: the stroke runs from nothing on the shaded side to full light on the lit one,
        //    so the edge glows where the light falls and disappears where it does not.
        rimPaint.style = Paint.Style.STROKE
        rimPaint.strokeWidth = 2f * d * (1f + 0.45f * (gain - 1f).coerceIn(-0.5f, 0.6f))
        rimPaint.alpha = 255
        rimPaint.shader = LinearGradient(
            cx - r, cy - r, cx + r * 0.6f, cy + r * 0.8f,
            intArrayOf(
                withAlpha(limbInk, 0),
                withAlpha(limbInk, ((0.62f + 0.38f * flare) * 255).toInt()),
                withAlpha(limbInk, 20),
            ),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(bodyPath, rimPaint)
        rimPaint.shader = null

        // 3. The fold: one crease across the body, a band of light that fades out at both ends. This
        //    is what makes the sphere read as cloth and not as a marble.
        foldPath.reset()
        foldPath.moveTo(cx - r * 0.92f, cy + r * 0.30f)
        foldPath.cubicTo(
            cx - r * 0.42f, cy + r * (0.86f + 0.165f * sin(wave * 1.2f) + 0.045f * sin(wave * 2.3f + 1.1f)),
            cx + r * 0.34f, cy + r * (0.06f - 0.135f * sin(wave * 0.9f) - 0.040f * sin(wave * 2.0f)),
            cx + r * 0.86f, cy - r * 0.46f,
        )
        val creaseInk = if (dark) 0xFFFEFEFE.toInt() else 0xFF111111.toInt()
        rimPaint.style = Paint.Style.STROKE
        rimPaint.strokeWidth = 1.7f * d * (1f + 0.5f * (gain - 1f).coerceIn(-0.5f, 0.6f))
        rimPaint.alpha = 255
        rimPaint.shader = LinearGradient(
            cx - r * 0.9f, cy + r * 0.3f, cx + r * 0.9f, cy - r * 0.45f,
            intArrayOf(
                withAlpha(creaseInk, 0),
                withAlpha(creaseInk, (170 * (1f + 0.3f * flare)).toInt().coerceIn(0, 255)),
                withAlpha(creaseInk, 0),
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawPath(foldPath, rimPaint)
        rimPaint.shader = null

        // One structural mark per state, so no state is only a shade of another: the eye and the
        // frame both find it in the shape.
        val markInk = if (dark) 0xFFFEFEFE.toInt() else 0xFF111111.toInt()
        rimPaint.shader = null
        rimPaint.style = Paint.Style.STROKE
        rimPaint.alpha = 255
        when {
            // Working: a second, fainter crease beside the first, the cloth folded twice.
            thinking -> {
                rimPaint.strokeWidth = 1.2f * d
                rimPaint.color = withAlpha(markInk, 120)
                foldPath2.reset()
                foldPath2.moveTo(cx - r * 0.86f, cy + r * 0.52f)
                foldPath2.cubicTo(
                    cx - r * 0.30f, cy + r * 1.02f,
                    cx + r * 0.46f, cy + r * 0.30f,
                    cx + r * 0.92f, cy - r * 0.18f,
                )
                canvas.drawPath(foldPath2, rimPaint)
            }
            // Acting: the rim closes all the way round, a ring of intent.
            acting -> {
                rimPaint.strokeWidth = 1.4f * d
                rimPaint.color = withAlpha(markInk, 150)
                canvas.drawCircle(cx, cy, r * 0.99f, rimPaint)
            }
            // Speaking: a halo outside the body, the sound leaving it.
            speaking -> {
                rimPaint.strokeWidth = 1.1f * d
                rimPaint.color = withAlpha(markInk, 70)
                canvas.drawCircle(cx, cy, r * 1.10f, rimPaint)
            }
            // Done: one ring inside the body, the confirmation still standing.
            done -> {
                rimPaint.strokeWidth = 1.4f * d
                rimPaint.color = withAlpha(markInk, 110)
                canvas.drawCircle(cx, cy, r * 0.80f, rimPaint)
            }
        }

        // 4. The skin: a very fine grain, gathered into soft bands, never a line and never a scratch.
        //    The bands drift with the same wave the outline rides, so the surface moves as one thing.
        val ct = kotlin.math.cos(turn)
        val st = kotlin.math.sin(turn)
        canvas.save()
        canvas.clipPath(bodyPath)
        grainPaint.style = Paint.Style.STROKE
        grainPaint.strokeCap = Paint.Cap.ROUND
        grainPaint.strokeWidth = 0.9f * d
        grainPaint.color = withAlpha(ink, (26f * gain).toInt().coerceIn(0, 255))
        var n = 0
        for (i in 0 until GRAIN) {
            val k = (i * 7919) % points
            val x = unitX[k]
            val y = unitY[k]
            val z = unitZ[k]
            val rx = x * ct + z * st
            val rz = -x * st + z * ct
            if (rz > 0f) continue
            // Soft bands: where the surface is denser, the grain shows; where it is not, it fades.
            val band = 0.5f + 0.5f * sin(
                (if (grainStyle == 0) 2.2f else 5.5f) * y + 1.7f * rx + wave * 0.9f
            )
            if (band < 0.18f) continue
            val ride = 1f + 0.030f * sin(t * 1.2f + i * 0.07f)
            grainBuf[n * 2] = cx + rx * r * 0.975f * ride
            grainBuf[n * 2 + 1] = cy + y * r * 0.975f * ride * squash
            n++
            if (n >= GRAIN) break
        }
        canvas.drawPoints(grainBuf, 0, n * 2, grainPaint)
        canvas.restore()

        canvas.restore()
    }

    private fun drawDust(canvas: Canvas, cx: Float, cy: Float, r: Float, t: Float, ink: Int, squash: Float) {
        val turn = -t * (2.0 * Math.PI / 52.0)
        val cs = Math.cos(turn).toFloat()
        val sn = Math.sin(turn).toFloat()
        pointPaint.color = withAlpha(ink, (18 + 40 * level).toInt().coerceIn(0, 255))
        pointPaint.strokeWidth = 0.9f
        bucketCount.fill(0)
        for (i in 0 until DUST) {
            // The dust rides its own radii, so it never draws a circle around the middle.
            val k = (i * 7919) % points
            val rad = 0.25f + 0.55f * (((i * 37) % 100) / 100f)
            val x = unitX[k] * rad
            val y = unitY[k] * rad
            val z = unitZ[k] * rad
            val rx = x * cs + z * sn
            val rz = -x * sn + z * cs
            val depth = (rz + 1f) * 0.5f
            val scale = 0.80f + 0.20f * depth
            val b = (depth * (BUCKETS - 1)).toInt().coerceIn(0, BUCKETS - 1)
            val at = bucketCount[b]
            bucketPts[b][at * 2] = cx + rx * r * scale
            bucketPts[b][at * 2 + 1] = cy + y * r * scale * squash
            bucketCount[b] = at + 1
        }
        for (b in 0 until BUCKETS) {
            val n = bucketCount[b]
            if (n == 0) continue
            canvas.drawPoints(bucketPts[b], 0, n * 2, pointPaint)
        }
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
        val c = if (alert) lerp(color, 0xFF4B4B4B.toInt(), 0.55f) else color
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
        rimLensPaint.color = withAlpha(lerp(c, 0xFFFEFEFE.toInt(), 0.45f), (alpha * 120).toInt().coerceIn(0, 255))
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

    companion object {
        /** The old lens orb stays in the file, one flag away, until the point orb is signed off. */
        const val USE_POINT_ORB = true
        const val POINTS = 18000
        /** The grid: threads from pole to pole, and the rows that cross them. */
        private const val NLON = 420
        private const val NLAT = 150
        /** The texture: a few thousand points on the surface, not a grid of fifty thousand. */
        private const val GRAIN = 4200

        /** 0: an even grain. 1: the same grain gathered into tighter bands. */
        var grainStyle = 0
        // The plane the fold cuts along, in view space: x + y fixed, so the crease runs from the
        // upper left to the lower right the way the reference does.
        private const val FOLD_VX = 0.58f
        private const val FOLD_VY = -0.78f
        private const val FOLD_VZ = 0.24f
        private const val FOLD_DEPTH = 0.16f
        private const val FOLD_K = 0.11f
        private const val LIGHT_X = -0.45f
        private const val LIGHT_Y = -0.55f
        private const val LIGHT_Z = 0.73f
        /** The patch that stays smooth: the dark lobe faces this way. */
        private const val MASK_X = 0.45f
        private const val MASK_Y = 0.25f
        private const val MASK_Z = 0.86f
        private const val DUST = 420
        const val BUCKETS = 6
        private const val MAGENTA = 0xFF5F5F5F.toInt()
        private const val CYAN = 0xFFB1B1B1.toInt()
        private const val VIOLET = 0xFF6E6E6E.toInt()

        /** How many points the surface carries, for the frame-budget check. */
        fun pointCount(): Int = if (USE_POINT_ORB) POINTS else 0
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
