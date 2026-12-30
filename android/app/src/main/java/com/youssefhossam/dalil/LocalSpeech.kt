package com.youssefhossam.dalil

import android.content.Context
import android.content.Intent
import android.os.Build
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

/**
 * هل السمع بيحصل على الجهاز ولا على السحاب؟
 *
 * The owner's real problem is not a feature: it is that a spoken request left the phone, the network was
 * poor, and the sentence was lost. So this answers one question in words he can read — is on-device
 * recognition available for his language on this phone — and it records the reason whenever Dalil had to
 * fall back, instead of doing it silently.
 *
 * Android 12+ can recognise speech on the phone with a downloaded language pack; Android 13+ can also be
 * asked which languages it has. Below 12 there is no on-device path at all, and this says so.
 */
object LocalSpeech {

    /** What the phone says about on-device recognition, cached because it is asked for on screen. */
    data class Status(
        val supported: Boolean = false,
        val installed: List<String> = emptyList(),
        val downloadable: List<String> = emptyList(),
        val checked: Boolean = false,
    )

    private val cached = AtomicReference(Status())

    /** Why the last attempt did not stay on the device, in words, or null when it did. */
    @Volatile
    var lastFallback: String? = null
        private set

    fun noteFallback(reason: String) {
        lastFallback = reason
    }

    fun status(): Status = cached.get()

    /** Ask the platform once: is on-device recognition there, and does it have this language? */
    fun probe(context: Context, language: String = "ar-EG") {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            cached.set(Status(supported = false, checked = true))
            return
        }
        val supported = runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
        if (!supported) {
            cached.set(Status(supported = false, checked = true))
            return
        }
        // Android 13+ answers which languages are installed and which can be downloaded. Asking needs a
        // recogniser instance and a callback, so the answer is cached and the recogniser is released.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            cached.set(Status(supported = true, checked = true))
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        val recognizer = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull()
        if (recognizer == null) {
            cached.set(Status(supported = true, checked = true))
            return
        }
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        runCatching {
            recognizer.checkRecognitionSupport(intent, executor, object : android.speech.RecognitionSupportCallback {
                override fun onSupportResult(support: android.speech.RecognitionSupport) {
                    val installed = runCatching { support.installedOnDeviceLanguages.orEmpty() }.getOrDefault(emptyList())
                    val pending = runCatching { support.pendingOnDeviceLanguages.orEmpty() }.getOrDefault(emptyList())
                    cached.set(Status(supported = true, installed = installed, downloadable = pending, checked = true))
                    runCatching { recognizer.destroy() }
                    executor.shutdown()
                }

                override fun onError(error: Int) {
                    cached.set(Status(supported = true, checked = true))
                    runCatching { recognizer.destroy() }
                    executor.shutdown()
                }
            })
        }.onFailure {
            cached.set(Status(supported = true, checked = true))
            runCatching { recognizer.destroy() }
            executor.shutdown()
        }
    }

    /** The line for the settings screen and the log: what the phone can do, and what it did last time. */
    fun line(status: Status, fallback: String?, arabic: Boolean): String = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ->
            if (arabic) "السمع المحلي محتاج أندرويد ١٢ أو أحدث — النسخة دي أقدم، فالسمع على السحاب."
            else "on-device speech needs Android 12 or newer; this phone is older, so speech goes to the cloud."
        !status.supported ->
            if (arabic) "مفيش سمع محلي على الجهاز ده، فالسمع بيحصل على السحاب. لو النت وحش، الأمر ممكن يضيع."
            else "no on-device speech on this phone, so speech goes to the cloud; a poor connection can lose a sentence."
        !status.checked ->
            if (arabic) "السمع المحلي متاح على الجهاز ده (اللغة بتتأكد أول استخدام)."
            else "on-device speech is available on this phone (the language is confirmed on first use)."
        status.installed.any { it.startsWith("ar", true) } -> {
            val used = fallback?.let { if (arabic) " · آخر مرة رجع للسحاب: $it" else " · last fallback: $it" }.orEmpty()
            if (arabic) "السمع محلي بالعربي ✓$used" else "speech is local, Arabic ✓$used"
        }
        status.downloadable.any { it.startsWith("ar", true) } ->
            if (arabic) "العربي مش منزّل للسمع المحلي — تقدر تنزّله من نافذة اللغة في أندرويد."
            else "Arabic is not installed for on-device speech; Android can download it."
        else ->
            if (arabic) "الجهاز مش بيقول إن العربي متاح محلي — السمع هيكون على السحاب."
            else "the phone does not list Arabic for on-device speech; speech will use the cloud."
    }

    /** The recogniser that keeps speech on the phone, or null when this phone cannot. */
    fun recognizer(context: Context): SpeechRecognizer? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        val ok = runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
        if (!ok) {
            noteFallback("on-device recognition is not available on this phone")
            return null
        }
        return runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull()
    }

    /** Ask Android to download the language pack for this language, when it can. */
    fun requestDownload(recognizer: SpeechRecognizer?, intent: Intent): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return runCatching { recognizer?.triggerModelDownload(intent) != null }.getOrDefault(false)
    }

    fun localeName(language: String): String = runCatching { Locale.forLanguageTag(language).displayName }.getOrDefault(language)
}
