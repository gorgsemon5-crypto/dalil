package com.youssefhossam.dalil

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.Drawable
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import kotlin.math.max

/**
 * The engraving beside each settings section title: two thin line-art glyphs for the things Dalil
 * actually drives - cursor, keyboard, mic, terminal, wifi, bluetooth, battery, app grid, screenshot,
 * send, the Android robot and a notification. One stroke weight, one ink, different sizes and
 * angles per section, always in the free half of the row so no glyph ever sits under a word.
 * Drawn with Canvas paths: no bitmaps, nothing to decode, nothing that scales with the screen.
 */
class DiveIconField(private val seed: Int = 0) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = DivePalette.DETAIL
    }
    private val path = Path()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val dp = w / 390f
        // Two glyphs per section title, in the free half of the row, never under the words.
        for (k in 0 until 2) {
            val icon = ICONS[(seed * 3 + k * 5 + 4).mod(ICONS.size)]
            val cx = w * (0.13f + 0.17f * k)
            val cy = h * 0.5f
            val size = dp * (17f + 3f * k)
            paint.strokeWidth = max(1f, size * 0.055f)
            paint.alpha = 56 - 10 * k
            val save = canvas.save()
            canvas.rotate((((seed * 7 + k * 11) % 30) - 15).toFloat(), cx, cy)
            for (s in icon) {
                path.reset()
                var i = 0
                while (i + 1 < s.size) {
                    val x = cx + s[i] * size
                    val y = cy + s[i + 1] * size
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    i += 2
                }
                canvas.drawPath(path, paint)
            }
            for (c in CIRCLES[(seed * 3 + k * 5 + 4).mod(ICONS.size)]) {
                canvas.drawCircle(cx + c[0] * size, cy + c[1] * size, c[2] * size, paint)
            }
            canvas.restoreToCount(save)
        }
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        private val ICONS: Array<Array<FloatArray>> = arrayOf(
            // cursor
            arrayOf(floatArrayOf(-0.3000f, -0.4400f, 0.3200f, -0.0200f, 0.0200f, 0.0400f, -0.0800f, 0.4400f, -0.3000f, -0.4400f)),
            // keyboard
            arrayOf(floatArrayOf(-0.4400f, -0.2200f, 0.4400f, -0.2200f, 0.4400f, 0.1400f, -0.4400f, 0.1400f, -0.4400f, -0.2200f)),
            // mic
            arrayOf(floatArrayOf(-0.1600f, -0.4000f, 0.1600f, -0.4000f, 0.1600f, -0.1000f, -0.1600f, -0.1000f, -0.1600f, -0.4000f), floatArrayOf(0.3000f, -0.1000f, 0.2853f, -0.0073f, 0.2427f, 0.0763f, 0.1763f, 0.1427f, 0.0927f, 0.1853f, 0.0000f, 0.2000f, -0.0927f, 0.1853f, -0.1763f, 0.1427f, -0.2427f, 0.0763f, -0.2853f, -0.0073f, -0.3000f, -0.1000f), floatArrayOf(0.0000f, 0.2000f, 0.0000f, 0.4000f), floatArrayOf(-0.1600f, 0.4000f, 0.1600f, 0.4000f)),
            // terminal
            arrayOf(floatArrayOf(-0.4600f, -0.3200f, 0.4600f, -0.3200f, 0.4600f, 0.3200f, -0.4600f, 0.3200f, -0.4600f, -0.3200f), floatArrayOf(-0.3000f, -0.1400f, -0.1400f, 0.0200f, -0.3000f, 0.1800f), floatArrayOf(0.0200f, 0.1800f, 0.2800f, 0.1800f)),
            // wifi
            arrayOf(floatArrayOf(-0.3988f, 0.0340f, -0.3635f, -0.0279f, -0.3188f, -0.0833f, -0.2657f, -0.1307f, -0.2056f, -0.1690f, -0.1401f, -0.1971f, -0.0710f, -0.2142f, -0.0000f, -0.2200f, 0.0710f, -0.2142f, 0.1401f, -0.1971f, 0.2056f, -0.1690f, 0.2657f, -0.1307f, 0.3188f, -0.0833f, 0.3635f, -0.0279f, 0.3988f, 0.0340f), floatArrayOf(-0.2561f, 0.0839f, -0.2275f, 0.0401f, -0.1915f, 0.0022f, -0.1494f, -0.0286f, -0.1023f, -0.0513f, -0.0520f, -0.0653f, -0.0000f, -0.0700f, 0.0520f, -0.0653f, 0.1023f, -0.0513f, 0.1494f, -0.0286f, 0.1915f, 0.0022f, 0.2275f, 0.0401f, 0.2561f, 0.0839f), floatArrayOf(-0.1187f, 0.1458f, -0.1014f, 0.1235f, -0.0799f, 0.1050f, -0.0552f, 0.0913f, -0.0282f, 0.0829f, -0.0000f, 0.0800f, 0.0282f, 0.0829f, 0.0552f, 0.0913f, 0.0799f, 0.1050f, 0.1014f, 0.1235f, 0.1187f, 0.1458f)),
            // bluetooth
            arrayOf(floatArrayOf(0.0000f, -0.4400f, 0.2800f, -0.1600f, -0.2600f, 0.1400f, 0.2800f, 0.4400f, 0.0000f, 0.1800f, 0.0000f, -0.4400f)),
            // battery
            arrayOf(floatArrayOf(-0.4600f, -0.1800f, 0.2800f, -0.1800f, 0.2800f, 0.1800f, -0.4600f, 0.1800f, -0.4600f, -0.1800f), floatArrayOf(0.3400f, -0.0700f, 0.4600f, -0.0700f, 0.4600f, 0.0700f, 0.3400f, 0.0700f), floatArrayOf(-0.3600f, -0.0800f, -0.2000f, -0.0800f, -0.2000f, 0.0800f, -0.3600f, 0.0800f, -0.3600f, -0.0800f)),
            // grid
            arrayOf(floatArrayOf(-0.4400f, -0.4400f, -0.0600f, -0.4400f, -0.0600f, -0.0600f, -0.4400f, -0.0600f, -0.4400f, -0.4400f), floatArrayOf(0.0600f, -0.4400f, 0.4400f, -0.4400f, 0.4400f, -0.0600f, 0.0600f, -0.0600f, 0.0600f, -0.4400f), floatArrayOf(-0.4400f, 0.0600f, -0.0600f, 0.0600f, -0.0600f, 0.4400f, -0.4400f, 0.4400f, -0.4400f, 0.0600f), floatArrayOf(0.0600f, 0.0600f, 0.4400f, 0.0600f, 0.4400f, 0.4400f, 0.0600f, 0.4400f, 0.0600f, 0.0600f)),
            // screenshot
            arrayOf(floatArrayOf(-0.4400f, -0.1800f, -0.4400f, -0.4400f, -0.1800f, -0.4400f), floatArrayOf(0.1800f, -0.4400f, 0.4400f, -0.4400f, 0.4400f, -0.1800f), floatArrayOf(0.4400f, 0.1800f, 0.4400f, 0.4400f, 0.1800f, 0.4400f), floatArrayOf(-0.1800f, 0.4400f, -0.4400f, 0.4400f, -0.4400f, 0.1800f)),
            // send
            arrayOf(floatArrayOf(-0.4400f, -0.3400f, 0.4400f, 0.0000f, -0.4400f, 0.3400f, -0.2400f, 0.0000f, -0.4400f, -0.3400f), floatArrayOf(-0.2400f, 0.0000f, 0.4400f, 0.0000f)),
            // android
            arrayOf(floatArrayOf(-0.3400f, -0.1600f, -0.3284f, -0.2480f, -0.2944f, -0.3300f, -0.2404f, -0.4004f, -0.1700f, -0.4544f, -0.0880f, -0.4884f, -0.0000f, -0.5000f, 0.0880f, -0.4884f, 0.1700f, -0.4544f, 0.2404f, -0.4004f, 0.2944f, -0.3300f, 0.3284f, -0.2480f, 0.3400f, -0.1600f), floatArrayOf(-0.3400f, -0.1600f, -0.3400f, 0.3000f, 0.3400f, 0.3000f, 0.3400f, -0.1600f), floatArrayOf(-0.2400f, -0.3600f, -0.3400f, -0.4800f), floatArrayOf(0.2400f, -0.3600f, 0.3400f, -0.4800f)),
            // bell
            arrayOf(floatArrayOf(-0.3200f, -0.0600f, -0.3091f, -0.1428f, -0.2771f, -0.2200f, -0.2263f, -0.2863f, -0.1600f, -0.3371f, -0.0828f, -0.3691f, -0.0000f, -0.3800f, 0.0828f, -0.3691f, 0.1600f, -0.3371f, 0.2263f, -0.2863f, 0.2771f, -0.2200f, 0.3091f, -0.1428f, 0.3200f, -0.0600f), floatArrayOf(-0.3200f, -0.0600f, -0.3200f, 0.1600f, 0.3200f, 0.1600f, 0.3200f, -0.0600f), floatArrayOf(-0.1000f, 0.1600f, -0.1000f, 0.2800f, 0.1000f, 0.2800f, 0.1000f, 0.1600f), floatArrayOf(0.0000f, -0.3800f, 0.0000f, -0.4200f)),
        )

        private val CIRCLES: Array<Array<FloatArray>> = arrayOf(
            // cursor
            arrayOf(),
            // keyboard
            arrayOf(floatArrayOf(-0.2600f, -0.0500f, 0.0350f), floatArrayOf(-0.0600f, -0.0500f, 0.0350f), floatArrayOf(0.1400f, -0.0500f, 0.0350f), floatArrayOf(-0.1600f, 0.0700f, 0.0300f), floatArrayOf(0.0600f, 0.0700f, 0.0300f)),
            // mic
            arrayOf(),
            // terminal
            arrayOf(),
            // wifi
            arrayOf(floatArrayOf(0.0000f, 0.3400f, 0.0550f)),
            // bluetooth
            arrayOf(),
            // battery
            arrayOf(),
            // grid
            arrayOf(),
            // screenshot
            arrayOf(),
            // send
            arrayOf(),
            // android
            arrayOf(floatArrayOf(-0.1400f, -0.0400f, 0.0500f), floatArrayOf(0.1400f, -0.0400f, 0.0500f)),
            // bell
            arrayOf(floatArrayOf(0.0000f, 0.3000f, 0.0500f)),
        )

        // x fraction of width, y fraction of page height, size in dp, angle, icon, alpha
        private val PLACEMENTS: Array<FloatArray> = arrayOf(
            floatArrayOf(0.367f, 0.012f, 16f, 17.5f, 0f, 64f),
            floatArrayOf(0.91f, 0.011f, 27f, 15.1f, 8f, 53f),
            floatArrayOf(0.629f, 0.057f, 16f, 18.2f, 2f, 46f),
            floatArrayOf(0.593f, 0.095f, 22f, -1.6f, 9f, 57f),
            floatArrayOf(0.083f, 0.14f, 16f, 12.9f, 4f, 53f),
            floatArrayOf(0.814f, 0.179f, 27f, 20.8f, 11f, 45f),
            floatArrayOf(0.623f, 0.183f, 22f, -21.6f, 7f, 59f),
            floatArrayOf(0.236f, 0.224f, 24f, 2.8f, 1f, 46f),
            floatArrayOf(0.221f, 0.234f, 15f, 8.9f, 9f, 49f),
            floatArrayOf(0.514f, 0.276f, 24f, -5.0f, 3f, 56f),
            floatArrayOf(0.26f, 0.311f, 17f, -7.7f, 10f, 57f),
            floatArrayOf(0.224f, 0.337f, 17f, -6.3f, 5f, 47f),
            floatArrayOf(0.582f, 0.333f, 30f, 16.0f, 1f, 63f),
            floatArrayOf(0.298f, 0.374f, 24f, -9.9f, 7f, 64f),
            floatArrayOf(0.793f, 0.419f, 18f, 8.5f, 2f, 43f),
            floatArrayOf(0.264f, 0.421f, 14f, -21.0f, 10f, 51f),
            floatArrayOf(0.403f, 0.466f, 14f, -6.5f, 4f, 52f),
            floatArrayOf(0.239f, 0.514f, 18f, 2.5f, 11f, 53f),
            floatArrayOf(0.143f, 0.561f, 27f, -1.3f, 6f, 43f),
            floatArrayOf(0.164f, 0.598f, 15f, -21.2f, 1f, 56f),
            floatArrayOf(0.502f, 0.6f, 24f, 19.7f, 9f, 55f),
            floatArrayOf(0.225f, 0.639f, 30f, 4.6f, 3f, 45f),
            floatArrayOf(0.169f, 0.677f, 22f, 14.8f, 10f, 62f),
            floatArrayOf(0.565f, 0.679f, 30f, 12.8f, 6f, 61f),
            floatArrayOf(0.541f, 0.718f, 14f, -3.6f, 0f, 49f),
            floatArrayOf(0.174f, 0.713f, 30f, -13.8f, 8f, 64f),
            floatArrayOf(0.194f, 0.757f, 24f, 6.2f, 2f, 61f),
            floatArrayOf(0.582f, 0.8f, 16f, -7.1f, 9f, 58f),
            floatArrayOf(0.523f, 0.795f, 14f, -2.6f, 5f, 57f),
            floatArrayOf(0.614f, 0.826f, 18f, 19.5f, 11f, 54f),
            floatArrayOf(0.459f, 0.877f, 24f, 6.3f, 6f, 59f),
            floatArrayOf(0.111f, 0.932f, 30f, -18.7f, 1f, 42f),
            floatArrayOf(0.092f, 0.926f, 30f, -0.9f, 9f, 62f),
            floatArrayOf(0.231f, 0.974f, 22f, 8.9f, 3f, 58f),
        )
    }
}
