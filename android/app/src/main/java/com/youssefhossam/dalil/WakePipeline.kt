package com.youssefhossam.dalil

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.nio.FloatBuffer

/**
 * The openWakeWord feature chain, in plain Kotlin so it can run and be tested without Android:
 *
 *   16 kHz window (1,280 new samples + 480 overlap) -> melspectrogram -> embedding -> «دليل» classifier.
 *
 * Model bytes come from the caller, so the app passes its assets and a unit test passes the same files.
 */
class WakePipeline(melBytes: ByteArray, embBytes: ByteArray, kwBytes: ByteArray) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val options = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(2)
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    }
    private val melSession = env.createSession(melBytes, options)
    private val embSession = env.createSession(embBytes, options)
    private val kwSession = env.createSession(kwBytes, options)
    private val melInput = melSession.inputNames.first()
    private val embInput = embSession.inputNames.first()
    private val kwInput = kwSession.inputNames.first()

    /** How many embeddings the classifier expects; the shipped model uses 16 (1.28 s of audio). */
    val frames: Int = run {
        val shape = (kwSession.inputInfo[kwInput]?.info as? TensorInfo)?.shape
        if (shape != null && shape.size >= 2 && shape[1] > 0) shape[1].toInt() else 16
    }

    /** 1,760 samples in, up to 8 rows of 32 mel bins out (the openWakeWord scaling: value / 10 + 2). */
    fun mel(window: FloatArray): List<FloatArray>? = runCatching {
        OnnxTensor.createTensor(env, FloatBuffer.wrap(window), longArrayOf(1L, window.size.toLong())).use { input ->
            melSession.run(mapOf(melInput to input)).use { result ->
                val flat = floats(result[0].value)
                val rows = flat.size / 32
                if (rows <= 0) return null
                val keep = minOf(8, rows)
                val start = rows - keep
                List(keep) { f ->
                    val base = (start + f) * 32
                    FloatArray(32) { b -> flat[base + b] / 10f + 2f }
                }
            }
        }
    }.getOrNull()

    /** 76 mel rows (6.08 s of context) in, one 96-value speech embedding out. */
    fun embedding(mel76: Collection<FloatArray>): FloatArray? = runCatching {
        val flat = FloatArray(76 * 32)
        var p = 0
        for (row in mel76) { System.arraycopy(row, 0, flat, p, 32); p += 32 }
        OnnxTensor.createTensor(env, FloatBuffer.wrap(flat), longArrayOf(1L, 76L, 32L, 1L)).use { input ->
            embSession.run(mapOf(embInput to input)).use { result ->
                val out = floats(result[0].value)
                if (out.size >= 96) out.copyOfRange(out.size - 96, out.size) else null
            }
        }
    }.getOrNull()

    /** The last [frames] embeddings in, one score in [0, 1] out. */
    fun score(feats: Collection<FloatArray>): Float? = runCatching {
        val flat = FloatArray(frames * 96)
        var p = 0
        for (f in feats) { System.arraycopy(f, 0, flat, p, 96); p += 96 }
        OnnxTensor.createTensor(env, FloatBuffer.wrap(flat), longArrayOf(1L, frames.toLong(), 96L)).use { input ->
            kwSession.run(mapOf(kwInput to input)).use { result -> floats(result[0].value).firstOrNull() }
        }
    }.getOrNull()

    override fun close() {
        runCatching { kwSession.close() }
        runCatching { embSession.close() }
        runCatching { melSession.close() }
        runCatching { options.close() }
    }

    private fun floats(value: Any?): FloatArray {
        val out = ArrayList<Float>(256)
        fun walk(v: Any?) {
            when (v) {
                is FloatArray -> for (x in v) out += x
                is Array<*> -> for (x in v) walk(x)
            }
        }
        walk(value)
        return out.toFloatArray()
    }
}
