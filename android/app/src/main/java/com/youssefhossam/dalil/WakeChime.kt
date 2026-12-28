package com.youssefhossam.dalil

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * The sound the wake word makes instead of a spoken reply.
 *
 * The user asked for no words at all: say «دليل», hear a short chime, talk. The two notes are synthesised
 * here, so the cue needs no audio asset, no network and no text-to-speech engine, and it cannot be turned
 * off by the TTS settings.
 */
object WakeChime {
    private const val RATE = 24_000

    /** Plays the cue and calls [onDone] once it has actually played out. */
    fun play(onDone: () -> Unit = {}) {
        Thread({
            runCatching { tone() }
            onDone()
        }, "Dalil-WakeChime").start()
    }

    private fun tone() {
        val notes = intArrayOf(880, 1174) // A5 then D6: a small rising fifth, not a beep
        val perNote = RATE * 9 / 100 // 90 ms each
        val samples = ShortArray(perNote * notes.size)
        var at = 0
        for (hz in notes) {
            for (n in 0 until perNote) {
                val t = n.toDouble() / RATE
                // A 8 ms attack and an exponential decay keep it a chime rather than a flat tone.
                val attack = minOf(1.0, n / (RATE * 0.008))
                val env = attack * exp(-3.2 * t)
                samples[at++] = (sin(2 * PI * hz * t) * env * Short.MAX_VALUE * 0.32).toInt().toShort()
            }
        }
        val pcm = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            val v = samples[i].toInt()
            pcm[i * 2] = (v and 0xFF).toByte()
            pcm[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
        }
        play(pcm)
    }

    private fun play(pcm: ByteArray) {
        val minBuf = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(maxOf(minBuf, pcm.size))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            var written = 0
            while (written < pcm.size) {
                val n = track.write(pcm, written, pcm.size - written)
                if (n <= 0) break
                written += n
            }
            if (written < pcm.size) L.w(TAG, "wake chime short: wrote $written of ${pcm.size} bytes")
            track.play()
            // Wait for the cue to leave the speaker: the microphone opens right after it.
            val totalFrames = pcm.size / 2
            val deadline = SystemClock.uptimeMillis() + (totalFrames * 1000L / RATE) + 1_000L
            while (SystemClock.uptimeMillis() < deadline) {
                val head = runCatching { track.playbackHeadPosition }.getOrDefault(0)
                if (head >= totalFrames) break
                Thread.sleep(8)
            }
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    private const val TAG = "DalilWake"
}
