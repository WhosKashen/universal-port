package com.universalport.device

/** Maps the GL_VENDOR / GL_RENDERER strings the driver reports to a vendor id used by component manifests. */
object GpuVendor {
    fun fromGlStrings(vendor: String?, renderer: String?): String? {
        val s = "${vendor.orEmpty()} ${renderer.orEmpty()}".lowercase()
        return when {
            s.isBlank() -> null
            "adreno" in s || "qualcomm" in s -> "qualcomm"
            "mali" in s || s.trim().startsWith("arm") -> "arm"
            "powervr" in s || "imagination" in s -> "imagination"
            "xclipse" in s || "samsung" in s -> "samsung"
            "nvidia" in s -> "nvidia"
            else -> null
        }
    }
}
