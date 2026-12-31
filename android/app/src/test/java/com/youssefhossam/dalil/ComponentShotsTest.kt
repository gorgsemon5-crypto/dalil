package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The component sheet: every element the identity work touches, side by side, on the daylight page and on
 * the overlay's dark surface — so a component that only works in one place shows up as a wrong picture
 * instead of a surprise on the phone.
 *
 * Round two, after the first sheet came back flat: real layered shadows, a readable hierarchy (heavy title,
 * quiet description), chips of one height with a visible selected state, a switch in the brand blue, an
 * empty state with the orb and a sentence, and a 56dp button with a pressed state.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComponentShotsTest {

    private val out = File("build/screenshots").apply { mkdirs() }

    private fun ctx(): Context = RuntimeEnvironment.getApplication().apply { setTheme(R.style.Theme_Dalil) }
    private fun c(id: Int): Int = ctx().getColor(id)
    private fun dp(v: Float): Int = (v * ctx().resources.displayMetrics.density).toInt()

    /** Two stacked shadows: a wide soft one and a tight one. Drawn by hand so it renders on the JVM too. */
    private class Shadow(ctx: Context, private val radius: Float) : View(ctx) {
        override fun onDraw(canvas: Canvas) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val box = RectF(0f, 0f, width.toFloat(), height.toFloat())
            p.color = 0x0F0C1E38
            box.inset(-radius * 0.10f, -radius * 0.16f)
            canvas.drawRoundRect(box, radius * 1.25f, radius * 1.25f, p)
            p.color = 0x1A0C1E38
            box.inset(radius * 0.06f, radius * 0.06f)
            canvas.drawRoundRect(box, radius * 1.1f, radius * 1.1f, p)
            p.color = 0x240C1E38
            box.inset(radius * 0.10f, radius * 0.10f)
            canvas.drawRoundRect(box, radius, radius, p)
        }
    }

    /** A card with the shadow under it and the glass on top. */
    private fun card(dark: Boolean = false): LinearLayout {
        val wrap = LinearLayout(ctx()).apply { orientation = LinearLayout.VERTICAL }
        val frame = FrameLayout(ctx()).apply { clipChildren = false; clipToPadding = false }
        frame.addView(Shadow(ctx(), 24f * ctx().resources.displayMetrics.density))
        val inner = LinearLayout(ctx()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18f), dp(16f), dp(18f), dp(16f))
            background = GradientDrawable().apply {
                cornerRadius = 24f * ctx().resources.displayMetrics.density
                setColor(if (dark) 0xF0111E33.toInt() else c(R.color.surface_card))
                setStroke(dp(1f).coerceAtLeast(1), if (dark) 0x33FFFFFF else c(R.color.border_hairline))
            }
        }
        frame.addView(inner)
        wrap.addView(frame)
        return wrap
    }

    private fun title(text: String, dark: Boolean = false) = TextView(ctx()).apply {
        this.text = text
        textSize = 15f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(if (dark) c(R.color.surface_page) else c(R.color.text_primary))
    }

    private fun body(text: String, dark: Boolean = false) = TextView(ctx()).apply {
        this.text = text
        textSize = 13f
        setTextColor(if (dark) c(R.color.brand_primary_soft) else c(R.color.text_secondary))
        setPadding(0, dp(5f), 0, 0)
    }

    private fun pill(text: String, pressed: Boolean = false): TextView {
        // Pressing must darken, never lighten: the deep end of the brand, then the shadow navy.
        val start = if (pressed) c(R.color.brand_primary) else c(R.color.brand_primary)
        val end = if (pressed) c(R.color.text_primary) else c(R.color.brand_primary_strong)
        return TextView(ctx()).apply {
            this.text = text
            textSize = 15f
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(c(R.color.surface_page))
            letterSpacing = 0.01f
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(start, end)).apply {
                cornerRadius = 999f
            }
            layoutParams = LinearLayout.LayoutParams(-1, dp(56f))
        }
    }

    /** One chip height, equal side padding, and a selected state that reads at a glance. */
    private fun chip(text: String, selected: Boolean = false, dark: Boolean = false): TextView = TextView(ctx()).apply {
        this.text = text
        textSize = 13f
        gravity = Gravity.CENTER
        maxLines = 1
        setTypeface(typeface, if (selected) Typeface.BOLD else Typeface.NORMAL)
        setTextColor(
            when {
                dark && selected -> c(R.color.brand_primary_soft)
                dark -> c(R.color.surface_page)
                selected -> c(R.color.brand_primary)
                else -> c(R.color.text_secondary)
            },
        )
        setPadding(dp(16f), 0, dp(16f), 0)
        background = GradientDrawable().apply {
            cornerRadius = 999f
            setColor(
                when {
                    dark && selected -> 0x332A8CFB
                    dark -> 0x1AFFFFFF
                    selected -> 0x1F1D7DFA
                    else -> c(R.color.surface_field)
                },
            )
            setStroke(dp(if (selected) 1.5f else 1f).coerceAtLeast(1), if (selected) c(R.color.brand_accent) else c(R.color.border_hairline))
        }
        minWidth = dp(64f)
        includeFontPadding = false
        layoutParams = LinearLayout.LayoutParams(-2, dp(36f))
    }

    /** The switch, drawn: brand blue when on, so its state is obvious. */
    private class Toggle(ctx: Context, private val on: Boolean) : View(ctx) {
        init { layoutParams = LinearLayout.LayoutParams((46f * ctx.resources.displayMetrics.density).toInt(), (28f * ctx.resources.displayMetrics.density).toInt()) }
        override fun onDraw(canvas: Canvas) {
            val d = resources.displayMetrics.density
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = if (on) context.getColor(R.color.brand_accent) else 0x330C1E38
            canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), height / 2f, height / 2f, p)
            p.color = Color.WHITE
            val r = height * 0.40f
            val cx = if (on) width - r - 4f * d else r + 4f * d
            canvas.drawCircle(cx, height / 2f, r, p)
        }
    }

    private fun titleRow(text: String, dark: Boolean) = title(text, dark)

    private fun row(title: String, on: Boolean, dark: Boolean = false) = LinearLayout(ctx()).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(this@ComponentShotsTest.titleRow(title, dark), LinearLayout.LayoutParams(0, -2, 1f))
        addView(Toggle(ctx(), on))
    }

    /** The empty state: the orb, a sentence, and a hint — not one grey line in a void. */
    private fun emptyState(dark: Boolean = false) = LinearLayout(ctx()).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(18f), dp(26f), dp(18f), dp(26f))
        addView(ImageView(ctx()).apply {
            setImageBitmap(BitmapFactory.decodeResource(ctx().resources, R.drawable.ring_mark).let {
                Bitmap.createScaledBitmap(it, dp(44f), dp(44f), true)
            })
            alpha = if (dark) 0.9f else 1f
        }, LinearLayout.LayoutParams(dp(44f), dp(44f)).apply { bottomMargin = dp(10f) })
        addView(title(if (dark) "مفيش حاجة اتسجلت" else "مفيش حاجة اتسجلت لسه", dark), LinearLayout.LayoutParams(-2, -2))
        addView(body(if (dark) "أول أمر تقوله هيظهر هنا" else "أول أمر تقوله هيظهر هنا، ومعاه نتيجته", dark).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(4f) })
    }

    private fun heading(text: String, dark: Boolean = false) = TextView(ctx()).apply {
        this.text = text
        textSize = 12f
        letterSpacing = 0.06f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(if (dark) c(R.color.brand_primary_soft) else c(R.color.text_muted))
        setPadding(0, dp(20f), 0, dp(8f))
    }

    private fun sheet(dark: Boolean): LinearLayout = LinearLayout(ctx()).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(if (dark) c(R.color.text_primary) else c(R.color.surface_page_top))
        setPadding(dp(20f), dp(16f), dp(20f), dp(24f))

        addView(heading("بطاقة", dark))
        addView(card(dark).apply {
            getChildAt(0).let { frame ->
                (frame as FrameLayout).getChildAt(1).let { inner ->
                    (inner as LinearLayout).addView(title("الذاكرة الطويلة", dark))
                    inner.addView(body("بيفتكر اللي يهمّك بين الجلسات، وبينسى الباقي", dark))
                }
            }
        })

        addView(heading("زر", dark))
        addView(pill("ابدأ التحكم"))
        addView(pill("ابدأ التحكم (مضغوط)", pressed = true).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(56f)).apply { topMargin = dp(10f) }
        })

        addView(heading("شيب", dark))
        addView(LinearLayout(ctx()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(chip("جيميناي فلاش", selected = true, dark = dark))
            addView(chip("دايمًا", dark = dark), LinearLayout.LayoutParams(-2, dp(36f)).apply { marginStart = dp(8f) })
        })

        addView(heading("صف إعداد", dark))
        addView(card(dark).apply {
            getChildAt(0).let { frame ->
                (frame as FrameLayout).getChildAt(1).let { inner ->
                    (inner as LinearLayout).addView(row("صوت الردود", true, dark))
                }
            }
        })

        addView(heading("حالة فاضية", dark))
        addView(card(dark).apply {
            getChildAt(0).let { frame ->
                (frame as FrameLayout).getChildAt(1).let { inner ->
                    (inner as LinearLayout).setPadding(0, 0, 0, 0)
                    inner.addView(emptyState(dark))
                }
            }
        })
    }

    private fun render(view: View, name: String, width: Int = 720) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, width, view.measuredHeight)
        val bitmap = Bitmap.createBitmap(width, view.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
    fun componentsOnTheDaylightPage() = render(sheet(dark = false), "components-light")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun componentsOnTheOverlaySurface() = render(sheet(dark = true), "components-overlay-dark")
}
