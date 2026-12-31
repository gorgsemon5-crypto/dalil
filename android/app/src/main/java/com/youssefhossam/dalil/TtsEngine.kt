package com.youssefhossam.dalil

import android.content.Context
import android.os.SystemClock
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Natural Arabic & English Voice Output Engine:
 * - "off": Quiet text-card mode (like Skydive's silent execution).
 * - "gemini_tts": Studio-quality `gemini-3.8-flash-tts` (Free AI Studio tier, native Arabic + English PCM).
 * - "system": Android TextToSpeech, with support for selecting an installed offline neural engine
 *   such as Sherpa-ONNX Jordanian Arabic (`vits-piper-ar_JO-kareem-medium`).
 */
class TtsEngine(private val context: Context, private val prefs: Prefs) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())
    private var sysTts: TextToSpeech? = null
    private var sysReady = false
    private var activeEnginePkg: String = ""
    private var playJob: Job? = null
    private var activeTrack: AudioTrack? = null

    @Volatile var speaking = false
    private var watchdogJob: kotlinx.coroutines.Job? = null
        private set
    private var onDone: (() -> Unit)? = null

    private val audio by lazy { context.getSystemService(AudioManager::class.java) }
    private var focusRequest: AudioFocusRequest? = null

    /**
     * Speech holds audio focus for as long as it lasts. Losing it to a call or another app is the main
     * reason a reply gets cut in the middle, so the cut is logged with its reason instead of just happening.
     */
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                L.w(TAG, "audio focus lost (change=$change) while speaking=$speaking; the voice stops here")
                stop()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ->
                L.i(TAG, "another app asked to duck; Dalil keeps speaking at full volume")
        }
    }

    private fun takeFocus(): Boolean = runCatching {
        if (focusRequest != null) return@runCatching true
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(focusListener, main)
            .build()
        val granted = audio?.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (granted) focusRequest = request else L.w(TAG, "audio focus refused; speaking anyway")
        granted
    }.getOrDefault(false)

    private fun dropFocus() {
        runCatching { focusRequest?.let { audio?.abandonAudioFocusRequest(it) } }
        focusRequest = null
    }

    init { initSystemTts() }

    fun initSystemTts() {
        val pkg = prefs.ttsEnginePkg.trim()
        if (sysTts != null && pkg == activeEnginePkg) return
        runCatching { sysTts?.shutdown() }
        sysReady = false
        activeEnginePkg = pkg
        val listener = TextToSpeech.OnInitListener { status ->
            sysReady = status == TextToSpeech.SUCCESS
            if (sysReady) sysTts?.setSpeechRate(1.08f)
        }
        sysTts = if (pkg.isNotEmpty()) TextToSpeech(context, listener, pkg) else TextToSpeech(context, listener)
        sysTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { finish() }
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { finish() }
            override fun onStop(id: String?, interrupted: Boolean) { finish() }
        })
    }

    /** Lists all installed Android TTS engines (including Sherpa-ONNX offline Jordanian Arabic if installed). */
    fun installedEngines(): List<Pair<String, String>> =
        runCatching { sysTts?.engines?.map { it.name to it.label }.orEmpty() }.getOrDefault(emptyList())

    /** Speaks a brief offline system voice cue (0ms, no network) for safety confirmation prompts. */
    fun speakCue(text: String, after: (() -> Unit)? = null) {
        if (text.isBlank()) {
            after?.invoke()
            return
        }
        main.post {
            stop()
            takeFocus()
            speaking = true
            onDone = after
            speakSystem(text)
        }
    }

    fun speak(text: String, force: Boolean = false, after: (() -> Unit)? = null) {
        val mode = prefs.ttsMode
        if ((!force && mode == "off") || text.isBlank()) {
            after?.invoke()
            return
        }
        stop()
        takeFocus()
        speaking = true
        onDone = after
        val useGemini = (mode == "gemini_tts" || (force && prefs.geminiKey != null)) && !prefs.geminiKey.isNullOrBlank()
        if (useGemini) {
            playJob = scope.launch {
                val ok = speakGemini(text)
                if (!ok) main.post { speakSystem(text) } else finish()
            }
        } else {
            main.post { speakSystem(text) }
        }
    }

    fun stop(reason: String = "stopped") {
        if (speaking) L.i(TAG, "speech cut: $reason")
        watchdogJob?.cancel(); watchdogJob = null
        dropFocus()
        playJob?.cancel(); playJob = null
        runCatching { activeTrack?.stop(); activeTrack?.release() }; activeTrack = null
        runCatching { sysTts?.stop() }
        speaking = false
        onDone = null
    }

    fun release() {
        stop()
        runCatching { sysTts?.shutdown() }; sysTts = null
        scope.cancel()
    }

    /**
     * The utterance listener is the only thing that clears `speaking`, and some engines never call it
     * for a cut or an unsupported language. The watchdog clears the flag on an estimate of how long
     * the words take, so a stuck flag can never mute the microphone for good.
     */
    private fun startSpeechWatchdog(text: String) {
        watchdogJob?.cancel()
        val estimate = (1200L + 90L * text.length).coerceIn(2_500L, 30_000L)
        watchdogJob = scope.launch {
            delay(estimate)
            if (speaking) {
                L.w(TAG, "the voice never reported finishing; clearing the speaking flag after ${estimate} ms")
                finish()
            }
        }
    }

    private fun finish() {
        main.post {
            if (!speaking) return@post
            speaking = false
            dropFocus()
            val cb = onDone; onDone = null
            cb?.invoke()
        }
    }

    private fun speakSystem(text: String) {
        initSystemTts()
        val eng = sysTts
        if (eng == null || !sysReady) { finish(); return }
        eng.language = if (prefs.languageMode != VoiceLanguages.AUTO_CODE) {
            Locale.forLanguageTag(VoiceLanguages.bcp47Locale(prefs.languageMode))
        } else if (Words.hasArabic(text)) {
            Locale.forLanguageTag(VoiceLanguages.ARABIC)
        } else {
            Locale.US
        }
        // A failed speak() never calls the utterance listener, and `speaking` would stay true for
        // ever. That is not a cosmetic flag: the Live mic drops every frame while it is set, so the
        // assistant goes deaf. Clear it here, and let the watchdog below catch the rest.
        val queued = runCatching {
            eng.speak(text, TextToSpeech.QUEUE_FLUSH, null, "u" + System.nanoTime())
        }.getOrDefault(TextToSpeech.ERROR)
        if (queued == TextToSpeech.ERROR) {
            L.w(TAG, "the system voice refused to speak; clearing the speaking flag")
            finish()
            return
        }
        startSpeechWatchdog(text)
    }

    /** Calls `gemini-3.8-flash-tts` over pooled OkHttp and plays raw 24kHz PCM directly on AudioTrack. */
    private fun speakGemini(text: String): Boolean {
        val key = prefs.geminiKey ?: return false
        val model = prefs.geminiTtsModel
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key"
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))))
            .put("generationConfig", JSONObject()
                .put("responseModalities", JSONArray().put("AUDIO"))
                .put("speechConfig", JSONObject()
                    .put("voiceConfig", JSONObject()
                        .put("prebuiltVoiceConfig", JSONObject().put("voiceName", prefs.geminiVoice)))))
            .toString()

        val req = Request.Builder()
            .url(url)
            .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return runCatching {
            Http.cloud.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return false
                val raw = res.body?.string() ?: return false
                val parts = JSONObject(raw).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                val inline = parts.getJSONObject(0).getJSONObject("inlineData")
                val pcm = Base64.decode(inline.getString("data"), Base64.DEFAULT)
                playPcm24k(pcm)
                true
            }
        }.getOrDefault(false)
    }

    /** Short linear fades so the buffer never starts or stops on a non-zero sample. */
    private fun fade(pcm: ByteArray, offset: Int, len: Int): ByteArray {
        val out = pcm.copyOfRange(offset, offset + len)
        val total = out.size / 2
        if (total < 8) return out
        val inN = minOf(total, FADE_IN_SAMPLES)
        val outN = minOf(total, FADE_OUT_SAMPLES)
        fun scale(i: Int, gain: Float) {
            val lo = out[i * 2].toInt() and 0xFF
            val hi = out[i * 2 + 1].toInt()
            val v = ((hi shl 8) or lo)
            val s = (v * gain).toInt().coerceIn(-32768, 32767)
            out[i * 2] = (s and 0xFF).toByte()
            out[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
        for (i in 0 until inN) scale(i, i.toFloat() / inN)
        for (i in 0 until outN) scale(total - 1 - i, i.toFloat() / outN)
        return out
    }

    private fun playPcm24k(pcm: ByteArray) {
        // Strip 44-byte WAV header if present.
        val offset = if (pcm.size > 44 && pcm[0] == 'R'.code.toByte() && pcm[1] == 'I'.code.toByte()) 44 else 0
        val len = pcm.size - offset
        if (len <= 0) return
        val rate = 24000
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build())
            .setAudioFormat(AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(rate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build())
            .setBufferSizeInBytes(maxOf(minBuf, len))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        activeTrack = track
        // A hard cut at the end of the buffer is the click people hear. Fade the last 10 ms into silence,
        // and the first 5 ms in, so the waveform starts and ends at zero.
        val samples = fade(pcm, offset, len)
        var written = 0
        while (written < samples.size) {
            val n = track.write(samples, written, samples.size - written)
            if (n <= 0) break
            written += n
        }
        if (written < samples.size) L.w(TAG, "audio buffer short: wrote $written of ${samples.size} bytes")
        track.play()
        // Let the buffer play out completely: a fixed sleep cut the last words of long replies.
        val totalFrames = len / 2
        val deadline = SystemClock.uptimeMillis() + (totalFrames * 1000L / rate) + 2_000L
        while (SystemClock.uptimeMillis() < deadline) {
            val head = runCatching { track.playbackHeadPosition }.getOrDefault(0)
            if (head >= totalFrames) break
            Thread.sleep(15)
        }
        runCatching { track.stop(); track.release() }
        if (activeTrack === track) activeTrack = null
    }

    private companion object {
        private const val FADE_IN_SAMPLES = 240   // 5 ms at 24 kHz
        private const val FADE_OUT_SAMPLES = 480  // 10 ms at 24 kHz
        private const val TAG = "DalilTts"
    }
}
