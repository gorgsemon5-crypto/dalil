package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import java.io.File
import java.time.Duration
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
 * The new orb, at four moments: at rest, part-way through its drift, under a finger, and after the
 * finger has gone. The masses move on the real clock, so two frames taken at different times must
 * differ — if they did not, nothing would be moving.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class OrbShotsTest {

    private val out = File("build/screenshots").apply { mkdirs() }

    private fun tick(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun prefs() {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("dalil", Context.MODE_PRIVATE)
            .edit()
            .putString("app_language", "ar")
            .putString("appearance_mode", "system")
            .putString("provider", "claude")
            .putBoolean("finished_practice", true)
            .putBoolean("dismissed_battery_tip", true)
            .putBoolean("dismissed_shortcut_tip", true)
            .putLong("update_checked_at", System.currentTimeMillis())
            .putString("later_version", "99.99.99")
            .apply()
    }

    private fun find(v: View): DalilOrbView? {
        if (v is DalilOrbView) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun shoot(root: View, name: String): Bitmap {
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
        return bitmap
    }

    private fun differing(a: Bitmap, b: Bitmap): Int {
        var n = 0
        for (y in 0 until a.height step 3) for (x in 0 until a.width step 3) {
            if (a.getPixel(x, y) != b.getPixel(x, y)) n++
        }
        return n
    }

    @Test
    fun theOrbDriftsAndAnswersATap() {
        prefs()
        val ctx = RuntimeEnvironment.getApplication()
        org.robolectric.Shadows.shadowOf(ctx).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        android.provider.Settings.Secure.putString(
            ctx.contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            AccessibilityState.component(ctx).flattenToString(),
        )
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        tick(1500) // let the page arrive; this measures the orb, not the entrance
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val orb = find(root)
        assertTrue("the orb must be in the tree", orb != null)

        val rest = shoot(root, "orb-1-rest")
        tick(1400) // the wave has moved to another arrangement
        val mid = shoot(root, "orb-2-drift")

        orb!!.pulse()
        tick(130) // the flare is at its brightest around here
        val pressed = shoot(root, "orb-3-pressed")

        tick(900) // the flare has gone; only the drift is left
        val released = shoot(root, "orb-4-released")

        val drift = differing(rest, mid)
        val flare = differing(mid, pressed)
        File(out, "orb-delta.txt").writeText(
            "rest vs drift: $drift\nmid vs pressed: $flare\n" +
                "rest vs released: ${differing(rest, released)}\n",
        )
        println("ORB rest-vs-drift=$drift mid-vs-pressed=$flare")
        assertTrue("the masses must drift: $drift", drift > 500)
        assertTrue("the tap must light it: $flare", flare > 200)
    }

    /** The same three moments on the dark page, which is where the orb is going to live. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun theOrbOnTheDarkPage() {
        prefs()
        val ctx = RuntimeEnvironment.getApplication()
        org.robolectric.Shadows.shadowOf(ctx).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        android.provider.Settings.Secure.putString(
            ctx.contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            AccessibilityState.component(ctx).flattenToString(),
        )
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        tick(1500)
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val orb = find(root)
        assertTrue("the orb must be in the tree", orb != null)
        val bitmap = Bitmap.createBitmap(411 * 3, 891 * 3, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // Draw the orb on its own thirty times and time it: this is software rendering on the JVM, so it
        // is an upper bound, not a phone number — but it catches a path that got ten times heavier.
        val runs = 30
        val start = System.nanoTime()
        for (i in 0 until runs) {
            tick(16)
            orb!!.draw(canvas)
        }
        val perFrame = (System.nanoTime() - start) / 1_000_000.0 / runs
        println("ORB_FRAME_MS=$perFrame points=${DalilOrbView.pointCount()}")
        File(out, "orb-frame.txt").writeText("draw ms per frame (JVM software): $perFrame\npoints: ${DalilOrbView.pointCount()}\n")

        // Eight frames over two seconds: enough to judge the movement itself, not four stills.
        for (f in 1..8) {
            if (f > 1) tick(250)
            shoot(root, "orb-dark-$f")
        }
        orb!!.pulse()
        tick(130)
        shoot(root, "orb-dark-pressed")
    }
}
