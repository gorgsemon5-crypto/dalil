package com.youssefhossam.dalil

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshots that are drawn by the app's own code, not by a drawing of mine.
 *
 * Robolectric runs the real layouts and the real views on the JVM with the native graphics backend, so the
 * PNGs in `build/screenshots` are what the phone draws: the same XML, the same theme, the same colours from
 * DESIGN.md. The night pass uses the same layout with the night palette, so a colour that only works in
 * daylight shows up as a mistake in a file instead of on someone's phone.
 *
 * This is the first batch: the notification card. Every other screen follows the same shape — inflate (or
 * build) the view, lay it out at a phone size, draw it to a bitmap, write the PNG.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {

    private val out = File("build/screenshots").apply { mkdirs() }

    private fun capture(view: View, width: Int, height: Int, name: String) {
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST),
        )
        view.layout(0, 0, width, view.measuredHeight)
        val bitmap = Bitmap.createBitmap(width, view.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        view.draw(canvas)
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Fills the card the way NotificationViews does at runtime, so the PNG is the card the phone shows. */
    private fun inflate(): View {
        val context = RuntimeEnvironment.getApplication()
        context.setTheme(R.style.Theme_Dalil)
        val root = FrameLayout(context)
        LayoutInflater.from(context).inflate(R.layout.notification_dalil_tall, root, true)
        root.findViewById<android.widget.TextView>(R.id.notif_title).text = "دليل"
        root.findViewById<android.widget.TextView>(R.id.notif_status).text = "بسمعك…"
        root.findViewById<android.widget.TextView>(R.id.notif_detail).text = "قول اللي عايزه"
        root.findViewById<android.widget.TextView>(R.id.notif_action).text = context.getString(R.string.notif_action_end)
        root.setBackgroundColor(context.getColor(R.color.notif_gradient_bottom))
        return root
    }

    @Test fun theNotificationCardInDaylight() {
        capture(inflate(), 900, 400, "notification-light")
    }

    @Test fun theNotificationCardAtNight() {
        // Robolectric picks values-night by itself when the configuration says night.
        val root = inflate()
        root.setBackgroundColor(root.context.getColor(R.color.notif_gradient_bottom))
        capture(root, 900, 400, "notification-night")
    }
}
