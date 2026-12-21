package com.universalport.analyzer

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PeParserTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun parsesX64Imports() {
        val f = SyntheticPe.write(tmp.root, "g.exe", SyntheticPe.build(SyntheticPe.X64, true, listOf("KERNEL32.dll", "d3d11.dll")))
        val pe = PeParser.parse(f)
        assertNull(pe.error)
        assertEquals(Arch.X64, pe.arch)
        assertTrue(pe.isPe32Plus)
        assertEquals(listOf("kernel32.dll", "d3d11.dll"), pe.imports)
    }

    @Test fun parsesX86AndArm64() {
        val a = PeParser.parse(SyntheticPe.write(tmp.root, "a.exe", SyntheticPe.build(SyntheticPe.X86, false, listOf("sdl2.dll"))))
        val b = PeParser.parse(SyntheticPe.write(tmp.root, "b.exe", SyntheticPe.build(SyntheticPe.ARM64, true, emptyList())))
        assertEquals(Arch.X86, a.arch); assertFalse(a.isPe32Plus); assertEquals(listOf("sdl2.dll"), a.imports)
        assertEquals(Arch.ARM64, b.arch)
    }

    @Test fun detectsDll() {
        val pe = PeParser.parse(SyntheticPe.write(tmp.root, "x.dll", SyntheticPe.build(SyntheticPe.X64, true, emptyList(), dll = true)))
        assertTrue(pe.isDll)
    }

    @Test fun garbageDoesNotThrow() {
        val f = SyntheticPe.write(tmp.root, "bad.exe", ByteArray(200) { 7 })
        assertNotNull(PeParser.parse(f).error)
        assertNotNull(PeParser.parse(SyntheticPe.write(tmp.root, "tiny.exe", ByteArray(4))).error)
    }
}
