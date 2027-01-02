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


/** Configures transparent sunlit edge-to-edge bars with dark status/navigation glyphs. */
/** The active scheme for a context: its uiMode already carries the Appearance choice. */
fun dalilIsDark(context: android.content.Context): Boolean =
    DalilPalette.isDarkNight(context.resources.configuration.uiMode)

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
                val dark = dalilIsDark(activity)
                val flags = if (dark) 0
                else WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                w.insetsController?.setSystemBarsAppearance(flags, flags)
            } catch (_: Throwable) {
            }
        }
    }
}

/** Applies airy blue-navy tinted shadow styling on API 28+ so frosted cards float cleanly on the sky. */
fun View.applySkyElevation(elevationDp: Float, spotTint: Int = 0x330B1020) {
    val d = resources.displayMetrics.density
    elevation = elevationDp * d
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        outlineAmbientShadowColor = 0x160B1020
        outlineSpotShadowColor = spotTint
    }
}

fun dalilCardDrawable(d: Float, radiusDp: Float = 24f, strokeColor: Int = Color.WHITE, fillColor: Int = DalilPalette.CARD_FILL): GradientDrawable =
    GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(lift(fillColor, 1.06f), fillColor)).apply {
        // A surface is not a flat slab: it carries a hair of light on top and settles darker at the
        // bottom, which is the whole difference between a card and a rectangle of colour.
        cornerRadius = radiusDp * d
        setStroke((1f * d).toInt().coerceAtLeast(1), strokeColor)
    }

/** The same colour a little lighter, for the top of a surface. */
private fun lift(color: Int, factor: Float): Int {
    val a = (color ushr 24) and 0xFF
    val r = ((color ushr 16) and 0xFF)
    val g = ((color ushr 8) and 0xFF)
    val b = color and 0xFF
    fun up(v: Int) = (v * factor).toInt().coerceIn(0, 255)
    return (a shl 24) or (up(r) shl 16) or (up(g) shl 8) or up(b)
}

fun dalilFieldDrawable(
    d: Float,
    radiusDp: Float = 16f,
    strokeColor: Int = DalilPalette.LINE,
    fillColor: Int = DalilPalette.FIELD_FILL,
): GradientDrawable =
    GradientDrawable().apply {
        setColor(fillColor)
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
        setStroke((1f * d).toInt().coerceAtLeast(1), 0x1D0B1020)
    }

fun dalilBadgeDrawable(d: Float, hue: DalilPalette.Hue, radiusDp: Float = 11f): GradientDrawable =
    GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(hue.start, hue.end)).apply {
        cornerRadius = radiusDp * d
    }

/**
 * Full-bleed page canvas under every screen,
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
        val topColor = if (calm) DalilPalette.CANVAS else DalilPalette.SUNKEN
        baseShader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(topColor, Color.WHITE, DalilPalette.SURFACE),
            floatArrayOf(0f, 0.56f, 1f),
            Shader.TileMode.CLAMP,
        )
        val mul = if (calm) 0.62f else 1f
        fun alphaColor(rgb: Int, a: Float): Int =
            ((a * mul * 255f).toInt().coerceIn(0, 255) shl 24) or (rgb and 0x00FFFFFF)

        bloomAzure = RadialGradient(
            w * 0.02f, h * (if (calm) 0.02f else 0.14f), r * 0.90f,
            intArrayOf(alphaColor(0x5FCFA8, 0.46f), 0x0006B6D4),
            null, Shader.TileMode.CLAMP,
        )
        bloomSun = RadialGradient(
            w * 0.58f, h * (if (calm) -0.02f else 0.04f), r * 0.68f,
            intArrayOf(alphaColor(DalilPalette.BRASS_SOFT, 0.68f), 0x00E4D3B4),
            null, Shader.TileMode.CLAMP,
        )
        bloomCyan = RadialGradient(
            w * 0.08f, h * (if (calm) 0.32f else 0.46f), r * 0.76f,
            intArrayOf(alphaColor(0x5FCFA8, 0.40f), 0x0006B6D4),
            null, Shader.TileMode.CLAMP,
        )
        bloomCoral = RadialGradient(
            w * 0.96f, h * (if (calm) 0.24f else 0.38f), r * 0.66f,
            intArrayOf(alphaColor(0xE4D3B4, 0.42f), 0x00E4D3B4),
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

/** Dalil AI motion: one soft entrance for cards/sheets (fade + rise + settle), respects reduced motion via animator duration scale. */
fun View.dalilEnter(delayMs: Long = 0L) {
    val rise = 18f * resources.displayMetrics.density
    alpha = 0f; translationY = rise
    animate().alpha(1f).translationY(0f).setStartDelay(delayMs).setDuration(320L)
        .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
}
/**
 * Press feedback: the tap answers under the finger.
 *
 * The shrink itself belongs to [Motion.installPress], which every pressable view in the tree gets once;
 * this keeps the haptic and stays the call site a button makes when it is pressed.
 */
fun View.dalilPressFeedback() {
    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
}
/** Stagger a container's children in, top to bottom — used when a page first shows. */
fun android.view.ViewGroup.dalilEnterChildren(staggerMs: Long = 45L) {
    for (i in 0 until childCount) {
        val c = getChildAt(i)
        if (c.visibility == View.VISIBLE) c.dalilEnter(i * staggerMs)
    }
}
