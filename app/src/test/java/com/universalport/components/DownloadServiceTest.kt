package com.universalport.components

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetSocketAddress
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DownloadServiceTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var server: HttpServer
    private var payload = ByteArray(0)
    private var honorRange = true
    private val kp = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    private val device = DeviceProfile(listOf("arm64-v8a"), 33, "arm", 10L shl 30)

    @Before fun start() {
        payload = ByteArray(300_000) { (it % 251).toByte() }
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/f") { ex ->
            val range = ex.requestHeaders.getFirst("Range")
            if (range != null && honorRange) {
                val from = range.removePrefix("bytes=").removeSuffix("-").toInt()
                ex.sendResponseHeaders(206, (payload.size - from).toLong())
                ex.responseBody.use { it.write(payload, from, payload.size - from) }
            } else {
                ex.sendResponseHeaders(200, payload.size.toLong())
                ex.responseBody.use { it.write(payload) }
            }
        }
        server.start()
    }
    @After fun stop() = server.stop(0)

    private val url get() = "http://127.0.0.1:${server.address.port}/f"

    @Test fun downloadsFully() {
        val dest = File(tmp.root, "a.bin")
        assertEquals(DownloadResult.Done, Downloader(requireHttps = false).download(url, dest, payload.size.toLong()))
        assertArrayEquals(payload, dest.readBytes())
    }

    @Test fun pausesThenResumes() {
        val dest = File(tmp.root, "b.bin")
        val d = Downloader(requireHttps = false)
        var calls = 0
        val first = d.download(url, dest, payload.size.toLong(), cancelled = { ++calls > 2 })
        assertTrue(first is DownloadResult.Paused)
        assertTrue(File(dest.path + ".part").length() in 1 until payload.size.toLong())
        assertEquals(DownloadResult.Done, d.download(url, dest, payload.size.toLong()))
        assertArrayEquals(payload, dest.readBytes())
    }

    @Test fun restartsWhenServerIgnoresRange() {
        honorRange = false
        val dest = File(tmp.root, "c.bin")
        File(dest.path + ".part").writeBytes(ByteArray(1000) { 9 })
        assertEquals(DownloadResult.Done, Downloader(requireHttps = false).download(url, dest, payload.size.toLong()))
        assertArrayEquals(payload, dest.readBytes())
    }

    @Test fun refusesPlainHttpByDefault() {
        assertTrue(Downloader().download(url, File(tmp.root, "d.bin"), 10) is DownloadResult.Failed)
    }

    @Test fun rejectsOversizedResponse() {
        val r = Downloader(requireHttps = false).download(url, File(tmp.root, "e.bin"), 1000)
        assertTrue(r is DownloadResult.Failed)
    }

    @Test fun repositoryRequiresValidSignature() {
        val body = """{"schemaVersion":1,"components":[]}""".toByteArray()
        fun sig(k: java.security.PrivateKey) = Signature.getInstance("SHA256withECDSA").run {
            initSign(k); update(body); Base64.getEncoder().encodeToString(sign()) }
        val fetchGood = { u: String -> if (u.endsWith(".sig")) sig(kp.private).toByteArray() else body }
        assertEquals(0, RepositoryClient("https://r.invalid/index.json", kp.public, fetchGood).load().components.size)
        val other = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        val fetchBad = { u: String -> if (u.endsWith(".sig")) sig(other.private).toByteArray() else body }
        assertThrows(RepositoryException::class.java) { RepositoryClient("https://r.invalid/index.json", kp.public, fetchBad).load() }
        assertThrows(RepositoryException::class.java) { RepositoryClient("http://r.invalid/index.json", kp.public, fetchGood).load() }
    }

    @Test fun serviceInstallsEndToEndWithDependency() {
        fun zipBytes(name: String): ByteArray = java.io.ByteArrayOutputStream().also { bo ->
            ZipOutputStream(bo).use { z -> z.putNextEntry(ZipEntry(name)); z.write(1); z.closeEntry() } }.toByteArray()
        val pkgs = mapOf("base" to zipBytes("b.txt"), "top" to zipBytes("t.txt"))
        server.removeContext("/f")
        for ((id, bytes) in pkgs) server.createContext("/$id") { ex -> ex.sendResponseHeaders(200, bytes.size.toLong()); ex.responseBody.use { it.write(bytes) } }
        fun m(id: String, deps: List<Dependency>) = ComponentManifest(id, id, "1.0.0", ComponentCategory.TEST, "d", "arm64-v8a", 26,
            emptyList(), deps, emptyList(), "http://127.0.0.1:${server.address.port}/$id",
            java.security.MessageDigest.getInstance("SHA-256").digest(pkgs[id]!!).joinToString("") { "%02x".format(it) },
            Signature.getInstance("SHA256withECDSA").run { initSign(kp.private); update(pkgs[id]!!); Base64.getEncoder().encodeToString(sign()) },
            "MIT", pkgs[id]!!.size.toLong(), "")
        val catalog = listOf(m("base", emptyList()), m("top", listOf(Dependency("base"))))
        val root = tmp.newFolder("svc")
        val svc = ComponentService(root, ComponentInstaller(root, kp.public), Downloader(requireHttps = false))
        val r = svc.install("top", catalog, device)
        assertTrue(r.toString(), r is InstallResult.Success)
        val rows = svc.rows(catalog, device).associateBy { it.manifest.id }
        assertEquals(InstallState.INSTALLED, rows["base"]!!.state)
        assertEquals(InstallState.INSTALLED, rows["top"]!!.state)
    }
}
