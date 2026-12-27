package com.youssefhossam.dalil

import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.zip.InflaterInputStream

/**
 * Applies a Dalil delta patch to the APK that is already installed on the phone, so an update only
 * downloads the bytes that changed. `tools/make_patch.py` writes the patch; the format is documented there.
 *
 * Everything here is plain Java I/O, so the JVM unit tests run the same code the phone runs.
 */
object Patch {
    /** Release assets are named patch-<installed version>-to-<new version>.bin. */
    const val ASSET_PREFIX = "patch-"

    private val MAGIC = byteArrayOf(0x44, 0x41, 0x4C, 0x50) // "DALP"
    private const val VERSION = 1
    private const val HEADER = 4 + 1 + 8 + 8 + 32
    private const val OP_COPY = 0
    private const val OP_LITERAL = 1
    private const val OP_END = 2

    /**
     * Rebuilds [out] from [old] and [patch].
     * Returns the SHA-256 of the rebuilt file, or null when the patch does not belong to [old],
     * is damaged, or produces something other than what it promises. A failed rebuild deletes [out].
     */
    fun apply(old: File, patch: File, out: File): ByteArray? {
        val digest = try {
            rebuild(old, patch, out)
        } catch (t: Throwable) {
            null
        }
        if (digest == null) out.delete()
        return digest
    }

    fun sha256(file: File): ByteArray {
        val sha = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                sha.update(buffer, 0, n)
            }
        }
        return sha.digest()
    }

    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    private fun rebuild(old: File, patch: File, out: File): ByteArray? {
        FileInputStream(patch).use { raw ->
            val header = ByteArray(HEADER)
            var read = 0
            while (read < HEADER) {
                val n = raw.read(header, read, HEADER - read)
                if (n <= 0) return null
                read += n
            }
            if (!header.copyOfRange(0, 4).contentEquals(MAGIC)) return null
            if (header[4].toInt() != VERSION) return null
            val oldSize = readLong(header, 5)
            val newSize = readLong(header, 13)
            val expected = header.copyOfRange(21, 53)
            if (old.length() != oldSize) return null
            val sha = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            RandomAccessFile(old, "r").use { src ->
                DataInputStream(InflaterInputStream(raw)).use { ops ->
                    BufferedOutputStream(FileOutputStream(out), 64 * 1024).use { dst ->
                        var written = 0L
                        while (true) {
                            when (ops.readUnsignedByte()) {
                                OP_COPY -> {
                                    val offset = readLeLong(ops)
                                    val length = readLeInt(ops)
                                    if (offset < 0 || length < 0 || offset + length > oldSize) return null
                                    src.seek(offset)
                                    var left = length
                                    while (left > 0) {
                                        val n = src.read(buffer, 0, minOf(left, buffer.size))
                                        if (n < 0) return null
                                        dst.write(buffer, 0, n)
                                        sha.update(buffer, 0, n)
                                        left -= n
                                        written += n
                                    }
                                }
                                OP_LITERAL -> {
                                    var left = readLeInt(ops)
                                    if (left < 0) return null
                                    while (left > 0) {
                                        val n = ops.read(buffer, 0, minOf(left, buffer.size))
                                        if (n < 0) return null
                                        dst.write(buffer, 0, n)
                                        sha.update(buffer, 0, n)
                                        left -= n
                                        written += n
                                    }
                                }
                                OP_END -> {
                                    if (written != newSize) return null
                                    val actual = sha.digest()
                                    return if (actual.contentEquals(expected)) actual else null
                                }
                                else -> return null
                            }
                            if (written > newSize) return null
                        }
                    }
                }
            }
        }
        return null
    }

    /** Little-endian 64-bit read, the order make_patch.py writes. */
    private fun readLong(bytes: ByteArray, at: Int): Long {
        var value = 0L
        for (i in 7 downTo 0) value = (value shl 8) or (bytes[at + i].toLong() and 0xFF)
        return value
    }

    private fun readLeInt(ops: DataInputStream): Int {
        val bytes = ByteArray(4)
        ops.readFully(bytes)
        return (bytes[0].toInt() and 0xFF) or ((bytes[1].toInt() and 0xFF) shl 8) or
            ((bytes[2].toInt() and 0xFF) shl 16) or ((bytes[3].toInt() and 0xFF) shl 24)
    }

    private fun readLeLong(ops: DataInputStream): Long {
        val bytes = ByteArray(8)
        ops.readFully(bytes)
        var value = 0L
        for (i in 7 downTo 0) value = (value shl 8) or (bytes[i].toLong() and 0xFF)
        return value
    }
}
