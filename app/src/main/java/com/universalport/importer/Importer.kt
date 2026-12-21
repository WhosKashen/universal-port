package com.universalport.importer

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

class ImportCancelled : IOException("Import cancelled")

fun interface ProgressListener { fun onProgress(bytesDone: Long, currentFile: String) }

/** Cooperative cancellation: callers flip this from the UI thread. */
class CancelToken { @Volatile var cancelled = false; fun check() { if (cancelled) throw ImportCancelled() } }

object SafePaths {
    /** Resolves [entryName] inside [root]; throws if it would escape (zip-slip). */
    fun resolve(root: File, entryName: String): File {
        val normalized = entryName.replace('\\', '/').trimStart('/')
        if (normalized.isEmpty()) throw IOException("Empty entry name")
        val out = File(root, normalized).canonicalFile
        val rootCanon = root.canonicalFile
        if (out != rootCanon && !out.path.startsWith(rootCanon.path + File.separator))
            throw IOException("Blocked unsafe path: $entryName")
        return out
    }
}

object ZipExtractor {
    const val MAX_ENTRIES = 500_000

    /** Extracts into [dest]. Returns bytes written. Original archive is only read. */
    fun extract(input: InputStream, dest: File, cancel: CancelToken, progress: ProgressListener, maxBytes: Long = Long.MAX_VALUE): Long {
        dest.mkdirs()
        var total = 0L
        var entries = 0
        val buf = ByteArray(64 * 1024)
        ZipInputStream(input.buffered(256 * 1024)).use { zin ->
            while (true) {
                cancel.check()
                val e = zin.nextEntry ?: break
                if (++entries > MAX_ENTRIES) throw IOException("Too many entries")
                val target = SafePaths.resolve(dest, e.name)
                if (e.isDirectory) { target.mkdirs(); continue }
                target.parentFile?.mkdirs()
                target.outputStream().use { out ->
                    while (true) {
                        cancel.check()
                        val n = zin.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > maxBytes) throw IOException("Archive expands beyond the available space")
                        out.write(buf, 0, n)
                        progress.onProgress(total, e.name)
                    }
                }
            }
        }
        return total
    }
}

object Hashing {
    fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { s ->
            val buf = ByteArray(64 * 1024)
            while (true) { val n = s.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Cheap duplicate fingerprint: hash of the sorted "path:size" listing (no need to read multi-GB files). */
    fun fingerprint(entries: List<Pair<String, Long>>): String {
        val md = MessageDigest.getInstance("SHA-256")
        entries.sortedBy { it.first }.forEach { md.update("${it.first}:${it.second}\n".toByteArray()) }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
