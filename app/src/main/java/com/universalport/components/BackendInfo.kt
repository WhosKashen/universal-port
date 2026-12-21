package com.universalport.components

/** How a game would be executed. Every backend must say plainly what it can and cannot do. */
enum class BackendKind { NATIVE_ANDROID, WINDOWS_COMPATIBILITY, NATIVE_ADAPTATION }

data class BackendReport(
    val kind: BackendKind,
    val available: Boolean,
    val supported: List<String>,
    val limitations: List<String>,
    /** Component ids that must be installed before this backend can launch anything. */
    val missingComponents: List<String>,
)

interface ExecutionBackend {
    val kind: BackendKind
    fun report(installed: Map<String, String>): BackendReport
}

/** Compatibility (translation) path. Reports unavailable until real Wine and Box64 packages are installed. */
class WindowsCompatibilityBackend(private val required: List<String> = listOf("wine", "box64")) : ExecutionBackend {
    override val kind = BackendKind.WINDOWS_COMPATIBILITY
    override fun report(installed: Map<String, String>): BackendReport {
        val missing = required.filter { it !in installed }
        return BackendReport(
            kind = kind,
            available = missing.isEmpty(),
            supported = listOf("Runs Windows executables through CPU translation (not native)"),
            limitations = listOf(
                "Not a native port; performance and compatibility are per-game and untested until run on device",
                "No game is marked working until it has launched on a real device",
            ),
            missingComponents = missing,
        )
    }
}
