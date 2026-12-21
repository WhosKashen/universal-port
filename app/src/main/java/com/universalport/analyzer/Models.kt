package com.universalport.analyzer

enum class Arch(val label: String) {
    X86("x86 (32-bit)"), X64("x86-64"), ARM("ARM (32-bit)"), ARM64("ARM64"), UNKNOWN("unknown")
}

enum class Engine(val label: String) {
    UNITY("Unity"), UNREAL("Unreal Engine"), GODOT("Godot"), GAMEMAKER("GameMaker"),
    RPGMAKER_MV_MZ("RPG Maker MV/MZ"), RPGMAKER_LEGACY("RPG Maker XP/VX/Ace"),
    RENPY("Ren'Py"), SDL("SDL"), GLFW("GLFW"), MONOGAME_XNA("MonoGame/XNA"),
    COCOS2D("Cocos2d"), ELECTRON("Electron"), LIVE2D("Live2D Cubism"),
    UNKNOWN("Unknown / custom")
}

enum class GraphicsApi(val label: String) {
    DIRECTX9("DirectX 9"), DIRECTX10("DirectX 10"), DIRECTX11("DirectX 11"),
    DIRECTX12("DirectX 12"), OPENGL("OpenGL"), VULKAN("Vulkan")
}

enum class AudioApi(val label: String) {
    OPENAL("OpenAL"), FMOD("FMOD"), WWISE("Wwise"), SDL_AUDIO("SDL audio"),
    DIRECTSOUND("DirectSound"), XAUDIO2("XAudio2")
}

/** Result of reading one PE file. Never produced by executing the file. */
data class PeInfo(
    val path: String,
    val arch: Arch,
    val isPe32Plus: Boolean,
    val isDll: Boolean,
    val subsystem: Int,
    val isDotNet: Boolean,
    /** Lower-cased imported DLL names. */
    val imports: List<String>,
    val error: String? = null
)

data class ScanEntry(val path: String, val size: Long)

class ScanResult(val entries: List<ScanEntry>, val truncated: Boolean) {
    val totalBytes: Long = entries.sumOf { it.size }
    private val lowerPaths: List<String> = entries.map { it.path.lowercase().replace('\\', '/') }
    private val lowerNames: Set<String> = lowerPaths.map { it.substringAfterLast('/') }.toSet()

    fun hasName(name: String) = name.lowercase() in lowerNames
    fun hasNameMatching(regex: Regex) = lowerNames.any { regex.matches(it) }
    fun hasExt(ext: String) = lowerNames.any { it.endsWith("." + ext.lowercase()) }
    fun pathsWithExt(ext: String): List<String> =
        entries.filter { it.path.lowercase().endsWith("." + ext.lowercase()) }.map { it.path }
    fun hasPathContaining(fragment: String) = lowerPaths.any { it.contains(fragment.lowercase()) }
    fun hasDirNamed(dir: String): Boolean {
        val d = dir.lowercase()
        return lowerPaths.any { p -> p.startsWith("$d/") || p.contains("/$d/") }
    }
    fun hasDirSuffix(suffix: String) = lowerPaths.any { p ->
        p.split('/').dropLast(1).any { it.endsWith(suffix.lowercase()) }
    }
}

data class Detection(val engine: Engine, val confidence: Double, val evidence: List<String>)
