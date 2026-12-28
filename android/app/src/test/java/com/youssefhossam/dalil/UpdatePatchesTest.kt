package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** update.json may carry one patch per published version; the app must pick the one for its own build. */
class UpdatePatchesTest {

    private fun sha(c: Char) = c.toString().repeat(64)

    @Test
    fun readsAPatchList() {
        val m = UpdateManifestParser.parse(
            """{"version":"1.0.17","apk":"Dalil.apk","sha256":"${sha('a')}","patches":[
                 {"from":"1.0.16","asset":"patch-1.0.16-to-1.0.17.bin","sha256":"${sha('b')}","size":1},
                 {"from":"1.0.15","asset":"patch-1.0.15-to-1.0.17.bin","sha256":"${sha('c')}","size":2}]}"""
        )
        assertNotNull(m)
        assertEquals(2, m!!.patches.size)
        assertEquals("patch-1.0.16-to-1.0.17.bin", UpdateManifestParser.patchFor(m, "1.0.16")!!.asset)
        assertEquals("patch-1.0.15-to-1.0.17.bin", UpdateManifestParser.patchFor(m, "1.0.15")!!.asset)
        assertNull(UpdateManifestParser.patchFor(m, "1.0.14"))
    }

    @Test
    fun stillReadsTheOlderSinglePatch() {
        val m = UpdateManifestParser.parse(
            """{"version":"1.0.16","apk":"Dalil.apk","sha256":"${sha('a')}",
                 "patch":{"from":"1.0.15","asset":"patch-1.0.15-to-1.0.16.bin","sha256":"${sha('d')}","size":3}}"""
        )
        assertNotNull(m)
        assertEquals(1, m!!.patches.size)
        assertEquals("1.0.15", UpdateManifestParser.patchFor(m, "1.0.15")!!.from)
    }

    @Test
    fun anEntryWithoutADigestIsIgnored() {
        val m = UpdateManifestParser.parse(
            """{"version":"1.0.17","apk":"Dalil.apk","sha256":"${sha('a')}","patches":[
                 {"from":"1.0.16","asset":"patch-x.bin","sha256":"short"}]}"""
        )
        assertNotNull(m)
        assertTrue(m!!.patches.isEmpty())
        assertNull(UpdateManifestParser.patchFor(m, "1.0.16"))
    }

    @Test
    fun aBrokenManifestMeansTheFullDownload() {
        assertNull(UpdateManifestParser.parse("not json"))
        assertNull(UpdateManifestParser.parse("""{"version":"1.0.17"}"""))
    }
}
