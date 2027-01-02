package com.youssefhossam.dalil.ink

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// Ported from Freedive (MIT, Copyright (c) 2026 Larry Wang): src/control/kotlin/dev/freedive/PipInkExport.kt

private const val EXPORT_SIZE = 2048

internal fun drawingName(time: LocalDateTime): String {
    val stamp = time.format(DateTimeFormatter.ofPattern("MMM d 'at' HH'h'mm", Locale.US))
    return "Dalil drawing $stamp.png"
}

// The page is inset from the sheet so strokes never touch the paper edge.
internal fun RectF.inkPage() = RectF(this).apply { inset(width() * 0.075f, height() * 0.075f) }

internal fun RectF.inkPaper() = LinearGradient(
    left, top, right, bottom, 0xFFFDFDFD.toInt(), 0xFFF6F6F6.toInt(), Shader.TileMode.CLAMP
)

// Redraw only the model strokes. The screen, cursor and controls never enter the image.
internal fun InkDrawing.writePng(output: OutputStream): Boolean {
    val image = createBitmap(EXPORT_SIZE, EXPORT_SIZE)
    try {
        image.setHasAlpha(false)
        val canvas = Canvas(image)
        val sheet = RectF(0f, 0f, image.width.toFloat(), image.height.toFloat())
        val page = sheet.inkPage()
        val brush = Paint(Paint.ANTI_ALIAS_FLAG)
        brush.shader = sheet.inkPaper()
        canvas.drawRect(sheet, brush)
        brush.shader = null
        for (stroke in strokes) InkLine(stroke, page).paint(canvas, brush, 1f)
        return image.compress(Bitmap.CompressFormat.PNG, 100, output)
    } finally {
        image.recycle()
    }
}

/**
 * Every finished drawing is kept inside the app, so a drawing the user asked for is never lost and
 * never lands in their gallery unless they ask for it.
 */
internal fun Context.saveDrawingPrivate(drawing: InkDrawing): File? {
    val dir = File(filesDir, "drawings").apply { mkdirs() }
    val base = drawingName(LocalDateTime.now()).removeSuffix(".png")
    var target = File(dir, "$base.png")
    var n = 2
    while (target.exists()) target = File(dir, "$base ($n).png").also { n++ }
    return try {
        FileOutputStream(target).use { if (!drawing.writePng(it)) return null }
        target
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        null
    }
}

// Call off the main thread, and only when the user asked for the picture in their gallery.
internal fun Context.saveDrawing(drawing: InkDrawing, current: () -> Boolean): Boolean {
    val resolver = contentResolver
    val images = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val details = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, drawingName(LocalDateTime.now()))
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Dalil")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    var pending: Uri? = null
    var published = false
    try {
        if (!current()) return false
        val item = resolver.insert(images, details) ?: return false
        pending = item
        if (!current()) return false
        if (resolver.openOutputStream(item, "w")?.use { drawing.writePng(it) } != true) return false
        details.clear()
        details.put(MediaStore.Images.Media.IS_PENDING, 0)
        if (!current()) return false
        published = resolver.update(item, details, null, null) == 1
        return published
    } catch (_: IOException) {
        return false
    } catch (_: RuntimeException) {
        return false
    } finally {
        if (pending != null && !published) {
            try {
                resolver.delete(pending, null, null)
            } catch (_: RuntimeException) {
                // MediaStore will expire the unpublished item if storage went away.
            }
        }
    }
}
