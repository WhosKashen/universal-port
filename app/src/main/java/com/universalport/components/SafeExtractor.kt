package com.universalport.components

import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

class ExtractionException(message: String) : IOException(message)

/** ZIP extraction with path-traversal, symlink-free, entry-count and size limits. */
object SafeExtractor {
    const val MAX_ENTRIES = 20_000
    const val MAX_TOTAL_BYTES = 4L * 1024 * 1024 * 1024

    fun extract(zip: File, destDir: File, maxTotal: Long = MAX_TOTAL_BYTES): Long {
        destDir.mkdirs()
        val root = destDir.canonicalFile
        var total = 0L
        var entries = 0
        ZipInputStream(zip.inputStream().buffered()).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                if (++entries > MAX_ENTRIES) throw ExtractionException("Too many archive entries")
                val name = e.name.replace('\\', '/')
                if (name.startsWith("/") || name.split('/').any { it == ".." }) {
                    throw ExtractionException("Unsafe path in archive: ${e.name}")
                }
                val out = File(root, name).canonicalFile
                if (out.path != root.path && !out.path.startsWith(root.path + File.separator)) {
                    throw ExtractionException("Archive entry escapes target: ${e.name}")
                }
                if (e.isDirectory) { out.mkdirs(); continue }
                out.parentFile?.mkdirs()
                out.outputStream().use { os ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = zin.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > maxTotal) throw ExtractionException("Archive expands beyond size limit")
                        os.write(buf, 0, n)
                    }
                }
            }
        }
        if (entries == 0) throw ExtractionException("Archive is empty")
        return total
    }
}
