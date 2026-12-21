package com.universalport.engines

import com.universalport.analyzer.Engine
import com.universalport.analyzer.PeInfo
import com.universalport.analyzer.ScanResult
import com.universalport.porting.PortStatus

enum class Capability { DETECT, ASSESS, PREPARE_SOURCE, BUILD, RUN_TEST }

class AnalysisContext(val scan: ScanResult, val pes: List<PeInfo>) {
    /** True when the folder holds buildable source / an engine project, not just a shipped build. */
    val sourceKind: String? by lazy { SourceHints.detect(scan) }
}

data class Assessment(
    val status: PortStatus,
    val summary: String,
    val requirements: List<String>,
    val strategy: String
)

/**
 * One adapter per engine. Phase 1 adapters are DETECT + ASSESS only. An adapter may
 * add Capability.BUILD only after it produced a port that launched on real hardware.
 */
interface EngineAdapter {
    val engine: Engine
    val capabilities: Set<Capability>
    fun assess(ctx: AnalysisContext): Assessment
}

object SourceHints {
    fun detect(scan: ScanResult): String? = when {
        scan.hasName("CMakeLists.txt") || scan.hasExt("vcxproj") || scan.hasExt("sln") ||
            (scan.hasExt("cpp") && scan.hasExt("h")) -> "C/C++ source or build files"
        scan.hasName("project.godot") -> "Godot project"
        scan.hasExt("uproject") -> "Unreal project"
        scan.hasDirNamed("ProjectSettings") && scan.hasDirNamed("Assets") -> "Unity project"
        scan.hasExt("yyp") -> "GameMaker project"
        scan.hasExt("rpy") -> "Ren'Py source"
        else -> null
    }
}
