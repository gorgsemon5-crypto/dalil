package com.youssefhossam.dalil

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.io.File

/**
 * 3-Mode Speaking Engine designed to eliminate accidental background triggers:
 * - SMART (default): Mic is physically OFF at rest. Tap pill or hold Volume Down to talk for one turn,
 *   plus an optional 8s follow-up window after a task completes, then auto-sleeps.
 * - LIVE: Continuous listening (with near-field RMS peak tracking so faint side chatter doesn't hijack tasks).
 * - TYPE: Mic stays off; pill opens inline text bar.
 *
 * Two speech-to-text engines:
 * - GEMINI ([GeminiTranscriber]): Arabic and English in one sentence. The app decides the end of speech
 *   ([Prefs.pauseMs] of silence). It needs a Gemini key and a network.
 * - ANDROID (`SpeechRecognizer`): the fallback when there is no key, no network, or the Gemini engine fails.
 */
class Voice(private val context: Context, private val prefs: Prefs, private val listener: Listener) :
    GeminiTranscriber.Callbacks, TinyAsrSpeech.Callbacks {
    interface Listener {
        fun onSpeechStart()
        fun onSpeech(text: String, final: Boolean, nearField: Boolean)
        fun onLevel(rms: Float)
        fun onListening(on: Boolean, followUp: Boolean)
        fun onSpeechEnd() {}
        fun onVoiceProblem(message: String)
    }

    private val main = Handler(Looper.getMainLooper())
    val tts = TtsEngine(context, prefs)
    private var recognizer: SpeechRecognizer? = null
    private var onDevice = prefs.onDeviceSpeech
    @Volatile private var wanted = false
    @Volatile private var singleShot = false
    private var inFollowUp = false
    private var pttHeld = false
    private var peakRms = 0f
    private var pendingRestart: Runnable? = null
    private val stt = GeminiTranscriber(context, prefs, this)
    private var engine = ENGINE_NONE
    private var geminiBlockedUntil = 0L
    private var testPcm: File? = null
    private var testDry = false
    /** On-device hearing (tinyasr). Created on first use so a phone without the model pays nothing. */
    private var tinyEngine: TinyAsrSpeech? = null
    /** The local text of a sentence that is being heard again by Google, so it is never lost. */
    private var pendingLocalText: String? = null
    /** The local engine refused to run on this phone: stop trying it for this process. */
    @Volatile private var tinyBroken = false
    private var echoInput: NativeEchoInput? = null
    private var aecFailed = false
    private var lastSpokenText = ""
    private var lastSpokenEndedAt = 0L

    val listening get() = wanted
    val isFollowUp get() = inFollowUp

    private inline fun onMain(crossinline block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post { block() }
    }

    private fun cancelPendingRestart() {
        pendingRestart?.let { main.removeCallbacks(it) }
        pendingRestart = null
    }

    private val sleepTimer = Runnable {
        if (inFollowUp && !pttHeld) {
            L.i(TAG, "follow-up window expired -> mic sleeping")
            stop()
        }
    }

    /** Starts listening. In SMART/WAKE mode [oneShot]=true closes the mic automatically once the utterance completes. */
    fun start(oneShot: Boolean = prefs.micMode == "smart" || prefs.micMode == "wake", followUpMs: Long = 0L) {
        onMain {
            if (prefs.micMode == "type" && !oneShot && followUpMs <= 0L) { stop(); return@onMain }
            main.removeCallbacks(sleepTimer)
            cancelPendingRestart()
            wanted = true
            singleShot = oneShot
            inFollowUp = followUpMs > 0L
            peakRms = 0f
            if (followUpMs > 0L) main.postDelayed(sleepTimer, followUpMs)
            begin()
        }
    }

    /** Push-to-talk pressed (Volume Down hold). */
    fun pttDown() {
        onMain {
            pttHeld = true
            main.removeCallbacks(sleepTimer)
            cancelPendingRestart()
            tts.stop("push-to-talk took the microphone")
            wanted = true
            singleShot = true
            inFollowUp = false
            peakRms = 10f // Intentional PTT is always treated as near-field!
            begin()
        }
    }

    /** Push-to-talk released — signals end of utterance cleanly so final transcript arrives fast. */
    fun pttUp() {
        onMain {
            if (!pttHeld) return@onMain
            pttHeld = false
            when (engine) {
                ENGINE_GEMINI -> stt.endNow()
                ENGINE_TINYASR -> tinyEngine?.endNow()
                else -> runCatching { recognizer?.stopListening() }
            }
        }
    }

    fun stop() {
        // Clear flags synchronously so callers immediately see listening == false (no WakeWord re-arm race!).
        wanted = false
        singleShot = false
        pendingBegin = false
        onMain {
            main.removeCallbacks(sleepTimer)
            cancelPendingRestart()
            wanted = false
            singleShot = false
            inFollowUp = false
            pttHeld = false
            stt.stop()
            tinyEngine?.stop()
            pendingLocalText = null
            runCatching { recognizer?.cancel() }
            closeEchoInput()
            listener.onListening(false, false)
        }
    }

    fun release() {
        wanted = false
        singleShot = false
        onMain {
            main.removeCallbacks(sleepTimer)
            cancelPendingRestart()
            wanted = false
            stt.release()
            tinyEngine?.release()
            pendingLocalText = null
            runCatching { recognizer?.destroy() }; recognizer = null
            closeEchoInput()
            tts.release()
        }
    }

    private fun closeEchoInput() {
        runCatching { echoInput?.close() }
        echoInput = null
    }

    private fun ensureEchoInput(): NativeEchoInput? {
        if (Build.VERSION.SDK_INT < 33 || !prefs.nativeAecEnabled || aecFailed) return null
        echoInput?.let { return it }
        return runCatching {
            NativeEchoInput.open(
                onFailure = { reason ->
                    L.w(TAG, "Native AEC failed ($reason) -> falling back to standard microphone")
                    onMain { aecFailed = true; closeEchoInput() }
                },
                onRead = {
                    L.i(TAG, "Native AEC confirmed: recognizer reading processed audio")
                }
            )
        }.onFailure {
            L.i(TAG, "Standard microphone (Native AEC unavailable: ${it.message})")
            aecFailed = true
        }.getOrNull().also { echoInput = it }
    }

    fun say(text: String, force: Boolean = false, then: (() -> Unit)? = null) {
        // What is written for the screen is not what should come out of the speaker: markers, code and
        // links are read as noise. Empty after cleaning means there was nothing to say, so stay quiet.
        val spoken = SpeechText.forVoice(text)
        if (spoken.isEmpty()) {
            // Nothing to say: still answer on the main thread, so a caller's follow-up runs where it expects to.
            onMain { then?.invoke() }
            return
        }
        onMain {
            val wasListening = wanted
            val wasFollowUp = inFollowUp
            lastSpokenText = spoken
            if (wasListening) { stt.stop(); tinyEngine?.stop(); runCatching { recognizer?.cancel() } }
            tts.speak(spoken, force = force) {
                lastSpokenEndedAt = SystemClock.uptimeMillis()
                if (then != null) then.invoke()
                else if (wanted && (!singleShot || wasFollowUp) && !tts.speaking) begin()
                // Listening was asked for while this was still being said: now it can open.
                if (pendingBegin && wanted && !tts.speaking) begin()
            }
        }
    }

    /** Plays a short offline confirmation cue without closing Live's active microphone. */
    fun sayCue(text: String) {
        onMain {
            lastSpokenText = text
            lastSpokenEndedAt = SystemClock.uptimeMillis()
            tts.speakCue(text) {
                lastSpokenEndedAt = SystemClock.uptimeMillis()
            }
        }
    }

    /** Silences the voice now. [reason] is what the log says when a reply was cut in the middle. */
    fun quiet(reason: String = "asked to be quiet") { onMain { tts.stop(reason) } }

    private fun create() {
        runCatching { recognizer?.destroy() }
        // Local first: the owner's sentences were being lost on a bad connection, so speech stays on the
        // phone whenever the phone can do it, and every fallback is written down instead of happening quietly.
        val local = if (onDevice) LocalSpeech.recognizer(context) else null
        recognizer = local ?: run {
            if (onDevice) LocalSpeech.noteFallback("fell back to the network recogniser")
            SpeechRecognizer.createSpeechRecognizer(context)
        }
        recognizer!!.setRecognitionListener(recognition)
    }

    private fun intent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        val mode = prefs.languageMode
        val iso = VoiceLanguages.iso639Code(mode)
        val primaryLang = if (mode == VoiceLanguages.AUTO_CODE) {
            // Auto still listens in Arabic: the owner's phone is Arabic, and English was leaking in.
            prefs.languageList.firstOrNull { it.startsWith("ar", ignoreCase = true) } ?: VoiceLanguages.ARABIC
        } else {
            prefs.languageList.firstOrNull { iso != null && it.startsWith(iso, ignoreCase = true) }
                ?: VoiceLanguages.bcp47Locale(mode, fallback = prefs.language)
        }
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, primaryLang)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, onDevice)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        // Enable natural Arabic-English mixed speech detection in both Auto and Arabic modes
        // so code-switched commands ("افتح YouTube وابحث عن Lo-fi") preserve English app/tech terms cleanly (Action #2).
        if (mode == VoiceLanguages.AUTO_CODE || iso == "ar") {
            val langs = ArrayList<String>().apply {
                add(primaryLang)
                for (l in prefs.languageList) if (none { it.equals(l, ignoreCase = true) }) add(l)
                if (none { it.startsWith("ar", ignoreCase = true) }) add("ar")
            }
            putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", langs.drop(1).toTypedArray())
            if (Build.VERSION.SDK_INT >= 34 && langs.size > 1) {
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, langs)
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_QUICK_RESPONSE)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, langs)
            }
        }
        ensureEchoInput()?.let { aec ->
            runCatching { aec.attach(this) }.onFailure {
                L.w(TAG, "Native AEC attach failed (${it.message}) -> standard microphone")
                aecFailed = true
                closeEchoInput()
            }
        }
    }

    /**
     * True when listening was asked for while the voice was still speaking. The microphone opens on the
     * voice's own completion callback instead, so a reply is never cut by the microphone opening over it -
     * and a request made mid-sentence is not lost, which is what used to leave the session deaf.
     */
    private var pendingBegin = false

    private fun begin() {
        if (!wanted) return
        if (tts.speaking) { pendingBegin = true; return }
        pendingBegin = false
        if (tinyUsable()) {
            // Local first: the words never leave the phone, and a bad connection cannot lose them.
            engine = ENGINE_TINYASR
            runCatching { recognizer?.cancel() }
            stt.stop()
            val pcm = testPcm
            testPcm = null
            val noSpeechMs = if (singleShot && !pttHeld && !inFollowUp) NO_SPEECH_MS else 0L
            tiny().start(continuous = !singleShot, hold = pttHeld, noSpeechMs = noSpeechMs, testPcm = pcm, appNames = appLabels())
        } else if (geminiUsable()) {
            engine = ENGINE_GEMINI
            runCatching { recognizer?.cancel() }
            val pcm = testPcm
            testPcm = null
            // In a follow-up window the sleep timer closes the microphone, so the transcriber needs no limit.
            val noSpeechMs = if (singleShot && !pttHeld && !inFollowUp) NO_SPEECH_MS else 0L
            stt.start(continuous = !singleShot, hold = pttHeld, noSpeechMs = noSpeechMs, vocabulary = vocabulary(), testPcm = pcm)
        } else {
            engine = ENGINE_ANDROID
            stt.stop()
            if (recognizer == null) create()
            runCatching { recognizer!!.startListening(intent()) }.onFailure { restart(350, recreate = true) }
        }
        listener.onListening(true, inFollowUp)
    }

    private fun geminiUsable(): Boolean =
        prefs.sttEngine == "gemini" && !prefs.geminiKey.isNullOrBlank() &&
            SystemClock.elapsedRealtime() >= geminiBlockedUntil && online()

    private fun online(): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    /** App names and common product names help the transcriber write them in Latin letters. */
    private fun vocabulary(): List<String> =
        (BASE_VOCABULARY + ((context as? AgentService)?.apps?.labels().orEmpty())).distinct().take(300)

    /** The name of the engine that the next listen uses. For the settings screen. */
    val engineName get() = when {
        tinyUsable() -> "tinyasr"
        geminiUsable() -> "gemini"
        else -> "android"
    }

    /** The phone can hear by itself: the libraries loaded, the Arabic model is on disk, and the switch is on. */
    private fun tinyUsable(): Boolean = prefs.tinyAsr && !tinyBroken && TinyAsrSpeech.ready(context)

    private fun tiny(): TinyAsrSpeech {
        tinyEngine?.let { return it }
        return TinyAsrSpeech(context, prefs, this).also { tinyEngine = it }
    }

    /** App names on this phone, so the recogniser writes «تيك توك» and «واتساب» the way they are said. */
    private fun appLabels(): List<String> =
        runCatching { (context as? AgentService)?.apps?.labels().orEmpty() }.getOrDefault(emptyList())

    /** Every finished sentence, with the engine that heard it and why a second pass ran, in the action log. */
    private fun logSpeech(engine: String, text: String, note: String, ok: Boolean = true) {
        runCatching {
            val line = "$engine: ${text.take(90)}" + if (note.isEmpty()) "" else " · $note"
            ActionLog.of(context).add(LogEntry(System.currentTimeMillis(), "speech", line, ok))
        }
    }

    /**
     * Test without a voice: read a 16 kHz mono PCM file as if it came from the microphone.
     * With [dry] the final text goes to the log only, and no task starts.
     */
    fun testPcm(file: File, dry: Boolean) {
        onMain {
            testPcm = file
            testDry = dry
            start(oneShot = true)
        }
    }

    /** Test: the next listen reads this file in place of the microphone. For a spoken answer to a question. */
    fun testPcmNext(file: File) { onMain { testPcm = file } }

    // ---- GeminiTranscriber.Callbacks (main thread) ----

    override fun sttSpeechStart() {
        if (engine != ENGINE_GEMINI || !wanted) return
        main.removeCallbacks(sleepTimer)
        inFollowUp = false
        listener.onSpeechStart()
    }

    override fun sttLevel(level: Float) {
        if (engine != ENGINE_GEMINI || !wanted) return
        if (level > peakRms) peakRms = level
        listener.onLevel(level)
    }

    override fun sttPartial(text: String) {
        if (engine != ENGINE_GEMINI || !wanted || testDry) return
        listener.onSpeech(text, false, pttHeld || singleShot || peakRms >= NEAR_FIELD_RMS)
    }

    override fun sttSpeechEnd() {
        if (engine == ENGINE_GEMINI && wanted) listener.onSpeechEnd()
    }

    override fun sttResumeListening() {
        if (engine == ENGINE_GEMINI && wanted) listener.onListening(true, inFollowUp)
    }

    override fun sttFinal(text: String) {
        if (engine != ENGINE_GEMINI || !wanted) return
        if (testDry) {
            testDry = false
            L.i(TAG, "stt test (dry): $text")
            stop()
            return
        }
        deliver(text)
    }

    override fun sttNoSpeech() {
        if (engine != ENGINE_GEMINI || !wanted) return
        testDry = false
        stop()
    }

    override fun sttFailed(reason: String) {
        if (engine != ENGINE_GEMINI) return
        val local = pendingLocalText
        pendingLocalText = null
        if (local != null) {
            // The sentence was already heard on the phone; a failed cloud pass must not lose it.
            L.w(TAG, "gemini second pass failed ($reason) -> the local text")
            logSpeech("tinyasr", local, "رجوع جوجل فشل: $reason")
            deliver(local)
            return
        }
        L.w(TAG, "stt gemini failed ($reason) -> Android recognizer for ${GEMINI_BLOCK_MS / 1000} s")
        geminiBlockedUntil = SystemClock.elapsedRealtime() + GEMINI_BLOCK_MS
        testDry = false
        listener.onVoiceProblem(Strings.of(context, prefs).getString(R.string.voice_gemini_failed))
        if (wanted) begin()
    }

    private fun isSelfEcho(heard: String): Boolean {
        if (lastSpokenText.isBlank()) return false
        val sinceEnd = SystemClock.uptimeMillis() - lastSpokenEndedAt
        if (tts.speaking) return EchoFilter.isEcho(heard, lastSpokenText)
        if (sinceEnd in 0..2500L) return EchoFilter.isDelayedEcho(heard, lastSpokenText)
        return false
    }

    /** One final text from one of the two engines. */
    private fun deliver(t: String) {
        pendingLocalText = null
        if (t.isNotEmpty() && isSelfEcho(t)) {
            L.i(TAG, "ignored self-speech echo: $t")
            if (wanted && !singleShot && engine == ENGINE_ANDROID) restart()
            return
        }
        val near = pttHeld || singleShot || peakRms >= NEAR_FIELD_RMS
        peakRms = 0f
        L.i(TAG, "final (near=$near, oneShot=$singleShot, stt=${if (engine == ENGINE_GEMINI) "gemini" else "android"}): $t")
        val wasOneShot = singleShot
        if (wasOneShot) {
            wanted = false
            singleShot = false
            inFollowUp = false
        }
        // Deliver speech FIRST so Agent starts a task before onListening(false) runs (prevents 200ms WakeWord bounce!).
        if (t.isNotEmpty()) listener.onSpeech(t, true, near)
        if (wasOneShot) listener.onListening(false, false)
        // The Gemini engine continues by itself in continuous mode. The Android recognizer needs a restart.
        if (wanted && !singleShot && engine == ENGINE_ANDROID) restart()
    }

    private fun restart(delayMs: Long = 0, recreate: Boolean = false) {
        cancelPendingRestart()
        val r = Runnable {
            pendingRestart = null
            if (!wanted || tts.speaking || engine != ENGINE_ANDROID) return@Runnable
            if (recreate) { runCatching { recognizer?.destroy() }; recognizer = null }
            else runCatching { recognizer?.cancel() }
            begin()
        }
        pendingRestart = r
        main.postDelayed(r, delayMs)
    }

    private fun best(results: Bundle?): String =
        results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim() ?: ""

    private val recognition = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {
            if (engine != ENGINE_ANDROID) return
            main.removeCallbacks(sleepTimer)
            inFollowUp = false
            listener.onSpeechStart()
        }
        override fun onRmsChanged(rmsdB: Float) {
            if (engine != ENGINE_ANDROID) return
            if (rmsdB > peakRms) peakRms = rmsdB
            listener.onLevel(rmsdB)
        }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() { if (engine == ENGINE_ANDROID) listener.onSpeechEnd() }
        override fun onPartialResults(partial: Bundle?) {
            if (engine != ENGINE_ANDROID) return
            val t = best(partial)
            if (t.isNotEmpty()) listener.onSpeech(t, false, pttHeld || singleShot || peakRms >= NEAR_FIELD_RMS)
        }
        override fun onResults(results: Bundle?) {
            if (engine != ENGINE_ANDROID) return
            // The clock starts at the user's last word: that is the number that matters to them.
            Timing.heard()
            deliver(best(results))
        }
        override fun onError(error: Int) {
            if (engine != ENGINE_ANDROID) return
            L.d(TAG, "recognizer error $error (onDevice=$onDevice, oneShot=$singleShot)")
            // If Native AEC pipe was attached but never consumed by this ROM's recognizer, drop AEC immediately.
            val aec = echoInput
            if (aec != null && !aec.consumed && (error == SpeechRecognizer.ERROR_AUDIO || error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY)) {
                L.w(TAG, "Recognizer did not consume Native AEC pipe (err=$error) -> switching to standard microphone")
                aecFailed = true
                closeEchoInput()
                restart(150, recreate = true)
                return
            }
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    if (singleShot && !pttHeld) stop()
                    else if (wanted) restart()
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> if (wanted) restart(250, recreate = true)
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    stop()
                    listener.onVoiceProblem(Strings.of(context, prefs).getString(R.string.voice_mic_missing))
                }
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> {
                    if (onDevice) {
                        // The pack is missing: ask the platform for it, and say what happened.
                        LocalSpeech.download(context, SpeechNote.listeningLanguage(prefs)) { }
                        LocalSpeech.noteFallback("the on-device model for this language is not installed")
                        onDevice = false
                        if (wanted) restart(100, recreate = true)
                    } else if (singleShot) stop() else if (wanted) restart(900, recreate = true)
                }
                SpeechRecognizer.ERROR_CLIENT -> if (wanted) restart(200)
                else -> if (singleShot && !pttHeld) stop() else if (wanted) restart(600, recreate = true)
            }
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }


    // ---- TinyAsrSpeech.Callbacks: the on-device engine, all on the main thread ----

    override fun tinySpeechStart() {
        if (engine != ENGINE_TINYASR || !wanted) return
        main.removeCallbacks(sleepTimer)
        inFollowUp = false
        listener.onSpeechStart()
    }

    override fun tinyPartial(text: String) {
        if (engine != ENGINE_TINYASR || !wanted || testDry) return
        listener.onSpeech(text, false, pttHeld || singleShot || peakRms >= NEAR_FIELD_RMS)
    }

    override fun tinyLevel(level: Float) {
        if (engine != ENGINE_TINYASR || !wanted) return
        if (level > peakRms) peakRms = level
        listener.onLevel(level)
    }

    override fun tinySpeechEnd() {
        if (engine == ENGINE_TINYASR && wanted) listener.onSpeechEnd()
    }

    override fun tinyNoSpeech() {
        if (engine != ENGINE_TINYASR) return
        testDry = false
        stop()
    }

    override fun tinyFailed(reason: String) {
        if (engine != ENGINE_TINYASR) return
        // The phone cannot hear by itself right now. The engines that were there before take over, and the log
        // says why, so a phone with a half-downloaded model is a sentence away from working instead of deaf.
        L.w(TAG, "tinyasr failed ($reason) -> the engines that were there before")
        tinyBroken = true
        logSpeech("tinyasr", "", reason, ok = false)
        testDry = false
        if (wanted) begin() else listener.onVoiceProblem(reason)
    }

    override fun tinyFinal(text: String, pcm: File?, reason: String, speechMs: Long, eou: Float) {
        if (engine != ENGINE_TINYASR || !wanted) return
        if (testDry) {
            testDry = false
            L.i(TAG, "tinyasr test (dry): $text")
            logSpeech("tinyasr", text, "اختبار")
            stop()
            return
        }
        logSpeech("tinyasr", text, if (reason.isEmpty()) "محلي · $speechMs مللي" else "$reason · $speechMs مللي")
        if (pcm != null && geminiUsable()) {
            // A number, a Latin name, or an ending the local model was unsure about: Google hears the same audio.
            pendingLocalText = text
            engine = ENGINE_GEMINI
            L.i(TAG, "tinyasr -> gemini ($reason)")
            stt.start(continuous = false, hold = false, noSpeechMs = 0L, vocabulary = vocabulary(), testPcm = pcm)
            return
        }
        deliver(text)
    }

    companion object {
        const val TAG = "Dalil"
        private const val NEAR_FIELD_RMS = 4.2f
        private const val ENGINE_NONE = 0
        private const val ENGINE_GEMINI = 1
        private const val ENGINE_ANDROID = 2
        private const val ENGINE_TINYASR = 3
        /** One-shot listening stops when no speech starts in this time. */
        private const val NO_SPEECH_MS = 15_000L
        /** After a Gemini failure the Android recognizer does the work for this time. */
        private const val GEMINI_BLOCK_MS = 60_000L
        private val BASE_VOCABULARY = listOf(
            "Dalil", "ChatGPT", "Gemini", "DeepSeek", "Claude", "WhatsApp", "YouTube", "Play Store", "Google Play",
            "Gmail", "Instagram", "TikTok", "Telegram", "Google Maps", "Chrome", "Spotify", "Netflix", "Snapchat",
            "Facebook", "LinkedIn", "Wi-Fi", "Bluetooth",
        )
    }
}
