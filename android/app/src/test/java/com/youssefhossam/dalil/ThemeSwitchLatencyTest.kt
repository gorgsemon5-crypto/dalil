package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The switch has to feel like a switch. This measures the time from the press to the page being
 * drawn in the other scheme, on the simulated clock: what it proves is that nothing in the app adds
 * a wait of its own beyond the animation.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xhdpi")
class ThemeSwitchLatencyTest {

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

    private fun findToggle(v: View): ThemeToggleView? {
        if (v is ThemeToggleView) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findToggle(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun pageIsLight(activity: MainActivity): Boolean {
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        root.measure(
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 720, 1600)
        val bitmap = Bitmap.createBitmap(720, 1600, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        val c = bitmap.getPixel(2, 2)
        return ((c shr 16 and 0xFF) + (c shr 8 and 0xFF) + (c and 0xFF)) / 3 > 200
    }

    @Test fun theSwitchTurnsThePageWithoutRestartingIt() {
        store()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val looper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        looper.idleFor(java.time.Duration.ofSeconds(2))
        val toggle = findToggle(activity.findViewById<ViewGroup>(android.R.id.content))
            ?: throw AssertionError("no switch on the page")

        val started = android.os.SystemClock.uptimeMillis()
        toggle.performClick()
        // The setting is stored in the same frame as the press, and the icon turns with it.
        val stored = RuntimeEnvironment.getApplication()
            .getSharedPreferences("dalil", Context.MODE_PRIVATE)
            .getString("appearance_mode", null)
        org.junit.Assert.assertEquals("the scheme was not stored on the press", "light", stored)

        // The press itself has to start the switch: the setting is stored, and the mark is already
        // turning, in the same frame.
        org.junit.Assert.assertTrue("the mark was not turning right after the press", !toggle.settled)

        // The page is rebuilt in this same activity: no restart, and it comes out in the new scheme.
        looper.idleFor(java.time.Duration.ofMillis(600))
        org.junit.Assert.assertTrue("the mark never finished turning", toggle.settled)
        org.junit.Assert.assertFalse("the activity was restarted", activity.isDestroyed || activity.isFinishing)
        org.junit.Assert.assertTrue("the page did not turn light", pageIsLight(activity))
    }
}
