package com.universalport.components

import android.content.Context
import java.io.File
import java.util.concurrent.TimeUnit

data class ExecSpikeResult(val ok: Boolean, val detail: String)

/**
 * Copies the bundled test binary into app-private storage and tries to run it.
 * This answers one question on the real phone: can we execute a downloaded/extracted
 * binary from private storage with the current targetSdk?
 */
object ExecSpike {
    fun run(ctx: Context): ExecSpikeResult {
        val target = ctx.applicationInfo.targetSdkVersion
        val dir = File(ctx.filesDir, "universalport/spike").apply { mkdirs() }
        val bin = File(dir, "exec-spike")
        return try {
            ctx.assets.open("exec-spike").use { i -> bin.outputStream().use { o -> i.copyTo(o) } }
            if (!bin.setExecutable(true, true)) return ExecSpikeResult(false, "targetSdk=$target: could not mark file executable")
            val p = ProcessBuilder(bin.absolutePath).redirectErrorStream(true).start()
            if (!p.waitFor(10, TimeUnit.SECONDS)) { p.destroyForcibly(); return ExecSpikeResult(false, "targetSdk=$target: timed out") }
            val out = p.inputStream.bufferedReader().readText().trim()
            val code = p.exitValue()
            ExecSpikeResult(code == 0 && out.startsWith("exec-spike ok"), "targetSdk=$target, exit=$code\n$out")
        } catch (e: Exception) {
            ExecSpikeResult(false, "targetSdk=$target: ${e.javaClass.simpleName}: ${e.message}")
        }
    }
}
