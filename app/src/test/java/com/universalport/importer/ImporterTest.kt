package com.universalport.importer

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ImporterTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val bo = ByteArrayOutputStream()
        ZipOutputStream(bo).use { z -> entries.forEach { (n, c) -> z.putNextEntry(ZipEntry(n)); z.write(c.toByteArray()); z.closeEntry() } }
        return bo.toByteArray()
    }

    @Test fun extractsAndPreservesStructure() {
        val dest = tmp.newFolder("out")
        val n = ZipExtractor.extract(ByteArrayInputStream(zip("a/b/c.txt" to "hello", "root.txt" to "x")), dest, CancelToken(), ProgressListener { _, _ -> })
        assertEquals(6, n)
        assertEquals("hello", java.io.File(dest, "a/b/c.txt").readText())
    }

    @Test fun blocksZipSlip() {
        val dest = tmp.newFolder("out2")
        try {
            ZipExtractor.extract(ByteArrayInputStream(zip("../evil.txt" to "x")), dest, CancelToken(), ProgressListener { _, _ -> })
            fail("expected IOException")
        } catch (e: IOException) { assertTrue(e.message!!.contains("unsafe")) }
        assertFalse(java.io.File(dest.parentFile, "evil.txt").exists())
    }

    @Test fun cancelStopsExtraction() {
        val dest = tmp.newFolder("out3")
        val t = CancelToken().also { it.cancelled = true }
        try {
            ZipExtractor.extract(ByteArrayInputStream(zip("a.txt" to "x")), dest, t, ProgressListener { _, _ -> })
            fail("expected cancel")
        } catch (e: ImportCancelled) { }
    }

    @Test fun enforcesByteLimit() {
        val dest = tmp.newFolder("out4")
        try {
            ZipExtractor.extract(ByteArrayInputStream(zip("a.txt" to "0123456789")), dest, CancelToken(), ProgressListener { _, _ -> }, maxBytes = 5)
            fail("expected limit")
        } catch (e: IOException) { }
    }

    @Test fun fingerprintIsOrderIndependentAndSizeSensitive() {
        val a = Hashing.fingerprint(listOf("x" to 1L, "y" to 2L))
        assertEquals(a, Hashing.fingerprint(listOf("y" to 2L, "x" to 1L)))
        assertNotEquals(a, Hashing.fingerprint(listOf("x" to 1L, "y" to 3L)))
    }
}
