package com.universalport.components

import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL

sealed class DownloadResult {
    object Done : DownloadResult()
    /** Cancelled or paused; the .part file is kept so the next call resumes. */
    data class Paused(val bytesSoFar: Long) : DownloadResult()
    data class Failed(val reason: String) : DownloadResult()
}

/** Resumable HTTP(S) downloader using Range requests. Streams to disk; never buffers a package in RAM. */
class Downloader(private val requireHttps: Boolean = true) {
    fun download(
        url: String,
        dest: File,
        expectedSize: Long,
        onProgress: (done: Long, total: Long) -> Unit = { _, _ -> },
        cancelled: () -> Boolean = { false },
    ): DownloadResult {
        if (requireHttps && !url.startsWith("https://")) return DownloadResult.Failed("Refusing non-HTTPS URL")
        dest.parentFile?.mkdirs()
        val part = File(dest.path + ".part")
        var have = if (part.exists()) part.length() else 0L
        if (have > expectedSize) { part.delete(); have = 0 }
        if (have == expectedSize) return finish(part, dest, expectedSize)

        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            if (have > 0) conn.setRequestProperty("Range", "bytes=$have-")
            val code = conn.responseCode
            when (code) {
                206 -> {}
                200 -> if (have > 0) { part.delete(); have = 0 } // server ignored Range: restart cleanly
                else -> return DownloadResult.Failed("HTTP $code")
            }
            RandomAccessFile(part, "rw").use { raf ->
                raf.seek(have)
                conn.inputStream.use { ins ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (cancelled()) return DownloadResult.Paused(have)
                        val n = ins.read(buf)
                        if (n < 0) break
                        if (have + n > expectedSize) {
                            part.delete()
                            return DownloadResult.Failed("Server sent more data than the manifest declares")
                        }
                        raf.write(buf, 0, n)
                        have += n
                        onProgress(have, expectedSize)
                    }
                }
            }
        } catch (e: java.io.IOException) {
            return DownloadResult.Failed(e.message ?: "Network error") // .part kept for resume
        } finally {
            conn.disconnect()
        }
        return finish(part, dest, expectedSize)
    }

    private fun finish(part: File, dest: File, expected: Long): DownloadResult {
        if (part.length() != expected) return DownloadResult.Failed("Incomplete download (${part.length()} of $expected bytes)")
        dest.delete()
        return if (part.renameTo(dest)) DownloadResult.Done else DownloadResult.Failed("Could not finalize download file")
    }
}
