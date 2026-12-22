package com.universalport.components

import android.content.Context
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Spike: run an x86_64 Linux program through Box64 on the phone, using a bundled glibc loader
 * (no PRoot, no Wine). Reports raw outputs; says PASS only if the x86_64 program printed its line.
 */
object CompatSpike {
    fun run(ctx: Context): ExecSpikeResult {
        val dir = File(ctx.filesDir, "universalport/compat-spike")
        return try {
            dir.deleteRecursively()
            val tmp = File(ctx.cacheDir, "compat-spike.zip")
            ctx.assets.open("compat-spike.zip").use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            SafeExtractor.extract(tmp, dir)
            tmp.delete()
            dir.walkTopDown().filter { it.isFile }.forEach { it.setExecutable(true, true) }
            val info = File(dir, "BUILDINFO.txt").readText().trim()
            val ld = File(dir, "lib/ld-linux-aarch64.so.1").absolutePath
            val lib = File(dir, "lib").absolutePath
            val box = File(dir, "box64").absolutePath
            val ver = exec(dir, listOf(ld, "--library-path", lib, box, "--version"))
            val hello = exec(dir, listOf(ld, "--library-path", lib, box, File(dir, "hello_x86").absolutePath))
            val ok = hello.first == 0 && hello.second.contains("hello from an x86_64 program")
            ExecSpikeResult(ok, "$info\n\n[box64 --version] exit=${ver.first}\n${ver.second}\n\n[hello_x86] exit=${hello.first}\n${hello.second}")
        } catch (e: Exception) {
            ExecSpikeResult(false, "${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun exec(dir: File, cmd: List<String>): Pair<Int, String> {
        val pb = ProcessBuilder(cmd).directory(dir).redirectErrorStream(true)
        pb.environment()["HOME"] = dir.absolutePath
        pb.environment()["BOX64_LOG"] = "1"
        val p = pb.start()
        if (!p.waitFor(30, TimeUnit.SECONDS)) { p.destroyForcibly(); return -1 to "timed out after 30 s" }
        return p.exitValue() to p.inputStream.bufferedReader().readText().trim().take(3000)
    }
}
