package com.universalport.components

import java.security.PublicKey

/** Where the signed catalog lives. Both empty until the owner publishes a repository; the UI says so. */
object RepoConfig {
    const val INDEX_URL = ""
    const val PUBLIC_KEY_X509_B64 = ""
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
