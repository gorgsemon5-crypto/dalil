package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.ConnectivityManager
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import java.io.File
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
 * The first screen a new phone shows.
 *
 * The home page hides its cockpit and its command field while a setup step is missing, so the only thing
 * left is the setup card. If that card ever stops rendering, the app opens on an empty screen, which is
 * what a first run must never do. These tests draw the real activity in each first-run state and assert
 * that something with a real height is on the page.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class FirstRunTest {

    private val out = File("build/screenshots").apply { mkdirs() }

    private fun pref(block: android.content.SharedPreferences.Editor.() -> Unit) {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("dalil", Context.MODE_PRIVATE)
            .edit().apply(block).apply()
    }

    private fun grantMic() = shadowOf(RuntimeEnvironment.getApplication())
        .grantPermissions(android.Manifest.permission.RECORD_AUDIO)

    private fun grantAccess() {
        val ctx = RuntimeEnvironment.getApplication()
        val c = AccessibilityState.component(ctx).flattenToString()
        Settings.Secure.putString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, c)
    }

    private fun offline() {
        val cm = RuntimeEnvironment.getApplication().getSystemService(ConnectivityManager::class.java)
        shadowOf(cm).clearAllNetworks()
    }

    /** Lays the real activity out at a phone size, draws it, and returns the page it drew. */
    private fun draw(name: String, save: Boolean = false): Pair<ViewGroup, String> {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val w = 411 * 3
        val h = 891 * 3
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, w, h)
        val text = StringBuilder()
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            (v as? TextView)?.text?.let { text.append(it).append('\n') }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        if (save) {
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return root to text.toString()
    }

    /** The tallest visible child of the home page: the screen is empty when this is nothing. */
    private fun homeHeight(root: ViewGroup): Int {
        val page = root.getChildAt(0) as ViewGroup          // the ScrollView
        val column = page.getChildAt(0) as ViewGroup        // header + cockpit page
        val cockpit = column.getChildAt(1) as ViewGroup
        var tallest = 0
        for (i in 0 until cockpit.childCount) {
            val child = cockpit.getChildAt(i)
            if (child.visibility == View.VISIBLE) tallest = maxOf(tallest, child.height)
        }
        return tallest
    }

    @Test fun aFreshInstallOpensOnTheSetupCard() {
        val (root, text) = draw("run-fresh", save = true)
        assertTrue("the home page is empty on a fresh install", homeHeight(root) > 600)
        assertTrue("the setup card is missing", text.contains("Set up Dalil"))
        assertTrue("the first step is missing", text.contains("Step 1 of"))
    }

    @Test fun everyFirstRunStateHasSomethingOnThePage() {
        grantMic()
        grantAccess()
        pref { putString("provider", "claude") }
        val (doneRoot, _) = draw("run-done")
        assertTrue("all steps done but the practice is not finished", homeHeight(doneRoot) > 600)

        pref { putString("mic_mode", "type") }
        val (typeRoot, typeText) = draw("run-type-only")
        assertTrue("type-only mode", homeHeight(typeRoot) > 600)
        // Type-only mode needs no microphone, so with everything else done the cockpit is what shows.
        assertTrue("type-only mode has no home", typeText.contains("Start Diving"))
    }

    @Test fun offlineIsAStateNotAnEmptyScreen() {
        offline()
        grantMic()
        grantAccess()
        pref { putString("provider", "claude"); putBoolean("finished_practice", true) }
        val (root, text) = draw("run-offline", save = true)
        assertTrue("the offline screen is empty", homeHeight(root) > 600)
        // The bridge runs on the phone, so «claude» is not affected by a missing network.
        assertTrue("a local provider must not claim to be offline", !text.contains("No internet right now"))

        // A provider that really does need the network. The keys are encrypted, so a debug build cannot
        // sign in to a cloud provider; an unknown id takes the same branch as a build with a seeded key.
        pref { putString("provider", "local") }
        val (cloudRoot, cloudText) = draw("run-offline-cloud", save = true)
        assertTrue("the offline line is missing for a cloud provider", cloudText.contains("No internet right now"))
        assertTrue("the phone commands are not named as working", cloudText.contains("phone commands still work"))
        assertTrue("the offline screen is empty", homeHeight(cloudRoot) > 600)
    }

    @Test fun theBridgeIsNeverCalledOffline() {
        assertTrue(Offline.providerNeedsNetwork("gemini_live"))
        assertTrue(Offline.providerNeedsNetwork("deepseek"))
        assertTrue(Offline.providerNeedsNetwork("openrouter"))
        assertTrue(!Offline.providerNeedsNetwork("claude"))
    }
}
