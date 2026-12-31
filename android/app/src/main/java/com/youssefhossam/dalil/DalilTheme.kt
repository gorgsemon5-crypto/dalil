package com.youssefhossam.dalil

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowInsetsController
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Dalil's own design tokens for Android, read from the logo (res/drawable-nodpi/blob.png).
 *
 * Every constant here mirrors a token in res/values/colors.xml, which is the source of truth; the
 * names in the comments are the token each one stands for. DalilTokensTest fails the build if a
 * value drifts from the XML, so a colour is only ever changed in one place. The shapes and helpers
 * below build views out of those tokens: a frosted card, a field, a pill, a badge, the sky canvas
 * and the orb.
 */
object DalilPalette {
    // Ink: the deep navy of the glass, measured at its darkest (#021758).
    const val INK = 0xFF021758.toInt()            // text_primary
    const val DETAIL = 0xFF0F2C84.toInt()         // text_secondary
    const val MUTED = 0xFF3A71DC.toInt()          // text_muted
    const val HAIRLINE = 0x1A082888               // border_hairline

    // Surfaces: the glass from its lit top to its floor.
    const val SKY_TOP = 0xFFB7D3F1.toInt()        // surface_page_top
    const val SKY_CALM_TOP = 0xFFDDF0F9.toInt()   // surface_page
    const val SKY_SHEET = 0xFFEFF0F7.toInt()      // surface_page_bottom
    const val CARD_FILL = 0xDCFFFFFF              // surface_card
    const val FIELD_FILL = 0xEEFFFFFF             // surface_field

    // Brand: the blue body of the logo, its sheen, and the warm bloom in its corner.
    const val SKY_BLUE = 0xFF1B50D3.toInt()       // brand_primary
    const val SKY_START = 0xFF3A71DC.toInt()      // brand_blue_500
    const val SKY_DEEP = 0xFF082888.toInt()       // brand_primary_strong
    const val SKY_CYAN = 0xFF78C0F8.toInt()       // brand_accent
    const val SUN_GOLD = 0xFFB9825F.toInt()       // brand_warm
    const val SUN_GLOW = 0xFFE3CDBF.toInt()       // brand_warm, lightened to 82% for glows
    const val CORAL = 0xFFDC6A7B.toInt()          // status_error, the light-on-dark value
    const val CORAL_DEEP = 0xFFAE293D.toInt()     // status_error
    /** The warm bloom the logo carries in its lower corner. */
    const val BLOOM = 0xFFB9825F.toInt()          // brand_warm
    const val SEA = 0xFF0D9488.toInt()            // status_success
    const val SEA_LIGHT = 0xFF14B8A6.toInt()      // status_success, the light-on-dark value
    const val WARN = 0xFFA7511B.toInt()           // status_warning
    const val ERROR = 0xFFAE293D.toInt()          // status_error

    enum class Hue(val start: Int, val end: Int) {
        SKY(0xFFB7D3F1.toInt(), 0xFF569CF7.toInt()),
        SUN(0xFFE3CDBF.toInt(), 0xFFB9825F.toInt()),
        CORAL(0xFFEFE3DC.toInt(), 0xFFDC6A7B.toInt()),
        CLOUD(0xFFDDF0F9.toInt(), 0xFF78C0F8.toInt()),
        TEAL(0xFFC2F7ED.toInt(), 0xFF7FE0D4.toInt()),
    }
}

/** Configures transparent sunlit edge-to-edge bars with dark status/navigation glyphs. */
fun applyLightEdgeToEdge(activity: Activity) {
    val w = activity.window ?: return
    // Ensure PhoneWindow installs its DecorView before accessing insetsController (avoids NPE before setContentView).
    val decor = w.decorView
    @Suppress("DEPRECATION")
    w.statusBarColor = Color.TRANSPARENT
    @Suppress("DEPRECATION")
    w.navigationBarColor = Color.TRANSPARENT
    w.isNavigationBarContrastEnforced = false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < 35) w.setDecorFitsSystemWindows(false)
        decor.post {
            try {
                val flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                w.insetsController?.setSystemBarsAppearance(flags, flags)
            } catch (_: Throwable) {
            }
        }
    }
}

/** Applies airy blue-navy tinted shadow styling on API 28+ so frosted cards float cleanly on the sky. */
fun View.applySkyElevation(elevationDp: Float, spotTint: Int = 0x330C1E38) {
    val d = resources.displayMetrics.density
    elevation = elevationDp * d
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        outlineAmbientShadowColor = 0x160C1E38
        outlineSpotShadowColor = spotTint
    }
}

fun dalilCardDrawable(d: Float, radiusDp: Float = 24f, strokeColor: Int = Color.WHITE, fillColor: Int = DalilPalette.CARD_FILL): GradientDrawable =
    GradientDrawable().apply {
        setColor(fillColor)
        cornerRadius = radiusDp * d
        setStroke((1f * d).toInt().coerceAtLeast(1), strokeColor)
    }

fun dalilFieldDrawable(d: Float, radiusDp: Float = 16f, strokeColor: Int = DalilPalette.HAIRLINE): GradientDrawable =
    GradientDrawable().apply {
        setColor(DalilPalette.FIELD_FILL)
        cornerRadius = radiusDp * d
        setStroke((1f * d).toInt().coerceAtLeast(1), strokeColor)
    }

fun dalilGradientPill(d: Float, startColor: Int, endColor: Int, radiusDp: Float = 999f, strokeColor: Int = 0x45FFFFFF): GradientDrawable =
    GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(startColor, endColor)).apply {
        cornerRadius = radiusDp * d
        if (strokeColor != 0) setStroke((1f * d).toInt().coerceAtLeast(1), strokeColor)
    }

fun dalilQuietPill(d: Float, radiusDp: Float = 999f): GradientDrawable =
    GradientDrawable().apply {
        setColor(DalilPalette.FIELD_FILL)
        cornerRadius = radiusDp * d
        setStroke((1f * d).toInt().coerceAtLeast(1), 0x1D0C1E38)
    }

fun dalilBadgeDrawable(d: Float, hue: DalilPalette.Hue, radiusDp: Float = 11f): GradientDrawable =
    GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(hue.start, hue.end)).apply {
        cornerRadius = radiusDp * d
    }

/**
 * Full-bleed atmospheric sky canvas matching Mobile Dive's FlightSky architecture,
 * colored from Dalil's own App Icon (azure zenith, warm sunlight halo, lower cyan mist, whisper of coral).
 */
class DalilSkyDrawable(var calm: Boolean = false) : Drawable() {
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bloomPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lastW = 0
    private var lastH = 0
    private var lastCalm = calm

    private var baseShader: Shader? = null
    private var bloomAzure: Shader? = null
    private var bloomSun: Shader? = null
    private var bloomCyan: Shader? = null
    private var bloomCoral: Shader? = null

    private fun rebuild(bounds: Rect) {
        val w = bounds.width().toFloat().coerceAtLeast(1f)
        val h = bounds.height().toFloat().coerceAtLeast(1f)
        val r = min(w, h * 0.72f).coerceAtLeast(1f)
        val topColor = if (calm) DalilPalette.SKY_CALM_TOP else DalilPalette.SKY_TOP
        baseShader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(topColor, Color.WHITE, DalilPalette.SKY_SHEET),
            floatArrayOf(0f, 0.56f, 1f),
            Shader.TileMode.CLAMP,
        )
        val mul = if (calm) 0.62f else 1f
        fun alphaColor(rgb: Int, a: Float): Int =
            ((a * mul * 255f).toInt().coerceIn(0, 255) shl 24) or (rgb and 0x00FFFFFF)

        bloomAzure = RadialGradient(
            w * 0.02f, h * (if (calm) 0.02f else 0.14f), r * 0.90f,
            intArrayOf(alphaColor(0x4DBBFF, 0.46f), 0x004DBBFF),
            null, Shader.TileMode.CLAMP,
        )
        bloomSun = RadialGradient(
            w * 0.58f, h * (if (calm) -0.02f else 0.04f), r * 0.68f,
            intArrayOf(alphaColor(DalilPalette.SUN_GLOW, 0.68f), 0x00FFE4AD),
            null, Shader.TileMode.CLAMP,
        )
        bloomCyan = RadialGradient(
            w * 0.08f, h * (if (calm) 0.32f else 0.46f), r * 0.76f,
            intArrayOf(alphaColor(0x73DBFF, 0.40f), 0x0073DBFF),
            null, Shader.TileMode.CLAMP,
        )
        bloomCoral = RadialGradient(
            w * 0.96f, h * (if (calm) 0.24f else 0.38f), r * 0.66f,
            intArrayOf(alphaColor(0xFFCFC0, 0.42f), 0x00FFCFC0),
            null, Shader.TileMode.CLAMP,
        )
        lastW = bounds.width()
        lastH = bounds.height()
        lastCalm = calm
    }

    fun setCalmMode(next: Boolean) {
        if (calm != next) {
            calm = next
            invalidateSelf()
        }
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        if (b.width() != lastW || b.height() != lastH || calm != lastCalm) rebuild(b)
        val bf = b.left.toFloat()
        val tf = b.top.toFloat()
        val rf = b.right.toFloat()
        val btm = b.bottom.toFloat()

        basePaint.shader = baseShader
        canvas.drawRect(bf, tf, rf, btm, basePaint)

        for (shader in arrayOf(bloomAzure, bloomSun, bloomCyan, bloomCoral)) {
            bloomPaint.shader = shader
            canvas.drawRect(bf, tf, rf, btm, bloomPaint)
        }
    }

    override fun setAlpha(alpha: Int) {
        basePaint.alpha = alpha
        bloomPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        basePaint.colorFilter = colorFilter
        bloomPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}

/** Shared Origami Paper Glider vector painter (directly matching Dalil's App Icon). */
internal object DalilGliderPainter {
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    fun draw(canvas: Canvas, left: Float, top: Float, size: Float, outlined: Boolean = false) {
        fun x(f: Float) = left + size * f
        fun y(f: Float) = top + size * f

        // Soft drop shadow under the origami glider
        paint.shader = null
        paint.color = if (outlined) 0x1E0C1E38 else 0x360C1E38
        path.reset()
        path.moveTo(x(0.10f), y(0.47f))
        path.lineTo(x(0.92f), y(0.76f))
        path.lineTo(x(0.43f), y(0.88f))
        path.close()
        canvas.drawPath(path, paint)

        // A shader draws with the alpha of the paint color, so the wings need an opaque color again.
        paint.color = Color.WHITE
        // Vibrant warm amber-to-coral under-wing keel (prominently visible like AppIcon-1024.png)
        paint.shader = LinearGradient(
            x(0.26f), y(0.56f), x(0.90f), y(0.80f),
            0xFFFFAD33.toInt(), 0xFFF25A3B.toInt(), Shader.TileMode.CLAMP,
        )
        path.reset()
        path.moveTo(x(0.26f), y(0.54f))
        path.lineTo(x(0.90f), y(0.72f))
        path.lineTo(x(0.44f), y(0.84f))
        path.lineTo(x(0.31f), y(0.74f))
        path.close()
        canvas.drawPath(path, paint)

        // Upper folded bright origami wing
        paint.shader = LinearGradient(
            x(0.48f), y(0.14f), x(0.93f), y(0.71f),
            Color.WHITE, 0xFFECF6FF.toInt(), Shader.TileMode.CLAMP,
        )
        path.reset()
        path.moveTo(x(0.48f), y(0.14f))
        path.lineTo(x(0.93f), y(0.71f))
        path.lineTo(x(0.40f), y(0.46f))
        path.close()
        canvas.drawPath(path, paint)

        // Center origami fold shadow
        paint.shader = LinearGradient(
            x(0.40f), y(0.46f), x(0.93f), y(0.71f),
            0xFFB6D9F8.toInt(), 0xFF8CBCEB.toInt(), Shader.TileMode.CLAMP,
        )
        path.reset()
        path.moveTo(x(0.40f), y(0.46f))
        path.lineTo(x(0.93f), y(0.71f))
        path.lineTo(x(0.30f), y(0.59f))
        path.close()
        canvas.drawPath(path, paint)

        // Front pure crisp white folded wing
        paint.shader = LinearGradient(
            x(0.07f), y(0.41f), x(0.93f), y(0.71f),
            Color.WHITE, 0xFFF3F9FF.toInt(), Shader.TileMode.CLAMP,
        )
        path.reset()
        path.moveTo(x(0.07f), y(0.41f))
        path.lineTo(x(0.36f), y(0.36f))
        path.lineTo(x(0.93f), y(0.71f))
        path.lineTo(x(0.22f), y(0.55f))
        path.close()
        canvas.drawPath(path, paint)
        paint.shader = null

        if (outlined) {
            edgePaint.color = 0x520C1E38
            edgePaint.strokeWidth = (size * 0.036f).coerceAtLeast(1.3f)
            path.reset()
            path.moveTo(x(0.07f), y(0.41f))
            path.lineTo(x(0.36f), y(0.36f))
            path.lineTo(x(0.48f), y(0.14f))
            path.lineTo(x(0.93f), y(0.71f))
            path.lineTo(x(0.44f), y(0.84f))
            path.lineTo(x(0.31f), y(0.74f))
            path.lineTo(x(0.28f), y(0.57f))
            path.lineTo(x(0.22f), y(0.55f))
            path.close()
            canvas.drawPath(path, edgePaint)
        }
    }
}

/** Crisp vector header wordmark emblem showing Dalil's Origami Glider. */
class DalilGliderView(context: Context) : View(context) {
    override fun onDraw(canvas: Canvas) {
        val side = min(width, height).toFloat()
        if (side <= 0f) return
        DalilGliderPainter.draw(canvas, (width - side) / 2f, (height - side) / 2f, side, outlined = true)
    }
}

/**
 * Floating 6-lobe scalloped glass cloud emblem inspired by Mobile Dive's FlightCloud,
 * rendered in Dalil's AppIcon sky-blue, sunlit gold, and coral-amber palette with
 * the Origami Paper Glider floating inside. Gently hovers at rest and spins on tap.
 */
class DalilCloudView(context: Context) : View(context) {
    var live: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var alert: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private var phase = 0f
    private var spinTurns = 0f
    private var animator: ValueAnimator? = null

    /**
     * The owner's artwork: the blue glass blob with the paper plane inside it, at
     * res/drawable-nodpi/blob.png. When it is present the orb is drawn from it and the vector cloud
     * below is only the fallback, so the same view keeps working if the file is ever removed.
     */
    private val artwork: Bitmap? by lazy {
        // Decoded down to ~512px: the orb never draws larger than 184dp, so the full 1024 artwork
        // would cost 4 MB of heap for pixels that are thrown away.
        runCatching { decodeScaled(R.drawable.blob, 512) }.getOrNull()
    }
    private val artworkPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val artworkBox = RectF()

    private val cloudPath = Path()
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val symbolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
        strokeCap = Paint.Cap.ROUND
    }

    init {
        isClickable = true
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            spin()
        }
    }

    fun spin() {
        if (!animatorsEnabled()) return
        spinTurns += 360f
        animate()
            .rotation(spinTurns)
            .setDuration(680L)
            .setInterpolator(OvershootInterpolator(1.25f))
            .start()
    }

    private fun animatorsEnabled(): Boolean = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }.getOrDefault(true)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startMotionIfVisible()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) startMotionIfVisible() else stopMotion()
    }

    private fun startMotionIfVisible() {
        if (!animatorsEnabled() || visibility != VISIBLE || animator != null) return
        animator = ValueAnimator.ofFloat(0f, (Math.PI * 2.0).toFloat()).apply {
            duration = 3800L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                phase = it.animatedValue as Float
                postInvalidateOnAnimation()
            }
            start()
        }
    }

    private fun stopMotion() {
        animator?.cancel()
        animator = null
    }

    override fun onDetachedFromWindow() {
        stopMotion()
        super.onDetachedFromWindow()
    }

    /** Decodes a drawable with inSampleSize so a big artwork does not land in memory at full size. */
    private fun decodeScaled(id: Int, maxPx: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(resources, id, opts)
        var sample = 1
        while (maxOf(opts.outWidth, opts.outHeight) / (sample * 2) >= maxPx) sample *= 2
        val real = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeResource(resources, id, real)
    }

    /** Draws the artwork as the hero orb: contact shadow, a glow that breathes, and a slight parallax tilt. */
    private fun drawArtwork(canvas: Canvas, cx: Float, cy: Float, side: Float, wave: Float) {
        val art = artwork ?: return
        // Contact shadow so the orb sits on the page instead of floating flat.
        glowPaint.shader = RadialGradient(
            cx, cy + side * 0.46f, side * 0.44f,
            intArrayOf(0x2E123A6B, 0x00123A6B), null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy + side * 0.46f, side * 0.44f, glowPaint)

        // The halo breathes with the session: idle blue, live teal, alert red.
        val haloColor = when {
            alert -> 0x55D93F41
            live -> 0x550D9488
            else -> 0x55218DFA
        }
        val haloR = side * (0.62f + 0.075f * wave)
        glowPaint.shader = RadialGradient(
            cx, cy, haloR,
            intArrayOf(haloColor, 0x00218DFA), null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, haloR, glowPaint)

        // No rotation at all: the orb stays upright, and life comes from light instead. A soft highlight
        // travels across the glass once every few seconds, clipped to the orb so it reads as a reflection
        // rather than a moving sticker.
        val save = canvas.save()
        artworkBox.set(cx - side * 0.5f, cy - side * 0.5f, cx + side * 0.5f, cy + side * 0.5f)
        canvas.drawBitmap(art, null, artworkBox, artworkPaint)

        val sweep = ((phase / (Math.PI * 2.0)).toFloat()) // 0..1 over one slow turn of the animator
        val travel = cx - side * 0.9f + sweep * side * 1.8f
        val sweepPaint = glowPaint
        sweepPaint.shader = LinearGradient(
            travel - side * 0.22f, cy - side * 0.55f,
            travel + side * 0.22f, cy + side * 0.55f,
            intArrayOf(0x00FFFFFF, 0x5AFFFFFF, 0x00FFFFFF),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        val orb = Path().apply { addCircle(cx, cy, side * 0.49f, Path.Direction.CW) }
        canvas.clipPath(orb)
        canvas.drawRect(cx - side * 0.5f, cy - side * 0.5f, cx + side * 0.5f, cy + side * 0.5f, sweepPaint)
        canvas.restoreToCount(save)
    }

    /** The live waveform and the alert mark sit on top of the artwork, so both states stay readable. */
    private fun drawStateMark(canvas: Canvas, cx: Float, cy: Float, side: Float) {
        if (alert) {
            symbolPaint.strokeWidth = side * 0.075f
            symbolPaint.style = Paint.Style.STROKE
            canvas.drawLine(cx, cy - side * 0.17f, cx, cy + side * 0.05f, symbolPaint)
            symbolPaint.style = Paint.Style.FILL
            canvas.drawCircle(cx, cy + side * 0.165f, side * 0.044f, symbolPaint)
        } else if (live) {
            symbolPaint.style = Paint.Style.STROKE
            symbolPaint.strokeWidth = side * 0.068f
            val h1 = side * (0.11f + 0.04f * sin((phase * 2f).toDouble()).toFloat())
            val h2 = side * (0.20f + 0.05f * cos((phase * 2.4f).toDouble()).toFloat())
            val h3 = side * (0.12f - 0.04f * sin((phase * 1.8f).toDouble()).toFloat())
            val dx = side * 0.13f
            canvas.drawLine(cx - dx, cy - h1, cx - dx, cy + h1, symbolPaint)
            canvas.drawLine(cx, cy - h2, cx, cy + h2, symbolPaint)
            canvas.drawLine(cx + dx, cy - h3, cx + dx, cy + h3, symbolPaint)
        }
    }

    private fun buildCloudPath(cx: Float, cy: Float, side: Float) {
        cloudPath.reset()
        val turn = (Math.PI / 3.0)
        fun px(angle: Double, r: Double) = (cx + side * r * cos(angle)).toFloat()
        fun py(angle: Double, r: Double) = (cy + side * r * sin(angle)).toFloat()
        for (n in 0 until 6) {
            val a = n * turn + 0.14
            val sx = px(a - turn * 0.45, 0.457)
            val sy = py(a - turn * 0.45, 0.457)
            if (n == 0) cloudPath.moveTo(sx, sy)
            cloudPath.cubicTo(
                px(a - 0.247, 0.555), py(a - 0.247, 0.555),
                px(a + 0.247, 0.555), py(a + 0.247, 0.555),
                px(a + turn * 0.45, 0.457), py(a + turn * 0.45, 0.457),
            )
            cloudPath.quadTo(
                px(a + turn * 0.50, 0.444), py(a + turn * 0.50, 0.444),
                px(a + turn * 0.55, 0.457), py(a + turn * 0.55, 0.457),
            )
        }
        cloudPath.close()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val side = min(w, h) * 0.78f
        val cx = w / 2f
        val cy = h / 2f
        val wave = sin(phase.toDouble()).toFloat()
        val d = resources.displayMetrics.density
        val bobY = wave * 2.8f * d
        val breathScale = if (live) 1.0f + 0.032f * wave else 1.0f + 0.012f * wave

        val rootSave = canvas.save()
        canvas.translate(0f, bobY)
        canvas.scale(breathScale, breathScale, cx, cy)
        val left = cx - side / 2f
        val top = cy - side / 2f

        if (artwork != null) {
            drawArtwork(canvas, cx, cy, side, wave)
            drawStateMark(canvas, cx, cy, side)
            canvas.restoreToCount(rootSave)
            return
        }

        // Soft colored ambient halo beneath the cloud
        val haloColor = when {
            alert -> 0x48D93F41
            live -> 0x480D9488
            else -> 0x45218DFA
        }
        glowPaint.shader = RadialGradient(
            cx, cy + side * 0.08f, side * 0.62f,
            intArrayOf(haloColor, 0x00218DFA), null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy + side * 0.08f, side * 0.62f, glowPaint)

        buildCloudPath(cx, cy, side)

        // Clipped multi-layer iridescent glass cloud fill
        val save = canvas.save()
        canvas.clipPath(cloudPath)

        val baseColors = when {
            alert -> intArrayOf(DalilPalette.SUN_GOLD, DalilPalette.CORAL, DalilPalette.CORAL_DEEP)
            live -> intArrayOf(0xFF4CEBD6.toInt(), DalilPalette.SEA_LIGHT, DalilPalette.SKY_BLUE, DalilPalette.SUN_GOLD)
            else -> intArrayOf(0xFF62D8FF.toInt(), DalilPalette.SKY_BLUE, DalilPalette.SKY_DEEP, 0xFFFCAB70.toInt())
        }
        fillPaint.shader = LinearGradient(left, top, left + side, top + side, baseColors, null, Shader.TileMode.CLAMP)
        canvas.drawRect(left, top, left + side, top + side, fillPaint)

        // Top warm sunlit golden halo (honoring AppIcon zenith)
        fillPaint.shader = RadialGradient(
            left + side * (0.50f + wave * 0.05f), top + side * 0.10f, side * 0.46f,
            intArrayOf(0xB8FFE4AD.toInt(), 0x00FFE4AD), null, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(left, top, left + side, top + side, fillPaint)

        // Moving bright sky-cyan internal bloom
        fillPaint.shader = RadialGradient(
            left + side * (0.28f + wave * 0.10f), top + side * 0.42f, side * 0.50f,
            intArrayOf(if (alert) 0x44FFF2CC else 0xD46BE8FF.toInt(), 0x006BE8FF), null, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(left, top, left + side, top + side, fillPaint)

        // Warm coral-amber sunset shimmer on lower right
        fillPaint.shader = RadialGradient(
            left + side * 0.78f, top + side * 0.86f, side * 0.42f,
            intArrayOf(if (alert) 0xD8F0654A.toInt() else 0x9EF0654A.toInt(), 0x00F0654A), null, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(left, top, left + side, top + side, fillPaint)

        // Glossy top-left white specular highlight
        fillPaint.shader = RadialGradient(
            left + side * (0.31f + wave * 0.03f), top + side * 0.16f, side * 0.21f,
            intArrayOf(0xD8FFFFFF.toInt(), 0x44FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(left, top, left + side, top + side, fillPaint)

        // Subtle lower-right glass caustic
        fillPaint.shader = RadialGradient(
            left + side * 0.79f, top + side * 0.75f, side * 0.13f,
            intArrayOf(0x8EFFFFFF.toInt(), 0x00FFFFFF), null, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(left, top, left + side, top + side, fillPaint)

        // Soft blown-glass frosted inner rim (flush with edge, zero detached ring)
        strokePaint.shader = null
        strokePaint.color = 0x80FFFFFF.toInt()
        strokePaint.strokeWidth = side * 0.085f
        canvas.drawPath(cloudPath, strokePaint)

        strokePaint.color = 0xE6FFFFFF.toInt()
        strokePaint.strokeWidth = side * 0.026f
        canvas.drawPath(cloudPath, strokePaint)

        canvas.restoreToCount(save)

        // Delicate specular sky-glass edge flush on the cloud silhouette
        strokePaint.color = if (alert) 0x3AD93F41 else 0x38218DFA
        strokePaint.strokeWidth = (side * 0.006f).coerceAtLeast(1.2f)
        canvas.drawPath(cloudPath, strokePaint)

        // Foreground icon inside the cloud
        if (alert) {
            symbolPaint.strokeWidth = side * 0.075f
            symbolPaint.style = Paint.Style.STROKE
            canvas.drawLine(cx, cy - side * 0.17f, cx, cy + side * 0.05f, symbolPaint)
            symbolPaint.style = Paint.Style.FILL
            canvas.drawCircle(cx, cy + side * 0.165f, side * 0.044f, symbolPaint)
        } else if (live) {
            // Crisp 3-bar live voice waveform
            symbolPaint.style = Paint.Style.STROKE
            symbolPaint.strokeWidth = side * 0.068f
            val h1 = side * (0.11f + 0.04f * sin((phase * 2f).toDouble()).toFloat())
            val h2 = side * (0.20f + 0.05f * cos((phase * 2.4f).toDouble()).toFloat())
            val h3 = side * (0.12f - 0.04f * sin((phase * 1.8f).toDouble()).toFloat())
            val dx = side * 0.13f
            canvas.drawLine(cx - dx, cy - h1, cx - dx, cy + h1, symbolPaint)
            canvas.drawLine(cx, cy - h2, cx, cy + h2, symbolPaint)
            canvas.drawLine(cx + dx, cy - h3, cx + dx, cy + h3, symbolPaint)
        } else {
            val gliderSize = side * 0.60f
            DalilGliderPainter.draw(canvas, cx - gliderSize / 2f - side * 0.01f, cy - gliderSize / 2f + side * 0.01f, gliderSize, outlined = false)
        }
        canvas.restoreToCount(rootSave)
    }
}
