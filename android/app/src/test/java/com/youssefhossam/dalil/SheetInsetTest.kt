package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Insets
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A sheet ends above the phone's own navigation bar. The last row of a sheet resting on the system
 * buttons is a way to leave the app by accident.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class SheetInsetTest {

    private fun setUp() {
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

    @Test fun theSheetEndsAboveTheSystemBar() {
        setUp()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofSeconds(2))

        val sheet = DalilSheet(activity, light = true)
        val body = TextView(activity).apply { text = "آخر سطر في الشيت" }
        sheet.setContentView(body)
        sheet.show()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofSeconds(1))

        val host = activity.findViewById<ViewGroup>(android.R.id.content)
        val w = 720
        val h = 1600
        val barsBottom = 96
        val ime = WindowInsets.Builder()
            .setInsets(WindowInsets.Type.systemBars(), Insets.of(0, 60, 0, barsBottom))
            .build()
        ViewCompat.dispatchApplyWindowInsets(host, WindowInsetsCompat.toWindowInsetsCompat(ime, host))
        host.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        host.layout(0, 0, w, h)

        val loc = IntArray(2)
        body.getLocationInWindow(loc)
        val bodyBottom = loc[1] + body.height
        assertTrue(
            "the sheet's last row ends at $bodyBottom, and the system bar starts at ${h - barsBottom}",
            bodyBottom <= h - barsBottom,
        )
    }
}
