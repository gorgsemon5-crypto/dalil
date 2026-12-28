package com.youssefhossam.dalil

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * The «دليل» wake path.
 *
 * openWakeWord ships a trained English model ("hey_jarvis_v0.1.onnx") and there is no trained Arabic
 * keyword model, so this path listens with the platform speech recogniser in a loop and matches the
 * returned text with [WakePhrase]. It is heavier than the offline ONNX detector: the recogniser runs
 * through the speech service, so it needs an installed Arabic recognition pack (offline is preferred)
 * and it costs more battery than the 1%-CPU ONNX model. It is only armed while the wake mode is on and
 * the microphone is otherwise idle.
 */
class WakeListener(
    private val context: Context,
    private val prefs: Prefs,
    private val onPhrase: () -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var running = false
    private var released = false
    private var lastHitAt = 0L
    private var failures = 0
    private var onlineFallback = false
    private var restartToken = 0

    val active get() = running

    fun start() {
        if (running || released) return
        running = true
        failures = 0
        main.post { arm(0) }
        L.i(TAG, "«دليل» wake listener armed (offline=${!onlineFallback})")
    }

    fun stop() {
        if (!running) return
        running = false
        restartToken++
        main.post {
            runCatching { recognizer?.cancel() }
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

    private fun ensureRecognizer(): SpeechRecognizer? {
        recognizer?.let { return it }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            L.w(TAG, "«دليل» wake: no speech recogniser on this device")
            return null
        }
        val r = if (Build.VERSION.SDK_INT >= 31 && !onlineFallback &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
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
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, !onlineFallback)
        if (Build.VERSION.SDK_INT >= 34) {
            putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, arrayListOf("ar-EG", "en-US"))
        }
    }

    private fun arm(delayMs: Long) {
        if (!running || released) return
        val token = ++restartToken
        main.postDelayed({
            if (!running || released || token != restartToken) return@postDelayed
            val r = ensureRecognizer() ?: return@postDelayed
            runCatching { r.startListening(intent()) }.onFailure {
                L.w(TAG, "«دليل» wake: startListening failed (${it.message})")
                arm(900)
            }
        }, delayMs)
    }

    private fun hit(text: String) {
        val now = SystemClock.elapsedRealtime()
        if (!WakePhrase.fireAllowed(lastHitAt, now)) return
        lastHitAt = now
        L.i(TAG, "«دليل» wake phrase heard")
        main.post { onPhrase() }
    }

    private fun consider(texts: List<String>?) {
        if (texts.isNullOrEmpty()) return
        for (t in texts) if (WakePhrase.matches(t)) { hit(t); return }
    }

    private fun onFailure(message: String) {
        if (!running || released) return
        failures++
        // A device with no offline Arabic pack rejects the on-device recogniser; fall back once and say so.
        if (failures >= 3 && !onlineFallback) {
            onlineFallback = true
            L.w(TAG, "«دليل» wake: falling back to the network recogniser ($message)")
            main.post {
                runCatching { recognizer?.destroy() }
                recognizer = null
            }
        }
        arm(if (failures >= 3) 1200 else 600)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            onFailure("error $error")
        }

        override fun onResults(results: Bundle?) {
            failures = 0
            consider(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
            arm(250)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            consider(partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    companion object {
        private const val TAG = "DalilWakePhrase"
    }
}
