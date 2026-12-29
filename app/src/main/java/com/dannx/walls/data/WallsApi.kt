package com.dannx.walls.data

import android.content.Context
import android.util.Log
import com.dannx.walls.BuildConfig
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
        // Con sesión se leen también las colecciones privadas del usuario. Sin
        // sesión se mantiene la lectura pública anónima.
        val authenticated = prefs.accessToken != null
        val collections = if (authenticated) {
            getListAuthorized<CollectionDto>("collections?select=*&order=created_at.desc")
        } else {
            getList<CollectionDto>("collections?select=*&order=created_at.desc")
        }
        if (collections.isEmpty()) {
            return@withContext emptyList()
        }
        val items = if (authenticated) {
            getListAuthorized<CollectionItemDto>(
                "collection_items?select=*&order=position.asc,created_at.asc",
            )
        } else {
            getList<CollectionItemDto>(
                "collection_items?select=*&order=position.asc,created_at.asc",
            )
        }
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
            val authenticated = prefs.accessToken != null
            val encodedId = encodeQueryValue(collectionId)
            // La colección y sus fondos no dependen uno del otro: se piden en
            // paralelo para que el detalle no espere dos viajes en serie.
            val (collections, items) = coroutineScope {
                val collectionRows = async {
                    if (authenticated) {
                        getListAuthorized<CollectionDto>(
                            "collections?select=*&id=eq.$encodedId&limit=1",
                        )
                    } else {
                        getList<CollectionDto>(
                            "collections?select=*&id=eq.$encodedId&limit=1",
                        )
                    }
                }
                val itemRows = async {
                    if (authenticated) {
                        getListAuthorized<CollectionItemDto>(
                            "collection_items?select=*&collection_id=eq.$encodedId" +
                                "&order=position.asc,created_at.asc",
                        )
                    } else {
                        getList<CollectionItemDto>(
                            "collection_items?select=*&collection_id=eq.$encodedId" +
                                "&order=position.asc,created_at.asc",
                        )
                    }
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



    override suspend fun refreshSession(): AdminSession? =
        withContext(Dispatchers.IO) {
            sessionRefreshMutex.withLock {
                (refreshSessionOnce() as? RefreshOutcome.Renewed)?.session
            }
        }

    /**
     * Revoca la sesión en el servidor al cerrarla. Best-effort: un fallo de
     * red no debe impedir el cierre local, pero el token copiado deja de
     * valer en cuanto el servidor lo revoca.
     */
    override suspend fun revokeSession(accessToken: String?) {
        if (accessToken.isNullOrBlank() || !isConfigured) return
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("$baseUrl/auth/v1/logout")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $accessToken")
                    .post(ByteArray(0).toRequestBody(null))
                    .build()
                client.newCall(request).execute().use { it.close() }
            }
        }
    }

    private sealed interface RefreshOutcome {
        data class Renewed(val session: AdminSession) : RefreshOutcome

        /** El servidor rechazó el refresh token: la sesión murió. */
        data object Rejected : RefreshOutcome

        /** Fallo transitorio (red/servidor): la sesión guardada se conserva. */
        data class Transient(val error: DannXError) : RefreshOutcome
    }

    /**
     * Renueva el token solo si nadie lo renovó ya. Dos respuestas 401
     * simultáneas comparten una única rotación del refresh token.
     */
    private suspend fun renewSession(failedToken: String): RefreshOutcome =
        withContext(Dispatchers.IO) {
            sessionRefreshMutex.withLock {
                val current = prefs.accessToken
                if (current != null && current != failedToken) {
                    return@withLock RefreshOutcome.Renewed(
                        AdminSession(
                            email = prefs.adminEmail.orEmpty(),
                            token = current,
                            userId = prefs.userId.orEmpty(),
                        ),
                    )
                }
                refreshSessionOnce()
            }
        }

    private suspend fun refreshSessionOnce(): RefreshOutcome =
        withContext(Dispatchers.IO) {
            if (!isConfigured) return@withContext RefreshOutcome.Rejected
            val generation = prefs.sessionGeneration
            val refresh = prefs.refreshToken ?: return@withContext RefreshOutcome.Rejected
            try {
                val auth = authenticate(
                    path = "token?grant_type=refresh_token",
                    payload = json.encodeToString(RefreshRequest(refresh)),
                )
                // Si hubo un cierre de sesión durante la llamada, o la
                // cuenta cambió, no volver a guardar tokens: la sesión
                // que el usuario cerró no debe resucitar.
                if (prefs.sessionGeneration != generation || prefs.refreshToken != refresh) {
                    return@withContext RefreshOutcome.Rejected
                }
                val email = auth.user?.email ?: prefs.adminEmail ?: ""
                val id = auth.user?.id ?: prefs.userId.orEmpty()
                prefs.saveSession(email, auth.accessToken, auth.refreshToken, id)
                RefreshOutcome.Renewed(AdminSession(email, auth.accessToken, id))
            } catch (error: CancellationException) {
                throw error
            } catch (error: DannXError) {
                // Un rechazo del refresh token puede llegar como 400/401/403.
                // Los errores de red o del servidor no borran la sesión.
                if (error is DannXError.Offline || error is DannXError.Server) {
                    RefreshOutcome.Transient(error)
                } else {
                    // Otra sesión pudo guardarse mientras esta petición viajaba:
                    // solo se descarta si sigue siendo exactamente la rechazada.
                    if (prefs.sessionGeneration == generation && prefs.refreshToken == refresh) {
                        prefs.clearSession()
                    }
                    RefreshOutcome.Rejected
                }
            } catch (error: Exception) {
                RefreshOutcome.Transient(
                    DannXError.Offline(error.message.orEmpty()),
                )
            }
        }



    /**
     * Fondo del día: conteo exacto de vivos con `Prefer: count=exact` y la
     * posición pedida sobre el listado por id ascendente, filtrando siempre
     * papelera y archivados. Si cambia
     * el total entre el conteo y la lectura, se reajusta la posición una sola
     * vez; cualquier problema hace ocultar la tarjeta en silencio.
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




















    override suspend fun updateCollection(
        id: String,
        name: String,
        description: String,
        isPublic: Boolean,
    ): WallpaperCollection = withContext(Dispatchers.IO) {
        ensureConfigured()
        val body = executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url("$baseUrl/rest/v1/collections?id=eq.${encodeQueryValue(id)}")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
                    .header("Prefer", "return=representation")
                    .patch(
                        json.encodeToString(
                            CollectionUpdate(
                                name = name.trim().take(60),
                                description = description.trim(),
                                isPublic = isPublic,
                            ),
                        ).toRequestBody(JSON_MEDIA),
                    )
                    .build()
            },
        )
        json.decodeFromString<List<CollectionDto>>(body).firstOrNull()
            ?.toCollection(emptyList())
            ?: throw DannXError.Parse("El servidor no devolvió la colección actualizada.")
    }

    override suspend fun reorderCollection(
        collectionId: String,
        wallpaperIds: List<String>,
    ) {
        if (!isConfigured) return
        withContext(Dispatchers.IO) {
            val selected = wallpaperIds
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            if (selected.isEmpty()) return@withContext
            try {
                callRpc(
                    "reorder_collection",
                    json.encodeToString(
                        ReorderCollectionPayload(
                            collectionId = collectionId,
                            wallpaperIds = selected,
                        ),
                    ),
                )
            } catch (error: DannXError) {
                if (!error.isMissingRpc()) throw error
                reorderCollectionSequential(collectionId, selected)
            }
        }
    }

    /**
     * Compatibilidad cuando la RPC de orden todavía no está aplicada.
     */
    private suspend fun reorderCollectionSequential(
        collectionId: String,
        wallpaperIds: List<String>,
    ) {
        wallpaperIds.forEachIndexed { index, wallpaperId ->
            executeAuthorized(
                build = { token ->
                    Request.Builder()
                        .url(
                            "$baseUrl/rest/v1/collection_items" +
                                "?collection_id=eq.${encodeQueryValue(collectionId)}" +
                                "&wallpaper_id=eq.${encodeQueryValue(wallpaperId)}",
                        )
                        .header("apikey", anonKey)
                        .header("Authorization", "Bearer $token")
                        .header("Prefer", "return=minimal")
                        .patch(
                            json.encodeToString(PositionUpdate(index))
                                .toRequestBody(JSON_MEDIA),
                        )
                        .build()
                },
            )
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






    override suspend fun createCollection(
        name: String,
        description: String,
        isPublic: Boolean,
    ): WallpaperCollection = withContext(Dispatchers.IO) {
        ensureConfigured()
        val token = requireToken()
        val payload = NewCollection(
            name = name.trim(),
            description = description.trim(),
            ownerName = prefs.adminEmail?.substringBefore('@') ?: "DannX",
            isPublic = isPublic,
        )
        val body = executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url("$baseUrl/rest/v1/collections")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
                    .header("Prefer", "return=representation")
                    .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA))
                    .build()
            },
        )
        json.decodeFromString<List<CollectionDto>>(body).firstOrNull()
            ?.toCollection(emptyList())
            ?: throw DannXError.Parse("El servidor no devolvió la colección creada.")
    }

    override suspend fun addToCollection(collectionId: String, wallpaperId: String) {
        if (!isConfigured) return
        withContext(Dispatchers.IO) {
            insertCollectionItem(collectionId, wallpaperId)
        }
    }

    override suspend fun removeFromCollection(collectionId: String, wallpaperId: String) {
        if (!isConfigured) return
        withContext(Dispatchers.IO) {
            val token = requireToken()
            executeAuthorized(
                build = { token ->
                    Request.Builder()
                        .url(
                            "$baseUrl/rest/v1/collection_items" +
                                "?collection_id=eq.${encodeQueryValue(collectionId)}&wallpaper_id=eq.${encodeQueryValue(wallpaperId)}",
                        )
                        .header("apikey", anonKey)
                        .header("Authorization", "Bearer $token")
                        .delete()
                        .build()
                },
            )
        }
    }

    override suspend fun setCollectionWallpapers(
        collectionId: String,
        wallpaperIds: List<String>,
    ) {
        if (!isConfigured) return
        withContext(Dispatchers.IO) {
            val selected = wallpaperIds
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            val current = getListAuthorized<CollectionItemRef>(
                "collection_items?select=wallpaper_id&collection_id=eq.${encodeQueryValue(collectionId)}",
            ).map { it.wallpaperId }.toSet()
            val toAdd = selected.filterNot { it in current }
            val toRemove = current.filterNot { it in selected }

            if (toAdd.isNotEmpty()) {
                val start = current.size
                val payload = toAdd.mapIndexed { index, id ->
                    NewCollectionItem(
                        collectionId = collectionId,
                        wallpaperId = id,
                        position = start + index,
                    )
                }
                executeAuthorized(
                    build = { token ->
                        Request.Builder()
                            .url("$baseUrl/rest/v1/collection_items")
                            .header("apikey", anonKey)
                            .header("Authorization", "Bearer $token")
                            .header(
                                "Prefer",
                                "resolution=ignore-duplicates,return=minimal",
                            )
                            .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA))
                            .build()
                    },
                )
            }

            if (toRemove.isNotEmpty()) {
                executeAuthorized(
                    build = { token ->
                        Request.Builder()
                            .url(
                                "$baseUrl/rest/v1/collection_items" +
                                    "?collection_id=eq.${encodeQueryValue(collectionId)}" +
                                    "&wallpaper_id=in.${encodeQueryValue(postgrestInList(toRemove))}",
                            )
                            .header("apikey", anonKey)
                            .header("Authorization", "Bearer $token")
                            .delete()
                            .build()
                    },
                )
            }
        }
    }

    override suspend fun deleteCollection(id: String) {
        if (!isConfigured) return
        withContext(Dispatchers.IO) {
            val token = requireToken()
            executeAuthorized(
                build = { token ->
                    Request.Builder()
                        .url("$baseUrl/rest/v1/collections?id=eq.${encodeQueryValue(id)}")
                        .header("apikey", anonKey)
                        .header("Authorization", "Bearer $token")
                        .delete()
                        .build()
                },
            )
        }
    }



    private suspend fun callRpc(name: String, payload: String): String =
        executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url("$baseUrl/rest/v1/rpc/$name")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
                    .header("Prefer", "return=minimal")
                    .post(payload.toRequestBody(JSON_MEDIA))
                    .build()
            },
        )

    private fun DannXError.isMissingRpc(): Boolean = when (this) {
        is DannXError.Unexpected ->
            causeDetail.contains("PGRST202", ignoreCase = true) ||
                causeDetail.contains("Could not find the function", ignoreCase = true) ||
                causeDetail.contains("no existe la función", ignoreCase = true) ||
                causeDetail.contains("respondió 404", ignoreCase = true)
        else -> false
    }

    private fun defaultCategories(): List<WallpaperCategory> =
        DefaultCategories.mapIndexed { index, name ->
            WallpaperCategory(id = "demo-category-$index", name = name, position = index)
        }

    /**
     * Petición pública de lectura. No reintenta ante 401 porque no usa sesión.
     */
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

    /**
     * Lectura con el token del usuario. Renueva la sesión una vez si venció.
     */
    private suspend inline fun <reified T> getListAuthorized(path: String): List<T> {
        val body = executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url("$baseUrl/rest/v1/$path")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/json")
                    .get()
                    .build()
            },
        )
        return decodeList(body)
    }

    private inline fun <reified T> decodeList(body: String): List<T> =
        try {
            json.decodeFromString<List<T>>(body)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            throw DannXError.Parse(error.message.orEmpty())
        }

    private fun authenticate(path: String, payload: String): AuthResponse {
        val request = Request.Builder()
            .url("$baseUrl/auth/v1/$path")
            .header("apikey", anonKey)
            .post(payload.toRequestBody(JSON_MEDIA))
            .build()
        return client.newCall(request).execute().use { response ->
            val body = response.body?.readCappedString().orEmpty()
            if (!response.isSuccessful) {
                throw errorFor(response.code, body)
            }
            try {
                json.decodeFromString<AuthResponse>(body)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                throw DannXError.Parse(error.message.orEmpty())
            }
        }
    }

    /**
     * Ejecuta una petición autenticada. Si el servidor responde 401, renueva el
     * token una sola vez y reintenta; si vuelve a fallar, la sesión venció.
     */
    private suspend fun executeAuthorized(
        allowConflict: Boolean = false,
        build: (String) -> Request,
    ): String {
        val currentToken = prefs.accessToken ?: throw DannXError.SessionExpired
        val first = client.runRequest(build(currentToken))
        if (first.code != 401) {
            return first.readBody(allowConflict)
        }
        val renewed = renewSession(currentToken)
        val renewedSession = when (renewed) {
            is RefreshOutcome.Renewed -> renewed.session
            RefreshOutcome.Rejected -> {
                if (prefs.accessToken == currentToken) prefs.clearSession()
                throw DannXError.SessionExpired
            }
            // Fallo transitorio: la sesión guardada se conserva para el
            // próximo intento en vez de descartarla como si hubiera vencido.
            is RefreshOutcome.Transient -> throw renewed.error
        }
        val second = client.runRequest(build(renewedSession.token))
        if (second.code == 401) {
            if (prefs.accessToken == renewedSession.token) prefs.clearSession()
            throw DannXError.SessionExpired
        }
        return second.readBody(allowConflict)
    }










    private suspend fun insertCollectionItem(
        collectionId: String,
        wallpaperId: String,
    ) {
        val payload = NewCollectionItem(
            collectionId = collectionId,
            wallpaperId = wallpaperId,
        )
        executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url("$baseUrl/rest/v1/collection_items")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
                    .header("Prefer", "resolution=ignore-duplicates,return=minimal")
                    .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA))
                    .build()
            },
            allowConflict = true,
        )
    }

    private fun requireToken(): String =
        prefs.accessToken ?: throw DannXError.SessionExpired

    private fun ensureConfigured() {
        if (!isConfigured) {
            throw DannXError.Unexpected("Falta conectar el catálogo en la configuración del proyecto.")
        }
    }

    companion object {
        const val MAX_BYTES = 25L * 1024 * 1024
        private const val MAX_DETAIL_IDS = 100
        private const val IMAGE_DELETE_ATTEMPTS = 3
        private const val IMAGE_DELETE_RETRY_DELAY_MS = 800L

        // El refresh token es rotativo y la app comparte sesión entre la UI,
        // la rotación y los widgets. Esta exclusión debe cubrir todas las
        // instancias de WallsApi del proceso, no solo la que inició el intento.
        private val sessionRefreshMutex = Mutex()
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
