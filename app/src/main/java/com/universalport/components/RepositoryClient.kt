package com.universalport.components

import java.security.PublicKey

/** Test repository on this repo's component-manager branch, signed with a TEST key. Replace key and URL before shipping real components. */
object RepoConfig {
    const val INDEX_URL = "https://raw.githubusercontent.com/WhosKashen/universal-port/component-manager/docs/repo/index.json"
    const val PUBLIC_KEY_X509_B64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAELQZ4D2+MxuCYJnfBqQWzD8PB+PxrIe4cqRGIn+QNGbwxDZLMvsv7UX4fUZFTj1zXsH46nTX0SegWjxsHx4dh8g=="
    val configured get() = INDEX_URL.isNotBlank() && PUBLIC_KEY_X509_B64.isNotBlank()
}

class RepositoryException(message: String) : Exception(message)

/**
 * Fetches `<indexUrl>` and `<indexUrl>.sig`, verifies the ECDSA signature over the exact index bytes,
 * and only then parses. An unsigned or tampered index is never trusted.
 */
class RepositoryClient(
    private val indexUrl: String,
    private val key: PublicKey,
    private val fetch: (String) -> ByteArray,
) {
    fun load(): RepositoryIndex {
        if (!indexUrl.startsWith("https://")) throw RepositoryException("Repository URL must be https")
        val body = try { fetch(indexUrl) } catch (e: Exception) { throw RepositoryException("Could not fetch catalog: ${e.message}") }
        val sig = try { String(fetch("$indexUrl.sig")).trim() } catch (e: Exception) { throw RepositoryException("Could not fetch catalog signature: ${e.message}") }
        if (!Verifier.verifyBytesSignature(body, sig, key)) throw RepositoryException("Catalog signature is invalid; refusing to use it")
        return try { ManifestParser.parseIndex(String(body)) } catch (e: ManifestException) { throw RepositoryException(e.message ?: "Bad catalog") }
    }
}
