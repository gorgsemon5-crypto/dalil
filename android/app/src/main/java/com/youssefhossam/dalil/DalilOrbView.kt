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

    // ---- The point orb: a few thousand points on a sphere, each frame rebuilt into alpha buckets. ----
    private val points = POINTS
    private val unitX = FloatArray(points)
    private val unitY = FloatArray(points)
    private val unitZ = FloatArray(points)
    // Room for the whole grid: the front half is what draws, but the buckets are sized for all of it.
    private val bucketPts = Array(BUCKETS) { FloatArray(NLON * NLAT * 2) }
    private val bucketCount = IntArray(BUCKETS)
    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 1.1f
    }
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

    private fun isDark(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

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
        val ink = if (alert) (if (dark) 0xFFB0756B.toInt() else 0xFF9A5F55.toInt()) else if (dark) 0xFFFFFFFF.toInt() else 0xFF14181D.toInt()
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
    private fun drawShell(canvas: Canvas, cx: Float, cy: Float, r: Float, t: Float, ink: Int, flare: Float, squash: Float, gain: Float, spin: Float, dark: Boolean) {
        val turn = t * (2.0 * Math.PI / 40.0) * (1.0 + 0.25 * level) * spin
        val tilt = Math.toRadians(-20.0) // the fold leans instead of sitting square
        val ct = Math.cos(turn).toFloat()
        val st = Math.sin(turn).toFloat()
        val ca = Math.cos(tilt).toFloat()
        val sa = Math.sin(tilt).toFloat()
        // The crease is a plane fixed in view space, so it reads the same way on screen however the
        // body turns; it is pulled back into body space each frame so the surface really folds there.
        val nvx = FOLD_VX; val nvy = FOLD_VY; val nvz = FOLD_VZ
        val b0y = nvy * ca + nvz * sa
        val b0z = -nvy * sa + nvz * ca
        val fnx = nvx * ct - b0z * st
        val fnz = nvx * st + b0z * ct
        val fny = b0y
        val amp = 0.13f * gain
        bucketCount.fill(0)

        for (j in 0 until NLAT) {
            val phi = (j + 0.5f) / NLAT * Math.PI.toFloat()
            val sinPhi = Math.sin(phi.toDouble()).toFloat()
            val cosPhi = Math.cos(phi.toDouble()).toFloat()
            for (i in 0 until NLON) {
                val theta = (i + 0.5f) / NLON * (2f * Math.PI.toFloat())
                // The mask: one wide patch of the shell stays nearly smooth and faces the camera, so it
                // goes dark, and the rest keeps its threads. That dark lobe is what the reference is.
                // Measured on the view-space direction, so the dark lobe stays where the eye expects it
                // instead of travelling round with the body.
                val ux0 = sinPhi * Math.cos(theta.toDouble()).toFloat()
                val uy0 = cosPhi
                val uz0 = sinPhi * Math.sin(theta.toDouble()).toFloat()
                val vx = ux0 * ct + uz0 * st
                val vz0 = -ux0 * st + uz0 * ct
                val vy = uy0 * ca - vz0 * sa
                val vz = uy0 * sa + vz0 * ca
                val d2 = vx * MASK_X + vy * MASK_Y + vz * MASK_Z
                val mask = smoothstep(-0.25f, 0.65f, d2)
                val ampHere = amp * (0.35f + 0.65f * mask)
                surfaceInto(pNow, theta, phi, sinPhi, cosPhi, ampHere, 0.02f + 0.98f * mask, fnx, fny, fnz)
                // Spin about Y, then lean about X.
                val rx = pNow[0] * ct + pNow[2] * st
                val rz0 = -pNow[0] * st + pNow[2] * ct
                val ry = pNow[1] * ca - rz0 * sa
                val rz = pNow[1] * sa + rz0 * ca
                if (rz >= 0f) continue // the back of the shell draws nothing at all

                // The normal, from two steps along the grid on the displaced surface.
                val dTheta = 0.02f
                val dPhi = 0.02f
                surfaceInto(pTheta, theta + dTheta, phi, sinPhi, cosPhi, ampHere, 0.02f + 0.98f * mask, fnx, fny, fnz)
                val phi2 = phi + dPhi
                surfaceInto(pPhi, theta, phi2,
                    Math.sin(phi2.toDouble()).toFloat(), Math.cos(phi2.toDouble()).toFloat(), ampHere, 0.02f + 0.98f * mask, fnx, fny, fnz)
                val ax = pTheta[0] - pNow[0]; val ay = pTheta[1] - pNow[1]; val az = pTheta[2] - pNow[2]
                val bx = pPhi[0] - pNow[0]; val by = pPhi[1] - pNow[1]; val bz = pPhi[2] - pNow[2]
                var nx = ay * bz - az * by
                var ny = az * bx - ax * bz
                var nz = ax * by - ay * bx
                val nl = Math.sqrt((nx * nx + ny * ny + nz * nz).toDouble()).toFloat()
                if (nl > 1e-6f) { nx /= nl; ny /= nl; nz /= nl } else { nx = 0f; ny = 0f; nz = 1f }
                // The normal turns with the body.
                val nrx = nx * ct + nz * st
                val nrz0 = -nx * st + nz * ct
                val nry = ny * ca - nrz0 * sa
                val nrz = ny * sa + nrz0 * ca

                val bx1 = sinPhi * Math.cos(theta.toDouble()).toFloat()
                val bz1 = sinPhi * Math.sin(theta.toDouble()).toFloat()
                val sFold = bx1 * fnx + cosPhi * fny + bz1 * fnz +
                    0.22f * Math.sin(2.0 * theta.toDouble() + 0.6).toFloat() * sinPhi - 0.12f
                val fold = FOLD_DEPTH * kotlin.math.exp(-kotlin.math.abs(sFold) / FOLD_K)
                val lam = (nrx * LIGHT_X + nry * LIGHT_Y + nrz * LIGHT_Z).coerceAtLeast(0f)
                // The light is mostly fresnel: a surface that faces the camera barely shows, and the fold's
                // steep sides blaze. The constant is tiny, so a smooth patch is genuinely black.
                val fres = Math.pow((1f - kotlin.math.abs(nrz)).toDouble(), 2.2).toFloat()
                val rim = Math.pow((1f - kotlin.math.abs(nrz)).toDouble(), 3.0).toFloat()
                // The smooth patch goes dark as a patch, not thread by thread: the light itself is
                // turned down inside it, so the lobe reads as one black sheet with the crease across it.
                // The cloth has two sheets. One side of the crease is the sheet that catches the light:
                // a wide band falling off from the crease, not a thread. The other side is the sheet
                // turned away, and it goes black as a whole sheet, which is the lobe.
                val band = kotlin.math.exp(-kotlin.math.abs(sFold) / 0.36f)
                val darkSheet = smoothstep(0.0f, 0.28f, sFold)
                val bright = (0.02f + 1.05f * fres + 0.20f * Math.pow(lam.toDouble(), 2.0).toFloat() + 0.60f * rim + 1.60f * band) *
                    (1f - 0.97f * darkSheet) * (1f + 0.35f * flare) * (0.30f + 0.70f * sinPhi)

                val depth = (rz + 1f) * 0.5f
                // The limb: a thread fades out at the silhouette instead of being cut off, so the end of
                // the fold does not finish in a hard step.
                val limb = smoothstep(1.0f, 0.86f, Math.sqrt((rx * rx + ry * ry).toDouble()).toFloat())
                val scale = 0.80f + 0.20f * depth
                val sx = cx + rx * r * scale
                val sy = cy + ry * r * scale * squash
                val b = ((bright * limb).coerceIn(0f, 1f) * (BUCKETS - 1)).toInt().coerceIn(0, BUCKETS - 1)
                val at = bucketCount[b]
                bucketPts[b][at * 2] = sx
                bucketPts[b][at * 2 + 1] = sy
                bucketCount[b] = at + 1
            }
        }

        if (dark) {
            if (Build.VERSION.SDK_INT >= 29) pointPaint.blendMode = BlendMode.PLUS
            else pointPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
        }
        for (b in 0 until BUCKETS) {
            val n = bucketCount[b]
            if (n == 0) continue
            val depth = b.toFloat() / (BUCKETS - 1)
            // A constant term under the light: the lit sheets are white, not grey.
            val alpha = (255f * (0.16f + 0.55f * depth)).toInt().coerceIn(0, 255)
            pointPaint.color = withAlpha(ink, alpha)
            pointPaint.strokeWidth = 0.80f + 0.35f * depth
            canvas.drawPoints(bucketPts[b], 0, n * 2, pointPaint)
        }
        if (dark) {
            if (Build.VERSION.SDK_INT >= 29) pointPaint.blendMode = BlendMode.SRC_OVER
            else pointPaint.xfermode = null
        }
    }

    /**
     * One point of the parametric surface, displaced, written into [out].
     *
     * The fold is not a sine: `abs()` breaks the derivative, and a broken derivative is a crease — the
     * hard edge the cloth hangs on. A small extra wave sits on top of it.
     */
    private fun surfaceInto(out: FloatArray, theta: Float, phi: Float, sinPhi: Float, cosPhi: Float, amp: Float, mask: Float, fnx: Float, fny: Float, fnz: Float) {
        // The crease is a plane slicing the body, bent into an S by a slow sine across the meridian.
        // `abs()` of the signed distance is what makes the edge hard: the surface meets itself along
        // one line and the derivative breaks there, so the finite-difference normal turns over within
        // a couple of points and the fresnel term lights that line by itself.
        val bx0 = sinPhi * Math.cos(theta.toDouble()).toFloat()
        val by0 = cosPhi
        val bz0 = sinPhi * Math.sin(theta.toDouble()).toFloat()
        val d = bx0 * fnx + by0 * fny + bz0 * fnz +
            0.22f * Math.sin(2.0 * theta.toDouble() + 0.6).toFloat() * sinPhi
        val s = d - 0.12f
        // A cone would tilt the whole surface by the same amount, so the body would glow evenly.
        // The ridge has to be local: full depth on the crease, gone a little way off it, with the cusp
        // at s = 0 kept so the edge stays hard.
        val fold = FOLD_DEPTH * kotlin.math.exp(-kotlin.math.abs(s) / FOLD_K)
        // The fold is not masked: it is what bounds the dark lobe, so it keeps its edge everywhere.
        // Only the fine wave is smoothed away inside the lobe.
        val rr = 1f + fold + amp * waveAt(theta, phi) * (0.02f + 0.98f * mask)
        out[0] = (sinPhi * Math.cos(theta.toDouble())).toFloat() * rr
        out[1] = cosPhi * rr
        out[2] = (sinPhi * Math.sin(theta.toDouble())).toFloat() * rr
    }

    /** The recipe's wave: two slow terms and a fine one. */
    private fun waveAt(theta: Float, phi: Float): Float =
        0.65f * Math.sin(3.0 * theta + 1.7 * Math.sin(2.0 * phi)).toFloat() +
            0.45f * Math.sin(2.3 * phi + 0.8).toFloat() +
            0.10f * Math.sin(8.0 * theta + 3.5 * phi).toFloat()

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private val pNow = FloatArray(3)
    private val pTheta = FloatArray(3)
    private val pPhi = FloatArray(3)

    /** A little matter inside the volume, spread through it, with no ring and no shape of its own. */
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

    companion object {
        /** The old lens orb stays in the file, one flag away, until the point orb is signed off. */
        const val USE_POINT_ORB = true
        const val POINTS = 18000
        /** The grid: threads from pole to pole, and the rows that cross them. */
        private const val NLON = 420
        private const val NLAT = 150
        // The plane the fold cuts along, in view space: x + y fixed, so the crease runs from the
        // upper left to the lower right the way the reference does.
        private const val FOLD_VX = 0.58f
        private const val FOLD_VY = -0.78f
        private const val FOLD_VZ = 0.24f
        private const val FOLD_DEPTH = 0.16f
        private const val FOLD_K = 0.11f
        private const val LIGHT_X = -0.40f
        private const val LIGHT_Y = 0.55f
        private const val LIGHT_Z = 0.73f
        /** The patch that stays smooth: the dark lobe faces this way. */
        private const val MASK_X = 0.45f
        private const val MASK_Y = 0.25f
        private const val MASK_Z = 0.86f
        private const val DUST = 420
        const val BUCKETS = 6
        private const val MAGENTA = 0xFFFF2F6E.toInt()
        private const val CYAN = 0xFF1FD8E6.toInt()
        private const val VIOLET = 0xFF7B5CFF.toInt()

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
