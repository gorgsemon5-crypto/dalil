package com.youssefhossam.dalil

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * «حوّل الملف الصوتي ده لنص»: the half that Android already knows how to do.
 *
 * Any file the phone can play (mp3, m4a, wav, ogg, aac, amr, opus) is decoded here to exactly what the
 * transcriber wants: 16 kHz, one channel, 16-bit little-endian PCM. The decoder is the platform's own, so
 * nothing new is bundled; the resampling is a plain average over the samples that fall in each output
 * frame, which is enough for speech and costs no dependency.
 */
object AudioFile {

    /** Extensions worth offering in a picker. */
    val extensions = setOf("mp3", "m4a", "wav", "ogg", "opus", "aac", "flac", "amr", "3gp", "mp4", "m4b")

    fun looksLikeAudio(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in extensions

    /**
     * Decodes [source] into [out] as 16 kHz mono PCM. Returns false when the file is not audio the phone
     * can read, and writes nothing in that case.
     */
    fun toPcm16k(context: Context, source: File, out: File): Boolean = runCatching {
        if (!source.exists() || source.length() == 0L) return false
        val extractor = MediaExtractor()
        extractor.setDataSource(source.absolutePath)
        val track = (0 until extractor.trackCount).firstOrNull { i ->
            extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: run { extractor.release(); return false }

        val format = extractor.getTrackFormat(track)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: run { extractor.release(); return false }
        val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
        extractor.selectTrack(track)

        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(format, null, null, 0)
        codec.start()

        val info = MediaCodec.BufferInfo()
        val pcm = ArrayList<Short>(sampleRate * 8)
        var sawInputEnd = false
        var sawOutputEnd = false
        val deadline = System.currentTimeMillis() + TIMEOUT_MS

        while (!sawOutputEnd && System.currentTimeMillis() < deadline) {
            if (!sawInputEnd) {
                val inIndex = codec.dequeueInputBuffer(10_000)
                if (inIndex >= 0) {
                    val buffer = codec.getInputBuffer(inIndex) ?: ByteBuffer.allocate(0)
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        sawInputEnd = true
                    } else {
                        codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            when (val outIndex = codec.dequeueOutputBuffer(info, 10_000)) {
                MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                else -> if (outIndex >= 0) {
                    val buffer = codec.getOutputBuffer(outIndex)
                    if (buffer != null && info.size > 0) {
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        val shorts = buffer.order(ByteOrder.nativeOrder()).asShortBuffer()
                        val frame = ShortArray(shorts.remaining())
                        shorts.get(frame)
                        appendDownmixed(frame, channels, pcm)
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) sawOutputEnd = true
                }
            }
        }
        runCatching { codec.stop() }
        runCatching { codec.release() }
        runCatching { extractor.release() }
        if (pcm.isEmpty()) return false

        val resampled = resample(pcm.toShortArray(), sampleRate, TARGET_RATE)
        out.parentFile?.mkdirs()
        val bytes = ByteBuffer.allocate(resampled.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        resampled.forEach { bytes.putShort(it) }
        out.writeBytes(bytes.array())
        true
    }.getOrDefault(false)

    /** One average per output frame: speech survives this, and it needs no library. */
    fun resample(input: ShortArray, from: Int, to: Int): ShortArray {
        if (from == to || input.isEmpty()) return input
        val outSize = (input.size.toLong() * to / from).toInt().coerceAtLeast(1)
        val out = ShortArray(outSize)
        for (i in out.indices) {
            val start = (i.toLong() * from / to).toInt().coerceIn(0, input.size - 1)
            val end = ((i + 1).toLong() * from / to).toInt().coerceIn(start + 1, input.size)
            var sum = 0L
            for (j in start until end) sum += input[j]
            out[i] = (sum / (end - start)).toShort()
        }
        return out
    }

    /** Stereo and 5.1 both become one channel, so the transcriber gets what it expects. */
    private fun appendDownmixed(frame: ShortArray, channels: Int, out: MutableList<Short>) {
        if (channels <= 1) {
            frame.forEach { out.add(it) }
            return
        }
        var i = 0
        while (i + channels <= frame.size) {
            var sum = 0
            for (c in 0 until channels) sum += frame[i + c]
            out.add((sum / channels).toShort())
            i += channels
        }
    }

    const val TARGET_RATE = 16_000
    private const val TIMEOUT_MS = 60_000L
}
