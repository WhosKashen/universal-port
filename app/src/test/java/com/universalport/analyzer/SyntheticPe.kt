package com.universalport.analyzer

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Builds a minimal valid PE image in memory so tests need no real game binaries. */
object SyntheticPe {
    fun build(machine: Int, plus: Boolean, imports: List<String>, dll: Boolean = false): ByteArray {
        val optSize = if (plus) 240 else 224
        val peOff = 0x80
        val coff = peOff + 4
        val opt = coff + 20
        val secTable = opt + optSize
        val rawPtr = 0x400
        val va = 0x1000
        // Import data layout inside the section: descriptors, then names.
        val descBytes = (imports.size + 1) * 20
        val names = ByteArrayOutputStream()
        val nameRvas = ArrayList<Int>()
        for (n in imports) { nameRvas += va + descBytes + names.size(); names.write(n.toByteArray()); names.write(0) }
        val secSize = descBytes + names.size()
        val buf = ByteBuffer.allocate(rawPtr + secSize + 16).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(0, 0x5A4D.toShort()); buf.putInt(0x3C, peOff); buf.putInt(peOff, 0x4550)
        buf.putShort(coff, machine.toShort()); buf.putShort(coff + 2, 1)
        buf.putShort(coff + 16, optSize.toShort()); buf.putShort(coff + 18, (if (dll) 0x2002 else 0x0002).toShort())
        buf.putShort(opt, (if (plus) 0x20b else 0x10b).toShort())
        buf.putShort(opt + 68, 2)
        buf.putInt(opt + if (plus) 108 else 92, 16)
        val dirBase = opt + if (plus) 112 else 96
        buf.putInt(dirBase + 8, va); buf.putInt(dirBase + 12, descBytes) // import directory (index 1)
        buf.position(secTable); buf.put(".idata".toByteArray())
        buf.putInt(secTable + 8, secSize); buf.putInt(secTable + 12, va)
        buf.putInt(secTable + 16, secSize); buf.putInt(secTable + 20, rawPtr)
        for ((i, rva) in nameRvas.withIndex()) buf.putInt(rawPtr + i * 20 + 12, rva)
        // placeholder FirstThunk non-zero so descriptors are not mistaken for the terminator
        for (i in imports.indices) buf.putInt(rawPtr + i * 20 + 16, 0x2000)
        buf.position(rawPtr + descBytes); buf.put(names.toByteArray())
        return buf.array()
    }

    const val X86 = 0x14c
    const val X64 = 0x8664
    const val ARM64 = 0xaa64

    fun write(dir: File, rel: String, bytes: ByteArray = ByteArray(16)): File {
        val f = File(dir, rel); f.parentFile.mkdirs(); f.writeBytes(bytes); return f
    }
}
