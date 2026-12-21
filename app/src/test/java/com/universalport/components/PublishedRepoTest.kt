package com.universalport.components

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Guards the committed test repository: if anyone edits it without re-signing, CI fails. */
class PublishedRepoTest {
    private val dir = listOf(File("../docs/repo"), File("docs/repo")).first { it.isDirectory }

    @Test fun committedIndexAndPackageVerifyAgainstEmbeddedKey() {
        val key = Verifier.publicKeyFromBase64(RepoConfig.PUBLIC_KEY_X509_B64)
        val body = File(dir, "index.json").readBytes()
        val sig = File(dir, "index.json.sig").readText().trim()
        assertTrue("index signature", Verifier.verifyBytesSignature(body, sig, key))
        val m = ManifestParser.parseIndex(String(body)).components.single()
        val pkg = File(dir, m.url.substringAfterLast('/'))
        assertEquals(m.sizeBytes, pkg.length())
        assertEquals(m.sha256, Verifier.sha256Hex(pkg))
        assertTrue("package signature", Verifier.verifyFileSignature(pkg, m.signature, key))
        assertEquals(RepoConfig.INDEX_URL, m.url.substringBeforeLast('/') + "/index.json")
    }
}
