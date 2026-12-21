package com.universalport.components

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Component categories shown on the Components page. */
enum class ComponentCategory { GRAPHICS, DIRECTX, RUNTIME, AUDIO, INPUT, DEPENDENCY, TEST }

data class Dependency(val id: String, val minVersion: String? = null)

/**
 * One installable component version. Every field is required to come from the
 * repository; nothing is guessed or defaulted to look compatible.
 */
data class ComponentManifest(
    val id: String,
    val name: String,
    val version: String,
    val category: ComponentCategory,
    val description: String,
    val arch: String,
    val minAndroidApi: Int,
    /** Empty means "no GPU vendor restriction declared". Never means "verified everywhere". */
    val gpuVendors: List<String>,
    val dependencies: List<Dependency>,
    val conflicts: List<String>,
    val url: String,
    val sha256: String,
    /** Base64 ECDSA (SHA256withECDSA) signature over the package bytes. */
    val signature: String,
    val license: String,
    val sizeBytes: Long,
    val changelog: String,
)

data class RepositoryIndex(val schemaVersion: Int, val components: List<ComponentManifest>)

class ManifestException(message: String) : Exception(message)

object ManifestParser {
    const val SUPPORTED_SCHEMA = 1
    const val MAX_PACKAGE_BYTES = 2L * 1024 * 1024 * 1024
    private val ID = Regex("^[a-z0-9][a-z0-9._-]{0,63}$")
    private val VERSION = Regex("^[0-9]+(\\.[0-9]+){0,3}([-+][0-9A-Za-z.-]+)?$")
    private val HEX64 = Regex("^[0-9a-f]{64}$")

    fun parseIndex(json: String): RepositoryIndex {
        try {
            val root = JSONObject(json)
            val schema = root.getInt("schemaVersion")
            if (schema != SUPPORTED_SCHEMA) throw ManifestException("Unsupported schemaVersion $schema")
            val arr = root.getJSONArray("components")
            val list = (0 until arr.length()).map { parseComponent(arr.getJSONObject(it)) }
            val seen = HashSet<String>()
            for (c in list) if (!seen.add("${c.id}@${c.version}")) {
                throw ManifestException("Duplicate component ${c.id} ${c.version}")
            }
            return RepositoryIndex(schema, list)
        } catch (e: JSONException) {
            throw ManifestException("Malformed repository JSON: ${e.message}")
        }
    }

    fun parseComponent(o: JSONObject): ComponentManifest {
        fun req(k: String): String =
            o.optString(k, "").also { if (it.isBlank()) throw ManifestException("Missing field '$k'") }
        val id = req("id")
        if (!ID.matches(id)) throw ManifestException("Invalid id '$id'")
        val version = req("version")
        if (!VERSION.matches(version)) throw ManifestException("Invalid version '$version' for $id")
        val url = req("url")
        if (!url.startsWith("https://")) throw ManifestException("$id: download URL must be https")
        val sha = req("sha256").lowercase()
        if (!HEX64.matches(sha)) throw ManifestException("$id: sha256 must be 64 hex characters")
        val size = o.optLong("sizeBytes", -1)
        if (size <= 0 || size > MAX_PACKAGE_BYTES) throw ManifestException("$id: invalid sizeBytes")
        val category = try {
            ComponentCategory.valueOf(req("category").uppercase())
        } catch (e: IllegalArgumentException) {
            throw ManifestException("$id: unknown category '${o.optString("category")}'")
        }
        return ComponentManifest(
            id = id, name = req("name"), version = version, category = category,
            description = req("description"), arch = req("arch"),
            minAndroidApi = o.optInt("minAndroidApi", 26),
            gpuVendors = strings(o.optJSONArray("gpuVendors")).map { it.lowercase() },
            dependencies = deps(o.optJSONArray("dependencies")),
            conflicts = strings(o.optJSONArray("conflicts")),
            url = url, sha256 = sha, signature = req("signature"),
            license = req("license"), sizeBytes = size, changelog = o.optString("changelog", ""),
        )
    }

    private fun strings(a: JSONArray?): List<String> =
        if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }

    private fun deps(a: JSONArray?): List<Dependency> =
        if (a == null) emptyList() else (0 until a.length()).map {
            val d = a.getJSONObject(it)
            Dependency(d.getString("id"), d.optString("minVersion").ifBlank { null })
        }
}

/** Numeric dotted-version comparison; suffixes after '-' or '+' are ignored. */
object Versions {
    fun compare(a: String, b: String): Int {
        val x = a.substringBefore('-').substringBefore('+').split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.substringBefore('-').substringBefore('+').split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }
}
