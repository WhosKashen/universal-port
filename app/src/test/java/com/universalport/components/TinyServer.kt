package com.universalport.components

import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** Minimal loopback HTTP/1.1 server for tests. handler(path, rangeFrom) -> (status, body). */
class TinyServer(private val handler: (String, Int?) -> Pair<Int, ByteArray>) {
    private val ss = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    @Volatile private var running = true
    val port get() = ss.localPort

    init {
        thread(isDaemon = true) {
            while (running) {
                val s = try { ss.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) {
                    s.use {
                        val r = it.getInputStream().bufferedReader()
                        val path = (r.readLine() ?: return@thread).split(" ")[1]
                        var range: Int? = null
                        while (true) {
                            val l = r.readLine() ?: break
                            if (l.isEmpty()) break
                            if (l.startsWith("Range:", ignoreCase = true)) {
                                range = l.substringAfter("bytes=").substringBefore("-").trim().toIntOrNull()
                            }
                        }
                        val (status, body) = handler(path, range)
                        val text = if (status == 206) "Partial Content" else "OK"
                        val out = it.getOutputStream()
                        out.write("HTTP/1.1 $status $text\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        out.write(body)
                        out.flush()
                    }
                }
            }
        }
    }

    fun stop() { running = false; ss.close() }
}
