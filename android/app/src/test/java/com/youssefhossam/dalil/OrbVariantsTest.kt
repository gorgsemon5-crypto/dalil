package com.youssefhossam.dalil

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Two feels for the skin of the orb, drawn on the same body, so one can be chosen by eye. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class OrbVariantsTest {

    private val out = File("build/screenshots").apply { mkdirs() }

    private fun draw(name: String, style: Int, dark: Boolean) {
        DalilOrbView.grainStyle = style
        val ctx = RuntimeEnvironment.getApplication()
        val orb = DalilOrbView(ctx)
        orb.themeDark = dark
        val spec = View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY)
        orb.measure(spec, spec)
        orb.layout(0, 0, 600, 600)
        val bitmap = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(if (dark) 0xFF0A0A0A.toInt() else 0xFFFFFFFF.toInt())
        repeat(30) {
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(40))
            orb.draw(canvas)
        }
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun twoSkins() {
        draw("orb-skin-a-light", 0, false)
        draw("orb-skin-b-light", 1, false)
        draw("orb-skin-a-dark", 0, true)
        draw("orb-skin-b-dark", 1, true)
    }
}
