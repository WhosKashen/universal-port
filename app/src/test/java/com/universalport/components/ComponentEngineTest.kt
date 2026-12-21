package com.universalport.components

import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ComponentEngineTest {
    @get:Rule val tmp = TemporaryFolder()
    private val kp = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    private val device = DeviceProfile(listOf("arm64-v8a"), 33, "arm", 10L shl 30)
    private lateinit var installer: ComponentInstaller

    @Before fun setUp() { installer = ComponentInstaller(tmp.newFolder("root"), kp.public) }

    private fun zip(vararg entries: Pair<String, String>): File {
        val f = tmp.newFile()
        ZipOutputStream(f.outputStream()).use { z ->
            for ((n, c) in entries) { z.putNextEntry(ZipEntry(n)); z.write(c.toByteArray()); z.closeEntry() }
        }
        return f
    }

    private fun sign(f: File): String {
        val s = Signature.getInstance("SHA256withECDSA"); s.initSign(kp.private); s.update(f.readBytes())
        return Base64.getEncoder().encodeToString(s.sign())
    }

    private fun manifest(f: File, id: String = "test-pkg", version: String = "1.0.0", deps: List<Dependency> = emptyList(),
                         conflicts: List<String> = emptyList(), arch: String = "arm64-v8a", gpu: List<String> = emptyList()) =
        ComponentManifest(id, id, version, ComponentCategory.TEST, "harmless test package", arch, 26, gpu, deps, conflicts,
            "https://example.invalid/$id.zip", Verifier.sha256Hex(f), sign(f), "MIT", f.length(), "")

    @Test fun installsVerifiedPackage() {
        val f = zip("hello.txt" to "hi")
        val r = installer.install(manifest(f), f, device)
        assertTrue(r is InstallResult.Success)
        assertEquals("1.0.0", installer.installedVersions()["test-pkg"])
        assertEquals("hi", File(installer.versionDir("test-pkg", "1.0.0"), "hello.txt").readText())
    }

    @Test fun rejectsBadChecksumAndLeavesNothing() {
        val f = zip("a" to "1")
        val bad = manifest(f).copy(sha256 = "0".repeat(64))
        val r = installer.install(bad, f, device)
        assertEquals("checksum", (r as InstallResult.Failure).step)
        assertTrue(installer.installedVersions().isEmpty())
        assertFalse(installer.versionDir("test-pkg", "1.0.0").exists())
    }

    @Test fun rejectsBadSignature() {
        val f = zip("a" to "1")
        val other = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        val s = Signature.getInstance("SHA256withECDSA"); s.initSign(other.private); s.update(f.readBytes())
        val m = manifest(f).copy(signature = Base64.getEncoder().encodeToString(s.sign()))
        assertEquals("signature", (installer.install(m, f, device) as InstallResult.Failure).step)
    }

    @Test fun rejectsZipSlip() {
        val f = zip("../evil.txt" to "x")
        val r = installer.install(manifest(f), f, device)
        assertTrue(r is InstallResult.Failure)
        assertFalse(File(tmp.root, "evil.txt").exists())
        assertTrue(installer.installedVersions().isEmpty())
    }

    @Test fun rejectsWrongArchitecture() {
        val f = zip("a" to "1")
        val r = installer.install(manifest(f, arch = "x86_64"), f, device)
        assertEquals("compatibility", (r as InstallResult.Failure).step)
    }

    @Test fun failedInitCheckLeavesNothingActive() {
        val inst = ComponentInstaller(tmp.newFolder("r2"), kp.public, initCheck = { _, _ -> "init failed" })
        val f = zip("a" to "1")
        assertTrue(inst.install(manifest(f), f, device) is InstallResult.Failure)
        assertTrue(inst.installedVersions().isEmpty())
    }

    @Test fun upgradeSwitchVersionAndCleanup() {
        val f1 = zip("v" to "1"); val f2 = zip("v" to "2")
        installer.install(manifest(f1, version = "1.0.0"), f1, device)
        installer.install(manifest(f2, version = "2.0.0"), f2, device)
        assertEquals("2.0.0", installer.installedVersions()["test-pkg"])
        assertTrue(installer.switchVersion("test-pkg", "1.0.0"))
        assertEquals("1.0.0", installer.installedVersions()["test-pkg"])
        assertTrue(installer.cleanOldVersions("test-pkg") > 0)
        assertFalse(installer.versionDir("test-pkg", "2.0.0").exists())
    }

    @Test fun disableAndUninstall() {
        val f = zip("a" to "1")
        installer.install(manifest(f), f, device)
        installer.setDisabled("test-pkg", true)
        assertTrue(installer.installedVersions().isEmpty())
        assertTrue(installer.uninstall("test-pkg"))
        assertFalse(installer.versionDir("test-pkg", "1.0.0").exists())
    }

    @Test fun resolverOrdersDependenciesAndBlocksConflicts() {
        val f = zip("a" to "1")
        val base = manifest(f, id = "base")
        val top = manifest(f, id = "top", deps = listOf(Dependency("base")))
        val r = Resolver.resolve("top", null, listOf(base, top), emptyMap(), device) as ResolveResult.Ok
        assertEquals(listOf("base", "top"), r.order.map { it.id })
        val c = manifest(f, id = "c", conflicts = listOf("base"))
        assertTrue(Resolver.resolve("c", null, listOf(base, c), mapOf("base" to "1.0.0"), device) is ResolveResult.Failed)
    }

    @Test fun gpuVendorGatingRefusesMismatch() {
        val f = zip("a" to "1")
        val turnip = manifest(f, gpu = listOf("qualcomm"))
        assertEquals(Compat.INCOMPATIBLE, Resolver.checkCompat(turnip, device).state)
        assertEquals(Compat.UNKNOWN, Resolver.checkCompat(turnip, device.copy(gpuVendor = null)).state)
    }

    @Test fun parserRejectsBadManifests() {
        val ok = """{"schemaVersion":1,"components":[{"id":"x","name":"X","version":"1.0","category":"test","description":"d",
            "arch":"arm64-v8a","url":"https://a.invalid/x.zip","sha256":"${"a".repeat(64)}","signature":"s","license":"MIT","sizeBytes":5}]}"""
        assertEquals(1, ManifestParser.parseIndex(ok).components.size)
        assertThrows(ManifestException::class.java) { ManifestParser.parseIndex(ok.replace("https://", "http://")) }
        assertThrows(ManifestException::class.java) { ManifestParser.parseIndex(ok.replace("a".repeat(64), "zz")) }
        assertThrows(ManifestException::class.java) { ManifestParser.parseIndex("{not json") }
    }

    @Test fun compatibilityBackendReportsMissingComponents() {
        val r = WindowsCompatibilityBackend().report(emptyMap())
        assertFalse(r.available)
        assertEquals(listOf("wine", "box64"), r.missingComponents)
    }
}
