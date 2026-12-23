package com.dannx.walls.data.update

import java.io.File
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GitHubUpdateRepositoryTest {
    private val folder
        get() = File(RuntimeEnvironment.getApplication().cacheDir, "updates")

    @Before
    fun cleanFolder() {
        folder.deleteRecursively()
        folder.mkdirs()
    }

    @After
    fun removeFolder() {
        folder.deleteRecursively()
    }

    @Test
    fun `download uses a private temp file and preserves other active downloads`() = runBlocking {
        val payload = "nuevo-apk".toByteArray()
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(payload)
            .joinToString("") { String.format(Locale.ROOT, "%02x", it.toInt() and 0xff) }
        val otherPart = File(folder, "DannX-other.apk.123.part").apply {
            writeText("descarga en curso")
        }
        val stalePart = File(folder, "DannX-abandoned.apk.456.part").apply {
            writeText("descarga vieja")
            setLastModified(System.currentTimeMillis() - 2 * STALE_UPDATE_PART_MS)
        }
        val previousApk = File(folder, "DannX-old.apk").apply { writeText("viejo") }
        val client = client { request ->
            when {
                request.url.toString().endsWith(".sha256") -> response(
                    "$hash  DannX.apk",
                    "text/plain",
                )
                request.url.toString().endsWith("DannX.apk") -> response(
                    payload,
                    "application/octet-stream",
                )
                else -> response("{}", "application/json", 404)
            }
        }
        val repository = GitHubUpdateRepository(RuntimeEnvironment.getApplication(), client)
        val release = ReleaseInfo(
            version = "2.0.0",
            tagName = "v2.0.0",
            notes = "",
            apkUrl = "https://example.test/download/DannX.apk",
            checksumUrl = "https://example.test/download/DannX.apk.sha256",
            htmlUrl = "",
            publishedAt = "",
        )

        val downloaded = repository.downloadVerified(release) { _, _ -> }

        assertEquals("DannX-2.0.0.apk", downloaded.name)
        assertArrayEquals(payload, downloaded.readBytes())
        assertTrue(otherPart.exists())
        assertFalse(stalePart.exists())
        assertFalse(previousApk.exists())
        assertEquals(
            setOf(downloaded.name, otherPart.name),
            folder.listFiles().orEmpty().map { it.name }.toSet(),
        )
    }

    @Test
    fun `stale part files are selected for cleanup while fresh ones are kept`() {
        val now = 10_000_000L
        val target = File(folder, "DannX-2.0.0.apk")
        val fresh = File(folder, "DannX-fresh.apk.1.part").apply {
            writeText("en curso")
            setLastModified(now - 1_000L)
        }
        val stale = File(folder, "DannX-stale.apk.2.part").apply {
            writeText("abandonada")
            setLastModified(now - STALE_UPDATE_PART_MS - 1L)
        }
        val oldApk = File(folder, "DannX-old.apk").apply { writeText("viejo") }

        val toDelete = staleUpdateFilesToDelete(
            files = listOf(fresh, stale, oldApk, target),
            target = target,
            now = now,
        )

        assertEquals(setOf(stale, oldApk), toDelete.toSet())
    }

    @Test
    fun `a failed checksum removes only its own temporary file`() = runBlocking {
        val otherPart = File(folder, "DannX-other.apk.456.part").apply {
            writeText("descarga en curso")
        }
        val client = client { request ->
            when {
                request.url.toString().endsWith(".sha256") -> response(
                    "0".repeat(64) + "  DannX.apk",
                    "text/plain",
                )
                request.url.toString().endsWith("DannX.apk") -> response(
                    "contenido".toByteArray(),
                    "application/octet-stream",
                )
                else -> response("{}", "application/json", 404)
            }
        }
        val repository = GitHubUpdateRepository(RuntimeEnvironment.getApplication(), client)
        val release = ReleaseInfo(
            version = "2.0.0",
            tagName = "v2.0.0",
            notes = "",
            apkUrl = "https://example.test/download/DannX.apk",
            checksumUrl = "https://example.test/download/DannX.apk.sha256",
            htmlUrl = "",
            publishedAt = "",
        )

        val result = runCatching { repository.downloadVerified(release) { _, _ -> } }

        assertTrue(result.exceptionOrNull() is UpdateError.Checksum)
        assertTrue(otherPart.exists())
        assertEquals(setOf(otherPart.name), folder.listFiles().orEmpty().map { it.name }.toSet())
    }

    private fun client(
        handler: (okhttp3.Request) -> Response,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain -> handler(chain.request()) }
        .build()

    private fun response(
        text: String,
        mediaType: String,
        code: Int = 200,
    ): Response = response(text.toByteArray(), mediaType, code)

    private fun response(
        bytes: ByteArray,
        mediaType: String,
        code: Int = 200,
    ): Response = Response.Builder()
        .request(okhttp3.Request.Builder().url("https://example.test/").build())
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message(if (code == 200) "OK" else "Error")
        .body(bytes.toResponseBody(mediaType.toMediaType()))
        .build()
}
