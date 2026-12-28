package com.youssefhossam.dalil

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.util.Base64

/**
 * Reads the pixels of one control out of two captures Dalil already took, to tell a silent change
 * from no change at all. Only used when the accessibility tree says nothing moved, so it costs a
 * second capture only in the case that is already uncertain.
 */
internal object ScreenPixels {
    private const val HEADER = "data:image/jpeg;base64,"

    /** True when the pixels under [area] changed; null when either capture is missing or unusable. */
    fun regionChanged(
        before: String?,
        after: String?,
        area: Rect,
        screenWidth: Int,
        screenHeight: Int
    ): Boolean? {
        if (before == null || after == null || area.isEmpty || screenWidth <= 0 || screenHeight <= 0) return null
        val first = decode(before) ?: return null
        val second = decode(after) ?: return null
        if (first.width != second.width || first.height != second.height) return null
        val box = scaled(area, first.width, first.height, screenWidth, screenHeight) ?: return null
        val size = box.width() * box.height()
        if (size <= 0) return null
        val a = IntArray(size)
        val b = IntArray(size)
        return runCatching {
            first.getPixels(a, 0, box.width(), box.left, box.top, box.width(), box.height())
            second.getPixels(b, 0, box.width(), box.left, box.top, box.width(), box.height())
            RegionDiff.changed(a, b)
        }.getOrNull()
    }

    private fun scaled(area: Rect, width: Int, height: Int, screenWidth: Int, screenHeight: Int): Rect? {
        val sx = width.toFloat() / screenWidth
        val sy = height.toFloat() / screenHeight
        val box = Rect(
            (area.left * sx).toInt(),
            (area.top * sy).toInt(),
            (area.right * sx).toInt(),
            (area.bottom * sy).toInt(),
        )
        if (box.width() < 2 || box.height() < 2) return null
        return box.intersect(0, 0, width, height).let { if (it) box else null }
    }

    private fun decode(dataUrl: String): Bitmap? = runCatching {
        val body = if (dataUrl.startsWith(HEADER)) dataUrl.substring(HEADER.length) else dataUrl
        val bytes = Base64.decode(body, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}
