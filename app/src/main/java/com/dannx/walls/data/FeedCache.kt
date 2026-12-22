package com.dannx.walls.data

import android.content.Context
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Guarda en disco el último feed y las colecciones, para poder mostrar
 * contenido cuando no hay conexión.
 */
class FeedCache internal constructor(private val folder: File) : FeedCacheStore {
    constructor(context: Context) : this(context.cacheDir.resolve("feed-cache"))

    // La carpeta se crea Lazy dentro de IO: el FeedCache se construye en el
    // Factory del ViewModel, es decir, en el hilo principal durante el arranque.
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // Varias rutas (fusión del feed, detalle, relacionados, colecciones)
    // leen la misma caché en rápida sucesión. Guardar el último resultado
    // evita reabrir y decodificar el JSON completo en cada lectura; las
    // escrituras y el borrado mantienen la copia al día.
    private val memoryLock = Any()
    @Volatile private var memoryWallpapers: List<Wallpaper>? = null
    @Volatile private var memoryCollections: List<WallpaperCollection>? = null

    override suspend fun readWallpapers(): List<Wallpaper> = withContext(Dispatchers.IO) {
        memoryWallpapers?.let { return@withContext it }
        val file = folder.resolve(WALLPAPERS_FILE)
        val loaded = if (!file.exists()) {
            emptyList()
        } else {
            runCatching {
                json.decodeFromString<List<CachedWallpaper>>(file.readText())
                    .filter {
                        it.id.isNotBlank() && it.imageUrl.isNotBlank() &&
                            it.archivedAt.isBlank() && it.deletedAt.isBlank()
                    }
                    .map { it.toWallpaper() }
            }.getOrDefault(emptyList())
        }
        synchronized(memoryLock) {
            // Otra lectura pudo terminar primero: se comparte la misma lista.
            memoryWallpapers ?: loaded.also { memoryWallpapers = it }
        }
    }

    override suspend fun writeWallpapers(items: List<Wallpaper>) {
        withContext(Dispatchers.IO) {
            folder.mkdirs()
            runCatching {
                // Se descarta lo que una lectura también descartaría antes de
                // serializar: evita mapear dos veces y achica el archivo.
                val kept = items.take(MAX_WALLPAPERS).filter {
                    it.id.isNotBlank() && it.imageUrl.isNotBlank() &&
                        !it.isArchived && !it.isDeleted
                }
                val payload = kept.map { CachedWallpaper.from(it) }
                writeAtomically(folder.resolve(WALLPAPERS_FILE), json.encodeToString(payload))
                // Se guarda ya filtrado, igual que una lectura del disco, para
                // que la siguiente consulta no vuelva a parsear el archivo.
                synchronized(memoryLock) { memoryWallpapers = kept }
            }
        }
    }

    override suspend fun readCollections(): List<WallpaperCollection> = withContext(Dispatchers.IO) {
        memoryCollections?.let { return@withContext it }
        val file = folder.resolve(COLLECTIONS_FILE)
        val loaded = if (!file.exists()) {
            emptyList()
        } else {
            runCatching {
                json.decodeFromString<List<WallpaperCollection>>(file.readText())
            }.getOrDefault(emptyList())
        }
        synchronized(memoryLock) {
            memoryCollections ?: loaded.also { memoryCollections = it }
        }
    }

    override suspend fun writeCollections(items: List<WallpaperCollection>) {
        withContext(Dispatchers.IO) {
            folder.mkdirs()
            runCatching {
                val capped = items.take(MAX_COLLECTIONS)
                writeAtomically(
                    folder.resolve(COLLECTIONS_FILE),
                    json.encodeToString(capped),
                )
                synchronized(memoryLock) { memoryCollections = capped }
            }
        }
    }

    override suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) {
        runCatching {
            folder.walkTopDown()
                .filter { it.isFile }
                .sumOf { it.length() }
        }.getOrDefault(0L)
    }

    override suspend fun clear() {
        withContext(Dispatchers.IO) {
            runCatching {
                folder.deleteRecursively()
                folder.mkdirs()
            }
            synchronized(memoryLock) {
                memoryWallpapers = emptyList()
                memoryCollections = emptyList()
            }
        }
    }

    /**
     * Escribe primero en un archivo temporal y lo reemplaza de una vez, para
     * que un cierre a mitad de escritura no deje el caché corrupto. El nombre
     * temporal es único para que dos escrituras simultáneas no se pisen.
     */
    private fun writeAtomically(file: File, content: String) {
        val temp = File.createTempFile("${file.name}.", ".tmp", file.parentFile)
        try {
            temp.writeText(content)
            try {
                Files.move(
                    temp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: Exception) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            temp.delete()
        }
    }

    internal companion object {
        const val MAX_WALLPAPERS = 400
        const val MAX_COLLECTIONS = 100
        const val WALLPAPERS_FILE = "wallpapers.json"
        const val COLLECTIONS_FILE = "collections.json"
    }
}

@Serializable
internal data class CachedWallpaper(
    val id: String,
    val title: String,
    val category: String,
    val imageUrl: String,
    val thumbUrl: String = "",
    val author: String = "DannX",
    val width: Int = 0,
    val height: Int = 0,
    val featured: Boolean = false,
    val featuredPosition: Int = 0,
    val createdAt: String = "",
    val tags: List<String> = emptyList(),
    val categoryId: String? = null,
    val storagePath: String = "",
    val createdBy: String = "",
    val updatedAt: String = "",
    val archivedAt: String = "",
    val deletedAt: String = "",
    val placeholderColor: String = "",
) {
    fun toWallpaper(): Wallpaper = Wallpaper(
        id = id,
        title = title,
        category = category,
        imageUrl = imageUrl,
        thumbUrl = thumbUrl,
        author = author,
        width = width,
        height = height,
        featured = featured,
        featuredPosition = featuredPosition,
        createdAt = createdAt,
        tags = tags,
        categoryId = categoryId,
        storagePath = storagePath,
        createdBy = createdBy,
        updatedAt = updatedAt,
        archivedAt = archivedAt,
        deletedAt = deletedAt,
        placeholderColor = placeholderColor,
    )

    companion object {
        fun from(wallpaper: Wallpaper): CachedWallpaper = CachedWallpaper(
            id = wallpaper.id,
            title = wallpaper.title,
            category = wallpaper.category,
            imageUrl = wallpaper.imageUrl,
            thumbUrl = wallpaper.thumbUrl,
            author = wallpaper.author,
            width = wallpaper.width,
            height = wallpaper.height,
            featured = wallpaper.featured,
            featuredPosition = wallpaper.featuredPosition,
            createdAt = wallpaper.createdAt,
            tags = wallpaper.tags,
            categoryId = wallpaper.categoryId,
            storagePath = wallpaper.storagePath,
            createdBy = wallpaper.createdBy,
            updatedAt = wallpaper.updatedAt,
            archivedAt = wallpaper.archivedAt,
            deletedAt = wallpaper.deletedAt,
            placeholderColor = wallpaper.placeholderColor,
        )
    }
}
