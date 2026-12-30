package com.dannx.walls.data

import android.content.Context
import android.util.Log
import com.dannx.walls.BuildConfig
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class WallsApi(
    private val context: Context,
    private val prefs: Prefs,
    private val client: OkHttpClient = defaultClient(),
    private val retryPolicy: RetryPolicy = RetryPolicy(),
    baseUrlOverride: String? = null,
    anonKeyOverride: String? = null,
) : WallpapersRepository {
    private val baseUrl = (baseUrlOverride ?: BuildConfig.SUPABASE_URL).trim().trimEnd('/')
    private val anonKey = (anonKeyOverride ?: BuildConfig.SUPABASE_ANON_KEY).trim()
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        coerceInputValues = true
    }

    override val isConfigured: Boolean =
        baseUrl.startsWith("https://") && anonKey.isNotBlank()

    override suspend fun loadWallpapersPage(
        filter: WallpaperFilter,
    ): WallpaperPage = withContext(Dispatchers.IO) {
        val limit = filter.limit.coerceIn(1, 100)
        val offset = filter.offset.coerceAtLeast(0)
        if (!isConfigured) {
            val items = filterWallpapers(
                items = DemoWallpapers.items,
                query = filter.query,
                category = filter.category,
                tag = filter.tag,
                tags = filter.tags,
            ).filterNot { it.isArchived || it.isDeleted }
            val page = items.drop(offset).take(limit)
            return@withContext WallpaperPage(
                items = page,
                hasMore = offset + page.size < items.size,
                nextOffset = offset + page.size,
            )
        }
        retryPolicy.run {
            try {
                val rows = getList<WallpaperDto>(feedQuery(filter, limit, offset))
                val items = rows
                    // Se descarta en el DTO antes de construir el `Wallpaper`:
                    // las filas archivadas o borradas no llegan a mapearse.
                    .filter {
                        it.storagePath.isNotBlank() &&
                            it.archivedAt.isNullOrBlank() &&
                            it.deletedAt.isNullOrBlank()
                    }
                    .map { it.toWallpaper(baseUrl) }
                    .distinctBy { it.id }
                WallpaperPage(
                    items = items.take(limit),
                    hasMore = rows.size > limit,
                    // El offset avanza con las filas que devolvió el servidor,
                    // no con los fondos que sobreviven al filtro del cliente.
                    nextOffset = offset + rows.size.coerceAtMost(limit),
                )
            } catch (error: CancellationException) {
                // La cancelación no es un error del servidor: pasarla por
                // toDannXError la convertiría en Unexpected y el job cancelado
                // escribiría un error fantasma en el estado.
                throw error
            } catch (error: Throwable) {
                throw error.toDannXError()
            }
        }
    }


    override suspend fun loadCategories(): List<WallpaperCategory> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext defaultCategories()
        }
        getList<CategoryDto>("categories?select=*&order=position.asc,name.asc")
            .map { it.toCategory() }
    }

    override suspend fun loadSimilarWallpapers(
        wallpaperId: String,
        limit: Int,
    ): List<Wallpaper> = withContext(Dispatchers.IO) {
        if (!isConfigured || wallpaperId.isBlank()) return@withContext emptyList()
        val payload = json.encodeToString(
            SimilarWallpapersPayload(
                wallpaperId = wallpaperId,
                limit = limit.coerceIn(1, 12),
            ),
        )
        val request = Request.Builder()
            .url("$baseUrl/rest/v1/rpc/get_similar_wallpapers")
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $anonKey")
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .post(payload.toRequestBody(JSON_MEDIA))
            .build()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.readCappedString().orEmpty()
                if (!response.isSuccessful) {
                    throw errorFor(response.code, body)
                }
                decodeList<WallpaperDto>(body).map { it.toWallpaper(baseUrl) }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            throw error.toDannXError()
        }
    }

    override suspend fun loadCollections(): List<WallpaperCollection> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            // En la demo las colecciones de ejemplo se suman a las locales.
            return@withContext (prefs.localCollections() + DemoWallpapers.collections)
                .distinctBy { it.id }
        }
        val collections = getList<CollectionDto>("collections?select=*&order=created_at.desc")
        if (collections.isEmpty()) {
            return@withContext emptyList()
        }
        val items = getList<CollectionItemDto>(
            "collection_items?select=*&order=position.asc,created_at.asc",
        )
        val byCollection = items.groupBy { it.collectionId }
        collections.map { collection ->
            collection.toCollection(byCollection[collection.id].orEmpty())
        }
    }

    override suspend fun loadWallpapersByIds(ids: List<String>): List<Wallpaper> =
        withContext(Dispatchers.IO) {
            val clean = ids
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            if (clean.isEmpty()) return@withContext emptyList()
            if (!isConfigured) {
                val selected = clean.toSet()
                return@withContext DemoWallpapers.items.filter {
                    it.id in selected && !it.isArchived && !it.isDeleted
                }
            }
            retryPolicy.run {
                try {
                    clean.chunked(MAX_DETAIL_IDS)
                        .flatMap { chunk ->
                            getList<WallpaperDto>(
                                "wallpapers?select=*&id=in.${encodeQueryValue(postgrestInList(chunk))}" +
                                    "&limit=${chunk.size}",
                            )
                                .filter {
                                    it.storagePath.isNotBlank() &&
                                        it.archivedAt.isNullOrBlank() &&
                                        it.deletedAt.isNullOrBlank()
                                }
                                .map { it.toWallpaper(baseUrl) }
                        }
                        .distinctBy { it.id }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    throw error.toDannXError()
                }
            }
        }

    override suspend fun loadCollection(id: String): WallpaperCollection? =
        withContext(Dispatchers.IO) {
            val collectionId = id.trim()
            if (collectionId.isBlank()) return@withContext null
            if (!isConfigured) {
                return@withContext (prefs.localCollections() + DemoWallpapers.collections)
                    .firstOrNull { it.id == collectionId }
            }
            val encodedId = encodeQueryValue(collectionId)
            // La colección y sus fondos no dependen uno del otro: se piden en
            // paralelo para que el detalle no espere dos viajes en serie.
            val (collections, items) = coroutineScope {
                val collectionRows = async {
                    getList<CollectionDto>(
                        "collections?select=*&id=eq.$encodedId&limit=1",
                    )
                }
                val itemRows = async {
                    getList<CollectionItemDto>(
                        "collection_items?select=*&collection_id=eq.$encodedId" +
                            "&order=position.asc,created_at.asc",
                    )
                }
                collectionRows.await() to itemRows.await()
            }
            val collection = collections.firstOrNull() ?: return@withContext null
            collection.toCollection(items)
        }

    override suspend fun loadAppSettings(): AppSettings = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext AppSettings()
        }
        getList<AppSettingDto>("app_settings?select=key,value").toAppSettings()
    }

    /**
     * Fondo del día: conteo exacto de vivos con `Prefer: count=exact` y la
     * posición pedida sobre el listado por id ascendente, filtrando siempre
     * papelera y archivados. Si cambia el total entre el conteo y la lectura,
     * se reajusta la posición una sola vez; cualquier problema hace ocultar la
     * tarjeta en silencio.
     */
    override suspend fun loadDailyWallpaper(positionSeed: Long): Wallpaper? =
        withContext(Dispatchers.IO) {
            if (!isConfigured) {
                val items = DemoWallpapers.items.filter { !it.isArchived && !it.isDeleted }
                if (items.isEmpty()) return@withContext null
                return@withContext items[dailyIndex(positionSeed, items.size)]
            }
            try {
                val total = dailyCount() ?: return@withContext null
                if (total <= 0) return@withContext null
                val first = dailyWallpaperAt(dailyIndex(positionSeed, total))
                if (first != null) return@withContext first
                // El total ya no es el del conteo: una sola vez se vuelve a
                // contar y se vuelve a pedir la posición.
                val fresh = dailyCount() ?: return@withContext null
                if (fresh <= 0) return@withContext null
                dailyWallpaperAt(dailyIndex(positionSeed, fresh))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                null
            }
        }

    /** Cantidad exacta de wallpapers vivos; null si la lectura falla. */
    private fun dailyCount(): Int? {
        val request = Request.Builder()
            .url("$baseUrl/rest/v1/wallpapers?select=id&deleted_at=is.null&archived_at=is.null")
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $anonKey")
            .header("Accept", "application/json")
            .header("Prefer", "count=exact")
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val range = response.header("Content-Range") ?: return@use null
            range.substringAfterLast('/').toIntOrNull()
        }
    }

    /** El wallpaper vivo en esa posición del listado por id ascendente. */
    private fun dailyWallpaperAt(offset: Int): Wallpaper? {
        val path = "wallpapers?select=*&deleted_at=is.null&archived_at=is.null" +
            "&order=id.asc&limit=1&offset=$offset"
        val request = Request.Builder()
            .url("$baseUrl/rest/v1/$path")
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $anonKey")
            .header("Accept", "application/json")
            .build()
        return client.newCall(request).execute().use { response ->
            val body = response.body?.readCappedString().orEmpty()
            if (!response.isSuccessful) return@use null
            val items = runCatching { decodeList<WallpaperDto>(body) }.getOrNull() ?: return@use null
            items.firstOrNull()?.toWallpaper(baseUrl)?.takeIf { it.storagePath.isNotBlank() }
        }
    }

    /**
     * Reglas etiqueta→categoría. Es información auxiliar: si la migración
     * todavía no está aplicada o la lectura falla, la app sigue sin reglas en
     * lugar de romper el feed.
     */
    override suspend fun loadTagCategories(): List<TagCategory> =
        withContext(Dispatchers.IO) {
            if (!isConfigured) return@withContext emptyList()
            try {
                getList<TagCategoryDto>(
                    "tag_categories?select=tag,display_tag,category_id,categories(name)",
                ).map { it.toTagCategory() }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("DannX", "No se pudieron leer las reglas de etiquetas", error)
                emptyList()
            }
        }

    private fun defaultCategories(): List<WallpaperCategory> =
        DefaultCategories.mapIndexed { index, name ->
            WallpaperCategory(id = "demo-category-$index", name = name, position = index)
        }

    /** Petición pública de lectura con la anon key. */
    private inline fun <reified T> getList(path: String): List<T> {
        val request = Request.Builder()
            .url("$baseUrl/rest/v1/$path")
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $anonKey")
            .header("Accept", "application/json")
            .build()
        return client.newCall(request).execute().use { response ->
            val body = response.body?.readCappedString().orEmpty()
            if (!response.isSuccessful) {
                throw errorFor(response.code, body)
            }
            decodeList(body)
        }
    }

    private inline fun <reified T> decodeList(body: String): List<T> =
        try {
            json.decodeFromString<List<T>>(body)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            throw DannXError.Parse(error.message.orEmpty())
        }

    companion object {
        const val MAX_BYTES = 25L * 1024 * 1024
        private const val MAX_DETAIL_IDS = 100
        val JSON_MEDIA: MediaType = "application/json".toMediaType()

        /**
         * Cliente base compartido. Una sola pool de conexiones para la API, las
         * descargas y la comprobación de actualizaciones, así se reutiliza el
         * TLS con el mismo host en vez de abrir uno por instancia. Quien necesita
         * otros tiempos de espera hace `newBuilder()`, que conserva la pool.
         */
        private val sharedClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        fun defaultClient(): OkHttpClient = sharedClient
    }
}

/**
 * Posición del fondo del día dentro de una lista de [size] elementos.
 * [Math.floorMod] evita índices negativos si la fecha del equipo es anterior a
 * 1970 (o el seed llega negativo desde el widget).
 */
internal fun dailyIndex(seed: Long, size: Int): Int =
    Math.floorMod(seed, size.toLong()).toInt()
