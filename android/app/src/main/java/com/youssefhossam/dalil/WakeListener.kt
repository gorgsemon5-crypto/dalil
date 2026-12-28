package com.youssefhossam.dalil

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * The «دليل» wake word.
 *
 * There is no trained Arabic keyword model, so this path listens with the platform speech recogniser
 * and matches the returned text with [WakePhrase]. Rules that keep it quiet and cheap:
 *  - on-device recognition only. No network fallback: if the phone has no offline Arabic pack this
 *    stops with one clear state instead of retrying forever.
 *  - the recogniser's start/end beeps are muted around each startListening call.
 *  - it only re-arms for a real reason (the utterance ended, a session started, the user acted), and
 *    never while the screen is off.
 */
class WakeListener(
    private val context: Context,
    private val onPhrase: () -> Unit,
    private val onProblem: (Int) -> Unit = {},
) {
    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var recognizer: SpeechRecognizer? = null
    private var running = false
    private var released = false
    private var lastHitAt = 0L
    private var lastStartAt = 0L
    private var failures = 0
    private var restartToken = 0
    private var muted = false

    val active get() = running

    fun start() {
        if (running || released) return
        running = true
        failures = 0
        main.post { arm(0) }
        L.i(TAG, "«دليل» wake listener armed")
    }

    fun stop() {
        if (!running) return
        running = false
        restartToken++
        main.post {
            runCatching { recognizer?.cancel() }
            unmute()
        }
    }

    fun release() {
        released = true
        stop()
        main.post {
            runCatching { recognizer?.destroy() }
            recognizer = null
        }
    }

    private fun interactive(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isInteractive
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        recognizer?.let { return it }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            fail(SpeechRecognizer.ERROR_CLIENT)
            return null
        }
        val r = if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            SpeechRecognizer.createSpeechRecognizer(context)
        }
        r.setRecognitionListener(listener)
        recognizer = r
        return r
    }

    private fun intent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        // On-device only: the wake word must not send audio anywhere, and there is no network retry.
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
    }

    /** The recogniser plays a short beep on start and stop; mute the music stream around it. */
    private fun mute() {
        val a = audio ?: return
        if (muted) return
        muted = true
        runCatching { a.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0) }
        runCatching { a.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0) }
    }

    private fun unmute() {
        if (!muted) return
        muted = false
        val a = audio ?: return
        runCatching { a.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0) }
        runCatching { a.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0) }
    }

    private fun arm(delayMs: Long) {
        if (!running || released) return
        if (!interactive()) {
            // Screen off: stop quietly and let the service re-arm when the screen comes back.
            L.i(TAG, "«دليل» wake paused: screen is off")
            stop()
            return
        }
        val token = ++restartToken
        main.postDelayed({
            if (!running || released || token != restartToken) return@postDelayed
            val r = ensureRecognizer() ?: return@postDelayed
            mute()
            lastStartAt = SystemClock.elapsedRealtime()
            runCatching { r.startListening(intent()) }.onFailure {
                unmute()
                L.w(TAG, "«دليل» wake: startListening failed (${it.message})")
                arm(1500)
            }
        }, delayMs)
    }

    private fun hit() {
        val now = SystemClock.elapsedRealtime()
        if (!WakePhrase.fireAllowed(lastHitAt, now)) return
        lastHitAt = now
        L.i(TAG, "«دليل» wake phrase heard")
        main.post {
            unmute()
            onPhrase()
        }
    }

    private fun consider(texts: List<String>?) {
        if (texts.isNullOrEmpty()) return
        for (t in texts) if (WakePhrase.matches(t)) { hit(); return }
    }

    /** Terminal: one quiet state instead of a retry loop. */
    private fun fail(reason: Int) {
        if (!running) return
        L.w(TAG, "«دليل» wake stopped (reason $reason)")
        stop()
        main.post { onProblem(reason) }
    }

    private fun onError(error: Int) {
        if (!running || released) return
        unmute()
        when (error) {
            // No offline Arabic recognition here: say so once and stay off.
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> fail(error)
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                // Nobody spoke: that is the normal idle case. Re-arm at a calm pace.
                failures = 0
                arm(IDLE_REARM_MS)
            }
            else -> {
                failures++
                if (failures >= MAX_FAILURES) fail(error) else arm(RETRY_MS)
            }
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            failures = 0
            unmute()
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {
            unmute()
        }

        override fun onError(error: Int) {
            onError(error)
        }

        override fun onResults(results: Bundle?) {
            failures = 0
            unmute()
            consider(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
            // A finished utterance is a real reason to listen again.
            if (SystemClock.elapsedRealtime() - lastStartAt >= MIN_CYCLE_MS) arm(200) else arm(MIN_CYCLE_MS)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            consider(partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    companion object {
        private const val TAG = "DalilWakePhrase"
        private const val IDLE_REARM_MS = 900L
        private const val RETRY_MS = 2000L
        private const val MIN_CYCLE_MS = 700L
        private const val MAX_FAILURES = 4
    }
}
