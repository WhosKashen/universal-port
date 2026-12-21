package com.universalport.launcher

import com.universalport.analyzer.CompatibilityReport
import com.universalport.porting.PortStatus
import org.json.JSONObject
import java.io.File

data class GameEntry(
    val id: String,
    val name: String,
    val engine: String,
    val status: PortStatus,
    val fingerprint: String,
    val sizeBytes: Long,
    val importedAt: Long
)

/** Layout: library/<id>/{original/, meta.json, report.txt, work/}. Everything stays in app-private storage. */
class GameLibrary(private val root: File) {
    init { root.mkdirs() }

    fun originalDir(id: String) = File(File(root, id), "original")
    fun newId(): String = java.util.UUID.randomUUID().toString().take(8)

    fun save(entry: GameEntry, report: CompatibilityReport?) {
        val dir = File(root, entry.id); dir.mkdirs()
        File(dir, "meta.json").writeText(JSONObject().apply {
            put("id", entry.id); put("name", entry.name); put("engine", entry.engine)
            put("status", entry.status.name); put("fingerprint", entry.fingerprint)
            put("sizeBytes", entry.sizeBytes); put("importedAt", entry.importedAt)
        }.toString())
        if (report != null) File(dir, "report.txt").writeText(report.toText())
    }

    fun list(): List<GameEntry> = (root.listFiles() ?: emptyArray()).mapNotNull { d ->
        val f = File(d, "meta.json")
        if (!f.exists()) return@mapNotNull null
        try {
            val j = JSONObject(f.readText())
            GameEntry(j.getString("id"), j.getString("name"), j.getString("engine"),
                PortStatus.valueOf(j.getString("status")), j.optString("fingerprint"),
                j.optLong("sizeBytes"), j.optLong("importedAt"))
        } catch (e: Exception) { null }
    }.sortedByDescending { it.importedAt }

    fun reportText(id: String): String =
        File(File(root, id), "report.txt").takeIf { it.exists() }?.readText() ?: "No report yet."

    fun delete(id: String) { File(root, id).deleteRecursively() }
}
