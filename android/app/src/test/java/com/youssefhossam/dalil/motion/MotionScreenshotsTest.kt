package com.youssefhossam.dalil.motion

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Photographs the motion library at fixed points in each movement.
 *
 * A movement is a pure function of progress ([MotionSpec.apply]), so these tests do not wait for
 * anything: they ask for the frame at 0, half-way and the end and capture what a person would see. That
 * is the only honest way to review motion in a pull request, where nobody can see a tween run.
 *
 * Run with: ./gradlew :app:testDebugUnitTest --tests '*MotionScreenshotsTest*' -Proborazzi.test.record=true
 * The PNGs land in app/build/outputs/roborazzi/.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MotionScreenshotsTest {

    private val context get() = RuntimeEnvironment.getApplication()

    /** A page-coloured frame the size of a phone screen, with [content] sitting in the middle. */
    private fun stage(content: View, heightPx: Int = 420): FrameLayout {
        val frame = FrameLayout(context)
        frame.setBackgroundColor(0xFFE2F2FF.toInt())
        frame.addView(content, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        layout(frame, 411, heightPx)
        return frame
    }

    /** A card in the app's own colours, so the screenshots read as Dalil rather than as a test fixture. */
    private fun card(label: String, widthDp: Int = 300): TextView {
        val view = TextView(context)
        view.text = label
        view.setTextColor(0xFF0C1E38.toInt())
        view.textSize = 16f
        view.gravity = Gravity.CENTER_VERTICAL
        view.setPadding(48, 40, 48, 40)
        val bg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFFF4FAFF.toInt(), 0xFFD6ECFF.toInt()),
        )
        bg.cornerRadius = 44f
        bg.setStroke(3, 0xFFBBDCFB.toInt())
        view.background = bg
        view.elevation = 12f
        return view
    }

    private fun column(vararg children: View): LinearLayout {
        val column = LinearLayout(context)
        column.orientation = LinearLayout.VERTICAL
        for (child in children) {
            column.addView(child, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 32 })
        }
        column.setPadding(60, 60, 60, 60)
        return column
    }

    private fun layout(view: View, widthDp: Int, heightPx: Int) {
        val density = context.resources.displayMetrics.density
        val w = (widthDp * density).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, w, heightPx)
    }

    /**
     * Roborazzi needs the view to belong to a real window, so every shot gets a throwaway activity.
     * That is also closer to the truth: these are the pixels a person sees on a screen.
     */
    private var activity: android.app.Activity? = null

    private fun shoot(name: String, view: View) {
        val host = activity ?: org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java)
            .setup().get().also { activity = it }
        host.setContentView(view)
        view.captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test
    fun enter_start_middle_end() {
        val spec = MotionEffects.enter()
        for ((tag, fraction) in listOf("00-start" to 0f, "50-middle" to 0.5f, "99-end" to 1f)) {
            val item = card("مرحباً، أنا دليل")
            val frame = stage(column(item))
            spec.frame(item, fraction)
            shoot("motion-enter-$tag", frame)
        }
    }

    @Test
    fun press_down_and_release() {
        val down = MotionEffects.pressDown()
        val up = MotionEffects.pressUp()
        val resting = card("إرسال")
        shoot("motion-press-00-rest", stage(column(resting)).also { layout(it, 411, 420) })
        val pressed = card("إرسال")
        val f1 = stage(column(pressed))
        down.frame(pressed, 1f)
        shoot("motion-press-50-pressed", f1)
        val released = card("إرسال")
        val f2 = stage(column(released))
        up.frame(released, 0.35f) // the overshoot is at its widest a third of the way back
        shoot("motion-press-75-springback", f2)
    }

    @Test
    fun pulse_middle() {
        val spec = MotionEffects.pulse()
        val item = card("دليل بيسمع")
        val frame = stage(column(item))
        spec.frame(item, 0.45f)
        shoot("motion-pulse-peak", frame)
    }

    @Test
    fun sheet_slides_up() {
        val spec = MotionEffects.sheetIn()
        for ((tag, fraction) in listOf("00-offscreen" to 0f, "50-halfway" to 0.5f, "99-rest" to 1f)) {
            val sheet = card("اختر الموديل", 411)
            val frame = stage(column(sheet), heightPx = 300)
            sheet.translationY = 300f
            frame.measure(
                View.MeasureSpec.makeMeasureSpec((411 * context.resources.displayMetrics.density).toInt(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY),
            )
            frame.layout(0, 0, (411 * context.resources.displayMetrics.density).toInt(), 300)
            spec.frame(sheet, fraction)
            shoot("motion-sheet-$tag", frame)
        }
    }

    @Test
    fun stagger_three_rows() {
        val spec = MotionEffects.enter()
        val rows = listOf(card("أول سطر"), card("تاني سطر"), card("تالت سطر"))
        val frame = stage(column(*rows.toTypedArray()))
        // At 40ms apart, the frame 120ms in catches row one settled, row two half-way, row three at rest.
        val fractions = listOf(1f, 0.5f, 0f)
        rows.forEachIndexed { index, row -> spec.frame(row, fractions[index]) }
        shoot("motion-stagger-120ms", frame)
    }

    @Test
    fun shimmer_two_points() {
        for ((tag, phase) in listOf("25" to 0.25f, "55" to 0.55f)) {
            val shimmer = ShimmerView(context).apply {
                baseColor = 0x1A0C1E38
                lightColor = 0x88FFFFFF.toInt()
                radiusDp = 14f
                this.phase = phase
            }
            val holder = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(60, 60, 60, 60)
                addView(shimmer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 220))
            }
            shoot("motion-shimmer-$tag", stage(holder))
        }
    }

    @Test
    fun loading_orbit_three_points() {
        for ((tag, phase) in listOf("00" to 0f, "33" to 0.33f, "66" to 0.66f)) {
            val orbit = LoadingOrbit(context).apply { this.phase = phase }
            val holder = FrameLayout(context).apply { addView(orbit, FrameLayout.LayoutParams(160, 160, Gravity.CENTER)) }
            shoot("motion-loading-$tag", stage(holder, heightPx = 260))
        }
    }

    @Test
    fun screen_change_middle() {
        val spec = MotionEffects.screenIn()
        val screen = card("الإعدادات", 411)
        val frame = stage(column(screen), heightPx = 300)
        spec.frame(screen, 0.5f)
        shoot("motion-screen-in-50", frame)
    }

    @Test
    fun state_change_dip() {
        val spec = MotionEffects.stateChange()
        val item = card("الموديل: Gemini")
        val frame = stage(column(item))
        spec.frame(item, 0.5f)
        shoot("motion-state-change-50", frame)
    }

    @Test
    fun tap_pulse_ring() {
        val spec = MotionEffects.tapPulse()
        for ((tag, fraction) in listOf("00-start" to 0f, "50-spreading" to 0.5f, "99-gone" to 1f)) {
            val ring = android.view.View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.TRANSPARENT)
                    setStroke(6, 0xFF1D7DFA.toInt())
                }
            }
            val holder = FrameLayout(context).apply {
                addView(ring, FrameLayout.LayoutParams(140, 140, Gravity.CENTER))
            }
            val frame = stage(holder, heightPx = 320)
            spec.frame(ring, fraction)
            shoot("motion-tap-pulse-$tag", frame)
        }
    }
}
