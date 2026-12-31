package com.youssefhossam.dalil

import android.content.Context
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/**
 * The Arabic model file that tinyasr reads, and the one download that fetches it.
 *
 * The model is 31 MB compressed (47.7 MB on disk), so it does not ship inside the APK: the app is downloaded over
 * mobile data and an update that carries the model would be paid for again on every release. It arrives once,
 * from the model's own publisher (Apache-2.0), and stays in the app's private folder across updates.
 *
 * Everything here is honest about what happened: a download that stopped, a file that arrived incomplete, a file
 * that is not the model we asked for. Each has its own code, so the screen can say it in words.
 */
object TinyAsrModel {

    const val TAG = "Dalil"

    /** The model's publisher: the same files the library's README points at. */
    const val SOURCE_URL = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/ar.tzf.gz"

    /** The exact file this app expects: its size and its SHA-256, so a half download can never be loaded. */
    const val GZ_BYTES = 31_288_180L
    const val GZ_SHA256 = "ab77dcb6a17fd2b4b0d0ecf1534f6b1147ab28dbabcd6e5a4c4340bdd5eeb4e3"

    /** The unpacked model: what the library reads, and the size the settings row shows. */
    const val MODEL_BYTES = 47_732_701L

    /** A model file starts with this, so an HTML error page saved as a model is refused before it is loaded. */
    private val MAGIC = byteArrayOf('T'.code.toByte(), 'Z'.code.toByte(), 'F'.code.toByte())

    private const val GZ_NAME = "ar.tzf.gz"
    private const val MODEL_NAME = "ar.tzf"
    private const val VAD_NAME = "silero_vad.onnx"

    /** The app's own VAD asset, the same file the library ships with. Copied out because the library wants a path. */
    private const val VAD_ASSET = "vad/silero_vad.onnx"
    private const val VAD_BYTES = 2_204_103L

    enum class State { MISSING, READY, BROKEN }

    data class Info(val state: State, val bytes: Long, val reason: String? = null)

    /** Where the download got to. [stage] is one of [STAGE_DOWNLOAD], [STAGE_VERIFY], [STAGE_UNPACK]. */
    data class Progress(val stage: String, val bytes: Long, val total: Long) {
        val percent: Int get() = if (total > 0) ((bytes * 100) / total).toInt().coerceIn(0, 100) else 0
        val megabytes: Int get() = (bytes / (1024 * 1024)).toInt()
        val totalMegabytes: Int get() = (total / (1024 * 1024)).toInt()
    }

    /**
     * The outcome of one download attempt. [code] is what went wrong, in a form the screen can translate:
     * ok, offline, http, short, checksum, unpack, io.
     */
    data class Result(val ok: Boolean, val code: String, val bytes: Long = 0, val detail: String = "")

    const val STAGE_DOWNLOAD = "download"
    const val STAGE_VERIFY = "verify"
    const val STAGE_UNPACK = "unpack"

    fun dir(context: Context): File = File(context.filesDir, "tinyasr")

    fun modelFile(context: Context): File = File(dir(context), MODEL_NAME)

    fun vadFile(context: Context): File = File(dir(context), VAD_NAME)

    /** What the phone has right now, checked on the file itself rather than on a flag that could be stale. */
    fun info(context: Context): Info {
        val model = modelFile(context)
        if (!model.isFile || model.length() == 0L) return Info(State.MISSING, 0)
        if (model.length() != MODEL_BYTES) return Info(State.BROKEN, model.length(), "size")
        if (!startsWithMagic(model)) return Info(State.BROKEN, model.length(), "magic")
        return Info(State.READY, model.length())
    }

    /**
     * Make sure the VAD file is on disk. It is 2 MB that already ship inside the app, so this is a copy, not a
     * download, and it happens once.
     */
    fun ensureVad(context: Context): File? = runCatching {
        val target = vadFile(context)
        if (target.isFile && target.length() == VAD_BYTES) return target
        dir(context).mkdirs()
        context.assets.open(VAD_ASSET).use { input ->
            FileOutputStream(target).use { out -> input.copyTo(out, 64 * 1024) }
        }
        if (target.length() == VAD_BYTES) target else null
    }.getOrElse {
        L.w(TAG, "tinyasr: could not copy the VAD file (${it.message})")
        null
    }

    /**
     * Fetch the model, verify it, unpack it, and put it in place. Only a file that passed every check becomes
     * [modelFile]: the download lands in `.part`, the unpack in `.tmp`, and the rename is the last step.
     */
    fun download(context: Context, onProgress: (Progress) -> Unit): Result {
        val dir = dir(context)
        if (!dir.isDirectory && !dir.mkdirs()) return Result(false, "io", detail = "no folder")
        val part = File(dir, "$GZ_NAME.part")
        val unpacked = File(dir, "$MODEL_NAME.tmp")
        part.delete()
        unpacked.delete()
        return try {
            val request = Request.Builder().url(SOURCE_URL).build()
            var received = 0L
            var total = GZ_BYTES
            Http.download.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    L.w(TAG, "tinyasr model download: HTTP ${response.code}")
                    return Result(false, "http", detail = "HTTP ${response.code}")
                }
                val declared = response.body.contentLength()
                if (declared > 0) total = declared
                var lastPublish = 0L
                response.body.byteStream().use { input ->
                    FileOutputStream(part).use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            received += n
                            val now = System.currentTimeMillis()
                            if (now - lastPublish > 200) {
                                lastPublish = now
                                onProgress(Progress(STAGE_DOWNLOAD, received, total))
                            }
                        }
                    }
                }
            }
            onProgress(Progress(STAGE_DOWNLOAD, received, total))
            if (received != GZ_BYTES) {
                part.delete()
                L.w(TAG, "tinyasr model download stopped at $received of $GZ_BYTES bytes")
                return Result(false, "short", received, "$received/$GZ_BYTES")
            }
            onProgress(Progress(STAGE_VERIFY, 0, GZ_BYTES))
            val digest = sha256(part)
            if (digest != GZ_SHA256) {
                part.delete()
                L.w(TAG, "tinyasr model checksum does not match: $digest")
                return Result(false, "checksum", received, digest.take(12))
            }
            onProgress(Progress(STAGE_UNPACK, 0, MODEL_BYTES))
            var written = 0L
            GZIPInputStream(FileInputStream(part), 64 * 1024).use { input ->
                FileOutputStream(unpacked).use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        written += n
                    }
                }
            }
            if (written != MODEL_BYTES || !startsWithMagic(unpacked)) {
                unpacked.delete()
                part.delete()
                L.w(TAG, "tinyasr model unpacked to $written bytes (expected $MODEL_BYTES)")
                return Result(false, "unpack", written, "$written")
            }
            if (!unpacked.renameTo(modelFile(context))) {
                unpacked.delete()
                part.delete()
                return Result(false, "io", detail = "rename")
            }
            part.delete()
            L.i(TAG, "tinyasr model installed: $MODEL_BYTES bytes")
            Result(true, "ok", MODEL_BYTES)
        } catch (t: Throwable) {
            runCatching { part.delete() }
            runCatching { unpacked.delete() }
            val offline = t is java.io.IOException
            L.w(TAG, "tinyasr model download failed: ${t.javaClass.simpleName} ${t.message.orEmpty()}")
            Result(false, if (offline) "offline" else "io", detail = t.message.orEmpty().take(120))
        }
    }

    /** Free the 47 MB again. The next listen falls back to the engines that were there before. */
    fun delete(context: Context): Boolean = runCatching {
        modelFile(context).delete()
        File(dir(context), "$MODEL_NAME.tmp").delete()
        File(dir(context), "$GZ_NAME.part").delete()
    }.getOrDefault(false)

    /** The one-line state for the settings screen and the log. */
    fun line(context: Context): String {
        val info = info(context)
        val version = if (TinyAsr.available) TinyAsr.version() else 0
        return when {
            !TinyAsr.available -> "المحرك مش موجود على الجهاز ده (${TinyAsr.loadError ?: "?"})"
            info.state == State.MISSING -> "الموديل مش محمّل — نزّله مرة واحدة (31 ميجا)"
            info.state == State.BROKEN -> "ملف الموديل تلف (${info.bytes} بايت) — امسحه ونزّله تاني"
            else -> "الموديل العربي محمّل (${info.bytes / (1024 * 1024)} ميجا) · إصدار المكتبة $version"
        }
    }

    private fun startsWithMagic(file: File): Boolean = runCatching {
        file.inputStream().use { input ->
            val head = ByteArray(MAGIC.size)
            if (input.read(head) != MAGIC.size) return@runCatching false
            MAGIC.indices.all { head[it] == MAGIC[it] }
        }
    }.getOrDefault(false)

    private fun sha256(file: File): String = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")
}
