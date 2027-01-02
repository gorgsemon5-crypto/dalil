package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The screen the owner actually sees: the page after the switch has been pressed inside the app, not
 * the page a cold start builds. Every shot here is taken after a real switch.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xhdpi")
class SwitchShotsTest {

    private val out = File("build/screenshots").apply { mkdirs() }

    private fun store() {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("dalil", Context.MODE_PRIVATE)
            .edit()
            .putString("app_language", "ar")
            .putString("appearance_mode", "dark")
            .putLong("update_checked_at", System.currentTimeMillis())
            .putString("later_version", "99.99.99")
            .putString("provider", "claude")
            .putBoolean("finished_practice", true)
            .putBoolean("dismissed_battery_tip", true)
            .putBoolean("dismissed_shortcut_tip", true)
            .apply()
        org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication())
            .grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val ctx = RuntimeEnvironment.getApplication()
        Settings.Secure.putString(
            ctx.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            AccessibilityState.component(ctx).flattenToString(),
        )
    }

    private fun root(activity: MainActivity): ViewGroup =
        activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup

    private fun shoot(activity: MainActivity, name: String): Bitmap {
        val r = root(activity)
        r.measure(
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY),
        )
        r.layout(0, 0, 720, 1600)
        val bitmap = Bitmap.createBitmap(720, 1600, Bitmap.Config.ARGB_8888)
        r.draw(Canvas(bitmap))
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    private fun luminance(color: Int): Int =
        ((color shr 16 and 0xFF) + (color shr 8 and 0xFF) + (color and 0xFF)) / 3

    private fun findToggle(v: View): ThemeToggleView? {
        if (v is ThemeToggleView) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findToggle(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun press(activity: MainActivity) {
        val toggle = findToggle(root(activity)) ?: throw AssertionError("no switch on the page")
        toggle.performClick()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofSeconds(2))
    }

    /** Every label on the page has to be readable against what is behind it. */
    private fun labelsAreReadable(activity: MainActivity, background: Int): List<String> {
        val bad = ArrayList<String>()
        fun shown(v: View): Boolean {
            var p: View? = v
            while (p != null) {
                if (p.visibility != View.VISIBLE) return false
                p = p.parent as? View
            }
            return true
        }
        fun walk(v: View) {
            if (v is TextView && shown(v) && !v.text.isNullOrBlank()) {
                if (v.currentTextColor == background) bad.add(v.text.toString())
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root(activity))
        return bad
    }

    @Test fun thePageAfterASwitchInsideTheApp() {
        store()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofSeconds(2))

        val dark = shoot(activity, "after-start-dark")
        assertTrue("the page did not start dark", luminance(dark.getPixel(2, 2)) < 60)

        press(activity)
        val light = shoot(activity, "after-switch-light")
        val corner = luminance(light.getPixel(2, 2))
        assertTrue("the page did not turn light after the switch: $corner", corner > 200)

        val unreadable = labelsAreReadable(activity, light.getPixel(2, 2))
        assertTrue("labels are drawn in the page's own colour: $unreadable", unreadable.isEmpty())

        press(activity)
        val back = shoot(activity, "after-switch-dark")
        assertTrue("the page did not come back to the dark", luminance(back.getPixel(2, 2)) < 60)
        assertFalse("the page never changed", dark.sameAs(back))
    }
}
