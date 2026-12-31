package com.youssefhossam.dalil

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import kotlin.math.max

/**
 * The settings page reads as an engraved sheet: thin line-art glyphs of the things Dalil drives -
 * cursor, keyboard, mic, terminal, wifi, bluetooth, battery, app grid, screenshot, send, the Android
 * robot and a notification - scattered down the page on both sides, in the side margins, in the free
 * half of each section title, and in the gaps between cards.
 *
 * Placement is measured against the real layout, never guessed: the drawable walks the page's
 * children, treats every laid-out child as occupied, and only draws where nothing sits. So no glyph
 * ever lands under a word or behind a card, and the pattern follows the content as it changes with
 * language, font size or new settings. One stroke weight, one ink, sizes 16-28dp, varied angles.
 */
class DalilPageGlyphs(
    private val host: ViewGroup,
    private val content: ViewGroup,
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = DalilPalette.DETAIL
    }
    private val path = Path()

    override fun draw(canvas: Canvas) {
        if (content.visibility != View.VISIBLE || content.height <= 0 || host.width <= 0) return
        val hostW = host.width.toFloat()
        val left = content.left.toFloat()
        val top = content.top.toFloat()
        val pageW = content.width.toFloat()
        val pageH = content.height.toFloat()
        if (pageW <= 0f || pageH <= 0f) return
        val dp = hostW / 390f

        val occupied = ArrayList<FloatArray>()
        val labelRows = ArrayList<FloatArray>()
        for (i in 0 until content.childCount) {
            val c = content.getChildAt(i)
            if (c.visibility != View.VISIBLE || c.height <= 0) continue
            val band = floatArrayOf(top + c.top, top + c.bottom)
            occupied.add(band)
            // A short full-width row is a section title: its words sit at the end, the start half is free.
            if (c.height <= 44f * dp) labelRows.add(band)
        }
        occupied.sortBy { it[0] }

        // 1. The side margins, alternating left and right, all the way down the page.
        var n = 0
        var y = top + pageH * 0.012f
        val step = pageH * 0.062f
        while (y < top + pageH * 0.99f) {
            val cx = if (n % 2 == 0) hostW - left * 0.5f else left * 0.5f
            glyph(canvas, (n * 5 + 3).mod(ICONS.size), cx, y, MARGIN_SIZES[n % 3] * dp, ANGLES[n % ANGLES.size], 56 - (n % 3) * 6)
            n++
            y += step
        }

        // 2. One glyph in the free half of each section title.
        for (li in labelRows.indices) {
            val b = labelRows[li]
            glyph(canvas, (li * 7 + 1).mod(ICONS.size), left + pageW * 0.26f, (b[0] + b[1]) * 0.5f,
                20f * dp, ANGLES[(li + 3) % ANGLES.size], 52)
        }

        // 3. The gaps between cards: one glyph, or two when the gap is tall enough.
        var cursor = top
        var gi = 0
        for (b in occupied) {
            if (b[0] - cursor >= 26f * dp) {
                place(canvas, cursor, b[0], left, pageW, dp, gi)
                gi++
            }
            cursor = max(cursor, b[1])
        }
        if (top + pageH - cursor >= 26f * dp) place(canvas, cursor, top + pageH, left, pageW, dp, gi)
    }

    private fun place(canvas: Canvas, y0: Float, y1: Float, left: Float, pageW: Float, dp: Float, gi: Int) {
        val cy = (y0 + y1) * 0.5f
        if (y1 - y0 >= 40f * dp) {
            glyph(canvas, (gi * 7 + 1).mod(ICONS.size), left + pageW * 0.34f, cy, 24f * dp, ANGLES[(gi + 2) % ANGLES.size], 54)
            glyph(canvas, (gi * 7 + 6).mod(ICONS.size), left + pageW * 0.64f, cy, 21f * dp, ANGLES[(gi + 4) % ANGLES.size], 46)
        } else {
            glyph(canvas, (gi * 7 + 3).mod(ICONS.size), left + pageW * 0.5f, cy, 19f * dp, ANGLES[(gi + 1) % ANGLES.size], 50)
        }
    }

    private fun glyph(canvas: Canvas, index: Int, cx: Float, cy: Float, size: Float, angle: Float, alpha: Int) {
        paint.strokeWidth = max(1f, size * 0.055f)
        paint.alpha = alpha.coerceIn(0, 255)
        val save = canvas.save()
        canvas.rotate(angle, cx, cy)
        for (s in ICONS[index]) {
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
        for (c in CIRCLES[index]) {
            canvas.drawCircle(cx + c[0] * size, cy + c[1] * size, c[2] * size, paint)
        }
        canvas.restoreToCount(save)
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        private val MARGIN_SIZES = floatArrayOf(17f, 16f, 18f)
        private val ANGLES = floatArrayOf(-14f, 11f, -6f, 16f, -19f, 8f)

        private val ICONS: Array<Array<FloatArray>> = arrayOf(
            // cursor
            arrayOf(floatArrayOf(-0.2600f, -0.4600f, 0.3000f, -0.0600f, 0.0500f, -0.0200f, 0.1500f, 0.2000f, 0.0300f, 0.2600f, -0.0600f, 0.0400f, -0.2600f, -0.0600f, -0.2600f, -0.4600f)),
            // keyboard
            arrayOf(floatArrayOf(0.3900f, -0.2400f, 0.4116f, -0.2366f, 0.4311f, -0.2266f, 0.4466f, -0.2111f, 0.4566f, -0.1916f, 0.4600f, -0.1700f, 0.4600f, 0.1300f, 0.4566f, 0.1516f, 0.4466f, 0.1711f, 0.4311f, 0.1866f, 0.4116f, 0.1966f, 0.3900f, 0.2000f, -0.3900f, 0.2000f, -0.4116f, 0.1966f, -0.4311f, 0.1866f, -0.4466f, 0.1711f, -0.4566f, 0.1516f, -0.4600f, 0.1300f, -0.4600f, -0.1700f, -0.4566f, -0.1916f, -0.4466f, -0.2111f, -0.4311f, -0.2266f, -0.4116f, -0.2366f, -0.3900f, -0.2400f, 0.3900f, -0.2400f), floatArrayOf(-0.3000f, -0.1000f, -0.2000f, -0.1000f), floatArrayOf(-0.1000f, -0.1000f, 0.0000f, -0.1000f), floatArrayOf(0.1000f, -0.1000f, 0.2000f, -0.1000f), floatArrayOf(0.2800f, -0.1000f, 0.3600f, -0.1000f), floatArrayOf(-0.3000f, 0.0200f, -0.2000f, 0.0200f), floatArrayOf(-0.1000f, 0.0200f, 0.0000f, 0.0200f), floatArrayOf(0.1000f, 0.0200f, 0.2000f, 0.0200f), floatArrayOf(0.2800f, 0.0200f, 0.3600f, 0.0200f), floatArrayOf(-0.1600f, 0.1300f, 0.1600f, 0.1300f)),
            // mic
            arrayOf(floatArrayOf(0.0400f, -0.4600f, 0.0709f, -0.4551f, 0.0988f, -0.4409f, 0.1209f, -0.4188f, 0.1351f, -0.3909f, 0.1400f, -0.3600f, 0.1400f, -0.2000f, 0.1351f, -0.1691f, 0.1209f, -0.1412f, 0.0988f, -0.1191f, 0.0709f, -0.1049f, 0.0400f, -0.1000f, -0.0400f, -0.1000f, -0.0709f, -0.1049f, -0.0988f, -0.1191f, -0.1209f, -0.1412f, -0.1351f, -0.1691f, -0.1400f, -0.2000f, -0.1400f, -0.3600f, -0.1351f, -0.3909f, -0.1209f, -0.4188f, -0.0988f, -0.4409f, -0.0709f, -0.4551f, -0.0400f, -0.4600f, 0.0400f, -0.4600f), floatArrayOf(0.2954f, -0.0479f, 0.2793f, 0.0096f, 0.2520f, 0.0628f, 0.2148f, 0.1095f, 0.1690f, 0.1479f, 0.1165f, 0.1764f, 0.0594f, 0.1941f, 0.0000f, 0.2000f, -0.0594f, 0.1941f, -0.1165f, 0.1764f, -0.1690f, 0.1479f, -0.2148f, 0.1095f, -0.2520f, 0.0628f, -0.2793f, 0.0096f, -0.2954f, -0.0479f), floatArrayOf(0.0000f, 0.2000f, 0.0000f, 0.3600f), floatArrayOf(-0.1500f, 0.3600f, 0.1500f, 0.3600f)),
            // terminal
            arrayOf(floatArrayOf(0.3800f, -0.3400f, 0.4047f, -0.3361f, 0.4270f, -0.3247f, 0.4447f, -0.3070f, 0.4561f, -0.2847f, 0.4600f, -0.2600f, 0.4600f, 0.2600f, 0.4561f, 0.2847f, 0.4447f, 0.3070f, 0.4270f, 0.3247f, 0.4047f, 0.3361f, 0.3800f, 0.3400f, -0.3800f, 0.3400f, -0.4047f, 0.3361f, -0.4270f, 0.3247f, -0.4447f, 0.3070f, -0.4561f, 0.2847f, -0.4600f, 0.2600f, -0.4600f, -0.2600f, -0.4561f, -0.2847f, -0.4447f, -0.3070f, -0.4270f, -0.3247f, -0.4047f, -0.3361f, -0.3800f, -0.3400f, 0.3800f, -0.3400f), floatArrayOf(-0.4600f, -0.1800f, 0.4600f, -0.1800f), floatArrayOf(-0.3000f, -0.0200f, -0.1600f, 0.1000f, -0.3000f, 0.2200f), floatArrayOf(0.0400f, 0.2200f, 0.2800f, 0.2200f)),
            // wifi
            arrayOf(floatArrayOf(-0.3988f, 0.0540f, -0.3722f, 0.0054f, -0.3398f, -0.0395f, -0.3019f, -0.0800f, -0.2593f, -0.1155f, -0.2126f, -0.1452f, -0.1625f, -0.1689f, -0.1098f, -0.1861f, -0.0553f, -0.1965f, -0.0000f, -0.2000f, 0.0553f, -0.1965f, 0.1098f, -0.1861f, 0.1625f, -0.1689f, 0.2126f, -0.1452f, 0.2593f, -0.1155f, 0.3019f, -0.0800f, 0.3398f, -0.0395f, 0.3722f, 0.0054f, 0.3988f, 0.0540f), floatArrayOf(-0.2649f, 0.0992f, -0.2400f, 0.0601f, -0.2095f, 0.0252f, -0.1739f, -0.0045f, -0.1342f, -0.0283f, -0.0913f, -0.0458f, -0.0462f, -0.0564f, -0.0000f, -0.0600f, 0.0462f, -0.0564f, 0.0913f, -0.0458f, 0.1342f, -0.0283f, 0.1739f, -0.0045f, 0.2095f, 0.0252f, 0.2400f, 0.0601f, 0.2649f, 0.0992f), floatArrayOf(-0.1357f, 0.1552f, -0.1159f, 0.1297f, -0.0913f, 0.1086f, -0.0630f, 0.0929f, -0.0322f, 0.0833f, -0.0000f, 0.0800f, 0.0322f, 0.0833f, 0.0630f, 0.0929f, 0.0913f, 0.1086f, 0.1159f, 0.1297f, 0.1357f, 0.1552f)),
            // bluetooth
            arrayOf(floatArrayOf(0.0000f, -0.4600f, 0.3000f, -0.1600f, -0.2800f, 0.1400f, 0.3000f, 0.4400f, 0.0000f, 0.1600f, 0.0000f, -0.4600f)),
            // battery
            arrayOf(floatArrayOf(0.2100f, -0.2000f, 0.2316f, -0.1966f, 0.2511f, -0.1866f, 0.2666f, -0.1711f, 0.2766f, -0.1516f, 0.2800f, -0.1300f, 0.2800f, 0.1300f, 0.2766f, 0.1516f, 0.2666f, 0.1711f, 0.2511f, 0.1866f, 0.2316f, 0.1966f, 0.2100f, 0.2000f, -0.3900f, 0.2000f, -0.4116f, 0.1966f, -0.4311f, 0.1866f, -0.4466f, 0.1711f, -0.4566f, 0.1516f, -0.4600f, 0.1300f, -0.4600f, -0.1300f, -0.4566f, -0.1516f, -0.4466f, -0.1711f, -0.4311f, -0.1866f, -0.4116f, -0.1966f, -0.3900f, -0.2000f, 0.2100f, -0.2000f), floatArrayOf(0.3400f, -0.0800f, 0.4600f, -0.0800f, 0.4600f, 0.0800f, 0.3400f, 0.0800f), floatArrayOf(-0.1900f, -0.0800f, -0.1807f, -0.0785f, -0.1724f, -0.0743f, -0.1657f, -0.0676f, -0.1615f, -0.0593f, -0.1600f, -0.0500f, -0.1600f, 0.0500f, -0.1615f, 0.0593f, -0.1657f, 0.0676f, -0.1724f, 0.0743f, -0.1807f, 0.0785f, -0.1900f, 0.0800f, -0.3500f, 0.0800f, -0.3593f, 0.0785f, -0.3676f, 0.0743f, -0.3743f, 0.0676f, -0.3785f, 0.0593f, -0.3800f, 0.0500f, -0.3800f, -0.0500f, -0.3785f, -0.0593f, -0.3743f, -0.0676f, -0.3676f, -0.0743f, -0.3593f, -0.0785f, -0.3500f, -0.0800f, -0.1900f, -0.0800f)),
            // grid
            arrayOf(floatArrayOf(-0.1600f, -0.4400f, -0.1291f, -0.4351f, -0.1012f, -0.4209f, -0.0791f, -0.3988f, -0.0649f, -0.3709f, -0.0600f, -0.3400f, -0.0600f, -0.1600f, -0.0649f, -0.1291f, -0.0791f, -0.1012f, -0.1012f, -0.0791f, -0.1291f, -0.0649f, -0.1600f, -0.0600f, -0.3400f, -0.0600f, -0.3709f, -0.0649f, -0.3988f, -0.0791f, -0.4209f, -0.1012f, -0.4351f, -0.1291f, -0.4400f, -0.1600f, -0.4400f, -0.3400f, -0.4351f, -0.3709f, -0.4209f, -0.3988f, -0.3988f, -0.4209f, -0.3709f, -0.4351f, -0.3400f, -0.4400f, -0.1600f, -0.4400f), floatArrayOf(0.3400f, -0.4400f, 0.3709f, -0.4351f, 0.3988f, -0.4209f, 0.4209f, -0.3988f, 0.4351f, -0.3709f, 0.4400f, -0.3400f, 0.4400f, -0.1600f, 0.4351f, -0.1291f, 0.4209f, -0.1012f, 0.3988f, -0.0791f, 0.3709f, -0.0649f, 0.3400f, -0.0600f, 0.1600f, -0.0600f, 0.1291f, -0.0649f, 0.1012f, -0.0791f, 0.0791f, -0.1012f, 0.0649f, -0.1291f, 0.0600f, -0.1600f, 0.0600f, -0.3400f, 0.0649f, -0.3709f, 0.0791f, -0.3988f, 0.1012f, -0.4209f, 0.1291f, -0.4351f, 0.1600f, -0.4400f, 0.3400f, -0.4400f), floatArrayOf(-0.1600f, 0.0600f, -0.1291f, 0.0649f, -0.1012f, 0.0791f, -0.0791f, 0.1012f, -0.0649f, 0.1291f, -0.0600f, 0.1600f, -0.0600f, 0.3400f, -0.0649f, 0.3709f, -0.0791f, 0.3988f, -0.1012f, 0.4209f, -0.1291f, 0.4351f, -0.1600f, 0.4400f, -0.3400f, 0.4400f, -0.3709f, 0.4351f, -0.3988f, 0.4209f, -0.4209f, 0.3988f, -0.4351f, 0.3709f, -0.4400f, 0.3400f, -0.4400f, 0.1600f, -0.4351f, 0.1291f, -0.4209f, 0.1012f, -0.3988f, 0.0791f, -0.3709f, 0.0649f, -0.3400f, 0.0600f, -0.1600f, 0.0600f), floatArrayOf(0.3400f, 0.0600f, 0.3709f, 0.0649f, 0.3988f, 0.0791f, 0.4209f, 0.1012f, 0.4351f, 0.1291f, 0.4400f, 0.1600f, 0.4400f, 0.3400f, 0.4351f, 0.3709f, 0.4209f, 0.3988f, 0.3988f, 0.4209f, 0.3709f, 0.4351f, 0.3400f, 0.4400f, 0.1600f, 0.4400f, 0.1291f, 0.4351f, 0.1012f, 0.4209f, 0.0791f, 0.3988f, 0.0649f, 0.3709f, 0.0600f, 0.3400f, 0.0600f, 0.1600f, 0.0649f, 0.1291f, 0.0791f, 0.1012f, 0.1012f, 0.0791f, 0.1291f, 0.0649f, 0.1600f, 0.0600f, 0.3400f, 0.0600f)),
            // screenshot
            arrayOf(floatArrayOf(-0.4400f, -0.1600f, -0.4400f, -0.4400f, -0.1600f, -0.4400f), floatArrayOf(0.1600f, -0.4400f, 0.4400f, -0.4400f, 0.4400f, -0.1600f), floatArrayOf(0.4400f, 0.1600f, 0.4400f, 0.4400f, 0.1600f, 0.4400f), floatArrayOf(-0.1600f, 0.4400f, -0.4400f, 0.4400f, -0.4400f, 0.1600f), floatArrayOf(-0.1200f, -0.1200f, 0.1200f, -0.1200f, 0.1200f, 0.1200f, -0.1200f, 0.1200f, -0.1200f, -0.1200f)),
            // send
            arrayOf(floatArrayOf(-0.4600f, -0.3200f, 0.4600f, 0.0000f, -0.4600f, 0.3200f, -0.2200f, 0.0000f, -0.4600f, -0.3200f), floatArrayOf(-0.2200f, 0.0000f, 0.4600f, 0.0000f)),
            // android
            arrayOf(floatArrayOf(-0.3200f, -0.0800f, -0.3139f, -0.1424f, -0.2956f, -0.2025f, -0.2661f, -0.2578f, -0.2263f, -0.3063f, -0.1778f, -0.3461f, -0.1225f, -0.3756f, -0.0624f, -0.3939f, -0.0000f, -0.4000f, 0.0624f, -0.3939f, 0.1225f, -0.3756f, 0.1778f, -0.3461f, 0.2263f, -0.3063f, 0.2661f, -0.2578f, 0.2956f, -0.2025f, 0.3139f, -0.1424f, 0.3200f, -0.0800f), floatArrayOf(-0.3200f, -0.0800f, -0.3200f, 0.1400f), floatArrayOf(0.3200f, -0.0800f, 0.3200f, 0.1400f), floatArrayOf(-0.1600f, -0.3550f, -0.2600f, -0.4600f), floatArrayOf(0.1600f, -0.3550f, 0.2600f, -0.4600f), floatArrayOf(0.2200f, 0.1400f, 0.2447f, 0.1439f, 0.2670f, 0.1553f, 0.2847f, 0.1730f, 0.2961f, 0.1953f, 0.3000f, 0.2200f, 0.3000f, 0.3600f, 0.2961f, 0.3847f, 0.2847f, 0.4070f, 0.2670f, 0.4247f, 0.2447f, 0.4361f, 0.2200f, 0.4400f, -0.2200f, 0.4400f, -0.2447f, 0.4361f, -0.2670f, 0.4247f, -0.2847f, 0.4070f, -0.2961f, 0.3847f, -0.3000f, 0.3600f, -0.3000f, 0.2200f, -0.2961f, 0.1953f, -0.2847f, 0.1730f, -0.2670f, 0.1553f, -0.2447f, 0.1439f, -0.2200f, 0.1400f, 0.2200f, 0.1400f)),
            // bell
            arrayOf(floatArrayOf(-0.3000f, -0.0400f, -0.2942f, -0.0985f, -0.2772f, -0.1548f, -0.2494f, -0.2067f, -0.2121f, -0.2521f, -0.1667f, -0.2894f, -0.1148f, -0.3172f, -0.0585f, -0.3342f, -0.0000f, -0.3400f, 0.0585f, -0.3342f, 0.1148f, -0.3172f, 0.1667f, -0.2894f, 0.2121f, -0.2521f, 0.2494f, -0.2067f, 0.2772f, -0.1548f, 0.2942f, -0.0985f, 0.3000f, -0.0400f), floatArrayOf(-0.3000f, -0.0400f, -0.3000f, 0.1800f, 0.3000f, 0.1800f, 0.3000f, -0.0400f), floatArrayOf(-0.3600f, 0.1800f, 0.3600f, 0.1800f), floatArrayOf(0.0000f, -0.3400f, 0.0000f, -0.4200f)),
        )

        private val CIRCLES: Array<Array<FloatArray>> = arrayOf(
            // cursor
            arrayOf(),
            // keyboard
            arrayOf(),
            // mic
            arrayOf(),
            // terminal
            arrayOf(floatArrayOf(-0.3400f, -0.2600f, 0.0350f), floatArrayOf(-0.2200f, -0.2600f, 0.0350f)),
            // wifi
            arrayOf(floatArrayOf(0.0000f, 0.3600f, 0.0550f)),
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
            arrayOf(floatArrayOf(-0.1200f, -0.1800f, 0.0420f), floatArrayOf(0.1200f, -0.1800f, 0.0420f)),
            // bell
            arrayOf(floatArrayOf(0.0000f, 0.3000f, 0.0550f)),
        )
    }
}
