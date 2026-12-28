package com.youssefhossam.dalil

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.fail

/**
 * Screen proofs for the instrumented journeys.
 *
 * Every journey here is judged by the pixels the user would actually see, not by a log line or a return
 * value: the drawing bug this suite exists for returned a cheerful note and drew nothing.
 */
object ScreenProof {

    fun shot(): Bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()

    fun rectOf(sheet: RectF?): Rect {
        if (sheet == null) return Rect(0, 0, 0, 0)
        return Rect(sheet.left.toInt(), sheet.top.toInt(), sheet.right.toInt(), sheet.bottom.toInt())
    }

    private fun clipped(bitmap: Bitmap, area: Rect): Rect = Rect(
        area.left.coerceIn(0, bitmap.width - 1),
        area.top.coerceIn(0, bitmap.height - 1),
        area.right.coerceIn(0, bitmap.width),
        area.bottom.coerceIn(0, bitmap.height),
    )

    /** Pixels darker than [luma] inside [area]: ink on the white paper, and little else. */
    fun darkPixels(bitmap: Bitmap, area: Rect, luma: Int = 120): Int {
        val r = clipped(bitmap, area)
        var count = 0
        var y = r.top
        while (y < r.bottom) {
            var x = r.left
            while (x < r.right) {
                val c = bitmap.getPixel(x, y)
                val l = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
                if (l < luma) count++
                x += 2
            }
            y += 2
        }
        return count
    }

    /** How many pixels differ between two shots: a sheet arriving, ink appearing, a sheet going away. */
    fun changedPixels(a: Bitmap, b: Bitmap, area: Rect? = null): Int {
        val w = minOf(a.width, b.width)
        val h = minOf(a.height, b.height)
        val r = clipped(b, area ?: Rect(0, 0, w, h))
        var count = 0
        var y = r.top
        while (y < r.bottom) {
            var x = r.left
            while (x < r.right) {
                if (a.getPixel(x, y) != b.getPixel(x, y)) count++
                x += 2
            }
            y += 2
        }
        return count
    }

    /** How many different colours a coarse grid of the screen holds: a blank screen has almost none. */
    fun colours(bitmap: Bitmap, step: Int = 16): Int {
        val seen = HashSet<Int>()
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                seen.add(bitmap.getPixel(x, y))
                x += step
            }
            y += step
        }
        return seen.size
    }

    /** Waits for the screen to catch up: ink and windows arrive a frame or two after the call returns. */
    fun await(what: String, timeoutMs: Long = 8_000, check: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            if (check()) return
            SystemClock.sleep(200)
        }
        fail("$what: the screen never showed it within ${timeoutMs}ms")
    }
}
