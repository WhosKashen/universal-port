package com.universalport.components

/** What the device actually reports. Filled by runtime detection, never by device name tables. */
data class DeviceProfile(
    val abis: List<String>,
    val androidApi: Int,
    val gpuVendor: String?,
    val freeStorageBytes: Long,
)

enum class Compat { COMPATIBLE, INCOMPATIBLE, UNKNOWN }

data class CompatResult(val state: Compat, val reason: String)

sealed class ResolveResult {
    /** Install order: dependencies first. */
    data class Ok(val order: List<ComponentManifest>) : ResolveResult()
    data class Failed(val reason: String) : ResolveResult()
}

object Resolver {
    fun checkCompat(m: ComponentManifest, d: DeviceProfile): CompatResult {
        if (m.arch != "any" && m.arch !in d.abis) {
            return CompatResult(Compat.INCOMPATIBLE, "Needs ${m.arch}; device supports ${d.abis.joinToString()}")
        }
        if (d.androidApi < m.minAndroidApi) {
            return CompatResult(Compat.INCOMPATIBLE, "Needs Android API ${m.minAndroidApi}; device is ${d.androidApi}")
        }
        if (m.gpuVendors.isNotEmpty()) {
            val v = d.gpuVendor?.lowercase()
                ?: return CompatResult(Compat.UNKNOWN, "GPU vendor not detected; component targets ${m.gpuVendors.joinToString()}")
            if (v !in m.gpuVendors) {
                return CompatResult(Compat.INCOMPATIBLE, "Targets ${m.gpuVendors.joinToString()} GPUs; this device has $v")
            }
        }
        return CompatResult(Compat.COMPATIBLE, "Meets declared requirements (not a performance guarantee)")
    }

    /**
     * Resolves [targetId] (newest compatible version unless [version] given) plus dependencies,
     * rejecting conflicts with [installed] (id -> version) and with each other.
     */
    fun resolve(
        targetId: String,
        version: String?,
        catalog: List<ComponentManifest>,
        installed: Map<String, String>,
        device: DeviceProfile,
    ): ResolveResult {
        val order = LinkedHashMap<String, ComponentManifest>()
        val visiting = HashSet<String>()

        fun pick(id: String, min: String?, exact: String?): ComponentManifest? =
            catalog.filter { it.id == id }
                .filter { exact == null || it.version == exact }
                .filter { min == null || Versions.compare(it.version, min) >= 0 }
                .filter { checkCompat(it, device).state != Compat.INCOMPATIBLE }
                .maxWithOrNull { a, b -> Versions.compare(a.version, b.version) }

        fun visit(id: String, min: String?, exact: String?): String? {
            val have = installed[id]
            if (exact == null && have != null && (min == null || Versions.compare(have, min) >= 0)) return null
            if (order.containsKey(id)) return null
            if (!visiting.add(id)) return "Dependency cycle at $id"
            val m = pick(id, min, exact) ?: return "No compatible version of '$id' available"
            for (dep in m.dependencies) visit(dep.id, dep.minVersion, null)?.let { return it }
            order[id] = m
            visiting.remove(id)
            return null
        }

        visit(targetId, null, version)?.let { return ResolveResult.Failed(it) }
        val finalSet = installed.keys + order.keys
        for (m in order.values) for (c in m.conflicts) {
            if (c in finalSet) return ResolveResult.Failed("${m.id} conflicts with $c")
        }
        for (id in installed.keys) {
            val inst = catalog.firstOrNull { it.id == id && it.version == installed[id] } ?: continue
            for (c in inst.conflicts) if (c in order) return ResolveResult.Failed("Installed $id conflicts with ${c}")
        }
        val total = order.values.sumOf { it.sizeBytes } * 2 // download + extracted headroom
        if (total > device.freeStorageBytes) {
            return ResolveResult.Failed("Needs about $total bytes free; only ${device.freeStorageBytes} available")
        }
        return ResolveResult.Ok(order.values.toList())
    }
}
