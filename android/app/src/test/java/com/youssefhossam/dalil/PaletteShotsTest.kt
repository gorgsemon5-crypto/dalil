package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The four pages the owner chooses the accent from: the home page and the settings, in both schemes,
 * each after a real switch inside the app where a switch is involved.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xhdpi")
class PaletteShotsTest {

    private val out = File("build/screenshots").apply { mkdirs() }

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

    private fun root(activity: MainActivity): ViewGroup =
        activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup

    private fun shoot(activity: MainActivity, name: String) {
        val r = root(activity)
        r.measure(
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY),
        )
        r.layout(0, 0, 720, 1600)
        val bitmap = Bitmap.createBitmap(720, 1600, Bitmap.Config.ARGB_8888)
        r.draw(Canvas(bitmap))
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun findText(v: View, text: String): View? {
        if (v is TextView && v.text?.toString() == text) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i), text)?.let { return it }
        return null
    }

    /** The settings page, opened the way the bar opens it: the activity's own switch. */
    private fun openSettings(activity: MainActivity) {
        val m = MainActivity::class.java.getDeclaredMethod(
            "setSettingsVisible", Boolean::class.javaPrimitiveType, Boolean::class.javaPrimitiveType,
        )
        m.isAccessible = true
        m.invoke(activity, true, false)
    }

    @Test fun theHomePageAndTheSettingsInBothSchemes() {
        store("dark")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val looper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        looper.idleFor(java.time.Duration.ofSeconds(2))
        shoot(activity, "palette-home-dark")

        openSettings(activity)
        looper.idleFor(java.time.Duration.ofSeconds(1))
        shoot(activity, "palette-settings-dark")

        // Back to the home page, then a real switch to the light scheme.
        val back = MainActivity::class.java.getDeclaredMethod(
            "setSettingsVisible", Boolean::class.javaPrimitiveType, Boolean::class.javaPrimitiveType,
        )
        back.isAccessible = true
        back.invoke(activity, false, false)
        looper.idleFor(java.time.Duration.ofSeconds(1))
        val toggle = findToggle(root(activity)) ?: throw AssertionError("no switch")
        toggle.performClick()
        looper.idleFor(java.time.Duration.ofSeconds(2))
        shoot(activity, "palette-home-light")

        openSettings(activity)
        looper.idleFor(java.time.Duration.ofSeconds(1))
        shoot(activity, "palette-settings-light")
    }

    private fun findToggle(v: View): ThemeToggleView? {
        if (v is ThemeToggleView) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findToggle(v.getChildAt(i))?.let { return it }
        return null
    }
}
