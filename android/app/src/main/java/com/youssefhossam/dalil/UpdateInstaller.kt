package com.youssefhossam.dalil

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

/**
 * Prepares the newest release for installation. It prefers the patch built from the version installed
 * here, checks the rebuilt APK against the published SHA-256 and against the installed signing
 * certificate, and falls back to the full APK whenever anything does not add up.
 */
object UpdateInstaller {
    private const val MANIFEST = "update.json"

    /** What the caller should show and do next. */
    sealed class Result {
        /** A verified APK is on disk and the installer can be opened. */
        data class Ready(val apk: File) : Result()

        /** A verified APK is on disk, but Android has not allowed Dalil to install apps yet. */
        data class Permission(val apk: File) : Result()

        /** Nothing usable could be built, so the browser download was opened instead. */
        data class Full(val reason: String) : Result()
    }

    /** Builds the update off the main thread and reports a short progress label as it goes. */
    suspend fun prepare(context: Context, latest: String, onProgress: (String) -> Unit): Result =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val manifest = runCatching { fetchText("${Updates.RELEASE_BASE}/$MANIFEST") }
                .getOrNull()?.let(UpdateManifestParser::parse)
            if (manifest != null && manifest.version == latest &&
                UpdateManifestParser.patchFits(manifest, BuildConfig.VERSION_NAME)
            ) {
                val built = runCatching {
                    onProgress("patch")
                    val patch = File(dir, manifest.patchAsset!!)
                    download("${Updates.RELEASE_BASE}/${manifest.patchAsset}", patch)
                    check(Patch.hex(Patch.sha256(patch)) == manifest.patchSha256) { "patch digest" }
                    val rebuilt = File(dir, "Dalil-${manifest.version}.apk")
                    val digest = Patch.apply(File(context.applicationInfo.sourceDir), patch, rebuilt)
                        ?: error("patch does not fit this build")
                    check(Patch.hex(digest) == manifest.sha256) { "rebuilt digest" }
                    check(sameSignature(context, rebuilt)) { "signature" }
                    patch.delete()
                    rebuilt
                }.getOrNull()
                if (built != null) {
                    onProgress("ready")
                    return@withContext if (canInstall(context)) Result.Ready(built) else Result.Permission(built)
                }
            }
            // No patch, a patch for another version, or anything unexpected: the full APK, as before.
            onProgress("full")
            val opened = runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(Updates.APK_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.isSuccess
            Result.Full(if (opened) "browser" else "no browser")
        }

    /** True when Android lets this app hand an APK to the package installer. */
    fun canInstall(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    /** The system screen where the user allows Dalil to install apps. */
    fun openInstallPermission(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /** Hands a verified APK to the system installer. Returns false when nothing could take it. */
    fun install(context: Context, apk: File): Boolean {
        if (!canInstall(context)) {
            openInstallPermission(context)
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.updates", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    private fun fetchText(url: String): String =
        Http.auth.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            response.body.string()
        }

    private fun download(url: String, into: File) {
        Http.auth.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            into.outputStream().use { out -> response.body.byteStream().copyTo(out) }
        }
    }

    /** The rebuilt APK must be signed by the same key as the copy already on the phone. */
    @Suppress("DEPRECATION")
    private fun sameSignature(context: Context, apk: File): Boolean {
        val pm = context.packageManager
        val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            .signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet() ?: return false
        val candidate = pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            ?.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet() ?: return false
        return installed.isNotEmpty() && installed == candidate
    }
}
