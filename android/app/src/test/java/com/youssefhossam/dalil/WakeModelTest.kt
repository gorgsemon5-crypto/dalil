package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

/**
 * The shipped «دليل» model really loads and really produces scores through the openWakeWord chain:
 * mel (32 bins) -> embedding (96 values) -> classifier (one score in [0, 1]).
 *
 * The audio is synthetic, so this does not prove detection quality (the model card covers that); it
 * proves the wiring in this repo matches the model it ships.
 */
class WakeModelTest {

    private fun asset(name: String): ByteArray {
        val candidates = listOf(
            File("src/main/assets/wakeword/$name"),
            File("android/app/src/main/assets/wakeword/$name"),
        )
        val file = candidates.firstOrNull { it.exists() }
        assertNotNull("missing asset $name (looked in ${candidates.joinToString()})", file)
        return file!!.readBytes()
    }

    private fun tone(samples: Int, hz: Double = 220.0, rate: Int = 16000): FloatArray =
        FloatArray(samples) { i -> (8000.0 * sin(2 * PI * hz * i / rate)).toFloat() }

    @Test
    fun theShippedModelScoresAudio() {
        val p = WakePipeline(asset("melspectrogram.onnx"), asset("embedding_model.onnx"), asset("dalil_dalil.onnx"))
        try {
            assertEquals(16, p.frames)

            val audio = tone(1280 + 480)
            val window = audio.copyOf()
            val mel = p.mel(window)
            assertNotNull("mel produced nothing", mel)
            assertTrue("mel should give 32 bins per frame", mel!!.all { it.size == 32 })

            val buffer = ArrayDeque<FloatArray>().apply { repeat(76) { addLast(FloatArray(32) { 1.0f }) } }
            for (row in mel) { buffer.addLast(row); if (buffer.size > 76) buffer.removeFirst() }
            val embedding = p.embedding(buffer)
            assertNotNull("embedding produced nothing", embedding)
            assertEquals(96, embedding!!.size)

            val feats = ArrayDeque<FloatArray>()
            repeat(p.frames) { feats.addLast(embedding) }
            val score = p.score(feats)
            assertNotNull("classifier produced no score", score)
            assertTrue("score must be a probability, got $score", score!! >= 0f && score <= 1f)
        } finally {
            p.close()
        }
    }
}
