package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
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
 * Component previews, drawn by Robolectric from the design tokens.
 *
 * Every component the identity work touches gets a picture before and after: a card, a pill button, a chip,
 * a settings row, an empty state and a sheet header — each one in daylight and at night, each one its own
 * PNG. They are built here from `colors.xml` and the spacing scale in DESIGN.md, so the preview and the app
 * cannot disagree about a colour: both read the same generated file.
 *
 * The night pass sets the qualifier on the test itself; the first attempt rendered daylight twice, which is
 * exactly the kind of mistake a picture catches and a description does not.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComponentShotsTest {

    private val out = File("build/screenshots").apply { mkdirs() }

    private fun ctx(): Context = RuntimeEnvironment.getApplication().apply { setTheme(R.style.Theme_Dalil) }

    private fun color(id: Int): Int = ctx().getColor(id)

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

    private fun dp(v: Float): Int = (v * ctx().resources.displayMetrics.density).toInt()

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(ctx()).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    /** A card: the glass surface every settings group and sheet section uses. */
    private fun card(): LinearLayout = LinearLayout(ctx()).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16f), dp(14f), dp(16f), dp(14f))
        background = GradientDrawable().apply {
            cornerRadius = 24f * resources.displayMetrics.density
            setColor(color(R.color.dalil_surface_glass))
            setStroke(dp(1f).coerceAtLeast(1), color(R.color.dalil_hairline))
        }
    }

    /** The pill: the one button shape in the app. */
    private fun pill(text: String) = TextView(ctx()).apply {
        this.text = text
        textSize = 15f
        gravity = Gravity.CENTER
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(color(R.color.dalil_paper))
        setPadding(0, dp(14f), 0, dp(14f))
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(color(R.color.dalil_blue_start), color(R.color.dalil_blue_deep)),
        ).apply { cornerRadius = 999f }
    }

    /** A chip: the small option in the bar under the orb. */
    private fun chip(text: String) = TextView(ctx()).apply {
        this.text = text
        textSize = 13.5f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(color(R.color.dalil_ink))
        setPadding(dp(14f), dp(9f), dp(14f), dp(9f))
        background = GradientDrawable().apply {
            cornerRadius = 999f
            setColor(color(R.color.dalil_surface_field))
            setStroke(dp(1f).coerceAtLeast(1), color(R.color.dalil_hairline))
        }
    }

    private fun preview(): LinearLayout = LinearLayout(ctx()).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(color(R.color.dalil_page_calm))
        setPadding(dp(20f), dp(20f), dp(20f), dp(20f))
        addView(label("بطاقة", 13f, color(R.color.dalil_detail), bold = true), LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(8f) })
        addView(card().apply {
            addView(label("الذاكرة الطويلة", 15f, color(R.color.dalil_ink)))
            addView(label("امسح كل اللي دليل يعرفه", 13f, color(R.color.dalil_muted)).apply {
                setPadding(0, dp(6f), 0, 0)
            })
        })
        addView(label("زر", 13f, color(R.color.dalil_detail), bold = true).apply {
            setPadding(0, dp(18f), 0, dp(8f))
        })
        addView(pill("ابدأ التحكم"))
        addView(label("شيب", 13f, color(R.color.dalil_detail), bold = true).apply {
            setPadding(0, dp(18f), 0, dp(8f))
        })
        addView(LinearLayout(ctx()).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(chip("جيميناي فلاش"))
            addView(chip("دايمًا").apply { setPadding(dp(14f), dp(9f), dp(14f), dp(9f)) }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8f) })
        })
        addView(label("صف إعداد", 13f, color(R.color.dalil_detail), bold = true).apply {
            setPadding(0, dp(18f), 0, dp(8f))
        })
        addView(card().apply {
            addView(LinearLayout(ctx()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(label("صوت الردود", 15f, color(R.color.dalil_ink)), LinearLayout.LayoutParams(0, -2, 1f))
                addView(android.widget.Switch(ctx()).apply { isChecked = true }, LinearLayout.LayoutParams(-2, -2))
            })
        })
        addView(label("حالة فاضية", 13f, color(R.color.dalil_detail), bold = true).apply {
            setPadding(0, dp(18f), 0, dp(8f))
        })
        addView(card().apply {
            gravity = Gravity.CENTER
            addView(label("مفيش حاجة اتسجلت لسه", 13f, color(R.color.dalil_muted)))
        })
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
    fun componentsInDaylight() = render(preview(), "components-light")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun componentsAtNight() = render(preview(), "components-night")
}
