package com.universalport.importer

import android.content.Context
import android.net.Uri
import android.os.StatFs
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.IOException

/** Copies user-selected content (via Storage Access Framework) into app-private storage. Originals are never modified. */
class SafImporter(private val context: Context) {

    class Source(val name: String, val sizeBytes: Long, val isArchive: Boolean, val fileName: String = "")

    fun inspect(uri: Uri, isTree: Boolean): Source {
        return if (isTree) {
            val root = DocumentFile.fromTreeUri(context, uri) ?: throw IOException("Cannot open folder")
            Source(root.name ?: "game", treeSize(root), false)
        } else {
            val doc = DocumentFile.fromSingleUri(context, uri) ?: throw IOException("Cannot open file")
            val n = doc.name ?: "file"
            Source(n.substringBeforeLast('.'), doc.length(), n.lowercase().endsWith(".zip"), n)
        }
    }

    fun freeBytes(dir: File): Long = StatFs(dir.absolutePath).availableBytes

    private fun treeSize(d: DocumentFile): Long =
        d.listFiles().sumOf { if (it.isDirectory) treeSize(it) else it.length() }

    fun importTree(uri: Uri, dest: File, cancel: CancelToken, progress: ProgressListener) {
        val root = DocumentFile.fromTreeUri(context, uri) ?: throw IOException("Cannot open folder")
        var done = 0L
        fun walk(src: DocumentFile, out: File) {
            out.mkdirs()
            for (child in src.listFiles()) {
                cancel.check()
                val name = child.name ?: continue
                val target = SafePaths.resolve(out, name)
                if (child.isDirectory) walk(child, target)
                else context.contentResolver.openInputStream(child.uri)?.use { ins ->
                    target.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            cancel.check()
                            val n = ins.read(buf); if (n < 0) break
                            o.write(buf, 0, n); done += n
                            progress.onProgress(done, name)
                        }
                    }
                }
            }
        }
        walk(root, dest)
    }

    fun importFile(uri: Uri, dest: File, name: String, cancel: CancelToken, progress: ProgressListener) {
        dest.mkdirs()
        val target = SafePaths.resolve(dest, name)
        context.contentResolver.openInputStream(uri)?.use { ins ->
            target.outputStream().use { o ->
                val buf = ByteArray(64 * 1024); var done = 0L
                while (true) {
                    cancel.check()
                    val n = ins.read(buf); if (n < 0) break
                    o.write(buf, 0, n); done += n
                    progress.onProgress(done, name)
                }
            }
        } ?: throw IOException("Cannot read $name")
    }

    fun importZip(uri: Uri, dest: File, cancel: CancelToken, progress: ProgressListener, maxBytes: Long) {
        val ins = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot read archive")
        ins.use { ZipExtractor.extract(it, dest, cancel, progress, maxBytes) }
    }
}
