package com.dannx.walls

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.dannx.walls.data.CollectionDescriptionLimit
import com.dannx.walls.data.CollectionNameLimit
import com.dannx.walls.data.FeedCacheStore
import com.dannx.walls.data.LOCAL_COLLECTION_OWNER
import com.dannx.walls.data.LOCAL_COLLECTION_PREFIX
import com.dannx.walls.data.LocalStore
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallpaperCollection
import com.dannx.walls.data.isLocal
import com.dannx.walls.data.WallpapersRepository
import com.dannx.walls.R
import com.dannx.walls.util.StringResolver
import com.dannx.walls.util.get
import java.util.UUID

/**
 * Colecciones: detalle y mutaciones locales. Es el cuarto bloque extraído de
 * MainViewModel (docs/designs/main-viewmodel-split.md).
 *
 * MainViewModel sigue exponiendo la misma API pública y delega acá. Las
 * colecciones editables viven solo en el teléfono; las remotas son de solo
 * lectura. La caché del feed, el guardado local y el aviso de error
 * compartidos con otros bloques se pasan como lambdas.
 */
class CollectionsController(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<UiState>,
    private val prefs: LocalStore,
    private val api: WallpapersRepository,
    private val cache: FeedCacheStore,
    private val strings: StringResolver,
    private val cacheFeedItems: suspend (List<Wallpaper>) -> Unit,
    private val saveLocalCollections: (List<WallpaperCollection>) -> Unit,
    private val userMessage: (Throwable) -> String,
) {
    private var detailJob: Job? = null
    private var detailToken = 0

    /**
     * Resuelve una colección y todos sus fondos. Si la colección o alguna de
     * sus imágenes no está en memoria, la busca en caché y luego en el
     * servidor, sin cerrar la pantalla si algo falla.
     */
    fun loadCollectionDetail(id: String, force: Boolean = false) {
        val collectionId = id.trim()
        if (collectionId.isBlank()) {
            state.update {
                it.copy(
                    detailCollectionId = id,
                    detailCollection = LoadState.Error(
                        strings.get(R.string.detail_collection_missing),
                        ErrorKind.UNEXPECTED,
                    ),
                )
            }
            return
        }
        val current = state.value
        if (!force && current.detailCollectionId == collectionId &&
            current.detailCollection is LoadState.Content
        ) {
            return
        }
        current.collectionItems.firstOrNull { it.id == collectionId }?.let { collection ->
            if (!force && current.collectionDetailIsComplete(collection)) {
                detailToken += 1
                detailJob?.cancel()
                state.update {
                    it.copy(
                        detailCollectionId = collectionId,
                        detailCollection = LoadState.Content(
                            CollectionDetailData(collection, it.wallpapersFor(collection)),
                        ),
                        detailCollectionRefreshing = false,
                    )
                }
                return
            }
        }
        if (!force && current.detailCollectionId == collectionId &&
            current.detailCollection is LoadState.Loading &&
            detailJob?.isActive == true
        ) {
            return
        }

        val token = ++detailToken
        detailJob?.cancel()
        detailJob = scope.launch {
            state.update {
                if (detailToken != token) {
                    it
                } else {
                    val onScreen = it.detailCollectionId == collectionId &&
                        it.detailCollection is LoadState.Content
                    // Si ya hay contenido a la vista, la recarga no lo
                    // reemplaza por la pantalla de carga: solo enciende el
                    // indicador del gesto de actualizar.
                    if (force && onScreen) {
                        it.copy(detailCollectionRefreshing = true)
                    } else {
                        it.copy(
                            detailCollectionId = collectionId,
                            detailCollection = LoadState.Loading,
                            detailCollectionRefreshing = false,
                        )
                    }
                }
            }
            try {
                val localOrCached = state.value.collectionItems
                    .firstOrNull { it.id == collectionId }
                    ?: prefs.localCollections().firstOrNull { it.id == collectionId }
                    ?: cache.readCollections().firstOrNull {
                        it.id == collectionId && (it.isLocal || it.isPublic)
                    }
                // Al actualizar a mano una colección remota no alcanza con la
                // copia en memoria: hay que volver a pedirla para traer la
                // membresía y la metadata vigentes en el servidor.
                val localOnly = localOrCached?.isLocal == true
                val collection = if (force && !localOnly) {
                    api.loadCollection(collectionId) ?: throw CollectionNotFound()
                } else {
                    localOrCached
                        ?: api.loadCollection(collectionId)
                        ?: throw CollectionNotFound()
                }
                if (detailToken != token) return@launch
                if (!localOnly) {
                    // La copia de arranque también se mantiene al día para que
                    // sin red se vea la colección recién actualizada.
                    try {
                        val cachedCollections = cache.readCollections()
                        val next = if (cachedCollections.any { it.id == collection.id }) {
                            cachedCollections.map { if (it.id == collection.id) collection else it }
                        } else {
                            listOf(collection) + cachedCollections
                        }
                        cache.writeCollections(next)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        // La caché es un respaldo: si falla, el estado igual se actualiza.
                    }
                }
                if (detailToken != token) return@launch
                state.update { current ->
                    val exists = current.collectionItems.any { it.id == collection.id }
                    current.copy(
                        collectionItems = if (exists) {
                            current.collectionItems.map {
                                if (it.id == collection.id) collection else it
                            }
                        } else {
                            listOf(collection) + current.collectionItems
                        },
                    )
                }
                val known = state.value.wallpapersFor(collection).associateBy { it.id }
                val cached = if (collection.wallpaperIds.any { it !in known }) {
                    val fromCache = cache.readWallpapers()
                    if (detailToken != token) return@launch
                    fromCache.associateBy { it.id }
                } else {
                    emptyMap()
                }
                val missing = collection.wallpaperIds.filter { it !in known && it !in cached }
                val fetched = if (missing.isNotEmpty()) {
                    val loaded = api.loadWallpapersByIds(missing)
                    if (detailToken != token) return@launch
                    loaded.also { items -> if (items.isNotEmpty()) cacheFeedItems(items) }
                } else {
                    emptyList()
                }
                if (detailToken != token) return@launch
                val byId = known + cached + fetched.associateBy { it.id }
                val items = collection.wallpaperIds.mapNotNull { byId[it] }
                state.update {
                    it.copy(
                        detailCollectionId = collectionId,
                        detailCollection = LoadState.Content(
                            CollectionDetailData(collection, items),
                        ),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: CollectionNotFound) {
                if (detailToken == token) {
                    state.update {
                        it.copy(
                            detailCollectionId = collectionId,
                            detailCollection = LoadState.Error(
                                strings.get(R.string.detail_collection_missing),
                                ErrorKind.UNEXPECTED,
                            ),
                        )
                    }
                }
            } catch (error: Exception) {
                if (detailToken == token) {
                    state.update {
                        val onScreen = it.detailCollectionId == collectionId &&
                            it.detailCollection is LoadState.Content
                        if (onScreen) {
                            // La recarga falló pero lo que ya estaba sigue
                            // en pantalla: se avisa sin cerrar la vista.
                            it.copy(message = userMessage(error))
                        } else {
                            it.copy(
                                detailCollectionId = collectionId,
                                detailCollection = LoadState.Error(userMessage(error), error.kind()),
                            )
                        }
                    }
                }
            } finally {
                // Si otro token tomó el relevo, él pone sus propios flags.
                if (detailToken == token) {
                    state.update { it.copy(detailCollectionRefreshing = false) }
                }
            }
        }
    }

    fun clearCollectionDetail() {
        detailToken += 1
        detailJob?.cancel()
        state.update {
            it.copy(
                detailCollectionId = null,
                detailCollection = null,
                detailCollectionRefreshing = false,
            )
        }
    }

    private class CollectionNotFound : Exception()

    fun updateCollection(
        collectionId: String,
        name: String,
        description: String,
    ) {
        val clean = name.trim().take(CollectionNameLimit)
        if (clean.isBlank()) {
            state.update { it.copy(message = strings.get(R.string.msg_collection_name_required)) }
            return
        }
        val target = state.value.collectionItems.firstOrNull { it.id == collectionId } ?: return
        if (!state.value.canEdit(target)) return
        val cleanDescription = description.trim().take(CollectionDescriptionLimit)
        val updated = state.value.collectionItems.map { c ->
            if (c.id == collectionId) {
                c.copy(
                    name = clean,
                    description = cleanDescription,
                )
            } else {
                c
            }
        }
        saveLocalCollections(updated)
        state.update {
            it.copy(
                collectionItems = updated,
                message = strings.get(R.string.msg_collection_updated),
            ).collectionDetailUpdated(
                collectionId = collectionId,
                name = clean,
                description = cleanDescription,
            )
        }
    }

    fun reorderCollection(collectionId: String, wallpaperIds: List<String>) {
        val target = state.value.collectionItems.firstOrNull { it.id == collectionId } ?: return
        if (!state.value.canEdit(target)) return
        val updated = state.value.collectionItems.map { c ->
            if (c.id == collectionId) c.copy(wallpaperIds = wallpaperIds) else c
        }
        saveLocalCollections(updated)
        state.update {
            it.copy(
                collectionItems = updated,
                message = strings.get(R.string.msg_order_updated),
            ).collectionDetailWithWallpapers(collectionId, wallpaperIds)
        }
    }

    fun createCollection(
        name: String,
        description: String,
    ) {
        val cleanName = name.trim().take(CollectionNameLimit)
        if (cleanName.isBlank()) {
            state.update { it.copy(message = strings.get(R.string.msg_collection_name_required)) }
            return
        }
        val cleanDescription = description.trim().take(CollectionDescriptionLimit)
        val created = WallpaperCollection(
            id = "$LOCAL_COLLECTION_PREFIX${UUID.randomUUID()}",
            name = cleanName,
            description = cleanDescription,
            ownerId = LOCAL_COLLECTION_OWNER,
            ownerName = strings.get(R.string.owner_you),
            isPublic = false,
        )
        val updated = listOf(created) + state.value.collectionItems
        saveLocalCollections(updated)
        state.update {
            it.copy(
                collectionItems = updated,
                collections = LoadState.Content(updated),
                message = strings.get(R.string.msg_collection_created, cleanName),
                collectionCreatedTick = it.collectionCreatedTick + 1,
            )
        }
    }

    fun addToCollection(collectionId: String, wallpaper: Wallpaper) {
        val target = state.value.collectionItems.firstOrNull { it.id == collectionId } ?: return
        if (!state.value.canEdit(target)) return
        if (wallpaper.id in target.wallpaperIds) {
            state.update { it.copy(message = strings.get(R.string.msg_already_in_collection, target.name)) }
            return
        }
        val updated = state.value.collectionItems.map { collection ->
            if (collection.id == collectionId) {
                collection.copy(wallpaperIds = collection.wallpaperIds + wallpaper.id)
            } else {
                collection
            }
        }
        saveLocalCollections(updated)
        state.update {
            it.copy(
                collectionItems = updated,
                message = strings.get(R.string.msg_saved_in_collection, target.name),
            ).collectionDetailAdded(collectionId, wallpaper)
        }
    }

    fun removeFromCollection(collectionId: String, wallpaperId: String) {
        val target = state.value.collectionItems.firstOrNull { it.id == collectionId } ?: return
        if (!state.value.canEdit(target)) return
        val updated = state.value.collectionItems.map { collection ->
            if (collection.id == collectionId) {
                collection.copy(wallpaperIds = collection.wallpaperIds - wallpaperId)
            } else {
                collection
            }
        }
        saveLocalCollections(updated)
        state.update {
            it.copy(
                collectionItems = updated,
                message = strings.get(R.string.msg_removed_from_collection),
            ).collectionDetailWithout(collectionId, wallpaperId)
        }
    }

    /** Reemplaza la selección completa de fondos de una colección. */
    fun setCollectionWallpapers(collectionId: String, wallpaperIds: List<String>) {
        val target = state.value.collectionItems.firstOrNull { it.id == collectionId } ?: return
        if (!state.value.canEdit(target)) return
        val selected = wallpaperIds.distinct()
        val updated = state.value.collectionItems.map { collection ->
            if (collection.id == collectionId) {
                collection.copy(wallpaperIds = selected)
            } else {
                collection
            }
        }
        saveLocalCollections(updated)
        state.update {
            it.copy(
                collectionItems = updated,
                message = strings.get(R.string.msg_collection_updated),
            ).collectionDetailWithWallpapers(collectionId, selected)
        }
    }

    fun deleteCollection(collectionId: String) {
        val target = state.value.collectionItems.firstOrNull { it.id == collectionId } ?: return
        if (!state.value.canEdit(target)) return
        val updated = state.value.collectionItems.filterNot { it.id == collectionId }
        saveLocalCollections(updated)
        state.update {
            it.copy(
                collectionItems = updated,
                message = strings.get(R.string.msg_collection_deleted, target.name),
            ).collectionDetailDeleted(collectionId)
        }
    }
}

private fun UiState.wallpapersFor(collection: WallpaperCollection): List<Wallpaper> {
    val byId = wallpapers.associateBy { it.id }
    return collection.wallpaperIds.mapNotNull { byId[it] }
}

private fun UiState.collectionDetailIsComplete(collection: WallpaperCollection): Boolean {
    val known = wallpapers.map { it.id }.toSet()
    return collection.wallpaperIds.all { it in known }
}

private fun UiState.collectionDetailUpdated(
    collectionId: String,
    name: String,
    description: String,
): UiState {
    val detail = detailCollection as? LoadState.Content<CollectionDetailData> ?: return this
    if (detail.data.collection.id != collectionId) return this
    return copy(
        detailCollection = LoadState.Content(
            detail.data.copy(
                collection = detail.data.collection.copy(
                    name = name,
                    description = description,
                ),
            ),
        ),
    )
}

private fun UiState.collectionDetailAdded(
    collectionId: String,
    wallpaper: Wallpaper,
): UiState {
    val detail = detailCollection as? LoadState.Content<CollectionDetailData> ?: return this
    if (detail.data.collection.id != collectionId) return this
    if (wallpaper.id in detail.data.collection.wallpaperIds) return this
    return copy(
        detailCollection = LoadState.Content(
            detail.data.copy(
                collection = detail.data.collection.copy(
                    wallpaperIds = detail.data.collection.wallpaperIds + wallpaper.id,
                ),
                wallpapers = if (detail.data.wallpapers.any { it.id == wallpaper.id }) {
                    detail.data.wallpapers
                } else {
                    detail.data.wallpapers + wallpaper
                },
            ),
        ),
    )
}

private fun UiState.collectionDetailWithout(
    collectionId: String,
    wallpaperId: String,
): UiState {
    val detail = detailCollection as? LoadState.Content<CollectionDetailData> ?: return this
    if (detail.data.collection.id != collectionId) return this
    val collection = detail.data.collection.copy(
        wallpaperIds = detail.data.collection.wallpaperIds.filterNot {
            it == wallpaperId
        },
    )
    return copy(
        detailCollection = LoadState.Content(
            detail.data.copy(
                collection = collection,
                wallpapers = detail.data.wallpapers.filterNot { it.id == wallpaperId },
            ),
        ),
    )
}

private fun UiState.collectionDetailWithWallpapers(
    collectionId: String,
    wallpaperIds: List<String>,
): UiState {
    val detail = detailCollection as? LoadState.Content<CollectionDetailData> ?: return this
    if (detail.data.collection.id != collectionId) return this
    val selected = wallpaperIds.distinct()
    val byId = detail.data.wallpapers.associateBy { it.id }
    return copy(
        detailCollection = LoadState.Content(
            detail.data.copy(
                collection = detail.data.collection.copy(wallpaperIds = selected),
                wallpapers = selected.mapNotNull { byId[it] },
            ),
        ),
    )
}

private fun UiState.collectionDetailDeleted(collectionId: String): UiState {
    val detail = detailCollection as? LoadState.Content<CollectionDetailData> ?: return this
    if (detail.data.collection.id != collectionId) return this
    return copy(
        detailCollectionId = null,
        detailCollection = null,
    )
}
