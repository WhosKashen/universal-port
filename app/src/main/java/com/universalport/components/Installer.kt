package com.universalport.components

import org.json.JSONObject
import java.io.File
import java.security.PublicKey

enum class InstallState {
    AVAILABLE, DOWNLOADING, PAUSED, VERIFYING, INSTALLING, INSTALLED, UPDATE_AVAILABLE, INCOMPATIBLE, FAILED, DISABLED
}

sealed class InstallResult {
    data class Success(val id: String, val version: String) : InstallResult()
    /** Failure at [step]; nothing from this attempt is left active. */
    data class Failure(val step: String, val reason: String) : InstallResult()
}

/** Installed state: id -> active version, plus retained older versions and disabled flags. */
data class InstalledRecord(val id: String, val active: String, val versions: List<String>, val disabled: Boolean)

/**
 * Transactional installer. Layout under [root]:
 *   components/<id>/<version>/...   extracted files (version isolation)
 *   staging/<id>-<version>/         temp extraction, deleted on any failure
 *   registry.json                   active versions (written via temp file + rename)
 * Downloaded scripts are never executed; packages are plain file payloads.
 */
class ComponentInstaller(
    private val root: File,
    private val trustedKey: PublicKey,
    private val log: (String) -> Unit = {},
    /** Optional post-install smoke test of the extracted directory. Return null if OK, else an error. */
    private val initCheck: (ComponentManifest, File) -> String? = { _, _ -> null },
) {
    private val componentsDir = File(root, "components")
    private val stagingDir = File(root, "staging")
    private val registryFile = File(root, "registry.json")

    init { root.mkdirs() }

    fun installed(): Map<String, InstalledRecord> = readRegistry()

    fun installedVersions(): Map<String, String> =
        readRegistry().filterValues { !it.disabled }.mapValues { it.value.active }

    fun versionDir(id: String, version: String) = File(File(componentsDir, id), version)

    /** Install from an already-obtained package file (downloaded or imported offline). */
    fun install(m: ComponentManifest, pkg: File, device: DeviceProfile): InstallResult {
        val compat = Resolver.checkCompat(m, device)
        if (compat.state == Compat.INCOMPATIBLE) return fail("compatibility", compat.reason)
        if (pkg.length() != m.sizeBytes) {
            return fail("validate", "Package size ${pkg.length()} does not match manifest ${m.sizeBytes}")
        }
        log("Verifying signature for ${m.id} ${m.version}")
        if (!Verifier.verifyFileSignature(pkg, m.signature, trustedKey)) {
            return fail("signature", "Signature check failed")
        }
        log("Verifying SHA-256")
        val actual = Verifier.sha256Hex(pkg)
        if (actual != m.sha256) return fail("checksum", "SHA-256 mismatch (expected ${m.sha256}, got $actual)")

        val stage = File(stagingDir, "${m.id}-${m.version}")
        val finalDir = versionDir(m.id, m.version)
        try {
            stage.deleteRecursively()
            log("Extracting to staging")
            SafeExtractor.extract(pkg, stage)
            if (stage.walkTopDown().none { it.isFile }) return fail("validate", "Package contains no files")
            initCheck(m, stage)?.let { return fail("init", it) }

            val previous = readRegistry()[m.id]
            if (finalDir.exists()) finalDir.deleteRecursively()
            finalDir.parentFile.mkdirs()
            if (!stage.renameTo(finalDir)) return fail("activate", "Could not move staged files into place")

            val versions = ((previous?.versions ?: emptyList()) + m.version).distinct()
            writeRegistry(readRegistry() + (m.id to InstalledRecord(m.id, m.version, versions, false)))
            log("Installed ${m.id} ${m.version}")
            return InstallResult.Success(m.id, m.version)
        } catch (e: Exception) {
            finalDir.takeIf { readRegistry()[m.id]?.active != m.version }?.deleteRecursively()
            return fail("install", e.message ?: e.javaClass.simpleName)
        } finally {
            stage.deleteRecursively()
        }
    }

    /** Switch back to a retained older version. */
    fun switchVersion(id: String, version: String): Boolean {
        val rec = readRegistry()[id] ?: return false
        if (version !in rec.versions || !versionDir(id, version).isDirectory) return false
        writeRegistry(readRegistry() + (id to rec.copy(active = version)))
        return true
    }

    fun setDisabled(id: String, disabled: Boolean): Boolean {
        val rec = readRegistry()[id] ?: return false
        writeRegistry(readRegistry() + (id to rec.copy(disabled = disabled)))
        return true
    }

    /** Remove every version of a component. */
    fun uninstall(id: String): Boolean {
        val reg = readRegistry()
        if (id !in reg) return false
        writeRegistry(reg - id)
        File(componentsDir, id).deleteRecursively()
        return true
    }

    /** Delete non-active versions to reclaim space. Returns bytes freed. */
    fun cleanOldVersions(id: String): Long {
        val rec = readRegistry()[id] ?: return 0
        var freed = 0L
        for (v in rec.versions.filter { it != rec.active }) {
            val dir = versionDir(id, v)
            freed += dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            dir.deleteRecursively()
        }
        writeRegistry(readRegistry() + (id to rec.copy(versions = listOf(rec.active))))
        return freed
    }

    private fun fail(step: String, reason: String): InstallResult.Failure {
        log("FAILED at $step: $reason")
        return InstallResult.Failure(step, reason)
    }

    private fun readRegistry(): Map<String, InstalledRecord> {
        if (!registryFile.exists()) return emptyMap()
        val o = JSONObject(registryFile.readText())
        return o.keys().asSequence().associateWith { id ->
            val r = o.getJSONObject(id)
            val arr = r.getJSONArray("versions")
            InstalledRecord(id, r.getString("active"), (0 until arr.length()).map { arr.getString(it) }, r.optBoolean("disabled"))
        }
    }

    private fun writeRegistry(map: Map<String, InstalledRecord>) {
        val o = JSONObject()
        for ((id, r) in map) o.put(id, JSONObject().put("active", r.active)
            .put("versions", org.json.JSONArray(r.versions)).put("disabled", r.disabled))
        val tmp = File(root, "registry.json.tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(registryFile)) { registryFile.delete(); tmp.renameTo(registryFile) }
    }
}
