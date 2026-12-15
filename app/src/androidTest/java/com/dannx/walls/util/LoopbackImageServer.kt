package com.dannx.walls.util

import android.util.Log
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/**
 * Servidor HTTP mínimo en loopback: responde una sola vez con los bytes
 * dados y se apaga. Compartido por los tests instrumentados que descargan
 * imágenes sin red externa ni backend.
 */
internal class LoopbackImageServer(
    private val bytes: ByteArray,
    private val contentType: String = "image/png",
) {
    private val socket = ServerSocket(
        0,
        1,
        InetAddress.getByName("127.0.0.1"),
    )
    private val worker = thread(name = "loopback-image-server") {
        runCatching {
            socket.soTimeout = 10_000
            socket.accept().use { client ->
                client.soTimeout = 10_000
                val input = client.getInputStream().bufferedReader()
                while (true) {
                    val line = input.readLine() ?: break
                    if (line.isEmpty()) break
                }
                val header = "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: $contentType\r\n" +
                    "Content-Length: ${bytes.size}\r\n" +
                    "Connection: close\r\n\r\n"
                client.getOutputStream().apply {
                    write(header.toByteArray())
                    write(bytes)
                    flush()
                }
            }
        }.onFailure { Log.w("LoopbackImageServer", "Servidor de prueba", it) }
    }

    fun url(): String = "http://127.0.0.1:${socket.localPort}/wall.png"

    fun stop() {
        runCatching { socket.close() }
        worker.join(2_000)
    }
}
