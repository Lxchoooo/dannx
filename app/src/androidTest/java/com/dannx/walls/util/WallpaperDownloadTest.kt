package com.dannx.walls.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dannx.walls.data.Wallpaper
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Collections
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Descarga de imágenes contra un servidor en loopback: escritura a disco
 * con progreso, rechazo de respuestas que no son imagen y guardado en la
 * galería del sistema. Sin red externa ni backend.
 */
@RunWith(AndroidJUnit4::class)
class WallpaperDownloadTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun downloadToFileWritesServedImageAndReportsProgress() = runBlocking {
        val bytes = pngBytes(width = 48, height = 72)
        val server = LoopbackServer(bytes)
        val folder = File(context.cacheDir, "download-test-${System.currentTimeMillis()}")
        val destination = File(folder, "wall.png")
        val progress = Collections.synchronizedList(mutableListOf<Pair<Long, Long>>())
        try {
            val files = WallpaperFiles(context)
            val written = files.downloadToFile(
                wallpaper = Wallpaper(
                    id = "download-1",
                    title = "Download test",
                    category = "Test",
                    imageUrl = server.url(),
                ),
                destination = destination,
                onProgress = { downloaded, total -> progress.add(downloaded to total) },
            )

            assertEquals(destination, written)
            assertTrue(written.readBytes().contentEquals(bytes))
            assertTrue(progress.isNotEmpty())
            assertEquals(bytes.size.toLong(), progress.last().first)
            assertEquals(bytes.size.toLong(), progress.last().second)
        } finally {
            server.stop()
            folder.deleteRecursively()
        }
    }

    @Test
    fun downloadToFileRejectsNonImageResponse() {
        val server = LoopbackServer(
            bytes = "this is not an image".toByteArray(),
            contentType = "text/plain",
        )
        val folder = File(context.cacheDir, "download-test-${System.currentTimeMillis()}")
        val destination = File(folder, "wall.png")
        try {
            val files = WallpaperFiles(context)
            assertThrows(IOException::class.java) {
                runBlocking {
                    files.downloadToFile(
                        wallpaper = Wallpaper(
                            id = "download-2",
                            title = "Download test",
                            category = "Test",
                            imageUrl = server.url(),
                        ),
                        destination = destination,
                    )
                }
            }
            assertFalse(destination.exists())
        } finally {
            server.stop()
            folder.deleteRecursively()
        }
    }

    @Test
    fun saveToGalleryStoresImageUnderDannXPictures() = runBlocking {
        val bytes = pngBytes(width = 48, height = 72)
        val server = LoopbackServer(bytes)
        var savedUri: String? = null
        try {
            val files = WallpaperFiles(context)
            savedUri = files.saveToGallery(
                wallpaper = Wallpaper(
                    id = "download-3",
                    title = "Gallery test",
                    category = "Test",
                    imageUrl = server.url(),
                ),
                onProgress = { _, _ -> },
            )

            val uri = savedUri.toUri()
            val stored = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            assertTrue(stored!!.contentEquals(bytes))

            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.Images.Media.RELATIVE_PATH),
                null,
                null,
                null,
            )?.use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(
                    "${Environment.DIRECTORY_PICTURES}/DannX",
                    cursor.getString(0),
                )
            }
        } finally {
            savedUri?.let { runCatching { context.contentResolver.delete(it.toUri(), null, null) } }
            server.stop()
        }
    }

    private fun pngBytes(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(30, 60, 120))
        canvas.drawRect(
            0f,
            0f,
            width / 2f,
            height.toFloat(),
            Paint().apply { color = Color.rgb(210, 80, 60) },
        )
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        bitmap.recycle()
        return output.toByteArray()
    }

    /**
     * Servidor HTTP mínimo en loopback: responde una vez y se apaga.
     * Mismo patrón que el servidor del test de aplicar fondos.
     */
    private class LoopbackServer(
        private val bytes: ByteArray,
        private val contentType: String = "image/png",
    ) {
        private val socket = ServerSocket(
            0,
            1,
            InetAddress.getByName("127.0.0.1"),
        )
        private val worker = thread(name = "download-test-server") {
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
            }.onFailure { Log.w("WallpaperDownloadTest", "Servidor de prueba", it) }
        }

        fun url(): String = "http://127.0.0.1:${socket.localPort}/wall.png"

        fun stop() {
            runCatching { socket.close() }
            worker.join(2_000)
        }
    }
}
