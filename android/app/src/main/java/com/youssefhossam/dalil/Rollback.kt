package com.youssefhossam.dalil

import android.content.Context
import java.io.File

/**
 * «رجّعني للنسخة اللي فاتت»: a way back after an update that made things worse.
 *
 * Before Dalil hands a new version to the installer it keeps the APK that is running now, in the same
 * cache folder the update itself uses (so the installer can read it without a new permission). The
 * settings row appears only when there really is an older version to go back to, and it is gone again
 * once it has been used.
 */
object Rollback {

    private const val NAME = "previous.apk"
    private const val MIN_BYTES = 1_000_000L

    fun file(context: Context): File = File(File(context.cacheDir, "updates").apply { mkdirs() }, NAME)

    /** Called right before an update is installed: the running APK becomes the way back. */
    fun keep(context: Context): Boolean = runCatching {
        val running = File(context.applicationInfo.sourceDir)
        if (!running.exists() || running.length() < MIN_BYTES) return false
        running.copyTo(file(context), overwrite = true)
        true
    }.getOrDefault(false)

    fun available(context: Context): File? =
        file(context).takeIf { it.exists() && it.length() >= MIN_BYTES }

    /** Hands the kept APK to the installer. The system still asks the user to confirm the downgrade. */
    fun restore(context: Context): Boolean {
        val apk = available(context) ?: return false
        return UpdateInstaller.install(context, apk, keepCurrent = false)
    }

    fun drop(context: Context) {
        runCatching { file(context).delete() }
    }
}
