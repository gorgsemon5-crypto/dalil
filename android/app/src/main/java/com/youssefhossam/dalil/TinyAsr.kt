package com.youssefhossam.dalil

import java.io.File

/**
 * tinyasr: the phone hears the words itself.
 *
 * This is the whole native surface Dalil uses — one thin wrapper over the library's C API (Apache-2.0,
 * https://github.com/dkaraush/tinyasr, vendored build in `android/native`). The library is two shared objects:
 * `libtinyasr.so` (the recogniser) and `libtinyasr_jni.so` (the bridge in `android/native/tinyasr_jni.c`), so the
 * order below matters: the bridge is linked against the recogniser.
 *
 * Nothing here decides anything about the app: [TinyAsrModel] owns the files and [TinyAsrSpeech] owns the audio.
 * If the libraries are missing — an ABI without a build, or a phone that refuses to load them — [loadError] says
 * why and the app keeps using the engines it had.
 */
object TinyAsr {

    const val TAG = "Dalil"

    /** Why the native libraries are unusable on this phone, or null when they loaded. */
    val loadError: String? by lazy {
        try {
            System.loadLibrary("tinyasr")
            System.loadLibrary("tinyasr_jni")
            null
        } catch (t: Throwable) {
            L.w(TAG, "tinyasr libraries did not load: ${t.javaClass.simpleName} ${t.message.orEmpty()}")
            (t.message ?: t.javaClass.simpleName)
        }
    }

    val available: Boolean get() = loadError == null

    /** Set once the load result has been written to the action log, so it is one line and not one per turn. */
    private val noted = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Writes the library load into the action log the first time the engine is used: success with the
     * version, or the exact reason it did not load. A silent `.so` failure would look like «the feature
     * does nothing», which is the complaint this is meant to prevent.
     */
    fun noteLoad(context: android.content.Context) {
        if (!noted.compareAndSet(false, true)) return
        runCatching {
            val log = ActionLog.of(context)
            val error = loadError
            if (error == null) {
                val v = version()
                L.i(TAG, "tinyasr libraries loaded (version=$v)")
                log.add(LogEntry(System.currentTimeMillis(), "speech", "tinyasr loaded · version $v", true))
            } else {
                L.w(TAG, "tinyasr libraries missing: $error")
                log.add(LogEntry(System.currentTimeMillis(), "speech", "tinyasr did not load: $error", false))
            }
        }
    }

    /** The library's API/model version. A model file of another version is refused by the library itself. */
    fun version(): Int = runCatching { nativeVersion() }.getOrDefault(0)

    /** One loaded model pair, shared by every session. Close it when the app stops using the engine. */
    class Models private constructor(internal val handle: Long, val chunkMs: Int, val languages: List<String>) : AutoCloseable {

        @Volatile private var closed = false

        /** One live recognition. One language per session: the model is asked for exactly one code. */
        fun session(language: String = ARABIC, beam: Int = 0, lowCpu: Boolean = false): Session {
            check(!closed) { "the tinyasr models are closed" }
            val h = try {
                nativeSessionNew(handle, language, beam, lowCpu)
            } catch (e: IllegalStateException) {
                throw IllegalStateException(e.message ?: "tinyasr refused the session")
            }
            if (h == 0L) throw IllegalStateException("tinyasr refused the session")
            return Session(h)
        }

        fun setThreads(count: Int) {
            if (!closed) nativeSetThreads(handle, count)
        }

        override fun close() {
            if (closed) return
            closed = true
            nativeFreeModels(handle)
        }

        companion object {
            /**
             * The model's own code for Egyptian Arabic. The model carries the dialects separately (`ar`, `ar-EG`,
             * `ar-Gulf`, ...) and the app is spoken to in Egyptian, so the exact variant is asked for, not "ar".
             */
            const val ARABIC = "ar-EG"

            /** Load the recogniser and the VAD from disk, or null with the library's reason in [error]. */
            fun load(model: File, vad: File): Pair<Models?, String?> {
                if (!available) return null to (loadError ?: "the tinyasr libraries are missing")
                if (!model.isFile) return null to "the model file is missing"
                return try {
                    val handle = nativeLoadModels(model.absolutePath, vad.absolutePath)
                    if (handle == 0L) return null to "tinyasr refused the model"
                    val count = runCatching { nativeLangCount(handle) }.getOrDefault(0)
                    val codes = (0 until count).mapNotNull { i -> runCatching { nativeLang(handle, i) }.getOrNull() }
                    val chunk = runCatching { nativeChunkMs(handle) }.getOrDefault(320).coerceAtLeast(80)
                    Models(handle, chunk, codes) to null
                } catch (e: IllegalStateException) {
                    null to (e.message ?: "tinyasr refused the model")
                } catch (t: Throwable) {
                    null to (t.message ?: t.javaClass.simpleName)
                }
            }
        }
    }

    /** A streaming recognition: push 16 kHz mono floats, read back what changed. Not thread-safe per session. */
    class Session internal constructor(internal val handle: Long) : AutoCloseable {

        @Volatile private var closed = false

        /**
         * Bias the full-context passes toward Dalil's own commands. The library keeps at most 32 phrases; the
         * list is used as-is, so a two-word command is biased as one phrase instead of two loose words.
         */
        fun setPhrases(phrases: List<String>, score: Float = 0f) {
            if (closed) return
            runCatching { nativeSessionSetPhrases(handle, phrases.toTypedArray(), score) }
                .onFailure { L.w(TAG, "tinyasr biasing refused: ${it.message}") }
        }

        /** Feed [count] samples of 16 kHz mono audio; returns the library's JSON events ("" when nothing changed). */
        fun push(pcm: FloatArray, count: Int = pcm.size): String {
            if (closed) return ""
            return runCatching { nativeSessionPush(handle, pcm, count) }.getOrNull().orEmpty()
        }

        /** End of audio: the last events, everything final. */
        fun finish(): String {
            if (closed) return ""
            return runCatching { nativeSessionFinish(handle) }.getOrNull().orEmpty()
        }

        override fun close() {
            if (closed) return
            closed = true
            runCatching { nativeSessionFree(handle) }
        }
    }

    /**
     * Pin the calling thread to the fastest cores, as the library recommends on Android, and return how many
     * there are. Call it on the thread that will push audio, before the first session call.
     */
    fun pinToBigCores(): Int = runCatching { nativePinToBigCores() }.getOrDefault(0)

    private external fun nativeVersion(): Int
    private external fun nativeChunkMs(models: Long): Int
    private external fun nativeLoadModels(asrPath: String, vadPath: String): Long
    private external fun nativeFreeModels(models: Long)
    private external fun nativeLangCount(models: Long): Int
    private external fun nativeLang(models: Long, index: Int): String?
    private external fun nativeSetThreads(models: Long, threads: Int)
    private external fun nativePinToBigCores(): Int
    private external fun nativeSessionNew(models: Long, language: String, beam: Int, lowCpu: Boolean): Long
    private external fun nativeSessionSetPhrases(session: Long, phrases: Array<String>, score: Float)
    private external fun nativeSessionPush(session: Long, pcm: FloatArray, count: Int): String?
    private external fun nativeSessionFinish(session: Long): String?
    private external fun nativeSessionFree(session: Long)
}
