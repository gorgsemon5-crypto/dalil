package com.youssefhossam.dalil

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

/**
 * Installs the newest release. It prefers the patch built from the version installed here, checks the
 * rebuilt APK against the published SHA-256 and against the installed signing certificate, and falls
 * back to the full APK whenever anything does not add up. A failed patch never blocks the update.
 */
object UpdateInstaller {
    private const val MANIFEST = "update.json"

    /** Runs the update off the main thread. The return value is for logs only: the user sees the installer. */
    suspend fun update(context: Context, latest: String): String = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val manifest = runCatching { fetchText("${Updates.RELEASE_BASE}/$MANIFEST") }
            .getOrNull()?.let(UpdateManifestParser::parse)
        if (manifest != null && manifest.version == latest &&
            UpdateManifestParser.patchFits(manifest, BuildConfig.VERSION_NAME)
        ) {
            val built = runCatching {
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
                install(context, built)
                return@withContext "delta"
            }
        }
        // No patch, a patch for another version, or anything unexpected: the full APK, as before.
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(Updates.APK_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        "full"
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

    private fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.updates", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
