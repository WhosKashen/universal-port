package com.universalport.analyzer

import java.io.File

object FileScanner {
    const val MAX_ENTRIES = 300_000
    private const val MAX_PE_FILES = 150

    fun scan(root: File): ScanResult {
        val entries = ArrayList<ScanEntry>()
        var truncated = false
        val rootPath = root.absoluteFile.toPath()
        val stack = ArrayDeque<File>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (c in children) {
                if (java.nio.file.Files.isSymbolicLink(c.toPath())) continue // never follow links
                if (c.isDirectory) stack.add(c)
                else {
                    if (entries.size >= MAX_ENTRIES) { truncated = true; break }
                    entries += ScanEntry(rootPath.relativize(c.absoluteFile.toPath()).toString().replace('\\', '/'), c.length())
                }
            }
            if (truncated) break
        }
        entries.sortBy { it.path }
        return ScanResult(entries, truncated)
    }

    /** Parses every .exe/.dll (bounded). Executables are parsed first. */
    fun parsePeFiles(root: File, scan: ScanResult): List<PeInfo> {
        val candidates = scan.entries.map { it.path }
            .filter { val l = it.lowercase(); l.endsWith(".exe") || l.endsWith(".dll") }
            .sortedBy { if (it.lowercase().endsWith(".exe")) 0 else 1 }
            .take(MAX_PE_FILES)
        return candidates.map { PeParser.parse(File(root, it), it) }
    }
}
