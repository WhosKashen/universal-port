package com.universalport.components

import android.content.Context
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Spike: find out what stops glibc/Box64 from running inside the Android app sandbox.
 * Runs a syscall probe, the glibc loader alone, then Box64 and an x86_64 test program,
 * with and without glibc's rseq registration. Raw outputs only; PASS needs the x86_64 line.
 */
object CompatSpike {
    private const val NO_RSEQ = "glibc.pthread.rseq=0"

    fun run(ctx: Context): ExecSpikeResult {
        val dir = File(ctx.filesDir, "universalport/compat-spike")
        return try {
            dir.deleteRecursively()
            val tmp = File(ctx.cacheDir, "compat-spike.zip")
            ctx.assets.open("compat-spike.zip").use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            SafeExtractor.extract(tmp, dir)
            tmp.delete()
            val probe = File(dir, "syscall-probe")
            ctx.assets.open("syscall-probe").use { i -> probe.outputStream().use { o -> i.copyTo(o) } }
            dir.walkTopDown().filter { it.isFile }.forEach { it.setExecutable(true, true) }

            val ld = File(dir, "lib/ld-linux-aarch64.so.1").absolutePath
            val lib = File(dir, "lib").absolutePath
            val box = File(dir, "box64").absolutePath
            val hello = File(dir, "hello_x86").absolutePath
            val viaLd = { args: List<String> -> listOf(ld, "--library-path", lib) + args }

            val sb = StringBuilder(File(dir, "BUILDINFO.txt").readText().trim()).append("\n")
            fun step(title: String, cmd: List<String>, env: Map<String, String> = emptyMap()): Pair<Int, String> {
                val r = exec(dir, cmd, env)
                val sig = if (r.first > 128) " (signal ${r.first - 128}${if (r.first == 159) " = SIGSYS, blocked by seccomp" else ""})" else ""
                sb.append("\n[$title] exit=${r.first}$sig\n${r.second}\n")
                return r
            }
            step("syscall-probe", listOf(probe.absolutePath))
            val arm = File(dir, "hello_arm64").absolutePath
            step("glibc arm64 hello (no Box64)", viaLd(listOf(arm)))
            step("glibc arm64 hello, rseq off", viaLd(listOf(arm)), mapOf("GLIBC_TUNABLES" to NO_RSEQ))
            step("ld.so --version", viaLd(listOf("--version")))
            step("ld.so --version, rseq off", viaLd(listOf("--version")), mapOf("GLIBC_TUNABLES" to NO_RSEQ))
            step("box64 --version, rseq off", viaLd(listOf(box, "--version")), mapOf("GLIBC_TUNABLES" to NO_RSEQ))
            val h = step("hello_x86 via box64, rseq off", viaLd(listOf(box, hello)), mapOf("GLIBC_TUNABLES" to NO_RSEQ))
            val ok = h.first == 0 && h.second.contains("hello from an x86_64 program")
            ExecSpikeResult(ok, sb.toString())
        } catch (e: Throwable) {
            ExecSpikeResult(false, "${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun exec(dir: File, cmd: List<String>, env: Map<String, String>): Pair<Int, String> {
        val pb = ProcessBuilder(cmd).directory(dir).redirectErrorStream(true)
        pb.environment()["HOME"] = dir.absolutePath
        pb.environment()["BOX64_LOG"] = "1"
        pb.environment().putAll(env)
        val p = pb.start()
        val out = StringBuffer()
        val reader = Thread { try { p.inputStream.bufferedReader().forEachLine { out.append(it).append('\n') } } catch (_: Exception) {} }
        reader.start()
        if (!p.waitFor(20, TimeUnit.SECONDS)) {
            p.destroyForcibly(); reader.join(1000)
            return -1 to "timed out after 20 s; partial output:\n" + out.toString().trim().take(3000)
        }
        reader.join(2000)
        return p.exitValue() to out.toString().trim().take(3000)
    }
}
