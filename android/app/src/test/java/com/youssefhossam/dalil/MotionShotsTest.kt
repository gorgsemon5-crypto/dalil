package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import java.io.File
import java.time.Duration
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Proof that the motion actually moves.
 *
 * A still frame cannot show an animation, so this walks the real animator: it puts a finger on «ابدأ»,
 * lets the clock run to a fixed moment, and draws the screen there. Three frames — rest, mid-press,
 * released — and the number of pixels that differ between them. If the frames were identical the press
 * would not be running at all, which is exactly what the owner reported feeling.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class MotionShotsTest {

    private val out = File("build/screenshots").apply { mkdirs() }

    private fun prefs() {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("dalil", Context.MODE_PRIVATE)
            .edit()
            .putString("app_language", "ar")
            .putString("appearance_mode", "system")
            .putString("provider", "claude")
            .putBoolean("finished_practice", true)
            .putBoolean("dismissed_battery_tip", true)
            .putBoolean("dismissed_shortcut_tip", true)
            .putLong("update_checked_at", System.currentTimeMillis())
            .putString("later_version", "99.99.99")
            .apply()
    }

    private fun tick(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun draw(root: View, name: String): Bitmap {
        val w = 411 * 3
        val h = 891 * 3
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, w, h)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    private fun findButton(v: View, label: String): View? {
        // The one Button on the home screen is «ابدأ»: its label changes with the setup state, so the
        // class is the reliable handle, not the word.
        if (v is android.widget.Button) return v
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) findButton(v.getChildAt(i), label)?.let { return it }
        }
        return null
    }

    private fun differing(a: Bitmap, b: Bitmap): Int {
        var n = 0
        for (y in 0 until a.height step 3) {
            for (x in 0 until a.width step 3) {
                if (a.getPixel(x, y) != b.getPixel(x, y)) n++
            }
        }
        return n
    }

    @Test
    fun theStartButtonPressMoves() {
        prefs()
        val ctx0 = RuntimeEnvironment.getApplication()
        org.robolectric.Shadows.shadowOf(ctx0).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        android.provider.Settings.Secure.putString(
            ctx0.contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            AccessibilityState.component(ctx0).flattenToString(),
        )
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        tick(1200) // let the entrance animations finish: this measures the press, not the arrival
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val rest = draw(root, "motion-1-rest")

        val button = findButton(root, activity.getString(R.string.btn_start))
        assertTrue("the start button must be in the tree", button != null)
        val cx = button!!.left + button.width / 2f
        val cy = button.top + button.height / 2f
        val down = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, cx, cy, 0)
        button.dispatchTouchEvent(down)
        tick(90) // 90 of the press's 140 ms: the button is near its smallest here
        val midScale = button.scaleX
        val pressed = draw(root, "motion-2-pressed")

        val up = MotionEvent.obtain(0L, 200L, MotionEvent.ACTION_UP, cx, cy, 0)
        button.dispatchTouchEvent(up)
        tick(400) // the return is 280 ms; this lands after it has settled
        val released = draw(root, "motion-3-released")

        val pressDelta = differing(rest, pressed)
        val backDelta = differing(rest, released)
        File(out, "motion-delta.txt").writeText(
            "rest vs pressed: $pressDelta\nrest vs released: $backDelta\n" +
                "scale at 90ms of the press: $midScale\nscale after release: ${button.scaleX}\n",
        )
        // Printed so a failed run still says what it saw.
        println("MOTION rest-vs-pressed=$pressDelta rest-vs-released=$backDelta midScale=$midScale")
        assertTrue("the press must shrink the button: $midScale", midScale < 0.99f)
    }
}
