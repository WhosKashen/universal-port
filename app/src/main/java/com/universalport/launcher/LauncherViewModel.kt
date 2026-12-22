package com.universalport.launcher

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.universalport.analyzer.FileScanner
import com.universalport.analyzer.ReportBuilder
import com.universalport.importer.CancelToken
import com.universalport.importer.Hashing
import com.universalport.importer.ImportCancelled
import com.universalport.importer.SafImporter
import com.universalport.porting.PortStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    private val library = GameLibrary(File(app.filesDir, "library"))
    private val importer = SafImporter(app)
    private var cancel = CancelToken()

    var games by mutableStateOf(library.list())
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var progressText by mutableStateOf("")
        private set
    var openReport by mutableStateOf<Pair<String, String>?>(null)
        private set

    fun cancelImport() { cancel.cancelled = true }
    fun dismissMessage() { message = null }
    fun closeReport() { openReport = null }
    fun showReport(g: GameEntry) { openReport = g.name to library.reportText(g.id) }
    fun delete(g: GameEntry) { viewModelScope.launch(Dispatchers.IO) { library.delete(g.id); refresh() } }

    private suspend fun refresh() = withContext(Dispatchers.Main) { games = library.list() }

    fun import(uri: Uri, isTree: Boolean) {
        if (busy) return
        cancel = CancelToken(); busy = true; progressText = "Preparing…"
        viewModelScope.launch(Dispatchers.IO) {
            val id = library.newId()
            val dest = library.originalDir(id)
            try {
                val src = importer.inspect(uri, isTree)
                val lower = src.name.lowercase()
                val free = importer.freeBytes(getApplication<Application>().filesDir)
                // Zip expansion size is unknown up front; trees and single files are checked now.
                if (!src.isArchive && src.sizeBytes > free)
                    throw IllegalStateException("Not enough storage: need ${src.sizeBytes / 1_000_000} MB, have ${free / 1_000_000} MB")
                val fileName = src.fileName.lowercase()
                if (!isTree && (fileName.endsWith(".7z") || fileName.endsWith(".rar")))
                    throw IllegalStateException("7Z and RAR extraction is not implemented yet. Extract the archive first and import the folder, or import a ZIP.")
                val listener = com.universalport.importer.ProgressListener { done, cur ->
                    val t = "${done / 1_000_000} MB · $cur"
                    viewModelScope.launch(Dispatchers.Main) { progressText = t }
                }
                when {
                    isTree -> importer.importTree(uri, dest, cancel, listener)
                    src.isArchive -> importer.importZip(uri, dest, cancel, listener, free)
                    else -> importer.importFile(uri, dest, src.fileName.ifBlank { "file" }, cancel, listener)
                }
                withContext(Dispatchers.Main) { progressText = "Analyzing…" }
                val scan = FileScanner.scan(dest)
                val fp = Hashing.fingerprint(scan.entries.map { it.path to it.size })
                if (library.list().any { it.fingerprint == fp }) {
                    library.delete(id)
                    withContext(Dispatchers.Main) { message = "Duplicate: a game with identical files is already imported." }
                } else {
                    val pes = FileScanner.parsePeFiles(dest, scan)
                    val name = src.name.ifBlank { lower }
                    val report = ReportBuilder.build(name, scan, pes)
                    // Analysis never sets SUCCESSFULLY_PORTED; that requires an on-device test.
                    library.save(GameEntry(id, name, report.engine.label, report.status, fp, scan.totalBytes, System.currentTimeMillis()), report)
                    withContext(Dispatchers.Main) { message = "Imported and analyzed: $name" }
                }
            } catch (e: ImportCancelled) {
                library.delete(id); withContext(Dispatchers.Main) { message = "Import cancelled." }
            } catch (e: Exception) {
                library.delete(id); withContext(Dispatchers.Main) { message = "Import failed: ${e.message}" }
            } finally {
                withContext(Dispatchers.Main) { busy = false; progressText = "" }
                refresh()
            }
        }
    }
}
