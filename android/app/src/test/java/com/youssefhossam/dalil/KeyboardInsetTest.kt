package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Insets
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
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
 * The keyboard is the last thing on the page and it must not cover anything the owner needs: the bar
 * at the bottom and the box he writes in both move up with it and come back when it closes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class KeyboardInsetTest {

    private fun setUp(appearance: String) {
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

    /** The bottom edge of the view that carries the home label, in screen pixels. */
    private fun navBottom(activity: MainActivity, w: Int, h: Int): Int {
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, w, h)
        val label = findText(root, activity.getString(R.string.nav_home))
            ?: throw AssertionError("no bottom bar on the page")
        val loc = IntArray(2)
        label.getLocationInWindow(loc)
        return loc[1] + label.height
    }

    /** The view that carries the bar: it is the one that leaves the screen. */
    private fun navHostOf(activity: MainActivity): View {
        val label = findText(
            activity.findViewById<ViewGroup>(android.R.id.content),
            activity.getString(R.string.nav_home),
        ) ?: throw AssertionError("no bottom bar on the page")
        var v: View = label
        while (v.parent is View && (v.parent as View).parent is View) {
            v = v.parent as View
            if (v is android.widget.FrameLayout) return v
        }
        throw AssertionError("the bar has no host")
    }

    private fun findText(v: View, text: String): View? {
        if (v is android.widget.TextView && v.text?.toString() == text) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i), text)?.let { return it }
        return null
    }

    private fun sendKeyboard(activity: MainActivity, heightPx: Int, w: Int, h: Int) {
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val ime = WindowInsets.Builder()
            .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, heightPx))
            .setInsets(WindowInsets.Type.systemBars(), Insets.of(0, 60, 0, 90))
            .build()
        ViewCompat.dispatchApplyWindowInsets(root, WindowInsetsCompat.toWindowInsetsCompat(ime, root))
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, w, h)
    }

    @Test fun theBottomBarLeavesTheScreenWithTheKeyboard() {
        setUp("dark")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val looper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        looper.idleFor(java.time.Duration.ofSeconds(2))
        val w = 720
        val h = 1600
        sendKeyboard(activity, 0, w, h)
        looper.idleFor(java.time.Duration.ofSeconds(1))
        val barClosed = navHostOf(activity)
        assertTrue("the bar was not on screen with the keyboard closed", barClosed.translationY == 0f)

        sendKeyboard(activity, 900, w, h)
        looper.idleFor(java.time.Duration.ofSeconds(1))
        assertTrue(
            "the bar stayed on screen while the keyboard was open: ${barClosed.translationY}",
            barClosed.translationY > 0f,
        )
        org.junit.Assert.assertEquals("the bar was still drawn while the keyboard was open", 0f, barClosed.alpha, 0.01f)
    }

    @Test fun theBottomBarComesBackWhenTheKeyboardCloses() {
        setUp("light")
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofSeconds(2))
        val w = 720
        val h = 1600
        sendKeyboard(activity, 0, w, h)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofSeconds(1))
        val closed = navBottom(activity, w, h)
        sendKeyboard(activity, 900, w, h)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofSeconds(1))
        sendKeyboard(activity, 0, w, h)
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofSeconds(1))
        val again = navBottom(activity, w, h)
        assertTrue(
            "the bottom bar did not come back after the keyboard closed: $closed -> $again",
            kotlin.math.abs(again - closed) <= 2,
        )
    }
}
