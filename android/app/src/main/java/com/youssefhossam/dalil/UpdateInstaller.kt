package com.youssefhossam.dalil

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File

/**
 * Downloads an update inside the app, verifies it and hands it to the system installer.
 *
 * It prefers the patch built from the version installed here and falls back to the full APK when the
 * patch is missing, does not fit or fails a check. Nothing here opens a browser: the download runs in
 * the app, reports its progress, and can be cancelled.
 */
object UpdateInstaller {
    private const val MANIFEST = "update.json"
    private const val TAG = "DalilUpdate"

    enum class Phase { Idle, Downloading, Verifying, Ready, NeedsPermission, Failed }

    /** Everything the update card needs to draw itself. */
    data class State(
        val phase: Phase = Phase.Idle,
        val done: Long = 0,
        val total: Long = 0,
        val note: String? = null,
        val apk: File? = null,
    ) {
        val fraction: Float get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var dir: File? = null

    @Volatile
    var state: State = State()
        private set

    /** The screen listens while it is visible; the download itself does not depend on it. */
    @Volatile
    var listener: ((State) -> Unit)? = null

    private fun publish(next: State) {
        state = next
        listener?.invoke(next)
    }

    fun start(context: Context, latest: String) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        val work = File(app.cacheDir, "updates").apply { mkdirs() }
        dir = work
        publish(State(Phase.Downloading))
        job = scope.launch {
            try {
                run(app, work, latest)
            } catch (t: Throwable) {
                if (job?.isCancelled == true) {
                    publish(State(Phase.Idle))
                } else {
                    publish(State(Phase.Failed, note = t.message))
                }
            }
        }
    }

    fun cancel() {
        job?.cancel()
        dir?.listFiles()?.forEach { it.delete() }
        publish(State(Phase.Idle))
    }

    private suspend fun run(app: Context, work: File, latest: String) {
        val manifest = runCatching { fetchText("${Updates.RELEASE_BASE}/$MANIFEST") }
            .getOrNull()?.let(UpdateManifestParser::parse)

        val entry = manifest?.takeIf { it.version == latest }
            ?.let { UpdateManifestParser.patchFor(it, BuildConfig.VERSION_NAME) }
        if (entry != null) {
            val built = runCatching {
                val patch = File(work, entry.asset)
                download("${Updates.RELEASE_BASE}/${entry.asset}", patch)
                publish(State(Phase.Verifying, total = 1, done = 1))
                check(Patch.hex(Patch.sha256(patch)) == entry.sha256) { "patch digest" }
                val rebuilt = File(work, "Dalil-${manifest.version}.apk")
                val digest = Patch.apply(File(app.applicationInfo.sourceDir), patch, rebuilt)
                    ?: error("patch does not fit this build")
                check(Patch.hex(digest) == manifest.sha256) { "rebuilt digest" }
                check(sameSignature(app, rebuilt)) { "signature" }
                patch.delete()
                rebuilt
            }.getOrNull()
            if (built != null) {
                ready(app, built)
                return
            }
        }

        // The full APK, still inside the app.
        val apk = File(work, "Dalil-${latest}.apk")
        download(Updates.APK_URL, apk)
        publish(State(Phase.Verifying, total = 1, done = 1))
        val expected = manifest?.takeIf { it.version == latest }?.sha256
        if (expected != null) check(Patch.hex(Patch.sha256(apk)) == expected) { "download digest" }
        check(looksLikeApk(apk)) { "not an apk" }
        check(isOurPackage(app, apk, latest)) { "wrong package" }
        check(sameSignature(app, apk)) { "signature" }
        ready(app, apk)
    }

    private fun ready(app: Context, apk: File) {
        publish(State(if (canInstall(app)) Phase.Ready else Phase.NeedsPermission, apk = apk,
            total = 1, done = 1))
    }

    /** True when Android lets this app hand an APK to the package installer. */
    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /** The system screen where the user allows Dalil to install apps. */
    fun openInstallPermission(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /** Hands a verified APK to the system installer. Returns false when nothing could take it. */
    fun install(context: Context, apk: File, keepCurrent: Boolean = true): Boolean {
        // A way back: the version that is running now is copied before the new one is handed over.
        if (keepCurrent && apk.absolutePath != Rollback.file(context).absolutePath) Rollback.keep(context)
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
        Http.download.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) {
                L.w(TAG, "update metadata failed: HTTP ${response.code}")
                error("network")
            }
            response.body.string()
        }

    private suspend fun download(url: String, into: File) {
        // GitHub answers a release asset with a 302 to its object store, so this client follows redirects.
        val response = Http.download.newCall(Request.Builder().url(url).build()).execute()
        response.use {
            if (!it.isSuccessful) {
                L.w(TAG, "update download failed: HTTP ${it.code} for $url")
                error("network")
            }
            val total = it.body.contentLength().takeIf { n -> n > 0 } ?: 0L
            var done = 0L
            var lastPublish = 0L
            it.body.byteStream().use { input ->
                into.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        if (job?.isCancelled == true) {
                            into.delete()
                            return
                        }
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - lastPublish > 200) {
                            lastPublish = now
                            publish(State(Phase.Downloading, done = done, total = total))
                        }
                    }
                }
            }
            publish(State(Phase.Downloading, done = done, total = if (total > 0) total else done))
        }
    }

    /** A download that is really a zip starts with PK\u0003\u0004; an HTML error page does not. */
    private fun looksLikeApk(apk: File): Boolean = runCatching {
        apk.inputStream().use { input ->
            val head = ByteArray(4)
            if (input.read(head) != 4) return@runCatching false
            head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() &&
                head[2] == 3.toByte() && head[3] == 4.toByte()
        }
    }.getOrDefault(false)

    /** The archive must declare Dalil's package name and the version this release claims. */
    @Suppress("DEPRECATION")
    private fun isOurPackage(context: Context, apk: File, version: String): Boolean = runCatching {
        val info = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0) ?: return false
        info.packageName == context.packageName && info.versionName == version
    }.getOrDefault(false)

    /** The downloaded APK must be signed by the same key as the copy already on the phone. */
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
