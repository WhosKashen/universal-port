package com.universalport.analyzer

import com.universalport.engines.AdapterRegistry
import com.universalport.engines.AnalysisContext
import com.universalport.porting.PortStatus

data class CompatibilityReport(
    val gameName: String,
    val engine: Engine,
    val engineConfidence: Double,
    val evidence: List<String>,
    val otherDetections: List<Detection>,
    val architectures: Map<Arch, Int>,
    val graphics: Set<GraphicsApi>,
    val audio: Set<AudioApi>,
    val bundledDependencies: List<String>,
    val missingDependencies: List<String>,
    val sourceAvailability: String,
    val androidSummary: String,
    val status: PortStatus,
    val requiredModifications: List<String>,
    val strategy: String,
    val notes: List<String>
) {
    fun toText(): String = buildString {
        appendLine("Compatibility report: $gameName")
        appendLine()
        appendLine("Detected engine: ${engine.label} (confidence ${(engineConfidence * 100).toInt()}%)")
        evidence.forEach { appendLine("  - $it") }
        if (otherDetections.isNotEmpty())
            appendLine("Also detected: " + otherDetections.joinToString { it.engine.label })
        appendLine("Executable architecture: " +
            if (architectures.isEmpty()) "no PE files found" else architectures.entries.joinToString { "${it.key.label} x${it.value}" })
        appendLine("Graphics API: " + (graphics.joinToString { it.label }.ifEmpty { "not detected" }))
        appendLine("Audio: " + (audio.joinToString { it.label }.ifEmpty { "not detected" }))
        appendLine("Bundled dependencies: " + (bundledDependencies.take(25).joinToString().ifEmpty { "none found" }))
        appendLine("Missing dependencies: " + (missingDependencies.joinToString().ifEmpty { "none detected" }))
        appendLine("Source code: $sourceAvailability")
        appendLine()
        appendLine("Android compatibility: $androidSummary")
        appendLine("Status: ${status.label}")
        appendLine()
        appendLine("Required modifications:")
        requiredModifications.forEach { appendLine("  - $it") }
        appendLine()
        appendLine("Recommended strategy: $strategy")
        if (notes.isNotEmpty()) { appendLine(); notes.forEach { appendLine("Note: $it") } }
    }
}

object ReportBuilder {
    // DLLs that ship with Windows or the Microsoft redistributables, so they are not "missing".
    private val systemExact = setOf(
        "kernel32.dll", "user32.dll", "gdi32.dll", "advapi32.dll", "shell32.dll", "ole32.dll", "oleaut32.dll",
        "ws2_32.dll", "winmm.dll", "ntdll.dll", "comctl32.dll", "comdlg32.dll", "imm32.dll", "version.dll",
        "shlwapi.dll", "setupapi.dll", "dbghelp.dll", "psapi.dll", "crypt32.dll", "wininet.dll", "winhttp.dll",
        "iphlpapi.dll", "mswsock.dll", "bcrypt.dll", "ucrtbase.dll", "msvcrt.dll", "dwmapi.dll", "uxtheme.dll",
        "dxgi.dll", "d3d9.dll", "d3d10.dll", "d3d10_1.dll", "d3d11.dll", "d3d12.dll", "opengl32.dll", "glu32.dll",
        "dsound.dll", "dinput8.dll", "dinput.dll", "xinput1_3.dll", "xinput1_4.dll", "xinput9_1_0.dll",
        "vulkan-1.dll", "mscoree.dll", "shcore.dll", "userenv.dll", "secur32.dll", "normaliz.dll", "msimg32.dll",
        "mfplat.dll", "mf.dll", "mfreadwrite.dll", "wldap32.dll", "rpcrt4.dll", "netapi32.dll", "powrprof.dll"
    )
    private val systemPrefixes = listOf("api-ms-win-", "ext-ms-", "msvcp", "vcruntime", "msvcr", "concrt", "mfc",
        "d3dx9_", "d3dx10_", "d3dx11_", "d3dcompiler_", "xaudio2_", "xinput")

    private fun isSystem(dll: String) = dll in systemExact || systemPrefixes.any { dll.startsWith(it) }

    fun build(gameName: String, scan: ScanResult, pes: List<PeInfo>): CompatibilityReport {
        val detections = EngineDetector.detect(scan, pes)
        val primary = EngineDetector.primary(detections)
        val engine = primary?.engine ?: Engine.UNKNOWN
        val ctx = AnalysisContext(scan, pes)
        val assessment = AdapterRegistry.forEngine(engine).assess(ctx)

        val imports = pes.flatMap { it.imports }.toSet()
        val graphics = linkedSetOf<GraphicsApi>().apply {
            if ("d3d9.dll" in imports || imports.any { it.startsWith("d3dx9_") }) add(GraphicsApi.DIRECTX9)
            if ("d3d10.dll" in imports || "d3d10_1.dll" in imports) add(GraphicsApi.DIRECTX10)
            if ("d3d11.dll" in imports) add(GraphicsApi.DIRECTX11)
            if ("d3d12.dll" in imports) add(GraphicsApi.DIRECTX12)
            if ("opengl32.dll" in imports) add(GraphicsApi.OPENGL)
            if ("vulkan-1.dll" in imports) add(GraphicsApi.VULKAN)
            // Unity/Unreal choose the API at runtime; DLL names alone do not tell which.
        }
        val audio = linkedSetOf<AudioApi>().apply {
            if (scan.hasNameMatching(Regex("openal(32|64)?\\.dll")) || imports.any { it.startsWith("openal") }) add(AudioApi.OPENAL)
            if (scan.hasNameMatching(Regex("fmod.*\\.dll")) || imports.any { it.startsWith("fmod") }) add(AudioApi.FMOD)
            if (scan.hasName("AkSoundEngine.dll") || scan.hasPathContaining("wwise")) add(AudioApi.WWISE)
            if (imports.any { it.startsWith("sdl2") || it.startsWith("sdl3") }) add(AudioApi.SDL_AUDIO)
            if ("dsound.dll" in imports) add(AudioApi.DIRECTSOUND)
            if (imports.any { it.startsWith("xaudio2_") }) add(AudioApi.XAUDIO2)
        }

        val presentDlls = scan.entries.map { it.path.substringAfterLast('/').lowercase() }.toSet()
        val bundled = imports.filter { it in presentDlls }.sorted()
        val missing = imports.filter { it !in presentDlls && !isSystem(it) }.sorted()

        val archCount = pes.filter { it.error == null && !it.isDll }.groupingBy { it.arch }.eachCount()
            .ifEmpty { pes.filter { it.error == null }.groupingBy { it.arch }.eachCount() }

        val notes = ArrayList<String>()
        if (scan.truncated) notes.add("The file list was truncated at ${FileScanner.MAX_ENTRIES} entries; results may be incomplete.")
        pes.filter { it.error != null }.take(5).forEach { notes.add("Could not parse ${it.path}: ${it.error}") }
        if (pes.any { it.isDotNet }) notes.add(".NET assemblies detected (managed code, not native machine code).")
        if (primary != null && primary.confidence < 0.5) notes.add("Engine detection is low confidence; treat it as a hint.")
        if (archCount.keys.any { it == Arch.X64 || it == Arch.X86 })
            notes.add("Compiled x86/x86-64 code cannot be recompiled to ARM64 without source or an engine export path. Nothing was executed during analysis.")
        if (engine != Engine.UNKNOWN) notes.add("${engine.label} detection only: no build adapter is implemented yet.")

        return CompatibilityReport(
            gameName = gameName,
            engine = engine,
            engineConfidence = primary?.confidence ?: 0.0,
            evidence = primary?.evidence ?: listOf("No engine signatures matched"),
            otherDetections = detections.filter { it.engine != engine },
            architectures = archCount,
            graphics = graphics,
            audio = audio,
            bundledDependencies = bundled,
            missingDependencies = missing,
            sourceAvailability = ctx.sourceKind ?: "none found (shipped build only)",
            androidSummary = assessment.summary,
            status = assessment.status,
            requiredModifications = assessment.requirements,
            strategy = assessment.strategy,
            notes = notes
        )
    }
}
