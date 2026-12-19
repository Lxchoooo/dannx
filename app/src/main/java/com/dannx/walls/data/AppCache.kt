package com.dannx.walls.data

import android.content.Context
import coil3.annotation.ExperimentalCoilApi
import coil3.SingletonImageLoader
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Espacio que ocupan la caché del feed y la de las imágenes. */
interface AppCacheStore {
    suspend fun sizeBytes(): Long

    suspend fun clear()
}

/** Nombres de las carpetas propias dentro de `cacheDir`. */
internal const val EDITOR_CACHE_FOLDER = "editor"
internal const val SHARED_CACHE_FOLDER = "shared"
internal const val UPLOADS_CACHE_FOLDER = "uploads"
internal const val WALLPAPER_TMP_FOLDER = "wallpaper-tmp"

/** Suma y borra las cachés que administra la app. */
class AppCache(
    private val feedCache: FeedCacheStore,
    private val imageCache: ImageCacheStore,
    private val extraCaches: List<ImageCacheStore> = emptyList(),
) : AppCacheStore {
    override suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) {
        var total = feedCache.sizeBytes() + imageCache.sizeBytes()
        extraCaches.forEach { total += it.sizeBytes() }
        total
    }

    override suspend fun clear() = withContext(Dispatchers.IO) {
        feedCache.clear()
        imageCache.clear()
        extraCaches.forEach { it.clear() }
    }
}

/** Tamaño y borrado de la caché en disco de imágenes. */
interface ImageCacheStore {
    suspend fun sizeBytes(): Long

    suspend fun clear()
}

@OptIn(ExperimentalCoilApi::class)
class CoilImageCache(private val context: Context) : ImageCacheStore {
    override suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) {
        runCatching { SingletonImageLoader.get(context).diskCache?.size ?: 0L }.getOrDefault(0L)
    }

    override suspend fun clear() {
        withContext(Dispatchers.IO) {
            runCatching { SingletonImageLoader.get(context).diskCache?.clear() }
        }
    }
}

/**
 * Carpeta de caché propia de la app (originales del editor, copias para
 * compartir). No pasa por Coil, pero también ocupa espacio en disco, así que
 * cuenta y se borra desde Ajustes.
 */
class FolderCache(private val folder: File) : ImageCacheStore {
    override suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) {
        runCatching {
            if (!folder.exists()) {
                0L
            } else {
                folder.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            }
        }.getOrDefault(0L)
    }

    override suspend fun clear() {
        withContext(Dispatchers.IO) {
            runCatching { folder.deleteRecursively() }
        }
    }
}

/** Implementación vacía para tests. */
object EmptyAppCache : AppCacheStore {
    override suspend fun sizeBytes(): Long = 0L

    override suspend fun clear() = Unit
}
