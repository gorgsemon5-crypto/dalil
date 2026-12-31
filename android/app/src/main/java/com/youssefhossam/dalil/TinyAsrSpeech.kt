package com.youssefhossam.dalil

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Hearing with tinyasr: the microphone, the streaming, and the end of a sentence — all on the phone.
 *
 * The shape is the same as the Gemini transcriber's on purpose (speech start, partials, speech end, one final
 * text), so the rest of the app does not care which engine heard the words. What differs is where the work
 * happens: audio is pushed to the library in ~320 ms pieces and never leaves the device.
 *
 * When the sentence is one the local model is not the best at (numbers, Latin names, an unsure ending) and a
 * cloud pass is possible, the utterance's own audio is handed back with the final text, so the caller can let
 * Google hear the same words again — see [TinyAsrRouting]. The local text is always given first, so nothing is
 * lost when that second pass fails.
 */
class TinyAsrSpeech(private val context: Context, private val prefs: Prefs, private val cb: Callbacks) {

    interface Callbacks {
        fun tinySpeechStart()
        fun tinyPartial(text: String)

        /** The same scale the other engine reports, -2..10. */
        fun tinyLevel(level: Float)
        fun tinySpeechEnd()
        fun tinyNoSpeech()

        /** The engine cannot run at all: no libraries, no model, no microphone. */
        fun tinyFailed(reason: String)

        /**
         * One finished sentence. [pcm] is the utterance's audio when the caller should let the cloud hear it
         * again, and null when the local text is final. [reason] says why, in the words the log uses.
         */
        fun tinyFinal(text: String, pcm: File?, reason: String, speechMs: Long, eou: Float)
    }

    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    @Volatile private var run: Run? = null

    val active: Boolean get() = run != null

    /**
     * Start hearing. [continuous] keeps listening after each sentence; [hold] means push-to-talk is down, so the
     * utterance begins now and ends at [endNow]. [noSpeechMs] stops with [Callbacks.tinyNoSpeech] when nothing is
     * said in that time (0 means no limit).
     */
    fun start(continuous: Boolean, hold: Boolean, noSpeechMs: Long, testPcm: File? = null, appNames: List<String> = emptyList()) {
        val r = Run(continuous, hold, noSpeechMs, testPcm, appNames)
        synchronized(lock) {
            stopInternal()
            run = r
        }
        Thread({ loop(r) }, "Dalil-tinyasr").start()
    }

    /** Push-to-talk released: end the sentence now. */
    fun endNow() {
        run?.endRequested = true
    }

    /** Stop without a result. No callback follows. */
    fun stop() = synchronized(lock) { stopInternal() }

    fun release() = stop()

    private fun stopInternal() {
        val r = run ?: return
        run = null
        r.alive = false
    }

    private class Run(
        val continuous: Boolean,
        @Volatile var hold: Boolean,
        val noSpeechMs: Long,
        val testPcm: File?,
        val appNames: List<String>,
    ) {
        @Volatile var alive = true
        @Volatile var endRequested = false
    }

    private fun post(r: Run, block: () -> Unit) = main.post { if (r.alive) block() }

    private fun fail(r: Run, reason: String) {
        r.alive = false
        L.w(TAG, "tinyasr: $reason")
        post(r) { cb.tinyFailed(reason) }
    }

    private fun loop(r: Run) {
        val models = try {
            ensureModels()
        } catch (t: Throwable) {
            fail(r, "المحرك مش قادر يحمّل الموديل (${t.message ?: "خطأ"})")
            return
        }
        if (models == null) {
            fail(r, "الموديل العربي مش محمّل — نزّله من الإعدادات")
            return
        }
        // The library's own advice for Android: pin this thread to the fastest cores, then let it use them.
        val big = TinyAsr.pinToBigCores()
        models.setThreads(if (big > 1) big else 1)
        val src: Source? = r.testPcm?.let { FileSource(it) } ?: openMic(r)
        if (src == null) {
            fail(r, "الميكروفون مش متاح")
            return
        }
        val vad = SileroVad(context)
        vad.reset()
        val pauseMs = prefs.pauseMs
        val frame = ShortArray(SileroVad.FRAME)
        val preRoll = ArrayDeque<ShortArray>(PRE_ROLL_FRAMES + 1)
        // The library names its own chunk (640 ms for this model); pushing shorter pieces shows the open words
        // sooner, so the smaller of the two is used and the microphone latency stays where the app had it.
        val chunkSamples = minOf(models.chunkMs, TARGET_CHUNK_MS) * SAMPLES_PER_MS
        val chunk = FloatArray(chunkSamples)
        var chunkFill = 0
        var session: TinyAsr.Session? = null
        var turn = TinyAsrEvents.Turn()
        var clip = ArrayList<ShortArray>(256)
        var state = WAITING
        var waitingSince = SystemClock.uptimeMillis()
        var turnStartAt = 0L
        var speechRun = 0
        var silenceFrames = 0
        var speechEndShown = false
        var peak = 0.0
        var frameCount = 0
        var levelAt = 0L
        val phrases = TinyAsrBias.phrases(r.appNames)

        /** Push what is buffered to the library and hand the events to [turn], showing what changed. */
        fun flush() {
            val s = session ?: return
            if (chunkFill == 0) return
            val json = s.push(chunk, chunkFill)
            chunkFill = 0
            if (json.isNotEmpty()) {
                TinyAsrEvents.apply(turn, json)
                val shown = turn.text
                if (shown.isNotEmpty()) post(r) { cb.tinyPartial(shown) }
            }
        }

        fun addSamples(samples: ShortArray, count: Int = samples.size) {
            for (i in 0 until count) {
                chunk[chunkFill++] = samples[i] / 32768f
                if (chunkFill == chunk.size) flush()
            }
        }

        fun beginTurn(now: Long) {
            state = SPEECH
            turnStartAt = now
            speechRun = 0
            silenceFrames = 0
            speechEndShown = false
            peak = 0.0
            chunkFill = 0
            turn = TinyAsrEvents.Turn()
            clip = ArrayList(256)
            val fresh = runCatching { models.session(TinyAsr.Models.ARABIC) }.getOrNull()
            if (fresh == null) {
                fail(r, "المحرك رفض يبدأ جملة")
                state = WAITING
                return
            }
            fresh.setPhrases(phrases)
            session = fresh
            for (f in preRoll) addSamples(f)
            preRoll.clear()
            post(r) { cb.tinySpeechStart() }
        }

        fun finishTurn(now: Long, why: String) {
            val s = session
            session = null
            flush()
            val finalJson = s?.finish().orEmpty()
            if (finalJson.isNotEmpty()) TinyAsrEvents.apply(turn, finalJson)
            s?.close()
            val heard = turn.text.trim()
            val finalOnly = turn.finalText
            val text = if (finalOnly.isNotEmpty()) finalOnly else heard
            val speechMs = if (turnStartAt > 0) now - turnStartAt else 0L
            val online = online()
            val cloudReady = prefs.sttEngine == "gemini" && !prefs.geminiKey.isNullOrBlank()
            val decision = TinyAsrRouting.decide(text, turn.eou, speechMs, online, cloudReady)
            L.i(
                TAG, "tinyasr: \"$text\" ($why, ${speechMs} ms, eou ${turn.eou}, " +
                    "peak ${peak.toInt()}, ${if (decision.toCloud) "cloud: ${decision.reason}" else "local"})"
            )
            state = WAITING
            waitingSince = now
            speechRun = 0
            silenceFrames = 0
            speechEndShown = false
            r.endRequested = false
            vad.reset()
            if (text.isEmpty()) {
                post(r) { cb.tinyNoSpeech() }
                return
            }
            val pcm = if (decision.toCloud) saveUtterance(clip) else null
            clip = ArrayList(0)
            post(r) { cb.tinyFinal(text, pcm, decision.reason, speechMs, turn.eou) }
        }

        try {
            while (r.alive) {
                if (src.read(frame) < frame.size) {
                    if (r.alive) fail(r, "قراءة الميكروفون وقفت")
                    break
                }
                if (!r.alive) break
                val now = SystemClock.uptimeMillis()
                var sum = 0.0
                for (s in frame) sum += s.toDouble() * s
                val rms = sqrt(sum / frame.size)
                if (now - levelAt >= 64) {
                    levelAt = now
                    val level = (((20 * log10(maxOf(rms, 1.0) / 32768.0)) + 60) / 4).toFloat().coerceIn(-2f, 10f)
                    post(r) { cb.tinyLevel(level) }
                }
                if (++frameCount % 4 == 0) {
                    val p = vad.prob(frame, rms)
                    when (state) {
                        WAITING -> {
                            preRoll.addLast(frame.copyOf())
                            if (preRoll.size > PRE_ROLL_FRAMES) preRoll.removeFirst()
                            speechRun = if (p >= START_PROB) speechRun + 1 else 0
                            if (speechRun >= START_FRAMES || r.hold) {
                                beginTurn(now)
                            } else if (r.noSpeechMs > 0 && now - waitingSince > r.noSpeechMs) {
                                L.d(TAG, "tinyasr: no speech in ${r.noSpeechMs} ms")
                                post(r) { cb.tinyNoSpeech() }
                                if (!r.continuous) break
                                waitingSince = now
                            }
                        }
                        SPEECH -> {
                            addSamples(frame)
                            clip += frame.copyOf()
                            if (rms > peak) peak = rms
                            if (p >= END_PROB) {
                                silenceFrames = 0
                                if (speechEndShown) {
                                    speechEndShown = false
                                    post(r) { cb.tinySpeechStart() }
                                }
                            } else {
                                silenceFrames++
                            }
                            val silenceMs = silenceFrames * (SileroVad.FRAME * 1000L / SAMPLE_RATE) * 4
                            if (!r.hold && !speechEndShown && silenceMs >= 400) {
                                speechEndShown = true
                                post(r) { cb.tinySpeechEnd() }
                            }
                            when {
                                r.endRequested -> finishTurn(now, "push-to-talk released")
                                !r.hold && silenceMs >= pauseMs -> finishTurn(now, "silence $silenceMs ms")
                                now - turnStartAt > MAX_TURN_MS -> finishTurn(now, "maximum length")
                            }
                        }
                    }
                } else if (state == SPEECH) {
                    // The VAD runs every fourth frame; the audio of the other three must not be dropped.
                    addSamples(frame)
                    clip += frame.copyOf()
                }
            }
        } catch (t: Throwable) {
            L.w(TAG, "tinyasr: loop error ${t.javaClass.simpleName} ${t.message.orEmpty()}")
            if (r.alive) fail(r, "خطأ داخلي في المحرك")
        } finally {
            runCatching { session?.close() }
            runCatching { src.close() }
            synchronized(lock) { if (run === r) run = null }
        }
    }

    /** The utterance's audio as raw 16 kHz mono PCM, which is what the cloud transcriber's file source reads. */
    private fun saveUtterance(frames: List<ShortArray>): File? = runCatching {
        if (frames.isEmpty()) return null
        val file = File(context.cacheDir, "tinyasr_utterance.pcm")
        val data = ByteBuffer.allocate(frames.sumOf { it.size } * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (f in frames) for (s in f) data.putShort(s)
        RandomAccessFile(file, "rw").use {
            it.setLength(0)
            it.write(data.array())
        }
        file
    }.getOrElse {
        L.w(TAG, "tinyasr: could not save the utterance (${it.message})")
        null
    }

    private fun online(): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    // ---- Audio sources: the microphone, or a PCM file for a test without a voice ----

    private interface Source {
        fun read(buf: ShortArray): Int
        fun close()
    }

    @SuppressLint("MissingPermission")
    private fun openMic(r: Run): Source? {
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        for (attempt in 0 until 6) {
            if (!r.alive) return null
            val rec = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf * 2, SileroVad.FRAME * 16)
                )
            }.getOrNull()
            if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) {
                val started = runCatching { rec.startRecording(); rec.recordingState == AudioRecord.RECORDSTATE_RECORDING }
                    .getOrDefault(false)
                if (started) return MicSource(rec)
            }
            runCatching { rec?.release() }
            runCatching { Thread.sleep(150) }
        }
        return null
    }

    private class MicSource(private val rec: AudioRecord) : Source {
        private var closed = false
        override fun read(buf: ShortArray): Int {
            var got = 0
            while (got < buf.size) {
                val n = rec.read(buf, got, buf.size - got)
                if (n <= 0) return got
                got += n
            }
            return got
        }

        @Synchronized override fun close() {
            if (closed) return
            closed = true
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
    }

    /** Plays a PCM file at real-time speed, then silence: a test without a voice. */
    private class FileSource(file: File) : Source {
        private val pcm: ShortArray = file.readBytes().let { bytes ->
            ShortArray(bytes.size / 2).also { ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) }
        }
        private var pos = 0
        private var next = SystemClock.uptimeMillis()
        override fun read(buf: ShortArray): Int {
            next += buf.size * 1000L / SAMPLE_RATE
            val wait = next - SystemClock.uptimeMillis()
            if (wait > 0) Thread.sleep(wait)
            for (i in buf.indices) buf[i] = if (pos < pcm.size) pcm[pos++] else 0
            return buf.size
        }

        override fun close() {}
    }

    companion object {
        private const val TAG = "Dalil"
        private const val SAMPLE_RATE = 16000
        private const val SAMPLES_PER_MS = SAMPLE_RATE / 1000
        private const val WAITING = 0
        private const val SPEECH = 1
        private const val FRAME_MS = SileroVad.FRAME * 1000L / SAMPLE_RATE
        private const val PRE_ROLL_FRAMES = 16
        private const val START_PROB = 0.5f
        private const val END_PROB = 0.35f
        private const val START_FRAMES = 3
        private const val MAX_TURN_MS = 60_000L
        /** The piece of audio pushed at a time, in milliseconds. */
        private const val TARGET_CHUNK_MS = 320

        private val modelsLock = Any()

        @Volatile private var shared: TinyAsr.Models? = null

        /** True when the libraries loaded and the model file is on the phone, i.e. this engine can be used. */
        fun ready(context: Context): Boolean {
            TinyAsr.noteLoad(context)
            return TinyAsr.available && TinyAsrModel.info(context).state == TinyAsrModel.State.READY
        }

        /**
         * The loaded model, shared by every listen. Loading reads 47 MB and takes a moment, so the service
         * warms it in the background instead of making the first sentence wait.
         */
        fun ensureModels(context: Context): TinyAsr.Models? = synchronized(modelsLock) {
            TinyAsr.noteLoad(context)
            shared?.let { return it }
            if (!TinyAsr.available) return null
            if (TinyAsrModel.info(context).state != TinyAsrModel.State.READY) return null
            val vad = TinyAsrModel.ensureVad(context) ?: return null
            val (models, error) = TinyAsr.Models.load(TinyAsrModel.modelFile(context), vad)
            if (models == null) {
                L.w(TAG, "tinyasr: model did not load (${error ?: "?"})")
                return null
            }
            L.i(TAG, "tinyasr loaded: ${models.languages.joinToString(",")} · ${models.chunkMs} ms chunks")
            shared = models
            models
        }

        /** Load the model ahead of the first listen, on a background thread. */
        fun warmUp(context: Context) {
            if (!ready(context) || shared != null) return
            Thread({ runCatching { ensureModels(context) } }, "Dalil-tinyasr-warm").start()
        }

        /** Let go of the loaded model (its file is about to change or disappear). */
        fun forget() = synchronized(modelsLock) {
            shared?.close()
            shared = null
        }

        private fun ensureModels(): TinyAsr.Models? = shared
    }
}
