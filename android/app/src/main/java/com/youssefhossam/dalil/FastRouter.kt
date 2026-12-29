package com.youssefhossam.dalil

import android.content.Context
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.zip.CRC32

/**
 * The small on-device router: reads a whole order and says which command it is, or stays quiet.
 *
 * It is not a language model and it is not a chat partner. Its only job is to decide whether an order is
 * one of Dalil's known commands, so a simple «دوس على إرسال» costs no network call at all. When it is not
 * sure, it returns null and the existing parser and the model path run exactly as they did before.
 *
 * The weights are a hashed n-gram model trained on generated Egyptian phrasings; the file is ~1.5 MB and
 * inference is a sum over a few dozen buckets. The feature extraction here must stay byte-for-byte in
 * step with the trainer in the repo tools, or the buckets stop matching.
 */
class FastRouter private constructor(
    private val labels: List<String>,
    private val bias: IntArray,
    private val weights: ByteArray,
    private val buckets: Int,
    private val temperature: Float,
    val threshold: Float,
) {

    data class Route(val intent: String, val confidence: Double)

    private val crc = CRC32()

    /** The intent, or null when the router would rather let the model answer. */
    fun route(text: String): Route? {
        val features = features(text)
        if (features.isEmpty()) return null
        val scores = IntArray(labels.size)
        for (c in labels.indices) scores[c] = bias[c]
        for (f in features) {
            val b = bucket(f)
            for (c in labels.indices) scores[c] += weights[c * buckets + b] + 127
        }
        var top = 0
        for (c in labels.indices) if (scores[c] > scores[top]) top = c
        var sum = 0.0
        val scaled = DoubleArray(labels.size) { scores[it] / temperature.toDouble() }
        val max = scaled.max()
        for (v in scaled) sum += Math.exp(v - max)
        val confidence = Math.exp(scaled[top] - max) / sum
        if (confidence < threshold) return null
        val intent = labels[top]
        if (intent == UNKNOWN) return null
        return Route(intent, confidence)
    }

    private fun bucket(feature: String): Int {
        crc.reset()
        crc.update(feature.toByteArray(Charsets.UTF_8))
        return (crc.value % buckets).toInt()
    }

    private fun features(text: String): List<String> {
        val words = normalize(text).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val out = ArrayList<String>(words.size * 8)
        for (w in words) out += "w:$w"
        for (i in 1 until words.size) out += "b:${words[i - 1]}_${words[i]}"
        for (w in words) {
            val padded = "<$w>"
            for (n in 3..4) {
                var i = 0
                while (i + n <= padded.length) {
                    out += "c:" + padded.substring(i, i + n)
                    i++
                }
            }
        }
        return out
    }

    companion object {
        const val ASSET = "fast_router.bin"
        private const val MAGIC = 0x52545244 // "DRTR" little-endian
        private const val UNKNOWN = "unknown"

        /** Null when the asset is missing or from another format: the app then simply never routes. */
        fun load(context: Context): FastRouter? = runCatching {
            context.assets.open(ASSET).use { from(it.readBytes()) }
        }.getOrNull()

        fun from(bytes: ByteArray): FastRouter {
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            require(buf.int == MAGIC) { "not a router file" }
            val version = buf.int
            require(version == 1) { "router version $version" }
            val nLabels = buf.int
            val nBuckets = buf.int
            val lo = buf.float
            val scale = buf.float
            val temperature = buf.float
            val threshold = buf.float
            val labelLen = buf.int
            val labelBytes = ByteArray(labelLen).also { buf.get(it) }
            val labels = String(labelBytes, Charsets.UTF_8).split('\n')
            require(labels.size == nLabels) { "label count mismatch" }
            val bias = IntArray(nLabels) { buf.int }
            val weights = ByteArray(nLabels * nBuckets).also { buf.get(it) }
            // lo and scale only shift every class by the same amount, so they cancel in the softmax;
            // they are read to keep the file self-describing and to let the trainer change them later.
            require(lo.isFinite() && scale > 0f) { "bad scale" }
            return FastRouter(labels, bias, weights, nBuckets, temperature, threshold)
        }

        private val FOLD = mapOf(
            'أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا', 'ٱ' to 'ا', 'ٲ' to 'ا', 'ٳ' to 'ا',
            'ى' to 'ي', 'ﻯ' to 'ي', 'ﻰ' to 'ي',
            'ة' to 'ه', 'ؤ' to 'و', 'ئ' to 'ي',
        )
        private val ARABIC_DIGITS = "٠١٢٣٤٥٦٧٨٩"
        private val KEEP = Regex("[^0-9a-z_\\u0600-\\u06FF]+")

        /** Same folding the trainer uses: diacritics off, one form per letter, digits latin. */
        fun normalize(raw: String): String {
            val decomposed = java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFKD)
            val sb = StringBuilder(decomposed.length)
            for (ch in decomposed) {
                val type = Character.getType(ch)
                if (type == Character.NON_SPACING_MARK.toInt() ||
                    type == Character.COMBINING_SPACING_MARK.toInt() ||
                    type == Character.ENCLOSING_MARK.toInt()
                ) continue
                if (ch == '\u0640' || ch == 'ء') continue
                sb.append(FOLD[ch] ?: ch)
            }
            var s = sb.toString().lowercase(Locale.ROOT)
            for (i in ARABIC_DIGITS.indices) s = s.replace(ARABIC_DIGITS[i], ('0' + i))
            return KEEP.replace(s, " ").trim()
        }
    }
}
