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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The same page at night. The night scheme is the system's, so the shot is taken on a night device
 * rather than by forcing a preference: the activity reads its uiMode, exactly as it does on a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xhdpi")
class DeviceDarkShotsTest {

    private val out = File("build/screenshots").apply { mkdirs() }

    @Test fun theHomePageAtTheOwnersSizeInTheDark() {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("dalil", Context.MODE_PRIVATE)
            .edit()
            .putString("app_language", "ar")
            .putLong("update_checked_at", System.currentTimeMillis())
            .putString("later_version", "99.99.99")
            .putString("provider", "claude")
            .putBoolean("finished_practice", true)
            .putBoolean("dismissed_battery_tip", true)
            .putBoolean("dismissed_shortcut_tip", true)
            .apply()
        shadowOf(RuntimeEnvironment.getApplication())
            .grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val ctx = RuntimeEnvironment.getApplication()
        Settings.Secure.putString(
            ctx.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            AccessibilityState.component(ctx).flattenToString(),
        )
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        // Let the page settle: the header fades in and the sky spreads out.
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3))
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        root.measure(
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 720, 1600)
        val bitmap = Bitmap.createBitmap(720, 1600, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        File(out, "device-home-dark.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
