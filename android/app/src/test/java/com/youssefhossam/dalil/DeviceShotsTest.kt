package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The home page at the owner's own size: 720 by 1600 pixels, which is a 360 by 800 dp screen at two
 * densities. The other shots render a wider screen; this one exists so the orb, the pills and the one
 * action can be judged together in the proportions he actually sees, in both schemes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class DeviceShotsTest {

    private val out = File("build/screenshots").apply { mkdirs() }

    private fun arabic(block: android.content.SharedPreferences.Editor.() -> Unit = {}) {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("dalil", Context.MODE_PRIVATE)
            .edit()
            .putString("app_language", "ar")
            .putLong("update_checked_at", System.currentTimeMillis())
            .putString("later_version", "99.99.99")
            .apply(block).apply()
    }

    /** The setup card is the page until the phone is set up; the home page needs both grants. */
    private fun grantSetup() {
        org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication())
            .grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val ctx = RuntimeEnvironment.getApplication()
        Settings.Secure.putString(
            ctx.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            AccessibilityState.component(ctx).flattenToString(),
        )
    }

    private fun shoot(name: String) {
        grantSetup()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        // Let the page settle: the header fades in and the sky spreads out.
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3))
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val w = 720
        val h = 1600
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, w, h)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun theHomePageAtTheOwnersSize() {
        arabic {
            putString("provider", "claude")
            putBoolean("finished_practice", true)
            putBoolean("dismissed_battery_tip", true)
            putBoolean("dismissed_shortcut_tip", true)
        }
        shoot("device-home")
    }
}
