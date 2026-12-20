package com.dannx.walls.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.dannx.walls.BuildConfig
import java.time.Instant
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody

class WallsApi(
    private val context: Context,
    private val prefs: Prefs,
    private val client: OkHttpClient = defaultClient(),
    private val retryPolicy: RetryPolicy = RetryPolicy(),
) : WallpapersRepository {
    private val baseUrl = BuildConfig.SUPABASE_URL.trim().trimEnd('/')
    private val anonKey = BuildConfig.SUPABASE_ANON_KEY.trim()
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        coerceInputValues = true
    }
    private val refreshMutex = Mutex()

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

    override suspend fun loadAdminWallpapers(): List<Wallpaper> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext DemoWallpapers.items
        }
        retryPolicy.run { attempt ->
            try {
                adminWallpaperDtos()
                    .filter { it.storagePath.isNotBlank() }
                    .map { it.toWallpaper(baseUrl) }
            } catch (error: CancellationException) {
                // adminWallpaperDtos renueva el token y ahí se puede suspender:
                // sin esta guarda la cancelación se vuelve DannXError y el
                // studioJob cancelado resetea studioBusy de la carga nueva.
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
                .take(MAX_DETAIL_IDS)
            if (clean.isEmpty()) return@withContext emptyList()
            if (!isConfigured) {
                val selected = clean.toSet()
                return@withContext DemoWallpapers.items.filter {
                    it.id in selected && !it.isArchived && !it.isDeleted
                }
            }
            retryPolicy.run {
                try {
                    val idFilter = clean.joinToString(",") { encodeQueryValue(it) }
                    getList<WallpaperDto>(
                        "wallpapers?select=*&id=in.($idFilter)&limit=${clean.size}",
                    )
                        .filter {
                            it.storagePath.isNotBlank() &&
                                it.archivedAt.isNullOrBlank() &&
                                it.deletedAt.isNullOrBlank()
                        }
                        .map { it.toWallpaper(baseUrl) }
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

    override suspend fun saveAppSettings(settings: AppSettings): AppSettings =
        withContext(Dispatchers.IO) {
            ensureConfigured()
            val clean = settings.normalized()
            val body = executeAuthorized(
                build = { token ->
                    Request.Builder()
                        .url("$baseUrl/rest/v1/app_settings?on_conflict=key")
                        .header("apikey", anonKey)
                        .header("Authorization", "Bearer $token")
                        .header(
                            "Prefer",
                            "resolution=merge-duplicates,return=representation",
                        )
                        .post(
                            json.encodeToString(clean.toAppSettingRows())
                                .toRequestBody(JSON_MEDIA),
                        )
                        .build()
                },
            )
            runCatching {
                json.decodeFromString<List<AppSettingDto>>(body).toAppSettings()
            }.getOrDefault(clean).normalized()
        }

    override suspend fun signIn(email: String, password: String): AdminSession =
        withContext(Dispatchers.IO) {
            ensureConfigured()
            val generation = prefs.sessionGeneration
            val auth = authenticate(
                path = "token?grant_type=password",
                payload = json.encodeToString(LoginRequest(email.trim(), password)),
            )
            // Si hubo un cierre de sesión mientras tanto, no resucitarla.
            if (prefs.sessionGeneration != generation) {
                throw DannXError.SessionExpired
            }
            val resolved = auth.user?.email ?: email.trim()
            prefs.saveSession(
                email = resolved,
                access = auth.accessToken,
                refresh = auth.refreshToken,
                id = auth.user?.id,
            )
            AdminSession(resolved, auth.accessToken, auth.user?.id.orEmpty())
        }

    override suspend fun refreshSession(): AdminSession? =
        withContext(Dispatchers.IO) {
            refreshMutex.withLock {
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
            refreshMutex.withLock {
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
                    prefs.clearSession()
                    RefreshOutcome.Rejected
                }
            } catch (error: Exception) {
                RefreshOutcome.Transient(
                    DannXError.Offline(error.message.orEmpty()),
                )
            }
        }

    /**
     * Sube una imagen normalizada: si el formato no está permitido (por ejemplo
     * HEIC) o pesa más de 25 MB, se convierte a JPEG antes de enviarla.
     */
    override suspend fun uploadWallpaper(
        uri: Uri,
        title: String,
        category: String,
        categoryId: String?,
        tags: List<String>,
        collectionId: String?,
    ): UploadOutcome = withContext(Dispatchers.IO) {
        ensureConfigured()
        // Falla antes de preparar la imagen si no hay sesión.
        requireToken()
        val prepared = prepareUploadImage(context, uri, MAX_BYTES)
        val fileName = "${sha256Hex(prepared.file)}.${prepared.extension}"
        try {
            // El nombre lleva el hash del contenido: si ya existe una ficha
            // viva con esa ruta, se devuelve sin volver a subir ni duplicar.
            findWallpaperByStoragePath(fileName)?.let { existing ->
                return@withContext UploadOutcome(
                    wallpaper = existing.toWallpaper(baseUrl),
                    warning = "El fondo ya está publicado.",
                    alreadyExists = true,
                )
            }
            val variants = runCatching {
                prepareWallpaperVariants(context, prepared.file)
            }.getOrNull()
            try {
                uploadObject(fileName, prepared)
                uploadVariants(fileName, variants)
                val author = prefs.adminEmail?.substringBefore('@') ?: "DannX"
                val created = try {
                    insertWallpaper(
                        wallpaper = NewWallpaper(
                            title = title.trim().ifBlank { "Sin título" }.take(120),
                            category = category.trim().take(40).ifBlank { "Abstracto" },
                            categoryId = categoryId,
                            storagePath = fileName,
                            author = author.take(60),
                            width = prepared.width,
                            height = prepared.height,
                            tags = tags.map { it.trim() }
                                .filter { it.isNotBlank() }
                                .distinct()
                                .take(12),
                        ),
                    )
                } catch (error: Throwable) {
                    // El archivo ya está arriba pero la ficha falló: se borra para
                    // no dejar basura en el almacenamiento.
                    runCatching { deleteObject(fileName) }
                    deleteVariantsQuietly(fileName)
                    throw if (error.message.orEmpty().contains("Could not find the table")) {
                        DannXError.Unexpected("Falta crear las tablas del catálogo.")
                    } else {
                        error
                    }
                }
                val warning = if (collectionId != null) {
                    try {
                        insertCollectionItem(collectionId, created.id)
                        null
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: DannXError.SessionExpired) {
                        // La ficha ya está publicada; se propaga para que la app
                        // vuelva a pedir sesión y no muestre un falso éxito.
                        throw error
                    } catch (error: Exception) {
                        "El fondo se publicó, pero no se pudo agregar a la colección."
                    }
                } else {
                    null
                }
                UploadOutcome(
                    wallpaper = created.toWallpaper(baseUrl),
                    warning = warning,
                )
            } finally {
                variants?.delete()
            }
        } finally {
            prepared.file.delete()
        }
    }

    override suspend fun updateWallpaper(
        wallpaperId: String,
        title: String,
        category: String,
        categoryId: String?,
        author: String,
        tags: List<String>,
        featured: Boolean,
        featuredPosition: Int,
    ): Wallpaper = withContext(Dispatchers.IO) {
        ensureConfigured()
        val body = executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url("$baseUrl/rest/v1/wallpapers?id=eq.${encodeQueryValue(wallpaperId)}")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
                    .header("Prefer", "return=representation")
                    .patch(
                        json.encodeToString(
                            WallpaperUpdate(
                                title = title.trim().ifBlank { "Sin título" }.take(120),
                                category = category.trim().take(40).ifBlank { "Abstracto" },
                                categoryId = categoryId,
                                author = author.trim().ifBlank { "DannX" }.take(60),
                                tags = cleanTags(tags),
                                featured = featured,
                                featuredPosition = featuredPosition.coerceAtLeast(0),
                            ),
                        ).toRequestBody(JSON_MEDIA),
                    )
                    .build()
            },
        )
        json.decodeFromString<List<WallpaperDto>>(body).firstOrNull()
            ?.toWallpaper(baseUrl)
            ?: throw DannXError.Parse("El servidor no devolvió el fondo actualizado.")
    }

    /**
     * Fondo del día: conteo exacto de vivos con `Prefer: count=exact` y la
     * posición pedida sobre el listado por id ascendente, filtrando siempre
     * papelera y archivados aunque haya sesión de administración. Si cambia
     * el total entre el conteo y la lectura, se reajusta la posición una sola
     * vez; cualquier problema hace ocultar la tarjeta en silencio.
     */
    override suspend fun loadDailyWallpaper(positionSeed: Long): Wallpaper? =
        withContext(Dispatchers.IO) {
            if (!isConfigured) {
                val items = DemoWallpapers.items.filter { !it.isArchived && !it.isDeleted }
                if (items.isEmpty()) return@withContext null
                return@withContext items[(positionSeed % items.size).toInt()]
            }
            try {
                val total = dailyCount() ?: return@withContext null
                if (total <= 0) return@withContext null
                val first = dailyWallpaperAt((positionSeed % total).toInt())
                if (first != null) return@withContext first
                // El total ya no es el del conteo: una sola vez se vuelve a
                // contar y se vuelve a pedir la posición.
                val fresh = dailyCount() ?: return@withContext null
                if (fresh <= 0) return@withContext null
                dailyWallpaperAt((positionSeed % fresh).toInt())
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

    override suspend fun reorderFeatured(ids: List<String>) = withContext(Dispatchers.IO) {
        ensureConfigured()
        val clean = ids.distinct()
        if (clean.isEmpty()) return@withContext
        try {
            callRpc(
                "reorder_featured",
                json.encodeToString(ReorderFeaturedPayload(clean)),
            )
        } catch (error: DannXError) {
            if (!error.isMissingRpc()) throw error
            reorderFeaturedSequential(clean)
        }
    }

    override suspend fun bulkSetFeatured(
        ids: List<String>,
        featured: Boolean,
    ) = withContext(Dispatchers.IO) {
        ensureConfigured()
        val clean = ids.distinct()
        if (clean.isEmpty()) return@withContext
        try {
            callRpc(
                "bulk_set_featured",
                json.encodeToString(BulkFeaturedPayload(clean, featured)),
            )
        } catch (error: DannXError) {
            if (!error.isMissingRpc()) throw error
            bulkSetFeaturedSequential(clean, featured)
        }
    }

    override suspend fun bulkSetArchived(
        ids: List<String>,
        archived: Boolean,
    ) = withContext(Dispatchers.IO) {
        ensureConfigured()
        val clean = ids.distinct()
        if (clean.isEmpty()) return@withContext
        try {
            callRpc(
                "bulk_set_archived",
                json.encodeToString(BulkArchivedPayload(clean, archived)),
            )
        } catch (error: DannXError) {
            if (!error.isMissingRpc()) throw error
            val payload = if (archived) {
                json.encodeToString(ArchivedPatch(Instant.now().toString()))
            } else {
                // explicitNulls = false omite null: el JSON se arma a mano.
                """{"archived_at":null}"""
            }
            patchWallpapers(clean, payload)
        }
    }

    override suspend fun bulkSetCategory(
        ids: List<String>,
        categoryId: String,
    ) = withContext(Dispatchers.IO) {
        ensureConfigured()
        val clean = ids.distinct()
        if (clean.isEmpty() || categoryId.isBlank()) return@withContext
        try {
            callRpc(
                "bulk_set_category",
                json.encodeToString(BulkCategoryPayload(clean, categoryId)),
            )
        } catch (error: DannXError) {
            if (!error.isMissingRpc()) throw error
            patchWallpapers(clean, json.encodeToString(CategoryPatch(categoryId)))
        }
    }

    override suspend fun softDeleteWallpapers(ids: List<String>) =
        withContext(Dispatchers.IO) {
            ensureConfigured()
            val clean = ids.distinct()
            if (clean.isEmpty()) return@withContext
            try {
                callRpc(
                    "soft_delete_wallpapers",
                    json.encodeToString(BulkIdsPayload(clean)),
                )
            } catch (error: DannXError) {
                if (!error.isMissingRpc()) throw error
                patchWallpapers(
                    clean,
                    json.encodeToString(
                        DeletedPatch(
                            deletedAt = Instant.now().toString(),
                            deletedBy = prefs.session()?.userId?.takeIf { it.isNotBlank() },
                        ),
                    ),
                )
            }
        }

    override suspend fun restoreWallpapers(ids: List<String>) =
        withContext(Dispatchers.IO) {
            ensureConfigured()
            val clean = ids.distinct()
            if (clean.isEmpty()) return@withContext
            try {
                callRpc(
                    "restore_wallpapers",
                    json.encodeToString(BulkIdsPayload(clean)),
                )
            } catch (error: DannXError) {
                if (!error.isMissingRpc()) throw error
                // explicitNulls = false omite null: el JSON se arma a mano.
                patchWallpapers(clean, """{"deleted_at":null,"deleted_by":null}""")
            }
        }

    private suspend fun reorderFeaturedSequential(ids: List<String>) {
        ids.forEachIndexed { index, wallpaperId ->
            patchWallpapers(
                listOf(wallpaperId),
                json.encodeToString(FeaturedPositionUpdate(index)),
            )
        }
    }

    private suspend fun bulkSetFeaturedSequential(
        ids: List<String>,
        featured: Boolean,
    ) {
        val selected = ids.toSet()
        val current = adminWallpaperDtos().filter { it.id in selected }
        var nextPosition = (current.filter { it.featured && it.deletedAt == null }
            .maxOfOrNull { it.featuredPosition } ?: -1) + 1
        current.forEach { dto ->
            val position = if (featured && !dto.featured) {
                nextPosition++
            } else {
                dto.featuredPosition
            }
            patchWallpapers(
                listOf(dto.id),
                json.encodeToString(FeaturedPatch(featured, position)),
            )
        }
    }

    private suspend fun patchWallpapers(ids: List<String>, payload: String) {
        val clean = ids.distinct()
        if (clean.isEmpty()) return
        executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url(
                        "$baseUrl/rest/v1/wallpapers?id=in.(" +
                            "${clean.joinToString(",") { encodeQueryValue(it) }})",
                    )
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
                    .header("Prefer", "return=minimal")
                    .patch(payload.toRequestBody(JSON_MEDIA))
                    .build()
            },
        )
    }

    override suspend fun replaceWallpaperImage(
        wallpaper: Wallpaper,
        uri: Uri,
    ): Wallpaper = withContext(Dispatchers.IO) {
        ensureConfigured()
        // Falla antes de preparar la imagen si no hay sesión.
        requireToken()
        val prepared = prepareUploadImage(context, uri, MAX_BYTES)
        val fileName = "${UUID.randomUUID()}.${prepared.extension}"
        val variants = runCatching { prepareWallpaperVariants(context, prepared.file) }.getOrNull()
        val oldPath = wallpaper.storagePath.ifBlank {
            wallpaper.imageUrl.substringAfter("/object/public/wallpapers/", "")
        }
        try {
            uploadObject(fileName, prepared)
            uploadVariants(fileName, variants)
            val body = executeAuthorized(
                build = { token ->
                    Request.Builder()
                        .url("$baseUrl/rest/v1/wallpapers?id=eq.${encodeQueryValue(wallpaper.id)}")
                        .header("apikey", anonKey)
                        .header("Authorization", "Bearer $token")
                        .header("Prefer", "return=representation")
                        .patch(
                            json.encodeToString(
                                WallpaperImageUpdate(
                                    storagePath = fileName,
                                    width = prepared.width,
                                    height = prepared.height,
                                ),
                            ).toRequestBody(JSON_MEDIA),
                        )
                        .build()
                },
            )
            val updated = json.decodeFromString<List<WallpaperDto>>(body)
                .firstOrNull()
                ?.toWallpaper(baseUrl)
                ?: throw DannXError.Parse("El servidor no confirmó la nueva imagen.")
            // La imagen anterior solo se borra cuando la ficha ya apunta a la
            // nueva. Si el PATCH no confirmó, la ficha sigue usando la vieja.
            if (oldPath.isNotBlank() && oldPath != fileName) {
                runCatching { deleteObject(oldPath) }
                deleteVariantsQuietly(oldPath)
            }
            updated
        } catch (error: Throwable) {
            runCatching { deleteObject(fileName) }
            deleteVariantsQuietly(fileName)
            throw error
        } finally {
            prepared.file.delete()
            variants?.delete()
        }
    }

    override suspend fun archiveWallpaper(wallpaperId: String, archived: Boolean) {
        if (!isConfigured) return
        withContext(Dispatchers.IO) {
            val payload = if (archived) {
                """{"archived_at":"${Instant.now()}"}"""
            } else {
                """{"archived_at":null}"""
            }
            executeAuthorized(
                build = { token ->
                    Request.Builder()
                        .url("$baseUrl/rest/v1/wallpapers?id=eq.${encodeQueryValue(wallpaperId)}")
                        .header("apikey", anonKey)
                        .header("Authorization", "Bearer $token")
                        .header("Prefer", "return=minimal")
                        .patch(payload.toRequestBody(JSON_MEDIA))
                        .build()
                },
            )
        }
    }

    override suspend fun deleteWallpaper(wallpaper: Wallpaper): Boolean = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext true
        executeAuthorized(
            build = { authToken ->
                Request.Builder()
                    .url("$baseUrl/rest/v1/wallpapers?id=eq.${encodeQueryValue(wallpaper.id)}")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $authToken")
                    .delete()
                    .build()
            },
        )
        val path = wallpaper.storagePath.ifBlank {
            wallpaper.imageUrl.substringAfter("/object/public/wallpapers/", "")
        }
        if (path.isBlank()) return@withContext true
        // El registro ya no existe: borrar la imagen es limpiar detrás. Hasta
        // 3 intentos y, si el archivo se resiste, false para poder avisar.
        // Cada intento pide el token actual por si la sesión se renovó.
        var deletedImage = false
        var lastError: Throwable? = null
        var attempt = 0
        while (attempt < IMAGE_DELETE_ATTEMPTS && !deletedImage) {
            try {
                // Falla temprano si la sesión se perdió entre intentos.
                requireToken()
                deleteObject(path)
                deletedImage = true
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                lastError = error
                when {
                    error.isAlreadyGone() -> deletedImage = true
                    // Un fallo sin vuelta atrás (permiso, sesión vencida) no
                    // mejora con otra espera igual.
                    !error.isRetryableForImageDelete() -> break
                    attempt < IMAGE_DELETE_ATTEMPTS - 1 ->
                        delay(IMAGE_DELETE_RETRY_DELAY_MS)
                    else -> Unit
                }
            }
            attempt++
        }
        if (!deletedImage) {
            lastError?.let { error ->
                Log.w(
                    "DannX",
                    "No se pudo borrar la imagen tras $IMAGE_DELETE_ATTEMPTS intentos",
                    error,
                )
            }
        } else {
            deleteVariantsQuietly(path)
        }
        deletedImage
    }

    /**
     * Un archivo que ya no existe cuenta como borrado: el objetivo era que no
     * quede en Storage, y efecto ya lo tiene.
     */
    private fun Throwable.isAlreadyGone(): Boolean =
        (this as? DannXError.Unexpected)?.message?.contains("404") == true

    /**
     * Solo los errores del catálogo consultan si valen un reintento; cualquier
     * otro imprevisto (una IOException puntual, un NPE del SDK) se reintenta:
     * dejar la imagen a medias es peor que esperar un poco más.
     */
    private fun Throwable.isRetryableForImageDelete(): Boolean =
        when (this) {
            is DannXError -> this.isRetryable()
            else -> true
        }

    override suspend fun createCategory(
        name: String,
        position: Int,
    ): WallpaperCategory = withContext(Dispatchers.IO) {
        ensureConfigured()
        val body = executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url("$baseUrl/rest/v1/categories")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
                    .header("Prefer", "return=representation")
                    .post(
                        json.encodeToString(
                            NewCategory(
                                name = name.trim().take(40),
                                position = position,
                            ),
                        ).toRequestBody(JSON_MEDIA),
                    )
                    .build()
            },
        )
        json.decodeFromString<List<CategoryDto>>(body).firstOrNull()
            ?.toCategory()
            ?: throw DannXError.Parse("El servidor no devolvió la categoría creada.")
    }

    override suspend fun updateCategory(
        id: String,
        name: String,
        position: Int,
    ): WallpaperCategory = withContext(Dispatchers.IO) {
        ensureConfigured()
        val cleanName = name.trim().take(40)
        try {
            callRpc(
                "update_category",
                json.encodeToString(
                    UpdateCategoryPayload(
                        id = id,
                        name = cleanName,
                        position = position,
                    ),
                ),
            )
            WallpaperCategory(id = id, name = cleanName, position = position)
        } catch (error: DannXError) {
            if (!error.isMissingRpc()) throw error
            updateCategorySequential(id, cleanName, position)
        }
    }

    /**
     * Compatibilidad mientras la migración del Estudio no esté aplicada. La
     * versión con función actualiza la categoría y deja que el trigger
     * sincronice el texto de los fondos en la misma transacción.
     */
    private suspend fun updateCategorySequential(
        id: String,
        name: String,
        position: Int,
    ): WallpaperCategory {
        val body = executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url("$baseUrl/rest/v1/categories?id=eq.${encodeQueryValue(id)}")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
                    .header("Prefer", "return=representation")
                    .patch(
                        json.encodeToString(
                            CategoryUpdate(name = name, position = position),
                        ).toRequestBody(JSON_MEDIA),
                    )
                    .build()
            },
        )
        executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url("$baseUrl/rest/v1/wallpapers?category_id=eq.${encodeQueryValue(id)}")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
                    .header("Prefer", "return=minimal")
                    .patch(
                        json.encodeToString(CategoryNameUpdate(name))
                            .toRequestBody(JSON_MEDIA),
                    )
                    .build()
            },
        )
        return json.decodeFromString<List<CategoryDto>>(body).firstOrNull()
            ?.toCategory()
            ?: throw DannXError.Parse("El servidor no devolvió la categoría actualizada.")
    }

    override suspend fun deleteCategory(
        id: String,
        targetId: String?,
        targetName: String?,
    ) {
        if (!isConfigured) return
        withContext(Dispatchers.IO) {
            try {
                callRpc(
                    "delete_category",
                    json.encodeToString(
                        DeleteCategoryPayload(categoryId = id, targetId = targetId),
                    ),
                )
            } catch (error: DannXError) {
                if (!error.isMissingRpc()) throw error
                deleteCategorySequential(id, targetId, targetName)
            }
        }
    }

    /**
     * Compatibilidad mientras la migración del Estudio no esté aplicada: mueve
     * los fondos y después borra la categoría, en dos peticiones.
     */
    private suspend fun deleteCategorySequential(
        id: String,
        targetId: String?,
        targetName: String?,
    ) {
        if (targetId != null) {
            executeAuthorized(
                build = { token ->
                    Request.Builder()
                        .url("$baseUrl/rest/v1/wallpapers?category_id=eq.${encodeQueryValue(id)}")
                        .header("apikey", anonKey)
                        .header("Authorization", "Bearer $token")
                        .header("Prefer", "return=minimal")
                        .patch(
                            json.encodeToString(
                                CategoryAssignmentUpdate(
                                    categoryId = targetId,
                                    category = targetName.orEmpty().trim().take(40),
                                ),
                            ).toRequestBody(JSON_MEDIA),
                        )
                        .build()
                },
            )
        }
        executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url("$baseUrl/rest/v1/categories?id=eq.${encodeQueryValue(id)}")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
                    .delete()
                    .build()
            },
        )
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
     * Compatibilidad mientras la migración del Estudio no esté aplicada.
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

    override suspend fun addTag(tag: String, wallpaperIds: List<String>) {
        if (!isConfigured) return
        withContext(Dispatchers.IO) {
            val clean = tag.trim().take(40)
            val selected = wallpaperIds
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            if (clean.isBlank() || selected.isEmpty()) return@withContext
            try {
                callRpc(
                    "add_wallpaper_tag",
                    json.encodeToString(
                        AddTagPayload(tag = clean, wallpaperIds = selected),
                    ),
                )
            } catch (error: DannXError) {
                if (!error.isMissingRpc()) throw error
                addTagSequential(clean, selected)
            }
        }
    }

    override suspend fun renameTag(oldTag: String, newTag: String) {
        if (!isConfigured) return
        withContext(Dispatchers.IO) {
            val old = oldTag.trim()
            val new = newTag.trim().take(40)
            if (old.isBlank() || new.isBlank()) return@withContext
            try {
                callRpc(
                    "rename_wallpaper_tag",
                    json.encodeToString(RenameTagPayload(oldTag = old, newTag = new)),
                )
            } catch (error: DannXError) {
                if (!error.isMissingRpc()) throw error
                renameTagSequential(old, new)
            }
        }
    }

    override suspend fun deleteTag(tag: String) {
        if (!isConfigured) return
        withContext(Dispatchers.IO) {
            val clean = tag.trim()
            if (clean.isBlank()) return@withContext
            try {
                callRpc(
                    "delete_wallpaper_tag",
                    json.encodeToString(DeleteTagPayload(tag = clean)),
                )
            } catch (error: DannXError) {
                if (!error.isMissingRpc()) throw error
                deleteTagSequential(clean)
            }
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

    override suspend fun setTagCategory(
        tags: List<String>,
        categoryId: String,
    ): Int = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext 0
        val clean = tags
            .map { it.trim().trimStart('#').trim().take(40) }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
        if (clean.isEmpty() || categoryId.isBlank()) return@withContext 0
        try {
            callRpcScalar(
                "set_tag_category",
                json.encodeToString(SetTagCategoryPayload(clean, categoryId)),
            ).trim().trim('"').toIntOrNull() ?: 0
        } catch (error: DannXError) {
            if (!error.isMissingRpc()) throw error
            0
        }
    }

    override suspend fun deleteTagCategory(tag: String) {
        if (!isConfigured) return
        withContext(Dispatchers.IO) {
            val clean = tag.trim().trimStart('#').trim()
            if (clean.isBlank()) return@withContext
            try {
                callRpc(
                    "delete_tag_category",
                    json.encodeToString(DeleteTagCategoryPayload(clean)),
                )
            } catch (error: DannXError) {
                if (!error.isMissingRpc()) throw error
            }
        }
    }

    /**
     * Compatibilidad mientras la migración del Estudio no esté aplicada.
     */
    private suspend fun addTagSequential(tag: String, wallpaperIds: List<String>) {
        val token = requireToken()
        val selected = wallpaperIds.toSet()
        adminWallpaperDtos()
            .filter { it.id in selected }
            .forEach { dto ->
                val tags = cleanTags(dto.tags + tag)
                if (tags != dto.tags) updateTags(token, dto.id, tags)
            }
    }

    /**
     * Compatibilidad mientras la migración del Estudio no esté aplicada.
     */
    private suspend fun renameTagSequential(oldTag: String, newTag: String) {
        val token = requireToken()
        adminWallpaperDtos().forEach { dto ->
            if (dto.tags.none { it.equals(oldTag, ignoreCase = true) }) {
                return@forEach
            }
            val tags = cleanTags(
                dto.tags.map { if (it.equals(oldTag, ignoreCase = true)) newTag else it },
            )
            updateTags(token, dto.id, tags)
        }
    }

    /**
     * Compatibilidad mientras la migración del Estudio no esté aplicada.
     */
    private suspend fun deleteTagSequential(tag: String) {
        val token = requireToken()
        adminWallpaperDtos().forEach { dto ->
            if (dto.tags.none { it.equals(tag, ignoreCase = true) }) {
                return@forEach
            }
            val tags = dto.tags.filterNot { it.equals(tag, ignoreCase = true) }
            updateTags(token, dto.id, tags)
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
                                    "&wallpaper_id=in.(" +
                                    "${toRemove.joinToString(",") { encodeQueryValue(it) }})",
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

    private suspend fun adminWallpaperDtos(): List<WallpaperDto> {
        val body = executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url("$baseUrl/rest/v1/wallpapers?select=*&order=created_at.desc")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/json")
                    .get()
                    .build()
            },
        )
        return json.decodeFromString<List<WallpaperDto>>(body)
    }

    private suspend fun updateTags(token: String, wallpaperId: String, tags: List<String>) {
        executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url("$baseUrl/rest/v1/wallpapers?id=eq.${encodeQueryValue(wallpaperId)}")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
                    .header("Prefer", "return=minimal")
                    .patch(
                        json.encodeToString(TagsUpdate(tags)).toRequestBody(JSON_MEDIA),
                    )
                    .build()
            },
        )
    }

    /**
     * Llama a una función de base de datos. Si la migración todavía no se
     * aplicó, PostgREST responde PGRST202 y quien llama puede usar el
     * recorrido de compatibilidad.
     */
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

    /**
     * RPC que devuelve un escalar (un conteo, por ejemplo). Sin la cabecera
     * `return=minimal` para que PostgREST incluya el valor en el cuerpo.
     */
    private suspend fun callRpcScalar(name: String, payload: String): String =
        executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url("$baseUrl/rest/v1/rpc/$name")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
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

    private fun cleanTags(tags: List<String>): List<String> = allTags(tags)
        .map { it.take(40) }
        .filter { it.isNotBlank() }
        .take(12)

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
                prefs.clearSession()
                throw DannXError.SessionExpired
            }
            // Fallo transitorio: la sesión guardada se conserva para el
            // próximo intento en vez de descartarla como si hubiera vencido.
            is RefreshOutcome.Transient -> throw renewed.error
        }
        val second = client.runRequest(build(renewedSession.token))
        if (second.code == 401) {
            prefs.clearSession()
            throw DannXError.SessionExpired
        }
        return second.readBody(allowConflict)
    }

    /**
     * Valida que un nombre de objeto no escape el prefijo `wallpapers/`:
     * segmentos vacíos, `.`/`..` o caracteres de URL (`\`, `?`, `#`, `%`)
     * quedan fuera. Devuelve el nombre listo para interpolar en la URL.
     */
    private fun validatedStorageObjectName(fileName: String): String {
        val segments = fileName.split('/')
        if (segments.any { segment ->
                segment.isEmpty() || segment == "." || segment == ".." ||
                    segment.any { it == '\\' || it == '?' || it == '#' || it == '%' }
            }
        ) {
            throw DannXError.Unexpected("Ruta de imagen inválida.")
        }
        return segments.joinToString("/") { segment ->
            java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }
    }

    private suspend fun uploadObject(
        fileName: String,
        prepared: PreparedImage,
        multipartName: String = fileName,
    ) {
        val objectName = validatedStorageObjectName(fileName)
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                multipartName,
                prepared.file.asRequestBody(prepared.mime.toMediaType()),
            )
            .build()
        try {
            executeAuthorized(
                build = { token ->
                    Request.Builder()
                        .url("$baseUrl/storage/v1/object/wallpapers/$objectName")
                        .header("apikey", anonKey)
                        .header("Authorization", "Bearer $token")
                        .header("x-upsert", "false")
                        .post(body)
                        .build()
                },
            )
        } catch (error: Throwable) {
            throw error.uploadFriendly()
        }
    }

    /**
     * Sube las variantes propias. Si alguna falla, la publicación sigue: el
     * lector cae al original cuando la miniatura no existe.
     */
    private suspend fun uploadVariants(fileName: String, variants: WallpaperVariants?) {
        if (variants == null) return
        val thumbName = wallpaperVariantObjectName(fileName, WallpaperThumbFolder) ?: return
        val displayName = wallpaperVariantObjectName(fileName, WallpaperDisplayFolder) ?: return
        uploadVariantBestEffort(thumbName, variants.thumb)
        uploadVariantBestEffort(displayName, variants.display)
    }

    private suspend fun uploadVariantBestEffort(objectName: String, image: PreparedImage) {
        try {
            uploadObject(objectName, image, image.file.name)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            // Variante opcional: el original sigue sirviendo de respaldo.
        }
    }

    /**
     * Limpieza best-effort de las variantes de una imagen que se reemplazó o
     * borró. No debe tapar el resultado de la operación principal.
     */
    private suspend fun deleteVariantsQuietly(fileName: String) {
        for (folder in listOf(WallpaperThumbFolder, WallpaperDisplayFolder)) {
            val objectName = wallpaperVariantObjectName(fileName, folder) ?: continue
            try {
                deleteObject(objectName)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                // Si la variante nunca se subió, no hay nada que limpiar.
            }
        }
    }

    private suspend fun deleteObject(fileName: String) {
        // Un storage_path del servidor no debe escapar el prefijo wallpapers.
        val encoded = validatedStorageObjectName(fileName)
        executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url("$baseUrl/storage/v1/object/wallpapers/$encoded")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
                    .delete()
                    .build()
            },
        )
    }

    /**
     * Traduce los errores más comunes del almacenamiento a algo que se entienda.
     */
    private fun Throwable.uploadFriendly(): Throwable {
        val detail = message.orEmpty()
        return when {
            this is DannXError.Forbidden -> DannXError.Unexpected(
                "Tu cuenta no tiene permiso de administrador para subir archivos.",
            )

            this is DannXError.Unexpected && detail.contains("mime type", ignoreCase = true) ->
                DannXError.Unexpected(
                    "El formato de la imagen no está permitido. Probá con JPG, PNG o WebP.",
                )

            this is DannXError.Unexpected && detail.contains("maximum", ignoreCase = true) ->
                DannXError.Unexpected("La imagen supera el límite de 25 MB.")

            this is DannXError.Unexpected &&
                detail.contains("bucket not found", ignoreCase = true) ->
                DannXError.Unexpected(
                    "Falta crear el almacenamiento «wallpapers» del catálogo.",
                )

            else -> this
        }
    }

    private suspend fun findWallpaperByStoragePath(storagePath: String): WallpaperDto? {
        val body = executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url(
                        "$baseUrl/rest/v1/wallpapers?select=*" +
                            "&storage_path=eq.${encodeQueryValue(storagePath)}" +
                            "&deleted_at=is.null&limit=1",
                    )
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
            },
        )
        return json.decodeFromString<List<WallpaperDto>>(body).firstOrNull()
    }

    private suspend fun insertWallpaper(wallpaper: NewWallpaper): WallpaperDto {
        val body = executeAuthorized(
            build = { token ->
                Request.Builder()
                    .url("$baseUrl/rest/v1/wallpapers")
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer $token")
                    .header("Prefer", "return=representation")
                    .post(json.encodeToString(wallpaper).toRequestBody(JSON_MEDIA))
                    .build()
            },
        )
        return json.decodeFromString<List<WallpaperDto>>(body).firstOrNull()
            ?: throw DannXError.Parse("El servidor no devolvió el fondo creado.")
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
