package com.universalport.analyzer

/** Rule-based detection. Evidence is always recorded so the report can explain itself. */
object EngineDetector {

    fun detect(scan: ScanResult, pes: List<PeInfo>): List<Detection> {
        val imports = pes.flatMap { it.imports }.toSet()
        val out = ArrayList<Detection>()

        fun add(engine: Engine, vararg checks: Pair<Boolean, String>) {
            val hits = checks.filter { it.first }
            if (hits.isNotEmpty()) {
                val conf = (1.0 - Math.pow(0.5, hits.size.toDouble())).coerceAtMost(0.98) // 1 hit=50%, 2=75%, 3=88%
                out += Detection(engine, conf, hits.map { it.second })
            }
        }

        add(Engine.UNITY,
            scan.hasName("UnityPlayer.dll") to "UnityPlayer.dll present",
            (scan.hasDirSuffix("_Data") && scan.hasName("globalgamemanagers")) to "*_Data/globalgamemanagers present",
            (scan.hasName("UnityCrashHandler64.exe") || scan.hasName("UnityCrashHandler32.exe")) to "UnityCrashHandler present",
            scan.hasName("Assembly-CSharp.dll") to "Managed/Assembly-CSharp.dll present (Mono scripting)",
            scan.hasName("GameAssembly.dll") to "GameAssembly.dll present (IL2CPP scripting)")

        add(Engine.UNREAL,
            scan.hasNameMatching(Regex(".*-win(64|32)-shipping\\.exe")) to "*-Win64-Shipping.exe present",
            scan.hasPathContaining("/content/paks/") to "Content/Paks present",
            (scan.hasExt("pak") && scan.hasDirNamed("engine")) to "Engine/ directory with .pak files",
            scan.hasExt("uproject") to ".uproject present (full project)")

        add(Engine.GODOT,
            scan.hasExt("pck") to ".pck data pack present",
            scan.hasName("project.godot") to "project.godot present (full project)",
            (scan.hasExt("gd") || scan.hasExt("tscn")) to ".gd/.tscn project files present")

        add(Engine.GAMEMAKER,
            scan.hasName("data.win") to "data.win present",
            (scan.hasName("options.ini") && scan.hasExt("ogg") && scan.hasName("data.win")) to "options.ini alongside data.win",
            scan.hasExt("yyp") to ".yyp project present (full project)")

        add(Engine.RPGMAKER_MV_MZ,
            scan.hasName("rmmz_core.js") to "rmmz_core.js present (MZ)",
            scan.hasName("rpg_core.js") to "rpg_core.js present (MV)",
            (scan.hasName("package.json") && scan.hasDirNamed("www")) to "package.json with www/ (NW.js layout)")

        add(Engine.RPGMAKER_LEGACY,
            (scan.hasExt("rgss3a") || scan.hasExt("rgss2a") || scan.hasExt("rgssad")) to "RGSS archive present",
            scan.hasNameMatching(Regex("rgss\\d+.*\\.dll")) to "RGSS runtime DLL present",
            (scan.hasExt("rxdata") || scan.hasExt("rvdata") || scan.hasExt("rvdata2")) to "RPG Maker data files present")

        add(Engine.RENPY,
            scan.hasDirNamed("renpy") to "renpy/ directory present",
            (scan.hasExt("rpa") || scan.hasExt("rpyc")) to ".rpa/.rpyc files present",
            scan.hasExt("rpy") to ".rpy sources present")

        add(Engine.SDL,
            scan.hasNameMatching(Regex("sdl[23]?\\.dll")) to "SDL runtime DLL present",
            (imports.any { it.startsWith("sdl2") || it.startsWith("sdl3") || it == "sdl.dll" }) to "executable imports SDL")

        add(Engine.GLFW,
            scan.hasNameMatching(Regex("glfw3?\\.dll")) to "glfw DLL present",
            imports.any { it.startsWith("glfw") } to "executable imports GLFW")

        add(Engine.MONOGAME_XNA,
            scan.hasName("MonoGame.Framework.dll") to "MonoGame.Framework.dll present",
            scan.hasName("Microsoft.Xna.Framework.dll") to "XNA Framework assembly present",
            scan.hasExt("xnb") to ".xnb content files present")

        add(Engine.COCOS2D,
            scan.hasNameMatching(Regex("libcocos2d.*\\.dll|cocos2d.*\\.dll")) to "cocos2d DLL present",
            scan.hasName("libcocos2d.dll") to "libcocos2d.dll present")

        add(Engine.ELECTRON,
            scan.hasPathContaining("resources/app.asar") to "resources/app.asar present",
            (scan.hasName("resources.pak") && scan.hasName("icudtl.dat")) to "Chromium resources.pak + icudtl.dat present",
            (scan.hasName("ffmpeg.dll") && scan.hasName("libegl.dll")) to "ffmpeg.dll + libEGL.dll present")

        add(Engine.LIVE2D,
            (scan.hasExt("moc3") || scan.hasExt("moc")) to "Live2D .moc3/.moc model present",
            scan.hasNameMatching(Regex(".*\\.model3?\\.json")) to "model(3).json present",
            scan.hasNameMatching(Regex("live2dcubismcore.*\\.dll")) to "Live2DCubismCore DLL present")

        // A wrapper like NW.js / Electron / Unity can also contain SDL etc.; keep all, sorted by confidence.
        return out.sortedByDescending { it.confidence }
    }

    /** Primary engine = best detection; low-confidence lone hits for generic libs yield to a real engine. */
    fun primary(detections: List<Detection>): Detection? {
        if (detections.isEmpty()) return null
        val libs = setOf(Engine.SDL, Engine.GLFW, Engine.LIVE2D)
        val engines = detections.filter { it.engine !in libs }
        return engines.firstOrNull() ?: detections.first()
    }
}
