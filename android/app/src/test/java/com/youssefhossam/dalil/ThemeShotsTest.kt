package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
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
 * The same screens in the other two shapes a person can meet them in: dark, and English.
 *
 * The Arabic light screens are covered by [ArabicShotsTest]; these prove the identity holds when the
 * page goes dark and when the app speaks English, which is the pair the owner asked to see.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ThemeShotsTest {

    private val out = File("build/screenshots").apply { mkdirs() }

    private fun prefs(language: String, appearance: String) {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("dalil", Context.MODE_PRIVATE)
            .edit()
            .putString("app_language", language)
            .putString("appearance_mode", appearance)
            .putString("provider", "claude")
            .putBoolean("finished_practice", true)
            .putLong("update_checked_at", System.currentTimeMillis())
            .putString("later_version", "99.99.99")
            .apply()
    }

    private fun shoot(name: String, settings: Boolean) {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        if (settings) {
            MainActivity::class.java.getDeclaredMethod("setSettingsVisible", Boolean::class.java, Boolean::class.java)
                .apply { isAccessible = true }
                .invoke(activity, true, false)
        }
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

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun theHomeInDarkArabic() {
        prefs("ar", "system")
        shoot("dark-home", settings = false)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun theSettingsInDarkArabic() {
        prefs("ar", "system")
        shoot("dark-settings", settings = true)
    }

    /** The switch rows sit below the fold: this is the page scrolled to them, in the dark. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun theSwitchesInDarkArabic() {
        prefs("ar", "system")
        // Two of the six default to on: switching these two off proves the control reads the stored
        // value instead of always starting on.
        RuntimeEnvironment.getApplication().getSharedPreferences("dalil", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("volume_ptt", false)
            .putBoolean("quiet_auto_end", false)
            .apply()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        MainActivity::class.java.getDeclaredMethod("setSettingsVisible", Boolean::class.java, Boolean::class.java)
            .apply { isAccessible = true }
            .invoke(activity, true, false)
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val w = 411 * 3
        val h = 891 * 3
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, w, h)
        val scroll = findScroll(root)
        scroll?.scrollTo(0, 1750)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, w, h)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        File(out, "dark-settings-switches.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun findScroll(v: View): android.widget.ScrollView? {
        if (v is android.widget.ScrollView) return v
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                findScroll(v.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    @Test fun theHomeInEnglish() {
        prefs("en", "system")
        shoot("en-home", settings = false)
    }

    /** The same page at night, once setup is behind you. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun theReadyHomeInDark() {
        prefs("ar", "system")
        val ctx = RuntimeEnvironment.getApplication()
        ctx.getSharedPreferences("dalil", Context.MODE_PRIVATE).edit()
            .putBoolean("dismissed_battery_tip", true)
            .putBoolean("dismissed_shortcut_tip", true).apply()
        org.robolectric.Shadows.shadowOf(ctx)
            .grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        android.provider.Settings.Secure.putString(
            ctx.contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            AccessibilityState.component(ctx).flattenToString(),
        )
        shoot("dark-home-ready", settings = false)
    }

    /** The home page in English once setup is behind you: the layout the owner reads, not the card. */
    @Test fun theReadyHomeInEnglish() {
        prefs("en", "system")
        val ctx = RuntimeEnvironment.getApplication()
        ctx.getSharedPreferences("dalil", Context.MODE_PRIVATE).edit()
            .putBoolean("dismissed_battery_tip", true)
            .putBoolean("dismissed_shortcut_tip", true).apply()
        org.robolectric.Shadows.shadowOf(ctx)
            .grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        android.provider.Settings.Secure.putString(
            ctx.contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            AccessibilityState.component(ctx).flattenToString(),
        )
        shoot("en-home-ready", settings = false)
    }

    /** The report on a fresh install: the empty state, which is the one a new person meets first. */
    @Test
    fun theReportEmptyInArabic() {
        prefs("ar", "system")
        val activity = Robolectric.buildActivity(ReportActivity::class.java).setup().get()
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
        File(out, "report-empty.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun theReportEmptyInDark() {
        prefs("ar", "system")
        val activity = Robolectric.buildActivity(ReportActivity::class.java).setup().get()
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
        File(out, "report-empty-dark.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun theSettingsInEnglish() {
        prefs("en", "system")
        shoot("en-settings", settings = true)
    }

    /** The English settings page at night: the same page the owner reads in the dark, in English. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun theSettingsInEnglishAtNight() {
        prefs("en", "system")
        shoot("en-settings-dark", settings = true)
    }
}
