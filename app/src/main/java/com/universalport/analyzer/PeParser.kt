package com.universalport.analyzer

import java.io.File
import java.io.RandomAccessFile

/**
 * Minimal PE reader. It only reads bytes; the file is never loaded or executed.
 * Malformed files produce a PeInfo with [PeInfo.error] set instead of throwing.
 */
object PeParser {
    private const val MAX_IMPORTS = 512
    private const val MAX_NAME = 260

    fun parse(file: File, displayPath: String = file.name): PeInfo = try {
        RandomAccessFile(file, "r").use { parseRaf(it, displayPath) }
    } catch (e: Exception) {
        fail(displayPath, "unreadable: ${e.message}")
    }

    private fun fail(path: String, msg: String) =
        PeInfo(path, Arch.UNKNOWN, false, false, 0, false, emptyList(), msg)

    private fun RandomAccessFile.u16(at: Long): Int { seek(at); val a = read(); val b = read(); return a or (b shl 8) }
    private fun RandomAccessFile.u32(at: Long): Long {
        seek(at)
        val a = read().toLong(); val b = read().toLong(); val c = read().toLong(); val d = read().toLong()
        return a or (b shl 8) or (c shl 16) or (d shl 24)
    }

    private class Section(val va: Long, val vsize: Long, val rawPtr: Long, val rawSize: Long)

    private fun parseRaf(f: RandomAccessFile, path: String): PeInfo {
        val len = f.length()
        if (len < 0x40) return fail(path, "too small for a PE file")
        if (f.u16(0) != 0x5A4D) return fail(path, "no MZ header")
        val peOff = f.u32(0x3C)
        if (peOff <= 0 || peOff + 24 > len) return fail(path, "bad PE offset")
        if (f.u32(peOff) != 0x00004550L) return fail(path, "no PE signature")

        val coff = peOff + 4
        val machine = f.u16(coff)
        val nSections = f.u16(coff + 2)
        val optSize = f.u16(coff + 16)
        val characteristics = f.u16(coff + 18)
        val arch = when (machine) {
            0x14c -> Arch.X86
            0x8664 -> Arch.X64
            0x1c0, 0x1c4 -> Arch.ARM
            0xaa64 -> Arch.ARM64
            else -> Arch.UNKNOWN
        }
        val isDll = (characteristics and 0x2000) != 0

        val opt = coff + 20
        if (optSize < 96 || opt + optSize > len) return fail(path, "bad optional header")
        val magic = f.u16(opt)
        val plus = when (magic) { 0x10b -> false; 0x20b -> true; else -> return fail(path, "unknown optional header magic") }
        val subsystem = f.u16(opt + 68)
        val dirBase = opt + if (plus) 112 else 96
        val nDirs = f.u32(opt + if (plus) 108 else 92).toInt().coerceIn(0, 16)

        fun dir(i: Int): Pair<Long, Long> =
            if (i < nDirs && dirBase + i * 8 + 8 <= opt + optSize)
                f.u32(dirBase + i * 8L) to f.u32(dirBase + i * 8L + 4) else 0L to 0L

        val sectionTable = opt + optSize
        val sections = ArrayList<Section>()
        for (i in 0 until nSections.coerceAtMost(96)) {
            val s = sectionTable + i * 40L
            if (s + 40 > len) break
            sections += Section(f.u32(s + 12), f.u32(s + 8), f.u32(s + 20), f.u32(s + 16))
        }

        fun rvaToOff(rva: Long): Long {
            for (s in sections) {
                val span = maxOf(s.vsize, s.rawSize)
                if (rva >= s.va && rva < s.va + span) return s.rawPtr + (rva - s.va)
            }
            return -1
        }

        val isDotNet = dir(14).first != 0L
        val imports = ArrayList<String>()
        val (impRva, _) = dir(1)
        if (impRva != 0L) {
            val impOff = rvaToOff(impRva)
            if (impOff >= 0) {
                var d = impOff
                while (imports.size < MAX_IMPORTS && d + 20 <= len) {
                    val nameRva = f.u32(d + 12)
                    val first = f.u32(d + 16)
                    if (nameRva == 0L && first == 0L) break
                    val nameOff = rvaToOff(nameRva)
                    if (nameOff in 0 until len) imports += readName(f, nameOff, len)
                    d += 20
                }
            }
        }
        return PeInfo(path, arch, plus, isDll, subsystem, isDotNet, imports.filter { it.isNotEmpty() })
    }

    private fun readName(f: RandomAccessFile, off: Long, len: Long): String {
        f.seek(off)
        val sb = StringBuilder()
        while (sb.length < MAX_NAME && f.filePointer < len) {
            val b = f.read()
            if (b <= 0) break
            sb.append(b.toChar())
        }
        return sb.toString().lowercase()
    }
}
