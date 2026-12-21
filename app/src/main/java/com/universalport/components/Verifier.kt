package com.universalport.components

import java.io.File
import java.io.InputStream
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** SHA-256 and ECDSA verification. Streams data; never loads whole packages into RAM. */
object Verifier {
    fun sha256Hex(file: File): String = file.inputStream().use { sha256Hex(it) }

    fun sha256Hex(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun publicKeyFromBase64(x509Der: String): PublicKey =
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(x509Der)))

    /** Verifies a detached base64 SHA256withECDSA signature over a file. Returns false on any failure. */
    fun verifyFileSignature(file: File, signatureB64: String, key: PublicKey): Boolean = try {
        val sig = Signature.getInstance("SHA256withECDSA")
        sig.initVerify(key)
        file.inputStream().use { ins ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                sig.update(buf, 0, n)
            }
        }
        sig.verify(Base64.getDecoder().decode(signatureB64))
    } catch (e: Exception) {
        false
    }

    fun verifyBytesSignature(data: ByteArray, signatureB64: String, key: PublicKey): Boolean = try {
        val sig = Signature.getInstance("SHA256withECDSA")
        sig.initVerify(key)
        sig.update(data)
        sig.verify(Base64.getDecoder().decode(signatureB64))
    } catch (e: Exception) {
        false
    }
}
