package com.universalport.components

import java.io.File

/** One entry on the Components page. */
data class ComponentRow(
    val manifest: ComponentManifest,
    val compat: CompatResult,
    val state: InstallState,
    val installedVersion: String?,
)

/** Glue: catalog + resolver + downloader + installer. Blocking; call from a background thread. */
class ComponentService(
    private val root: File,
    private val installer: ComponentInstaller,
    private val downloader: Downloader = Downloader(),
    private val log: (String) -> Unit = {},
) {
    private val downloads = File(root, "cache/downloads")

    fun rows(catalog: List<ComponentManifest>, device: DeviceProfile): List<ComponentRow> {
        val reg = installer.installed()
        return catalog.groupBy { it.id }.map { (id, versions) ->
            val newest = versions.maxWithOrNull { a, b -> Versions.compare(a.version, b.version) }!!
            val rec = reg[id]
            val compat = Resolver.checkCompat(newest, device)
            val state = when {
                rec?.disabled == true -> InstallState.DISABLED
                rec != null && Versions.compare(newest.version, rec.active) > 0 -> InstallState.UPDATE_AVAILABLE
                rec != null -> InstallState.INSTALLED
                compat.state == Compat.INCOMPATIBLE -> InstallState.INCOMPATIBLE
                else -> InstallState.AVAILABLE
            }
            ComponentRow(newest, compat, state, rec?.active)
        }.sortedBy { it.manifest.name }
    }

    /** Resolve, download and install [id] with its dependencies. */
    fun install(
        id: String, catalog: List<ComponentManifest>, device: DeviceProfile,
        onProgress: (String, Long, Long) -> Unit = { _, _, _ -> }, cancelled: () -> Boolean = { false },
    ): InstallResult {
        val plan = Resolver.resolve(id, null, catalog, installer.installedVersions(), device)
        val order = when (plan) {
            is ResolveResult.Failed -> return InstallResult.Failure("resolve", plan.reason)
            is ResolveResult.Ok -> plan.order
        }
        var last: InstallResult = InstallResult.Failure("resolve", "Nothing to install")
        for (m in order) {
            val file = File(downloads, "${m.id}-${m.version}.pkg")
            log("Downloading ${m.id} ${m.version}")
            when (val r = downloader.download(m.url, file, m.sizeBytes, { d, t -> onProgress(m.id, d, t) }, cancelled)) {
                is DownloadResult.Paused -> return InstallResult.Failure("download", "Paused at ${r.bytesSoFar} bytes")
                is DownloadResult.Failed -> return InstallResult.Failure("download", r.reason)
                DownloadResult.Done -> {}
            }
            last = installer.install(m, file, device)
            file.delete()
            if (last is InstallResult.Failure) return last
        }
        return last
    }

    /** Offline install of a package file the user already has, against a manifest they also provide. */
    fun installOffline(m: ComponentManifest, pkg: File, device: DeviceProfile): InstallResult {
        val deps = m.dependencies.filter { installer.installedVersions()[it.id] == null }
        if (deps.isNotEmpty()) return InstallResult.Failure("resolve", "Missing dependencies: ${deps.joinToString { it.id }}")
        return installer.install(m, pkg, device)
    }

    fun clearDownloads(): Long {
        val n = downloads.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        downloads.deleteRecursively()
        return n
    }
}
