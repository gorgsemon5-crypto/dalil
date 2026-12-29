package com.youssefhossam.dalil

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * The logo, in colour, for the body of a notification.
 *
 * The status bar only takes a monochrome silhouette, and that is the small icon. The picture beside the
 * app name is a normal bitmap, so it carries the real mark: the blue orb, the white plane and the warm
 * bloom, the same artwork as the launcher icon, decoded once and reused.
 */
object NotificationLogo {

    private var cached: Bitmap? = null

    fun bitmap(context: Context): Bitmap? {
        cached?.let { return it }
        val decoded = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.ic_launcher_foreground)
        }.getOrNull() ?: return null
        val side = 192
        val scaled = if (decoded.width != side) Bitmap.createScaledBitmap(decoded, side, side, true) else decoded
        cached = scaled
        return scaled
    }
}
