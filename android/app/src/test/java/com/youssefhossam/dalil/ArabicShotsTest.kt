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
 * The screens in the language the owner actually uses.
 *
 * Dalil is an Arabic app: the owner reads it in Arabic, so a render in English proves nothing about
 * what he sees. These draw the real activity with the app language set to Arabic, which is the same
 * path `attachBaseContext` takes on the phone, and write the PNGs to build/screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ArabicShotsTest {

    private val out = File("build/screenshots").apply { mkdirs() }

    private fun arabic(block: android.content.SharedPreferences.Editor.() -> Unit = {}) {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("dalil", Context.MODE_PRIVATE)
            .edit().putString("app_language", "ar").apply(block).apply()
    }

    private fun shoot(name: String) {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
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
    }

    @Test fun theFirstScreenInArabic() {
        arabic()
        shoot("ar-first-run")
    }

    @Test fun theHomeScreenInArabic() {
        arabic { putString("provider", "claude"); putBoolean("finished_practice", true) }
        shadowOf(RuntimeEnvironment.getApplication())
            .grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val ctx = RuntimeEnvironment.getApplication()
        Settings.Secure.putString(
            ctx.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            AccessibilityState.component(ctx).flattenToString(),
        )
        shoot("ar-home")
    }
}
