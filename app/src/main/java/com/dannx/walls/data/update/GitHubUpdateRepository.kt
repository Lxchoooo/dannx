package com.dannx.walls.data.update

import android.content.Context
import com.dannx.walls.data.WallsApi
import com.dannx.walls.data.readCappedString
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale

/**
 * Consulta la API pública de GitHub y descarga el APK de la última release.
 * La lista se ordena por la versión del tag, no por la fecha de publicación,
 * para que la release rodante o una release vieja no oculten una versión nueva.
 */
class GitHubUpdateRepository(
    private val context: Context,
    private val client: OkHttpClient = WallsApi.defaultClient(),
) : UpdateRepository {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    override suspend fun latestRelease(): ReleaseInfo = withContext(Dispatchers.IO) {
        try {
            val body = requestText(
                url = "$REPO_URL/releases?per_page=30",
                accept = "application/vnd.github+json",
            )
            val releases = json.decodeFromString<List<GitHubReleaseDto>>(body)
            val candidates = releases
                .asSequence()
                .filterNot { it.draft || it.prerelease }
                .mapNotNull { release ->
                    AppVersion.parse(release.tagName)?.let { version -> version to release }
                }
                .sortedByDescending { it.first }
                .toList()
            if (candidates.isEmpty()) throw UpdateError.NoRelease

            // Solo la versión más alta puede ser "la última": si le faltan los
            // assets se informa el error en vez de ofrecer una release vieja
            // como si fuera la actual.
            val (version, release) = candidates.first()
            val apk = release.assets.firstOrNull { it.name == APK_NAME }
                ?: throw UpdateError.MissingAsset(APK_NAME)
            val checksum = release.assets.firstOrNull { it.name == CHECKSUM_NAME }
                ?: throw UpdateError.MissingAsset(CHECKSUM_NAME)
            // Opcional a propósito: las releases anteriores a la 1.9.6 no
            // traen el código y tienen que seguir funcionando.
            val versionAsset = release.assets.firstOrNull { it.name == VERSION_ASSET_NAME }
            ReleaseInfo(
                version = version.raw,
                versionCode = fetchVersionCode(versionAsset?.downloadUrl),
                tagName = release.tagName,
                notes = release.body.orEmpty(),
                apkUrl = apk.downloadUrl,
                checksumUrl = checksum.downloadUrl,
                htmlUrl = release.htmlUrl.orEmpty(),
                publishedAt = release.publishedAt.orEmpty(),
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: UpdateError) {
            throw error
        } catch (error: Exception) {
            throw UpdateError.Network(error.message.orEmpty())
        }
    }

    override suspend fun downloadVerified(
        release: ReleaseInfo,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, UPDATES_FOLDER).apply { mkdirs() }
        val safeVersion = release.version.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(folder, "DannX-$safeVersion.apk")
        val temporary = try {
            File.createTempFile("${target.name}.", ".part", folder)
        } catch (error: Exception) {
            throw UpdateError.Download(error.message.orEmpty())
        }
        // Cada descarga tiene su propio temporal: nunca se toca el .part de
        // otra en curso. Los APK finales viejos se limpian siempre; los .part
        // solo cuando quedaron abandonados (una descarga cancelada o muerta).
        staleUpdateFilesToDelete(
            files = folder.listFiles().orEmpty().toList(),
            target = target,
            now = System.currentTimeMillis(),
        ).forEach { it.delete() }

        try {
            val expected = fetchChecksum(release.checksumUrl)
            val request = Request.Builder()
                .url(release.apkUrl)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw UpdateError.Download("HTTP ${response.code}")
                }
                val body = response.body
                    ?: throw UpdateError.Download("Respuesta vacía")
                val total = body.contentLength()
                if (total > MAX_APK_BYTES) {
                    throw UpdateError.Download("La actualización supera el tamaño máximo permitido.")
                }
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                body.byteStream().use { input ->
                    temporary.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            if (downloaded > MAX_APK_BYTES) {
                                throw UpdateError.Download(
                                    "La actualización supera el tamaño máximo permitido.",
                                )
                            }
                            onProgress(downloaded, total)
                        }
                    }
                }
                if (total > 0 && downloaded != total) {
                    throw UpdateError.Download("Descarga incompleta")
                }
                val actual = digest.digest()
                    .joinToString("") { String.format(Locale.ROOT, "%02x", it.toInt() and 0xff) }
                if (!actual.equals(expected, ignoreCase = true)) {
                    throw UpdateError.Checksum
                }
                if (!temporary.renameTo(target)) {
                    temporary.copyTo(target, overwrite = true)
                    temporary.delete()
                }
                target
            }
        } catch (error: CancellationException) {
            temporary.delete()
            throw error
        } catch (error: UpdateError) {
            temporary.delete()
            throw error
        } catch (error: Exception) {
            temporary.delete()
            throw UpdateError.Download(error.message.orEmpty())
        }
    }

    /**
     * Código de versión publicado con la release. Se lee de un asset aparte
     * porque el listado de releases solo expone el nombre del tag. Si falta o
     * viene mal, la comparación queda solo por nombre, como antes.
     */
    private fun fetchVersionCode(url: String?): Int? {
        if (url.isNullOrBlank()) return null
        return try {
            val body = requestText(url, accept = "application/json")
            json.decodeFromString<VersionAssetDto>(body).versionCode
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            null
        }
    }

    private fun fetchChecksum(url: String): String {
        val text = requestText(
            url = url,
            accept = "text/plain",
            notFound = UpdateError.MissingAsset(CHECKSUM_NAME),
        )
        val hash = text.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
        if (!HASH_PATTERN.matches(hash)) {
            throw UpdateError.MissingAsset(CHECKSUM_NAME)
        }
        return hash
    }

    private fun requestText(
        url: String,
        accept: String,
        notFound: UpdateError = UpdateError.NoRelease,
    ): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", accept)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        return client.newCall(request).execute().use { response ->
            val body = response.body?.readCappedString().orEmpty()
            if (!response.isSuccessful) {
                if (response.code == 404) throw notFound
                throw UpdateError.Network("HTTP ${response.code}")
            }
            body
        }
    }

    @Serializable
    private data class GitHubReleaseDto(
        @SerialName("tag_name") val tagName: String = "",
        val body: String? = null,
        @SerialName("html_url") val htmlUrl: String? = null,
        @SerialName("published_at") val publishedAt: String? = null,
        val draft: Boolean = false,
        val prerelease: Boolean = false,
        val assets: List<GitHubAssetDto> = emptyList(),
    )

    @Serializable
    private data class GitHubAssetDto(
        val name: String = "",
        @SerialName("browser_download_url") val downloadUrl: String = "",
    )

    /** Contenido de `DannX.version.json`, publicado desde la 1.9.6. */
    @Serializable
    private data class VersionAssetDto(
        val versionCode: Int? = null,
    )

    private companion object {
        const val REPO_URL = "https://api.github.com/repos/Lxchoooo/dannx"
        const val APK_NAME = "DannX.apk"
        const val CHECKSUM_NAME = "DannX.apk.sha256"
        const val VERSION_ASSET_NAME = "DannX.version.json"
        const val UPDATES_FOLDER = "updates"
        const val USER_AGENT = "DannX-Android"
        val HASH_PATTERN = Regex("^[a-fA-F0-9]{64}$")

        /** Tope de la descarga de actualización (el APK real pesa ~5 MB). */
        const val MAX_APK_BYTES = 128L * 1024 * 1024
    }
}

/** Un .part más viejo que esto se considera una descarga abandonada. */
internal const val STALE_UPDATE_PART_MS = 60L * 60 * 1000

/**
 * Archivos de la carpeta de actualizaciones que se pueden borrar antes de
 * descargar: APK finales de otras versiones y temporales `.part` abandonados.
 * Un `.part` reciente puede ser otra descarga en curso y se conserva.
 */
internal fun staleUpdateFilesToDelete(
    files: List<File>,
    target: File,
    now: Long,
    stalePartMs: Long = STALE_UPDATE_PART_MS,
): List<File> = files.filter { file ->
    file != target &&
        file.isFile &&
        (
            !file.name.endsWith(".part") ||
                file.lastModified() < now - stalePartMs
            )
}
