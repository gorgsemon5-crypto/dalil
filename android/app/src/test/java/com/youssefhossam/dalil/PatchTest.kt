package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * The delta update is only safe if a rebuilt APK is byte-identical to the published one, so these tests
 * run the real applier on a real patch: the fixture in test resources was written by tools/make_patch.py,
 * the same script the release workflow runs.
 */
class PatchTest {
    private fun fixture(name: String): ByteArray =
        javaClass.getResourceAsStream("/patch/$name")!!.use { it.readBytes() }

    private fun temp(name: String, bytes: ByteArray): File =
        File.createTempFile("dalil-$name", ".bin").apply { writeBytes(bytes); deleteOnExit() }

    private fun sha(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    @Test
    fun aPatchRebuildsTheNewFileByteForByte() {
        val old = temp("old", fixture("old.bin"))
        val patch = temp("patch", fixture("patch.bin"))
        val out = temp("out", ByteArray(0))

        val digest = Patch.apply(old, patch, out)

        assertNotNull("the patch should apply to its own base file", digest)
        assertEquals(Patch.hex(sha(fixture("new.bin"))), Patch.hex(digest!!))
        assertTrue("rebuilt file must equal the published file", out.readBytes().contentEquals(fixture("new.bin")))
        assertEquals(Patch.hex(sha(out.readBytes())), Patch.hex(Patch.sha256(out)))
    }

    @Test
    fun aDamagedPatchFailsCleanlyAndLeavesNoFile() {
        val old = temp("old", fixture("old.bin"))
        val damaged = fixture("patch.bin").copyOf()
        damaged[80] = (damaged[80].toInt() xor 0xFF).toByte()
        val patch = temp("damaged", damaged)
        val out = temp("out", ByteArray(0))

        assertNull(Patch.apply(old, patch, out))
        assertFalse("a failed rebuild must not leave a half-written APK", out.exists())
    }

    @Test
    fun aTruncatedPatchFailsCleanly() {
        val old = temp("old", fixture("old.bin"))
        val patch = temp("short", fixture("patch.bin").copyOf(40))
        val out = temp("out", ByteArray(0))

        assertNull(Patch.apply(old, patch, out))
        assertFalse(out.exists())
    }

    @Test
    fun aPatchForAnotherBaseFileIsRefused() {
        val wrongOld = temp("wrong", fixture("new.bin"))
        val patch = temp("patch", fixture("patch.bin"))
        val out = temp("out", ByteArray(0))

        assertNull("a patch must not be applied to a different APK", Patch.apply(wrongOld, patch, out))
        assertFalse(out.exists())
    }

    @Test
    fun aReleaseManifestIsReadAndOnlyMatchingPatchesAreUsed() {
        val json = """
            {"version":"1.0.9","apk":"Dalil.apk","sha256":"${"a".repeat(64)}",
             "patch":{"from":"1.0.8","asset":"patch-1.0.8-to-1.0.9.bin","sha256":"${"b".repeat(64)}"}}
        """.trimIndent()
        val manifest = UpdateManifestParser.parse(json)
        assertNotNull(manifest)
        assertEquals("1.0.9", manifest!!.version)
        assertNotNull("a patch from the installed version is used",
            UpdateManifestParser.patchFor(manifest, "1.0.8"))
        assertNull("a patch from another version must fall back to the full download",
            UpdateManifestParser.patchFor(manifest, "1.0.7"))
        assertNull(UpdateManifestParser.patchFor(manifest, ""))
    }

    @Test
    fun aReleaseWithoutAPatchFallsBackToTheFullDownload() {
        val json = """{"version":"1.0.9","apk":"Dalil.apk","sha256":"${"c".repeat(64)}"}"""
        val manifest = UpdateManifestParser.parse(json)
        assertNotNull(manifest)
        assertNull(UpdateManifestParser.patchFor(manifest!!, "1.0.8"))

        assertNull("a release with no usable digest is ignored",
            UpdateManifestParser.parse("""{"version":"1.0.9","apk":"Dalil.apk","sha256":"short"}"""))
        assertNull(UpdateManifestParser.parse("not json"))
        assertNull(UpdateManifestParser.parse(null))
    }
}
