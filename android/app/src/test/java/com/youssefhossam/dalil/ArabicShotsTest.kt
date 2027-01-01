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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
            .edit()
            .putString("app_language", "ar")
            // No update check in a render: a newer version on the network puts an update card on the
            // page, and the shot is of the identity, not of the updater.
            .putLong("update_checked_at", System.currentTimeMillis())
            .putString("later_version", "99.99.99")
            .apply(block).apply()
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
        // The everyday page: both one-time hints (battery card, quick-settings tile) are dismissed,
        // so the shot is the layout the owner actually opens the app to.
        arabic {
            putString("provider", "claude")
            putBoolean("finished_practice", true)
            putBoolean("dismissed_battery_tip", true)
            putBoolean("dismissed_shortcut_tip", true)
        }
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
    @Test fun theSettingsPageInArabic() {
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
        fun frame() {
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40))
            root.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
            )
            root.layout(0, 0, w, h)
        }
        frame()
        // The real path: the bar's third item is the settings, the same tap a finger makes.
        val settingsItem = findDescription(root, "الإعدادات")
        assertNotNull("the settings item is missing from the bar", settingsItem)
        settingsItem!!.performClick()
        // The page slides in on an animator; Robolectric has to run the looper for it to finish.
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500))
        repeat(12) { frame() }

        assertNull("the suggestions section is back", findText(root, "اقتراحات"))
        assertNull("a starter survived", findText(root, "افتح يوتيوب"))
        assertTrue("the settings page did not open", findText(root, "الذاكرة") != null)

        // The bar has to follow the page, not stay on the item it started from.
        @Suppress("UNCHECKED_CAST")
        val labels = MainActivity::class.java.getDeclaredField("navLabels").apply { isAccessible = true }
            .get(activity) as ArrayList<android.widget.TextView>
        // The item you are on carries the brand colour on its icon and its word; the others are the
        // quiet ink. The bar has to follow the page, not stay on the item it started from.
        assertEquals("the bar did not follow the page", DalilPalette.brand(false), labels[2].currentTextColor)
        assertTrue(
            "the whole bar is painted as active",
            labels[0].currentTextColor != labels[2].currentTextColor,
        )
        frame()
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        File(out, "ar-settings.png").outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

        // The end of the page: the updates row, and no report button (it lives in the bar).
        val scroll = findScroll(root)
        assertNotNull("the settings page has no scroll view", scroll)
        scroll!!.scrollTo(0, scroll.getChildAt(0).height)
        frame()
        val end = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(end))
        File(out, "ar-settings-end.png").outputStream()
            .use { end.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertNull("the report button is still in the settings", findText(root, "تقرير اليوم"))
        assertNotNull("the updates row is missing", findText(root, "التحديثات"))

        // The two things the home screen used to carry as capsules live beside the models now.
        // The provider list itself: the first provider's name is unique, so the shot always lands on
        // the model section even when the sections above it move.
        val listening = findTextStartingWith(root, "Skydive")
        assertNotNull("the provider list is missing from the settings", listening)
        var y = 0
        var walk: View? = listening
        while (walk != null && walk !== scroll.getChildAt(0)) { y += walk.top; walk = walk.parent as? View }
        scroll.scrollTo(0, (y - 240).coerceAtLeast(0))
        frame()
        val models = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(models))
        File(out, "ar-settings-models.png").outputStream()
            .use { models.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun findDescription(v: View, text: String): View? {
        if (v.contentDescription?.toString() == text) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findDescription(v.getChildAt(i), text)?.let { return it }
        return null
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

    /** A row whose label now carries the name and its state in one text block. */
    private fun findTextStartingWith(v: View, text: String): TextView? {
        if (v is TextView && v.text?.toString()?.trimStart('\u200F')?.startsWith(text) == true) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findTextStartingWith(v.getChildAt(i), text)?.let { return it }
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
        fun frame() {
            // The cross-fade and the level follow the clock, so the clock has to move between frames.
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40))
            root.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
            )
            root.layout(0, 0, w, h)
        }
        fun draw(name: String) {
            frame()
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            File(out, "$name.png").outputStream()
                .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        draw("ar-home-rest")

        val mark = findMark(root)
        assertNotNull("the mark is missing from the home screen", mark)
        mark!!
        mark.live = true
        mark.level(8f)
        // The cross-fade happens inside onDraw, so the frames have to be drawn, not only laid out.
        // One scratch bitmap: a fresh full-screen bitmap per frame is what ran the test process out of
        // memory on this box, and it proved nothing more.
        val scratch = Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888))
        repeat(24) {
            frame()
            root.draw(scratch)
        }
        // Prove the picture really is the listening state, not the rest state again.
        // The mark is the Orb now: the listening state is a real flag plus the eased microphone level.
        val live = DalilOrbView::class.java.getDeclaredField("live").apply { isAccessible = true }
            .getBoolean(mark)
        val level = DalilOrbView::class.java.getDeclaredField("level").apply { isAccessible = true }
            .getFloat(mark)
        assertTrue("the listening state never engaged", live)
        assertTrue("the orb never took the microphone level: level=$level", level > 0.1f)
        draw("ar-home-listening")

        // The mark on its own, in both states, so the artwork can be looked at without the screen.
        mark.measure(
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
        )
        mark.layout(0, 0, 600, 600)
        val bitmap = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        repeat(30) {
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40))
            mark.draw(canvas)
        }
        File(out, "ar-mark-listening.png").outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /**
     * The seven states of the Orb, each drawn from its real flag. The picture has to change with the
     * state: an assistant that looks identical while listening and while idle is telling the person
     * nothing. Every state is asserted to differ from idle by a real number of pixels.
     */
    @Test fun theSevenStatesOfTheOrb() {
        val ctx = RuntimeEnvironment.getApplication()
        fun shot(name: String, setup: DalilOrbView.() -> Unit): IntArray {
            val orb = DalilOrbView(ctx)
            val spec = View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY)
            orb.measure(spec, spec)
            orb.layout(0, 0, 600, 600)
            orb.setup()
            val bitmap = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            repeat(40) {
                org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40))
                orb.draw(canvas)
            }
            File(out, "orb-$name.png").outputStream()
                .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return IntArray(600 * 600).also { bitmap.getPixels(it, 0, 600, 0, 0, 600, 600) }
        }

        val idle = shot("idle") { }
        val listening = shot("listening") { live = true; level(8f) }
        val thinking = shot("thinking") { thinking = true }
        val acting = shot("acting") { acting = true }
        val speaking = shot("speaking") { speaking = true }
        val done = shot("done") { done = true }
        val failed = shot("failed") { alert = true }

        fun changed(other: IntArray, from: IntArray): Int {
            var n = 0
            for (i in from.indices) if (from[i] != other[i]) n++
            return n
        }
        val states = mapOf(
            "listening" to listening, "thinking" to thinking, "acting" to acting,
            "speaking" to speaking, "done" to done, "failed" to failed,
        )
        for ((name, pixels) in states) {
            assertTrue(
                "the $name state looks the same as idle",
                changed(pixels, idle) > 2000,
            )
        }
    }

    private fun findMark(v: View): RingMarkView? {
        if (v is RingMarkView) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findMark(v.getChildAt(i))?.let { return it }
        return null
    }

    /**
     * The model sheet and a dialog, on the identity's own motion. Both are real components: the sheet
     * is the one the provider chip opens, the dialog is the app's help dialog.
     */
    @Test fun theSheetAndTheDialogInArabic() {
        arabic()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        // The overlays are siblings of the page inside the content frame, so the shot is the frame.
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val w = 411 * 3
        val h = 891 * 3
        fun layout() {
            root.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
            )
            root.layout(0, 0, w, h)
        }
        layout()
        shadowOf(android.os.Looper.getMainLooper()).idle()

        // The provider chip on the home screen opens the sheet.
        // The same method the provider chip calls.
        MainActivity::class.java.getDeclaredMethod("showModelSheet").apply { isAccessible = true }.invoke(activity)
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(600))
        layout()
        val sheet = DalilOverlays.anyShowing()
        assertTrue("the sheet never opened", sheet)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        File(out, "ar-sheet.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // It closes on the back gesture, on the same curve.
        assertTrue("back did not reach the sheet", DalilOverlays.dismissTop())
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400))
        assertTrue("the sheet stayed on screen", !DalilOverlays.anyShowing())

        // The help dialog, through the activity's own method.
        val showHelp = MainActivity::class.java.getDeclaredMethod("showHelpDialog").apply { isAccessible = true }
        showHelp.invoke(activity)
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400))
        layout()
        val dialogShot = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(dialogShot))
        File(out, "ar-dialog.png").outputStream().use { dialogShot.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

}
