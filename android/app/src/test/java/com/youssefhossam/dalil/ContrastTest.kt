package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Every label on the page has to be readable against what is actually behind it. The page is drawn
 * and each visible label's own colour is measured against the pixels around it, in both schemes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class ContrastTest {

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

    private fun luminance(color: Int): Double {
        fun ch(v: Int): Double {
            val c = v / 255.0
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch((color shr 16) and 0xFF) + 0.7152 * ch((color shr 8) and 0xFF) + 0.0722 * ch(color and 0xFF)
    }

    private fun ratio(a: Int, b: Int): Double {
        val la = luminance(a); val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun openSettings(activity: MainActivity) {
        val m = MainActivity::class.java.getDeclaredMethod(
            "setSettingsVisible", Boolean::class.javaPrimitiveType, Boolean::class.javaPrimitiveType,
        )
        m.isAccessible = true
        m.invoke(activity, true, false)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofSeconds(1))
    }

    private fun offenders(appearance: String, settings: Boolean = false): List<String> {
        store(appearance)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofSeconds(2))
        if (settings) openSettings(activity)
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        root.measure(
            View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 720, 1600)
        val bitmap = Bitmap.createBitmap(720, 1600, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))

        val bad = ArrayList<String>()
        fun shown(v: View): Boolean {
            var p: View? = v
            while (p != null) {
                if (p.visibility != View.VISIBLE || p.alpha < 0.5f) return false
                p = p.parent as? View
            }
            return true
        }
        fun walk(v: View) {
            if (v is TextView && shown(v) && !v.text.isNullOrBlank()) {
                val loc = IntArray(2)
                v.getLocationInWindow(loc)
                val w = v.width.coerceAtLeast(1)
                val h = v.height.coerceAtLeast(1)
                // Only what is on the screen: a row below the fold is not something the owner sees,
                // and its coordinates would be measured against nothing.
                if (loc[0] >= 0 && loc[1] >= 0 && loc[0] + w <= 720 && loc[1] + h <= 1600) {
                    // Inside the label's own box, away from its corners: a pill's corner is the page
                    // behind it, and measuring against that would call white-on-black unreadable.
                    val corners = intArrayOf(
                        bitmap.getPixel((loc[0] + 8).coerceIn(0, 719), (loc[1] + h / 2).coerceIn(0, 1599)),
                        bitmap.getPixel((loc[0] + w - 9).coerceIn(0, 719), (loc[1] + h / 2).coerceIn(0, 1599)),
                        bitmap.getPixel((loc[0] + w / 2).coerceIn(0, 719), (loc[1] + 3).coerceIn(0, 1599)),
                        bitmap.getPixel((loc[0] + w / 2).coerceIn(0, 719), (loc[1] + h - 4).coerceIn(0, 1599)),
                    )
                    // A sample that landed on the glyph itself says nothing about the backdrop.
                    val behind = corners.filter { it != v.currentTextColor }
                    if (behind.isEmpty()) return@walk
                    val bg = behind.groupBy { it }.maxByOrNull { it.value.size }!!.key
                    val r = ratio(v.currentTextColor, bg)
                    val need = if (v.textSize >= 40f) 3.0 else 4.5
                    if (r < need) {
                        bad.add("${v.text} = %.2f (needs %.1f)".format(r, need))
                    }
                }
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return bad
    }

    @Test fun everyLabelIsReadableInTheLight() {
        val bad = offenders("light")
        assertTrue("labels below the readable contrast in light: $bad", bad.isEmpty())
    }

    @Test fun everyLabelIsReadableInTheDark() {
        val bad = offenders("dark")
        assertTrue("labels below the readable contrast in dark: $bad", bad.isEmpty())
    }

    @Test fun everyLabelInTheSettingsIsReadableInTheLight() {
        val bad = offenders("light", settings = true)
        assertTrue("settings labels below the readable contrast in light: $bad", bad.isEmpty())
    }

    @Test fun everyLabelInTheSettingsIsReadableInTheDark() {
        val bad = offenders("dark", settings = true)
        assertTrue("settings labels below the readable contrast in dark: $bad", bad.isEmpty())
    }
}
