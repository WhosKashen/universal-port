package com.universalport.analyzer

import com.universalport.porting.PortStatus
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ReportTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun analyze(root: File): CompatibilityReport {
        val scan = FileScanner.scan(root)
        return ReportBuilder.build("test", scan, FileScanner.parsePeFiles(root, scan))
    }

    @Test fun unityIl2cppNeedsSourceAndIsNeverPorted() {
        val r = tmp.newFolder("unity")
        SyntheticPe.write(r, "Game.exe", SyntheticPe.build(SyntheticPe.X64, true, listOf("kernel32.dll", "UnityPlayer.dll")))
        SyntheticPe.write(r, "UnityPlayer.dll"); SyntheticPe.write(r, "GameAssembly.dll")
        SyntheticPe.write(r, "Game_Data/globalgamemanagers")
        val rep = analyze(r)
        assertEquals(Engine.UNITY, rep.engine)
        assertEquals(PortStatus.REQUIRES_SOURCE, rep.status)
        assertNotEquals(PortStatus.SUCCESSFULLY_PORTED, rep.status)
        assertTrue(rep.architectures.containsKey(Arch.X64))
        assertTrue(rep.toText().contains("cannot be recompiled"))
    }

    @Test fun sdlWithSourceIsCompatible() {
        val r = tmp.newFolder("sdl")
        SyntheticPe.write(r, "CMakeLists.txt"); SyntheticPe.write(r, "src/main.cpp"); SyntheticPe.write(r, "src/a.h")
        SyntheticPe.write(r, "game.exe", SyntheticPe.build(SyntheticPe.X64, true, listOf("SDL2.dll")))
        SyntheticPe.write(r, "SDL2.dll")
        val rep = analyze(r)
        assertEquals(Engine.SDL, rep.engine)
        assertEquals(PortStatus.COMPATIBLE, rep.status)
        assertTrue(rep.audio.contains(AudioApi.SDL_AUDIO))
    }

    @Test fun sdlWithoutSourceNeedsSource() {
        val r = tmp.newFolder("sdl2")
        SyntheticPe.write(r, "game.exe", SyntheticPe.build(SyntheticPe.X64, true, listOf("SDL2.dll")))
        SyntheticPe.write(r, "SDL2.dll")
        assertEquals(PortStatus.REQUIRES_SOURCE, analyze(r).status)
    }

    @Test fun godotPckIsPartial() {
        val r = tmp.newFolder("godot")
        SyntheticPe.write(r, "game.exe", SyntheticPe.build(SyntheticPe.X64, true, listOf("kernel32.dll")))
        SyntheticPe.write(r, "game.pck")
        val rep = analyze(r)
        assertEquals(Engine.GODOT, rep.engine)
        assertEquals(PortStatus.PARTIALLY_COMPATIBLE, rep.status)
    }

    @Test fun rpgMakerMvDetected() {
        val r = tmp.newFolder("mv")
        SyntheticPe.write(r, "package.json"); SyntheticPe.write(r, "www/js/rpg_core.js")
        assertEquals(Engine.RPGMAKER_MV_MZ, analyze(r).engine)
    }

    @Test fun unknownX64WithoutSourceIsNotCompatible() {
        val r = tmp.newFolder("custom")
        SyntheticPe.write(r, "mystery.exe", SyntheticPe.build(SyntheticPe.X64, true, listOf("kernel32.dll", "d3d9.dll")))
        val rep = analyze(r)
        assertEquals(Engine.UNKNOWN, rep.engine)
        assertEquals(PortStatus.REQUIRES_SOURCE, rep.status)
        assertTrue(rep.graphics.contains(GraphicsApi.DIRECTX9))
    }

    @Test fun missingDependencyReported() {
        val r = tmp.newFolder("missing")
        SyntheticPe.write(r, "g.exe", SyntheticPe.build(SyntheticPe.X64, true, listOf("kernel32.dll", "vcruntime140.dll", "custom_lib.dll")))
        val rep = analyze(r)
        assertEquals(listOf("custom_lib.dll"), rep.missingDependencies)
    }

    @Test fun emptyFolderIsUnknownNotCompatible() {
        val r = tmp.newFolder("empty")
        val rep = analyze(r)
        assertEquals(Engine.UNKNOWN, rep.engine)
        assertEquals(PortStatus.UNSUPPORTED, rep.status)
    }
}
