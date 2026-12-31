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

    /** Android's own answer for «this phone has no on-device model for that language». */
    const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
    const val ERROR_LANGUAGE_UNAVAILABLE = 13

    private fun flag(context: Context) = java.io.File(context.filesDir, "local_speech_unsupported")

    /** True once the phone itself said it has no on-device Arabic: the button stops pretending. */
    fun knownUnsupported(context: Context): Boolean = flag(context).exists()

    private fun markUnsupported(context: Context, reason: String) {
        runCatching { flag(context).writeText(reason) }
    }

    /**
     * The words for a recogniser error, so the screen says what happened instead of a number.
     * 12 and 13 are the two that mean «there is no on-device Arabic on this phone at all».
     */
    fun errorMessage(code: Int, arabic: Boolean = true): String = when (code) {
        ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE ->
            if (arabic) "الجهاز ده مفيهوش عربي على الجهاز نفسه — محرك الكلام بتاع أندرويد بيعمل العربي على السحاب بس."
            else "this phone has no on-device Arabic; Android's engine does Arabic in the cloud only."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            if (arabic) "النت قطع أثناء التنزيل." else "the network dropped during the download."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
            if (arabic) "محتاج إذن المايك الأول." else "the microphone permission is missing."
        else ->
            if (arabic) "أندرويد رفض التنزيل (كود $code)." else "Android refused the download (code $code)."
    }

    /** What happened when the user asked for the language pack, in words. */
    data class DownloadResult(val started: Boolean, val message: String)

    /**
     * Ask Android to download the on-device language pack, and say what happened at every step.
     *
     * The pack is not a file Dalil writes: Android's own speech service owns it, downloads it and keeps it.
     * So the work is to make the request correctly (an on-device recogniser, the exact language), to hand
     * the progress back to the screen, and to say out loud when the platform refuses instead of leaving a
     * button that looks dead.
     */
    fun download(context: Context, language: String, onEvent: (DownloadResult) -> Unit): DownloadResult {
        fun fail(why: String): DownloadResult {
            noteFallback(why)
            L.w("Dalil", "local speech download refused: $why")
            onEvent(DownloadResult(false, why))
            return DownloadResult(false, why)
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return fail("تنزيل حزمة السمع محتاج أندرويد 13 أو أحدث، والجهاز ده أقدم.")
        }
        if (!runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)) {
            return fail("الجهاز مفيهوش محرك سمع على الجهاز، فمفيش حزمة تتنزّل.")
        }
        if (knownUnsupported(context)) {
            return fail(errorMessage(ERROR_LANGUAGE_NOT_SUPPORTED))
        }
        val recognizer = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull()
            ?: return fail("مش قادر أفتح محرك السمع على الجهاز.")
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        if (Build.VERSION.SDK_INT < 34) {
            // Android 13 can only download from inside a recognition request, not from a button, so the
            // honest answer is the screen that owns it instead of a button that does nothing.
            runCatching { recognizer.destroy() }
            return fail("التنزيل من الزرار محتاج أندرويد 14. هفتحلك إعدادات السمع تنزّلها من هناك.")
        }
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        val started = runCatching {
            recognizer.triggerModelDownload(intent, executor, object : android.speech.ModelDownloadListener {
                override fun onProgress(percent: Int) {
                    onEvent(DownloadResult(true, "بينزّل… $percent%"))
                }

                override fun onScheduled() {
                    onEvent(DownloadResult(true, "أندرويد قبل الطلب وهينزّل الحزمة."))
                }

                override fun onSuccess() {
                    // The phone reports the pack installed: ask it again so the screen shows «محمّل».
                    probe(context, language)
                    L.i("Dalil", "local speech pack installed for $language")
                    onEvent(DownloadResult(true, "خلص التنزيل — السمع المحلي بالعربي شغال."))
                    runCatching { executor.shutdown() }
                    runCatching { recognizer.destroy() }
                }

                override fun onError(error: Int) {
                    L.w("Dalil", "local speech download error $error")
                    if (error == ERROR_LANGUAGE_NOT_SUPPORTED || error == ERROR_LANGUAGE_UNAVAILABLE) {
                        // The phone has no local Arabic at all: remember it, so the row stops offering a
                        // download that cannot happen on this device.
                        markUnsupported(context, "error $error")
                    }
                    onEvent(DownloadResult(false, errorMessage(error)))
                    runCatching { executor.shutdown() }
                    runCatching { recognizer.destroy() }
                }
            })
        }
        if (started.isFailure) {
            runCatching { recognizer.destroy() }
            return fail("مش قادر أطلب التنزيل: ${started.exceptionOrNull()?.message ?: "خطأ غير معروف"}")
        }
        L.i("Dalil", "local speech download requested for $language")
        val out = DownloadResult(true, "طلبت حزمة العربي ($language) من أندرويد.")
        onEvent(out)
        return out
    }

    fun localeName(language: String): String = runCatching { Locale.forLanguageTag(language).displayName }.getOrDefault(language)
}
