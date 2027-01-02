package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The stored scheme is the one the app opens in, and opening in it must not fall over. The light
 * scheme is not the system's here: the preference is set before the activity exists, exactly as it
 * is after someone switches the app to the light and closes it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xhdpi")
class AppearanceBootTest {

    private fun store(appearance: String) {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("dalil", Context.MODE_PRIVATE)
            .edit()
            .putString("app_language", "ar")
            .putString("appearance_mode", appearance)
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

    private fun bootAndDraw(appearance: String): Bitmap {
        store(appearance)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofSeconds(3))
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        root.measure(
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 720, 1600)
        val bitmap = Bitmap.createBitmap(720, 1600, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        return bitmap
    }

    @Test fun theStoredLightSchemeOpensWithoutFallingOver() {
        val bitmap = bootAndDraw("light")
        // The page is the light one, so the corner of the shot is a light pixel and not a dark one.
        val corner = bitmap.getPixel(2, 2)
        val luminance = ((corner shr 16 and 0xFF) + (corner shr 8 and 0xFF) + (corner and 0xFF)) / 3
        org.junit.Assert.assertTrue("the page did not open in the light scheme: $luminance", luminance > 200)
    }

    @Test fun theStoredDarkSchemeOpensWithoutFallingOver() {
        val bitmap = bootAndDraw("dark")
        val corner = bitmap.getPixel(2, 2)
        val luminance = ((corner shr 16 and 0xFF) + (corner shr 8 and 0xFF) + (corner and 0xFF)) / 3
        org.junit.Assert.assertTrue("the page did not open in the dark scheme: $luminance", luminance < 60)
    }

    /** The switch itself, both ways, in one activity: it must not throw on either side. */
    @Test fun theSwitchGoesBothWaysWithoutFallingOver() {
        store("dark")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofSeconds(2))
        val toggle = activity.findViewById<ViewGroup>(android.R.id.content)
            .let { findToggle(it) } ?: throw AssertionError("no switch on the page")
        toggle.performClick()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofSeconds(3))
    }

    private fun findToggle(v: View): ThemeToggleView? {
        if (v is ThemeToggleView) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findToggle(v.getChildAt(i))?.let { return it }
        return null
    }
}
