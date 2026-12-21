package com.universalport.engines

import com.universalport.analyzer.Arch
import com.universalport.analyzer.Engine
import com.universalport.porting.PortStatus

private val DETECT_ASSESS = setOf(Capability.DETECT, Capability.ASSESS)

class UnityAdapter : EngineAdapter {
    override val engine = Engine.UNITY
    override val capabilities = DETECT_ASSESS
    override fun assess(ctx: AnalysisContext): Assessment {
        val il2cpp = ctx.scan.hasName("GameAssembly.dll")
        return if (ctx.sourceKind == "Unity project") Assessment(
            PortStatus.REQUIRES_MANUAL_WORK,
            "A Unity project is present, so an Android build is possible with the Unity Editor.",
            listOf("Unity Editor of the exact project version with Android Build Support (proprietary; not redistributable)",
                "A desktop/Linux/Windows machine: the Unity Editor does not run on Android"),
            "Open the project in Unity and build for Android ARM64. This app cannot run the Unity Editor.")
        else Assessment(
            PortStatus.REQUIRES_SOURCE,
            if (il2cpp) "IL2CPP build: gameplay code is compiled x86-64 machine code. It cannot be retargeted to ARM64 without the original Unity project."
            else "Mono build: scripts are .NET assemblies, but the shipped build is not a Unity project and cannot be rebuilt for Android as-is.",
            listOf("The original Unity project (Assets/ and ProjectSettings/) from the developer",
                "Unity Editor of the same version with Android Build Support (proprietary license)"),
            "No native port is possible from the shipped build alone. Ask the developer for the project or an Android build.")
    }
}

class UnrealAdapter : EngineAdapter {
    override val engine = Engine.UNREAL
    override val capabilities = DETECT_ASSESS
    override fun assess(ctx: AnalysisContext) = Assessment(
        if (ctx.sourceKind == "Unreal project") PortStatus.REQUIRES_MANUAL_WORK else PortStatus.REQUIRES_SOURCE,
        "Unreal games ship as cooked, platform-specific content. Windows cooked assets cannot be used on Android.",
        listOf("The full Unreal project and the same engine version (Epic license terms apply)",
            "A desktop machine with Android SDK/NDK; Unreal Editor does not run on Android"),
        "Rebuild for Android from the project. A phone with a Unisoc T606 will struggle with most Unreal games.")
}

class GodotAdapter : EngineAdapter {
    override val engine = Engine.GODOT
    override val capabilities = DETECT_ASSESS
    override fun assess(ctx: AnalysisContext) = if (ctx.sourceKind == "Godot project") Assessment(
        PortStatus.COMPATIBLE,
        "A Godot project is present. Godot has an official Android export target.",
        listOf("Godot editor of the matching version and Android export templates (MIT licensed)", "Android SDK for export"),
        "Export with the official Android template. Replace Windows-only GDExtension/DLL plugins with ARM64 builds.")
    else Assessment(
        PortStatus.PARTIALLY_COMPATIBLE,
        "Only a packed build (.pck) was found. A .pck can often be loaded by an Android export template of the same Godot version, unless encrypted.",
        listOf("Exact Godot version used by the game (needs to be determined)", "Matching Android export template",
            "No Windows-only native extensions (.dll GDExtensions would need ARM64 rebuilds from source)"),
        "Try packaging the .pck into an Android export of the same version. Not yet automated.")
}

class GameMakerAdapter : EngineAdapter {
    override val engine = Engine.GAMEMAKER
    override val capabilities = DETECT_ASSESS
    override fun assess(ctx: AnalysisContext) = Assessment(
        if (ctx.sourceKind == "GameMaker project") PortStatus.REQUIRES_MANUAL_WORK else PortStatus.REQUIRES_SOURCE,
        "GameMaker builds ship data.win for a specific runner. Android needs the matching Android runner.",
        listOf("The GameMaker project, or the runner for the exact version (licensed software)", "GameMaker IDE runs on desktop only"),
        "Rebuild the project for Android from GameMaker. Reusing data.win with another runner is not supported here.")
}

class RpgMakerAdapter(override val engine: Engine) : EngineAdapter {
    override val capabilities = DETECT_ASSESS
    override fun assess(ctx: AnalysisContext) = if (engine == Engine.RPGMAKER_MV_MZ) Assessment(
        PortStatus.PARTIALLY_COMPATIBLE,
        "MV/MZ games are HTML/JavaScript. They can run in an Android WebView wrapper.",
        listOf("A WebView/Cordova-style wrapper (not implemented yet)", "Plugins must not rely on desktop-only NW.js APIs"),
        "Wrap the www/ folder in an Android WebView app. Not implemented yet, so no compatibility is claimed.")
    else Assessment(
        PortStatus.PARTIALLY_COMPATIBLE,
        "XP/VX/Ace games use the RGSS Ruby runtime that the Windows build ships as a DLL. Android needs a reimplementation.",
        listOf("An open RGSS runtime for Android such as mkxp-z (check its license and the game's compatibility)", "The RTP assets some games depend on"),
        "Package the game data with an Android RGSS runtime. Not implemented yet.")
}

class RenPyAdapter : EngineAdapter {
    override val engine = Engine.RENPY
    override val capabilities = DETECT_ASSESS
    override fun assess(ctx: AnalysisContext) = Assessment(
        PortStatus.PARTIALLY_COMPATIBLE,
        "Ren'Py officially supports Android packaging from the game folder.",
        listOf("The same Ren'Py SDK version as the game (open source, MIT-style)", "Ren'Py's Android packaging runs on desktop (needs JDK/Android SDK)"),
        "Package the game/ folder with the Ren'Py Android builder. Not automated in this app yet.")
}

class SdlAdapter : EngineAdapter {
    override val engine = Engine.SDL
    override val capabilities = DETECT_ASSESS
    override fun assess(ctx: AnalysisContext) = if (ctx.sourceKind == "C/C++ source or build files") Assessment(
        PortStatus.COMPATIBLE,
        "SDL source is present. SDL has an official Android target, and this is the OpenSpades-style workflow.",
        listOf("Android NDK, CMake", "ARM64 builds of every third-party dependency", "Replacing Win32/Direct3D-specific code with SDL/OpenGL ES"),
        "Compile the source against SDL's Android project; fix platform-specific code.")
    else Assessment(
        PortStatus.REQUIRES_SOURCE,
        "The game uses SDL, which is portable, but the shipped EXE is x86/x86-64 machine code.",
        listOf("The game's C/C++ source code (or a Linux/Android build of it)", "ARM64 builds of its dependencies"),
        "Ask the developer for source. Without it no native port can be produced.")
}

class GlfwAdapter : EngineAdapter {
    override val engine = Engine.GLFW
    override val capabilities = DETECT_ASSESS
    override fun assess(ctx: AnalysisContext) = Assessment(
        PortStatus.REQUIRES_SOURCE,
        "GLFW does not support Android. A port needs source and a replacement windowing/input layer (e.g. SDL or native_app_glue).",
        listOf("Game source code", "Replace GLFW with an Android-capable layer", "Desktop OpenGL code must become OpenGL ES"),
        "Source-level port only.")
}

class MonoGameAdapter : EngineAdapter {
    override val engine = Engine.MONOGAME_XNA
    override val capabilities = DETECT_ASSESS
    override fun assess(ctx: AnalysisContext) = Assessment(
        PortStatus.REQUIRES_SOURCE,
        "MonoGame has an Android target, but it needs the game's project, and .xnb content must be rebuilt per platform. XNA itself has no Android support.",
        listOf("The C# project source", ".NET SDK with the Android workload (desktop tooling)", "Content pipeline rebuild"),
        "Rebuild the project with MonoGame's Android template.")
}

class CocosAdapter : EngineAdapter {
    override val engine = Engine.COCOS2D
    override val capabilities = DETECT_ASSESS
    override fun assess(ctx: AnalysisContext) = Assessment(
        PortStatus.REQUIRES_SOURCE,
        "Cocos2d-x supports Android but needs the game's source project.",
        listOf("Game source and matching Cocos version", "Android NDK"),
        "Rebuild from source for Android.")
}

class ElectronAdapter : EngineAdapter {
    override val engine = Engine.ELECTRON
    override val capabilities = DETECT_ASSESS
    override fun assess(ctx: AnalysisContext) = Assessment(
        PortStatus.REQUIRES_MANUAL_WORK,
        "Electron games are web apps (app.asar). Pure web content could run in a WebView; Node native modules and desktop APIs would not.",
        listOf("Inspect the asar for Node-only features", "A WebView wrapper (not implemented yet)"),
        "Extract app.asar and evaluate whether it works without Node APIs.")
}

class Live2DAdapter : EngineAdapter {
    override val engine = Engine.LIVE2D
    override val capabilities = DETECT_ASSESS
    override fun assess(ctx: AnalysisContext) = Assessment(
        PortStatus.REQUIRES_MANUAL_WORK,
        "Live2D files are model assets, not game logic. Rendering requires the Cubism SDK for Android.",
        listOf("Live2D Cubism SDK for Native (proprietary license; do not redistribute Cubism Core)", "The game's own logic or a replacement front end"),
        "Use the Cubism SDK for rendering only after the actual game engine is identified.")
}

class CustomEngineAdapter : EngineAdapter {
    override val engine = Engine.UNKNOWN
    override val capabilities = DETECT_ASSESS
    override fun assess(ctx: AnalysisContext): Assessment {
        val x64 = ctx.pes.any { it.arch == Arch.X64 || it.arch == Arch.X86 }
        return if (ctx.sourceKind == "C/C++ source or build files") Assessment(
            PortStatus.PARTIALLY_COMPATIBLE,
            "Buildable C/C++ source is present. Portability depends on Windows API and DirectX usage.",
            listOf("Android NDK and CMake", "Replace Win32/DirectX calls", "ARM64 builds of dependencies"),
            "Attempt an NDK build and port platform code. This is the manual OpenSpades-style workflow.")
        else Assessment(
            if (x64) PortStatus.REQUIRES_SOURCE else PortStatus.UNSUPPORTED,
            "No known engine detected and no source found. Compiled x86/x86-64 code cannot be converted to ARM64 natively.",
            listOf("The game's source code", "Or an official Android/Linux build from the developer"),
            "No native port is possible without source.")
    }
}

object AdapterRegistry {
    val all: List<EngineAdapter> = listOf(
        UnityAdapter(), UnrealAdapter(), GodotAdapter(), GameMakerAdapter(),
        RpgMakerAdapter(Engine.RPGMAKER_MV_MZ), RpgMakerAdapter(Engine.RPGMAKER_LEGACY),
        RenPyAdapter(), SdlAdapter(), GlfwAdapter(), MonoGameAdapter(), CocosAdapter(),
        ElectronAdapter(), Live2DAdapter(), CustomEngineAdapter()
    )
    fun forEngine(e: Engine): EngineAdapter = all.first { it.engine == e }
}
