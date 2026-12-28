package com.youssefhossam.dalil

import android.annotation.SuppressLint
import android.os.PowerManager
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * On-device, offline «دليل» wake word: the openWakeWord frontend plus a classifier trained for the word.
 * No microphone is opened for anything but this loop, no audio leaves the phone, and there is no beep.
 *
 * Signal pipeline (exact match to dscripka/openWakeWord):
 *   16kHz PCM16 (80ms = 1280 samples, int16 values cast directly to float32)
 *     -> melspectrogram.onnx on [1, 1760] (1280 new + 480 overlap) -> transform (x / 10 + 2) -> 8x32 frames
 *     -> embedding_model.onnx on [1, 76, 32, 1] -> 96-dim speech embedding
 *     -> dalil_dalil.onnx on [1, 16, 96] -> score [0..1], fired at 0.9 on two frames in a row
 */
class WakeWord(private val context: Context, private val onWake: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private var pipeline: WakePipeline? = null
    private var kwFrames = 16

    @Volatile private var running = false
    @Volatile private var released = false
    private var worker: Thread? = null
    private var lastTriggerAt = 0L

    val active get() = running

    @Synchronized
    private fun ensureModelsLoaded(): Boolean {
        if (pipeline != null) return true
        return runCatching {
            val t0 = SystemClock.uptimeMillis()
            fun asset(name: String): ByteArray = context.assets.open("wakeword/$name").use { it.readBytes() }
            val p = WakePipeline(asset("melspectrogram.onnx"), asset("embedding_model.onnx"), asset("dalil_dalil.onnx"))
            pipeline = p
            kwFrames = p.frames
            L.i(TAG, "«دليل» wake model loaded in ${SystemClock.uptimeMillis() - t0} ms (frames=$kwFrames)")
            true
        }.getOrElse {
            L.w(TAG, "«دليل» wake model load failed: ${it.message}")
            false
        }
    }

    @Synchronized
    fun start() {
        if (running || released) return
        running = true
        worker = Thread({ loop() }, "Dalil-WakeWord").apply {
            priority = Thread.NORM_PRIORITY
            start()
        }
    }

    @Synchronized
    fun stop() {
        if (!running) return
        running = false
        val t = worker
        worker = null
        if (t != null && t !== Thread.currentThread()) {
            runCatching { t.join(450) }
        }
    }

    @Synchronized
    fun release() {
        released = true
        stop()
        runCatching { pipeline?.close() }; pipeline = null
    }

    /** Tests a 16kHz mono s16le PCM file through the exact streaming pipeline (both int16 and normalized scale). */
    fun testPcmFile(path: String): String {
        if (!ensureModelsLoaded()) return "model load failed"
        val file = File(path)
        if (!file.exists()) return "file missing: $path"
        val bytes = file.readBytes()
        val shorts = ShortArray(bytes.size / 2)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)

        fun runScale(div: Float): Pair<Float, Int> {
            val step = 1280; val overlap = 480
            val rawWin = FloatArray(step + overlap)
            val melBuf = ArrayDeque<FloatArray>(96).apply { repeat(76) { addLast(FloatArray(32) { 1.0f }) } }
            val featBuf = ArrayDeque<FloatArray>(kwFrames + 8)
            var peak = 0f; var peakIdx = -1; var chunk = 0
            var pos = 0
            while (pos + step <= shorts.size) {
                System.arraycopy(rawWin, step, rawWin, 0, overlap)
                for (i in 0 until step) rawWin[overlap + i] = shorts[pos + i].toFloat() / div
                pos += step; chunk++
                val mels = runMel(rawWin) ?: continue
                for (row in mels) { melBuf.addLast(row); if (melBuf.size > 76) melBuf.removeFirst() }
                val emb = runEmbedding(melBuf) ?: continue
                featBuf.addLast(emb); if (featBuf.size > kwFrames) featBuf.removeFirst()
                if (featBuf.size < kwFrames) continue
                val sc = runClassifier(featBuf) ?: continue
                if (sc > peak) { peak = sc; peakIdx = chunk }
            }
            return peak to peakIdx
        }
        val (pInt16, idx1) = runScale(1f)
        val (pNorm, idx2) = runScale(32768f)
        return "samples=${shorts.size} int16_peak=${"%.4f".format(pInt16)}@chunk$idx1 norm_peak=${"%.4f".format(pNorm)}@chunk$idx2"
    }

    @SuppressLint("MissingPermission")
    private fun loop() {
        if (!ensureModelsLoaded()) { running = false; return }
        val rate = 16000
        val step = 1280 // 80ms
        val overlap = 480 // 3 * 160
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        var rec: AudioRecord? = null
        // Retry briefly in case SpeechRecognizer is still releasing the mic HAL right after a task/cancel.
        for (attempt in 0 until 4) {
            if (!running || released) return
            val candidate = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuf * 2, step * 8)
                )
            }.getOrNull()
            if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                rec = candidate
                break
            }
            runCatching { candidate?.release() }
            runCatching { Thread.sleep(220) }
        }
        if (rec == null) {
            L.w(TAG, "WakeWord AudioRecord init failed after retries")
            running = false
            return
        }

        val pcm = ShortArray(step)
        val rawWindow = FloatArray(step + overlap)
        // Pre-seed mel buffer with 1.0f exactly like dscripka/openWakeWord!
        val melBuf = ArrayDeque<FloatArray>(96).apply { repeat(76) { addLast(FloatArray(32) { 1.0f }) } }
        val featBuf = ArrayDeque<FloatArray>(kwFrames + 8)
        var framesSeen = 0
        var activeHangover = 0 // Keeps classifier running 2.5s AFTER speech stops (critical: wake peak arrives post-word!).
        var lastLogAt = 0L
        var logPeakScore = 0f
        var logPeakRms = 0.0
        var triggered = false
        var streak = 0

        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        rec.startRecording()
        L.i(TAG, "«دليل» wake armed (threshold=$THRESHOLD, screen off pauses it)")
        try {
            while (running && !released) {
                if (power?.isInteractive == false) {
                    L.i(TAG, "«دليل» wake paused: screen is off")
                    break
                }
                var read = 0
                while (read < step && running && !released) {
                    val n = rec.read(pcm, read, step - read)
                    if (n <= 0) break
                    read += n
                }
                if (!running || released || read < step) break

                System.arraycopy(rawWindow, step, rawWindow, 0, overlap)
                var sumSq = 0.0
                for (i in 0 until step) {
                    val v = pcm[i].toFloat()
                    rawWindow[overlap + i] = v
                    sumSq += v * v
                }
                val rms = sqrt(sumSq / step)
                if (rms > logPeakRms) logPeakRms = rms
                if (rms >= 90.0) activeHangover = 32 // 32 * 80ms = ~2.5s hangover after voice activity!
                else if (activeHangover > 0) activeHangover--

                val mels = runMel(rawWindow) ?: continue
                for (row in mels) {
                    melBuf.addLast(row)
                    if (melBuf.size > 76) melBuf.removeFirst()
                }
                val emb = runEmbedding(melBuf) ?: continue
                featBuf.addLast(emb)
                if (featBuf.size > kwFrames) featBuf.removeFirst()
                framesSeen++

                if (featBuf.size < kwFrames || framesSeen < 16 || activeHangover <= 0) continue

                val score = runClassifier(featBuf) ?: continue
                if (score > logPeakScore) logPeakScore = score

                val now = SystemClock.uptimeMillis()
                if (now - lastLogAt > 2500 && logPeakRms > 150.0) {
                    L.d(TAG, "WakeWord peak score=${"%.3f".format(logPeakScore)} rms=${logPeakRms.toInt()}")
                    lastLogAt = now; logPeakScore = 0f; logPeakRms = 0.0
                }

                streak = WakeGate.nextStreak(streak, score)
                if (WakeGate.shouldFire(streak, now - lastTriggerAt)) {
                    lastTriggerAt = now
                    streak = 0
                    L.i(TAG, "«دليل» wake fired (score=${"%.3f".format(score)}, rms=${rms.toInt()})")
                    triggered = true
                    running = false
                    break
                }
            }
        } catch (e: Exception) {
            L.w(TAG, "WakeWord loop error: ${e.message}")
        } finally {
            runCatching { rec.stop(); rec.release() }
            L.i(TAG, "WakeWord mic released (triggered=$triggered)")
        }
        if (triggered && !released) main.post { onWake() }
    }

    private fun runMel(window1760: FloatArray): List<FloatArray>? = pipeline?.mel(window1760)

    private fun runEmbedding(mel76: ArrayDeque<FloatArray>): FloatArray? = pipeline?.embedding(mel76)

    private fun runClassifier(feats: ArrayDeque<FloatArray>): Float? = pipeline?.score(feats)

    companion object {
        private const val TAG = "Dalil"
        private const val THRESHOLD = WakeGate.THRESHOLD
        private const val COOLDOWN_MS = WakeGate.COOLDOWN_MS
    }
}
