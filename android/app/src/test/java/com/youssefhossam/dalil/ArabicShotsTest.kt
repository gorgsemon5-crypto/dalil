package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    /** The suggestions are gone from every screen; this is the settings where they used to sit. */
    @Test fun theSettingsHaveNoSuggestions() {
        arabic { putString("provider", "claude"); putBoolean("finished_practice", true) }
        shadowOf(RuntimeEnvironment.getApplication())
            .grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val ctx = RuntimeEnvironment.getApplication()
        Settings.Secure.putString(
            ctx.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            AccessibilityState.component(ctx).flattenToString(),
        )
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val open = MainActivity::class.java.getDeclaredMethod(
            "setSettingsVisible",
            Boolean::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType,
        )
        open.isAccessible = true
        open.invoke(activity, true, false)

        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val w = 411 * 3
        val h = 891 * 3
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, w, h)

        assertNull("the suggestions section is back", findText(root, "اقتراحات"))
        assertNull("a starter survived", findText(root, "افتح يوتيوب"))

        // Scroll to where the section used to be, so the picture shows the gap it left.
        val scroll = findScroll(root)
        val label = findText(root, "الذاكرة")
        if (scroll != null && label != null) {
            var y = 0
            var v: View? = label
            while (v != null && v !== scroll) {
                y += v.top
                v = v.parent as? View
            }
            scroll.scrollTo(0, (y - 24).coerceAtLeast(0))
            root.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
            )
            root.layout(0, 0, w, h)
        }
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        File(out, "ar-settings-after-removal.png").outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun findScroll(v: View): ScrollView? {
        if (v is ScrollView) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findScroll(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun findText(v: View, text: String): TextView? {
        if (v is TextView && v.text?.toString() == text) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i), text)?.let { return it }
        return null
    }

    /** The home in the two states the design draws: at rest, and while the microphone is open. */
    @Test fun theHomeAtRestAndWhileListening() {
        arabic { putString("provider", "claude"); putBoolean("finished_practice", true) }
        shadowOf(RuntimeEnvironment.getApplication())
            .grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val ctx = RuntimeEnvironment.getApplication()
        Settings.Secure.putString(
            ctx.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            AccessibilityState.component(ctx).flattenToString(),
        )
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val w = 411 * 3
        val h = 891 * 3
        fun draw(name: String) {
            root.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
            )
            root.layout(0, 0, w, h)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            File(out, "$name.png").outputStream()
                .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        draw("ar-home-rest")

        // The two states of the mark itself, drawn on its own canvas so the screen layout is untouched.
        val mark = findMark(root)
        assertNotNull("the mark is missing from the home screen", mark)
        mark!!
        mark.measure(
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
        )
        mark.layout(0, 0, 600, 600)
        fun drawMark(name: String) {
            val bitmap = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            repeat(40) {
                // The cross-fade and the level both follow the clock, so the clock has to move.
                org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40))
                mark.invalidate()
                mark.draw(canvas)
            }
            File(out, "$name.png").outputStream()
                .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        drawMark("ar-mark-rest")
        mark.live = true
        mark.level(8f)
        drawMark("ar-mark-listening")
    }

    private fun findMark(v: View): RingMarkView? {
        if (v is RingMarkView) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findMark(v.getChildAt(i))?.let { return it }
        return null
    }
}
