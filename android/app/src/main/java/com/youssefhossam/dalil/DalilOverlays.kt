package com.youssefhossam.dalil

import android.app.Activity
import android.content.Context
import android.content.DialogInterface
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsAnimationCompat
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The sheet and the dialog, built here instead of the platform's AlertDialog and
 * BottomSheetDialog so their motion is the owner's. Every number below comes from
 * motion-sheets.md; changing one without changing that file is a bug.
 *
 * Neither is a system window: both are views laid over the activity's content, which is why the page
 * behind them stays visible (the scrim never reaches 100%) and why there is no white flash between
 * the page and the surface.
 */
object DalilMotion {
    /** The open curves. The close curves are shorter and never bounce. */
    val easeOut = PathInterpolator(0f, 0f, 0.2f, 1f)
    val easeIn = PathInterpolator(0.4f, 0f, 1f, 1f)

    /**
     * Runs a spring from [from] to [to] on the frame clock: stiffness in 1/s^2, [dampingRatio] 0.86
     * for the sheet, so it settles on the first swing. Returns a canceller.
     */
    fun spring(
        from: Float,
        to: Float,
        stiffness: Float = 360f,
        dampingRatio: Float = 0.86f,
        onFrame: (Float) -> Unit,
        onEnd: () -> Unit = {},
    ): Runnable {
        var x = from
        var v = 0f
        var last = 0L
        var cancelled = false
        val drag = 2f * dampingRatio * sqrt(stiffness)
        val body = object : Runnable {
            override fun run() {
                if (cancelled) return
                val now = System.nanoTime()
                if (last == 0L) last = now
                var dt = (now - last) / 1_000_000_000f
                last = now
                if (dt > 0.05f) dt = 0.05f
                var t = 0f
                while (t < dt) {
                    val step = minOf(dt - t, 0.004f)
                    val a = -stiffness * (x - to) - drag * v
                    v += a * step
                    x += v * step
                    t += step
                }
                onFrame(x)
                if (abs(x - to) < 0.5f && abs(v) < 8f) {
                    onFrame(to)
                    onEnd()
                    return
                }
                Choreographer.getInstance().postFrameCallback { run() }
            }
        }
        Choreographer.getInstance().postFrameCallback { body.run() }
        return Runnable { cancelled = true }
    }
}

/** Anything the overlay stack can close with the back gesture. */
interface DalilOverlayHost {
    fun closeWithMotion(): Boolean
}

/** The overlays on screen, newest last, so back closes the top one. */
object DalilOverlays {
    private val stack = ArrayList<DalilOverlayHost>()

    fun register(host: DalilOverlayHost) {
        if (!stack.contains(host)) stack.add(host)
    }

    fun unregister(host: DalilOverlayHost) {
        stack.remove(host)
    }

    /** Closes the newest overlay; false when there is none, so the caller can fall through. */
    fun dismissTop(): Boolean {
        val top = stack.lastOrNull() ?: return false
        return top.closeWithMotion()
    }

    fun anyShowing(): Boolean = stack.isNotEmpty()
}

private fun dp(activity: Activity, value: Float): Int =
    (value * activity.resources.displayMetrics.density).roundToInt()

// ============================== SHEET ==============================

/**
 * The bottom sheet: a 24dp top-corner panel that rises on a spring, the scrim darkening with it, a
 * 20dp shadow band above the edge, a 1dp copper lip and a 36x4 handle. Drag down past 30% of its
 * height, or flick it faster than 0.6dp/ms, and it leaves on the 240ms close curve.
 *
 * The panel is as tall as its content and no taller than 85% of the screen; past that the body
 * scrolls inside it.
 */
class DalilSheet(private val activity: Activity, private val light: Boolean = false) : DalilOverlayHost {

    /** Called after the sheet has left the screen. */
    var onDismiss: (() -> Unit)? = null

    var isShowing = false
        private set

    private val root: FrameLayout = FrameLayout(activity)
    private val scrim: View = View(activity)
    private val wrap: LinearLayout = LinearLayout(activity)
    private val panel: LinearLayout = LinearLayout(activity)
    private val content = FrameLayout(activity)
    private val scroller = CappedScroll(activity)
    private val band: View = View(activity)
    private var cancelSpring: Runnable? = null
    private var closing = false
    /** The phone's own bottom bar, so the sheet never rests on it. */
    private var barBottom = 0
    private var backCallback: Any? = null

    init {
        root.layoutParams = ViewGroup.LayoutParams(-1, -1)
        root.isClickable = true
        scrim.setBackgroundColor(Color.BLACK)
        scrim.alpha = 0f
        scrim.setOnClickListener { dismiss() }
        root.addView(scrim, FrameLayout.LayoutParams(-1, -1))

        wrap.orientation = LinearLayout.VERTICAL
        wrap.gravity = Gravity.BOTTOM
        // The shadow band: 20dp above the panel's top edge and nothing else. No box shadow, no
        // border around the sheet.
        band.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x00000000, 0x70000000))
        // The shadow lifts faster than the panel: while the sheet rises the band stretches 1.5x
        // vertically and fades in, which is what makes the rise read as a lift.
        band.pivotY = 0f
        band.scaleY = 1.5f
        band.alpha = 0.35f
        wrap.addView(band, LinearLayout.LayoutParams(-1, dp(activity, 20f)))

        panel.orientation = LinearLayout.VERTICAL
        // The dark panel is the sheet's own surface; a caller whose content is already a cream
        // surface (the model sheet) asks for the light one, and keeps the same chrome either way.
        panel.background = if (light) {
            GradientDrawable().apply {
                cornerRadii = floatArrayOf(
                    dp(activity, 24f).toFloat(), dp(activity, 24f).toFloat(),
                    dp(activity, 24f).toFloat(), dp(activity, 24f).toFloat(),
                    0f, 0f, 0f, 0f)
                setColor(0xFFFEFEFE.toInt())
            }
        } else {
            SheetSurface(dp(activity, 24f).toFloat(), dp(activity, 160f).toFloat())
        }
        panel.elevation = dp(activity, 16f).toFloat()
        panel.isClickable = true

        // The lip: 1dp of the brand at 22%, inset 26dp from both sides.
        panel.addView(View(activity).apply { setBackgroundColor(0x38177E70) },
            LinearLayout.LayoutParams(-1, dp(activity, 1f)).apply {
                marginStart = dp(activity, 26f)
                marginEnd = dp(activity, 26f)
            })
        // The handle: 36x4, ink at 20%, 12dp below the top edge.
        panel.addView(View(activity).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(activity, 2f).toFloat()
                setColor(0x330B1020)
            }
        }, LinearLayout.LayoutParams(dp(activity, 36f), dp(activity, 4f)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(activity, 12f)
        })

        scroller.cap = (activity.resources.displayMetrics.heightPixels * 0.85f).toInt()
        scroller.isFillViewport = false
        scroller.addView(content, FrameLayout.LayoutParams(-1, -2))
        panel.addView(scroller, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(activity, 8f)
            bottomMargin = dp(activity, 8f)
        })
        wrap.addView(panel, LinearLayout.LayoutParams(-1, -2))
        root.addView(wrap, FrameLayout.LayoutParams(-1, -1))
        // The keyboard is a guideline, not a jump: the overlay pads itself by the ime inset and the
        // animation callback keeps that padding in step with the keyboard's own animation.
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            // The sheet stops above the phone's own navigation bar, with air under it: the last row of
            // a sheet sitting on the system buttons is a way to leave the app by accident.
            barBottom = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            ).bottom
            val bottom = maxOf(ime, barBottom + dp(activity, 10f))
            if (v.paddingBottom != bottom) v.setPadding(0, 0, 0, bottom)
            insets
        }
        ViewCompat.setWindowInsetsAnimationCallback(root,
            object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                override fun onProgress(insets: WindowInsetsCompat, running: MutableList<WindowInsetsAnimationCompat>): WindowInsetsCompat {
                    val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                    root.setPadding(0, 0, 0, maxOf(ime, barBottom + dp(activity, 10f)))
                    return insets
                }
            })
        dragToDismiss()
    }

    /** The sheet's body. */
    fun setContentView(view: View) {
        content.removeAllViews()
        content.addView(view, FrameLayout.LayoutParams(-1, -2))
    }

    fun show() {
        if (isShowing) return
        val host = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        isShowing = true
        closing = false
        DalilOverlays.register(this)
        host.addView(root, ViewGroup.LayoutParams(-1, -1))
        root.post {
            if (Build.VERSION.SDK_INT >= 33) registerBack()
            val h = panel.height.toFloat().coerceAtLeast(1f)
            wrap.translationY = h
            cancelSpring?.run()
            // The scrim and the panel move together, never the scrim first.
            scrim.animate().alpha(0.46f).setDuration(200).setInterpolator(DalilMotion.easeOut).start()
            cancelSpring = DalilMotion.spring(from = h, to = 0f, onFrame = { y ->
                wrap.translationY = y
                val progress = (1f - (y / h)).coerceIn(0f, 1f)
                band.scaleY = 1f + 0.5f * (1f - progress)
                band.alpha = 0.35f + 0.65f * progress
            })
        }
    }

    /** The close: 240ms in, the scrim going back to nothing over the same time. */
    fun dismiss() {
        if (!isShowing || closing) return
        closing = true
        cancelSpring?.run()
        unregisterBack()
        if (keyboardIsUp()) {
            // The dialog must not close while the keyboard is still sliding down: wait out the
            // keyboard's own ~300ms and only then run the close.
            hideKeyboard()
            root.postDelayed({ closeNow() }, 350)
            return
        }
        closeNow()
    }

    private fun keyboardIsUp(): Boolean =
        ViewCompat.getRootWindowInsets(root)?.isVisible(WindowInsetsCompat.Type.ime()) == true

    private fun hideKeyboard() {
        val imm = activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(root.windowToken, 0)
    }

    private fun closeNow() {
        if (!isShowing) return
        val h = wrap.height.toFloat().coerceAtLeast(1f)
        val start = wrap.translationY
        val scrimStart = scrim.alpha
        val anim = android.animation.ValueAnimator.ofFloat(0f, 1f)
        anim.duration = 240
        anim.interpolator = DalilMotion.easeIn
        anim.addUpdateListener { a ->
            val t = a.animatedValue as Float
            wrap.translationY = start + (h - start) * t
            scrim.alpha = scrimStart * (1f - t)
        }
        anim.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) = finish()
        })
        anim.start()
    }

    override fun closeWithMotion(): Boolean {
        if (!isShowing) return false
        dismiss()
        return true
    }

    private fun finish() {
        if (!isShowing) return
        isShowing = false
        DalilOverlays.unregister(this)
        (root.parent as? ViewGroup)?.removeView(root)
        onDismiss?.invoke()
    }

    private fun registerBack() {
        if (Build.VERSION.SDK_INT < 33) return
        val cb = android.window.OnBackInvokedCallback { dismiss() }
        activity.onBackInvokedDispatcher.registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
        backCallback = cb
    }

    private fun unregisterBack() {
        if (Build.VERSION.SDK_INT < 33) return
        (backCallback as? android.window.OnBackInvokedCallback)?.let {
            activity.onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it)
        }
        backCallback = null
    }

    /** Dragging the panel: it follows the finger, and decides on release. */
    private fun dragToDismiss() {
        var downY = 0f
        var dragging = false
        var tracker: VelocityTracker? = null
        panel.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = ev.rawY
                    dragging = false
                    tracker?.recycle()
                    tracker = VelocityTracker.obtain().also { it.addMovement(ev) }
                    cancelSpring?.run()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(ev)
                    val dy = ev.rawY - downY
                    if (!dragging && abs(dy) > dp(activity, 4f)) dragging = true
                    if (dragging) {
                        wrap.translationY = dy.coerceAtLeast(0f)
                        val base = 0.46f
                        scrim.alpha = (base * (1f - wrap.translationY /
                            panel.height.toFloat().coerceAtLeast(1f))).coerceIn(0f, base)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tracker?.addMovement(ev)
                    tracker?.computeCurrentVelocity(1000)
                    val velocity = (tracker?.yVelocity ?: 0f) / 1000f
                    val dy = wrap.translationY
                    val past = dy > panel.height * 0.30f
                    if (dragging && (past || velocity > 0.6f)) {
                        dismiss()
                    } else {
                        val from = wrap.translationY
                        cancelSpring = DalilMotion.spring(from = from, to = 0f,
                            onFrame = { y -> wrap.translationY = y })
                        scrim.animate().alpha(0.46f).setDuration(120).start()
                    }
                    tracker?.recycle(); tracker = null
                    true
                }
                else -> false
            }
        }
    }
}

/** A ScrollView that is as tall as its content until [cap], then stops growing and scrolls. */
private class CappedScroll(context: Context) : ScrollView(context) {
    var cap: Int = Int.MAX_VALUE

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST))
    }
}

/** The panel's surface: top corners rounded, the copper-to-espresso fade over the first 160dp. */
private class SheetSurface(private val corner: Float, private val fade: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        paint.shader = LinearGradient(
            0f, b.top.toFloat(), 0f, b.top + fade,
            0xFF101010.toInt(), 0xFF101010.toInt(), Shader.TileMode.CLAMP,
        )
        path.reset()
        rect.set(b)
        path.addRoundRect(rect, floatArrayOf(corner, corner, corner, corner, 0f, 0f, 0f, 0f), Path.Direction.CW)
        canvas.drawPath(path, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
}

// ============================== DIALOG ==============================

/**
 * The dialog: min(screen - 48dp, 320dp) wide, 20dp corners and padding on the cream surface, a 7dp
 * copper dot at the start of the title, one action in a copper pill at the end of the row. It opens
 * on scale 0.96 -> 1 with a fade over 180ms; it closes on a 140ms fade with no scale, because
 * scaling out reads as a shudder.
 */
class DalilDialogView(private val activity: Activity) : DalilOverlayHost {

    var onDismiss: (() -> Unit)? = null
    var isShowing = false
        private set

    private val root = FrameLayout(activity)
    private val scrim = View(activity)
    private val card = LinearLayout(activity)
    private val header = LinearLayout(activity)
    private val titleView = TextView(activity)
    private val messageView = TextView(activity)
    private val body = LinearLayout(activity)
    private val actions = LinearLayout(activity)
    private var closing = false
    private var backCallback: Any? = null
    private var outsideCloses = true

    init {
        root.isClickable = true
        scrim.setBackgroundColor(Color.BLACK)
        scrim.alpha = 0f
        scrim.setOnClickListener { if (outsideCloses) dismiss() }
        root.addView(scrim, FrameLayout.LayoutParams(-1, -1))

        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(activity, 20f), dp(activity, 20f), dp(activity, 20f), dp(activity, 20f))
        card.background = GradientDrawable().apply {
            cornerRadius = dp(activity, 20f).toFloat()
            setColor(0xFFFEFEFE.toInt())
        }
        card.elevation = dp(activity, 12f).toFloat()

        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        titleView.setTextColor(DalilPalette.INK)
        titleView.textSize = DalilType.TITLE
        titleView.setTypeface(titleView.typeface, Typeface.BOLD)
        // A dot means one thing in this app: a live state. The title carries no decoration.
        header.addView(titleView, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(header, LinearLayout.LayoutParams(-1, -2))

        messageView.setTextColor(0xFF494949.toInt())
        messageView.textSize = DalilType.BODY
        messageView.setLineSpacing(dp(activity, 6f).toFloat(), 1f)
        messageView.setLineSpacing(0f, 1.25f)
        card.addView(messageView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(activity, 10f) })

        body.orientation = LinearLayout.VERTICAL
        card.addView(body, LinearLayout.LayoutParams(-1, -2))

        actions.orientation = LinearLayout.VERTICAL
        // Right of the row in a right-to-left layout is the start edge.
        actions.gravity = Gravity.START
        card.addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(activity, 18f) })

        root.addView(card, FrameLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER })
        placeCard()
        // The keyboard is a guideline: the card pads itself by the ime inset and follows the
        // keyboard's animation instead of jumping when it appears.
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            if (v.paddingBottom != ime) v.setPadding(0, 0, 0, ime)
            insets
        }
        ViewCompat.setWindowInsetsAnimationCallback(root,
            object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                override fun onProgress(insets: WindowInsetsCompat, running: MutableList<WindowInsetsAnimationCompat>): WindowInsetsCompat {
                    root.setPadding(0, 0, 0, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom)
                    return insets
                }
            })
    }

    private fun cardWidth(): Int {
        val screen = activity.resources.displayMetrics.widthPixels
        return minOf(screen - dp(activity, 48f), dp(activity, 320f))
    }

    private fun placeCard() {
        val width = cardWidth()
        (card.layoutParams as FrameLayout.LayoutParams).width = width
        card.requestLayout()
    }

    /** A dialog that must be answered keeps the scrim inert. */
    fun setOutsideTouchable(closes: Boolean) {
        outsideCloses = closes
    }

    fun setTitle(text: CharSequence?) {
        titleView.text = text
        header.visibility = if (text.isNullOrBlank()) View.GONE else View.VISIBLE
    }

    fun setMessage(text: CharSequence?) {
        // A bulleted line wraps under its first letter, not under the mark: a hanging indent, so the
        // second line never runs into the dot.
        val indent = dp(activity, 24f)
        messageView.text = when {
            text == null -> null
            text.contains('•') -> android.text.SpannableString(text).apply {
                // The span has to cover the whole item, wrapped lines included, or the second line
                // falls back to the page margin and runs into the mark.
                var lineStart = 0
                while (lineStart <= length) {
                    val lineEnd = indexOf('\n', lineStart).let { if (it < 0) length else it }
                    if (lineStart < lineEnd && this[lineStart] == '•') {
                        var itemEnd = lineEnd
                        while (itemEnd < length) {
                            val nextStart = itemEnd + 1
                            if (nextStart >= length) { itemEnd = length; break }
                            val nextEnd = indexOf('\n', nextStart).let { if (it < 0) length else it }
                            if (nextStart < nextEnd && this[nextStart] == '•') break
                            itemEnd = nextEnd
                        }
                        setSpan(
                            android.text.style.LeadingMarginSpan.Standard(0, indent),
                            lineStart, itemEnd, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
                        )
                    }
                    lineStart = lineEnd + 1
                }
            }
            else -> text
        }
        messageView.visibility = if (text.isNullOrBlank()) View.GONE else View.VISIBLE
    }

    fun addBody(view: View) {
        (view.parent as? ViewGroup)?.removeView(view)
        body.addView(view, LinearLayout.LayoutParams(-1, -2))
    }

    /**
     * The action row: one action in the copper pill at the end, the muted text buttons above it,
     * one per line. Nothing is ever set beside the pill, so no Arabic label is cut and nothing
     * leaves the card, however long the words are.
     */
    /**
     * One button system for every dialog and sheet:
     *  - primary  : the brand pill, always the last thing in the card
     *  - secondary: the brand colour as plain text, no fill
     *  - cancel   : the muted colour as plain text, lighter than the secondary
     */
    fun setActions(
        secondary: Pair<CharSequence, (() -> Unit)?>?,
        action: Pair<CharSequence, (() -> Unit)?>?,
        cancel: Pair<CharSequence, (() -> Unit)?>? = null,
    ) {
        actions.removeAllViews()
        actions.gravity = Gravity.START
        val inner = cardWidth() - dp(activity, 40f)
        secondary?.let { (label, onClick) ->
            actions.addView(textButton(label, onClick, primary = true), LinearLayout.LayoutParams(-2, -2))
        }
        cancel?.let { (label, onClick) ->
            actions.addView(textButton(label, onClick, primary = false), LinearLayout.LayoutParams(-2, -2))
        }
        if (action != null) {
            val (label, onClick) = action
            actions.addView(pill(label, onClick, inner), LinearLayout.LayoutParams(-2, dp(activity, 50f)).apply {
                topMargin = if (secondary == null && cancel == null) 0 else dp(activity, 12f)
            })
        }
    }

    private fun textButton(label: CharSequence, onClick: (() -> Unit)?, primary: Boolean) = TextView(activity).apply {
        text = label
        textSize = DalilType.LABEL
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setTypeface(typeface, if (primary) Typeface.BOLD else Typeface.NORMAL)
        setTextColor(if (primary) DalilPalette.BRAND else DalilPalette.MUTED)
        setPadding(dp(activity, 4f), dp(activity, 10f), dp(activity, 4f), dp(activity, 10f))
        setOnClickListener {
            onClick?.invoke()
            dismiss()
        }
    }

    /** The copper pill: at least 88dp, wider when the words need it, never wider than the card. */
    private fun pill(label: CharSequence, onClick: (() -> Unit)?, maxWidth: Int) = TextView(activity).apply {
        text = label
        textSize = DalilType.LABEL
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        gravity = Gravity.CENTER
        includeFontPadding = false
        setTextColor(android.graphics.Color.WHITE)
        setTypeface(typeface, Typeface.BOLD)
        minWidth = dp(activity, 120f)
        this.maxWidth = maxWidth
        setPadding(dp(activity, 20f), 0, dp(activity, 20f), 0)
        background = GradientDrawable().apply {
            cornerRadius = dp(activity, 999f).toFloat()
            setColor(DalilPalette.BRAND)
        }
        setOnClickListener {
            onClick?.invoke()
            dismiss()
        }
    }

    fun show() {
        if (isShowing) return
        val host = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        isShowing = true
        closing = false
        placeCard()
        DalilOverlays.register(this)
        host.addView(root, ViewGroup.LayoutParams(-1, -1))
        root.post {
            if (Build.VERSION.SDK_INT >= 33) registerBack()
            card.scaleX = 0.96f
            card.scaleY = 0.96f
            card.alpha = 0f
            card.animate().scaleX(1f).scaleY(1f).alpha(1f)
                .setDuration(180).setInterpolator(DalilMotion.easeOut).start()
            scrim.animate().alpha(0.52f).setDuration(160).setInterpolator(DalilMotion.easeOut).start()
        }
    }

    fun dismiss() {
        if (!isShowing || closing) return
        closing = true
        unregisterBack()
        if (keyboardIsUp()) {
            // Close only once the keyboard has finished leaving, so the card does not fade while the
            // window is still sliding.
            hideKeyboard()
            root.postDelayed({ fadeOut() }, 350)
            return
        }
        fadeOut()
    }

    private fun fadeOut() {
        if (!isShowing) return
        card.animate().alpha(0f).setDuration(140).start()
        scrim.animate().alpha(0f).setDuration(140).start()
        root.postDelayed({ finish() }, 150)
    }

    private fun keyboardIsUp(): Boolean =
        ViewCompat.getRootWindowInsets(root)?.isVisible(WindowInsetsCompat.Type.ime()) == true

    private fun hideKeyboard() {
        val imm = activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(root.windowToken, 0)
    }

    override fun closeWithMotion(): Boolean {
        if (!isShowing) return false
        dismiss()
        return true
    }

    private fun finish() {
        if (!isShowing) return
        isShowing = false
        DalilOverlays.unregister(this)
        (root.parent as? ViewGroup)?.removeView(root)
        onDismiss?.invoke()
    }

    private fun registerBack() {
        if (Build.VERSION.SDK_INT < 33) return
        val cb = android.window.OnBackInvokedCallback { dismiss() }
        activity.onBackInvokedDispatcher.registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
        backCallback = cb
    }

    private fun unregisterBack() {
        if (Build.VERSION.SDK_INT < 33) return
        (backCallback as? android.window.OnBackInvokedCallback)?.let {
            activity.onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it)
        }
        backCallback = null
    }
}

/**
 * Stands in for AlertDialog.Builder, with the same shape, so every call site keeps reading the same
 * way while the drawing and the motion come from the identity.
 */
class DalilAlert(private val activity: Activity) : DialogInterface {

    private var title: CharSequence? = null
    private var message: CharSequence? = null
    private var custom: View? = null
    private var choices: List<CharSequence>? = null
    private var checked = -1
    private var choiceListener: DialogInterface.OnClickListener? = null
    private var positive: Pair<CharSequence, DialogInterface.OnClickListener?>? = null
    private var negative: Pair<CharSequence, DialogInterface.OnClickListener?>? = null
    private var neutral: Pair<CharSequence, DialogInterface.OnClickListener?>? = null
    private var dismissListener: DialogInterface.OnDismissListener? = null
    private var cancelable = true
    private var view: DalilDialogView? = null

    val isShowing: Boolean get() = view?.isShowing == true

    fun setTitle(res: Int) = apply { title = activity.getString(res) }
    fun setTitle(text: CharSequence?) = apply { title = text }
    fun setMessage(res: Int) = apply { message = activity.getString(res) }
    fun setMessage(text: CharSequence?) = apply { message = text }
    fun setView(v: View) = apply { custom = v }
    fun setCancelable(cancel: Boolean) = apply { cancelable = cancel }

    fun setPositiveButton(res: Int, l: DialogInterface.OnClickListener?) =
        setPositiveButton(activity.getString(res), l)
    fun setPositiveButton(text: CharSequence, l: DialogInterface.OnClickListener?) = apply { positive = text to l }
    fun setNegativeButton(res: Int, l: DialogInterface.OnClickListener?) =
        setNegativeButton(activity.getString(res), l)
    fun setNegativeButton(text: CharSequence, l: DialogInterface.OnClickListener?) = apply { negative = text to l }
    fun setNeutralButton(res: Int, l: DialogInterface.OnClickListener?) =
        setNeutralButton(activity.getString(res), l)
    fun setNeutralButton(text: CharSequence, l: DialogInterface.OnClickListener?) = apply { neutral = text to l }

    fun setOnDismissListener(l: DialogInterface.OnDismissListener?) = apply { dismissListener = l }

    fun setSingleChoiceItems(items: Array<out CharSequence>, checkedItem: Int, l: DialogInterface.OnClickListener?) = apply {
        choices = items.toList()
        checked = checkedItem
        choiceListener = l
    }

    /** Kept so a call site that builds and then shows later reads the same as before. */
    fun create(): DalilAlert = this

    fun show(): DalilAlert {
        val v = DalilDialogView(activity)
        view = v
        v.onDismiss = { dismissListener?.onDismiss(this) }
        v.setTitle(title)
        v.setMessage(message)
        custom?.let { v.addBody(it) }
        choices?.let { items ->
            val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            items.forEachIndexed { i, label ->
                // Each row carries its own dot: copper for the chosen one, a hairline for the rest.
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(activity, 4f), dp(activity, 11f), dp(activity, 4f), dp(activity, 11f))
                    isClickable = true
                    setOnClickListener {
                        choiceListener?.onClick(this@DalilAlert, i)
                        dismiss()
                    }
                }
                row.addView(TextView(activity).apply {
                    text = label
                    textSize = DalilType.BODY
                    setTextColor(DalilPalette.INK)
                }, LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(View(activity).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(if (i == checked) DalilPalette.BRASS else 0x1F0B1020)
                    }
                }, LinearLayout.LayoutParams(dp(activity, 9f), dp(activity, 9f)).apply {
                    marginStart = dp(activity, 10f)
                })
                list.addView(row, LinearLayout.LayoutParams(-1, -2))
            }
            v.addBody(list)
        }
        if (!cancelable) v.setOutsideTouchable(false)
        val secondary: Pair<CharSequence, (() -> Unit)?>? = neutral?.let { (label, l) ->
            label to { l?.onClick(this, DialogInterface.BUTTON_NEUTRAL) }
        }
        val cancel: Pair<CharSequence, (() -> Unit)?>? = negative?.let { (label, l) ->
            label to { l?.onClick(this, DialogInterface.BUTTON_NEGATIVE) }
        }
        val action: Pair<CharSequence, (() -> Unit)?>? = positive?.let { (label, l) ->
            label to { l?.onClick(this, DialogInterface.BUTTON_POSITIVE) }
        } ?: if (secondary == null && cancel == null) {
            activity.getString(android.R.string.ok) to null
        } else {
            null
        }
        v.setActions(secondary, action, cancel)
        v.show()
        return this
    }

    override fun dismiss() {
        view?.dismiss()
    }

    override fun cancel() {
        view?.dismiss()
    }
}
