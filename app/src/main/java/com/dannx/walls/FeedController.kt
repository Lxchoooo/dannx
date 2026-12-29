package com.dannx.walls

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.dannx.walls.data.AppSettings
import com.dannx.walls.data.ColorCacheStore
import com.dannx.walls.data.DannXError
import com.dannx.walls.data.FeedCache
import com.dannx.walls.data.FeedCacheStore
import com.dannx.walls.data.LocalStore
import com.dannx.walls.data.TagCategory
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallpaperCategory
import com.dannx.walls.data.WallpaperCollection
import com.dannx.walls.data.WallpaperColor
import com.dannx.walls.data.WallpaperColorResolver
import com.dannx.walls.data.WallpaperFilter
import com.dannx.walls.data.WallpaperPage
import com.dannx.walls.data.WallpapersRepository
import com.dannx.walls.data.collectTagValues
import com.dannx.walls.data.mergeDistinctBy
import com.dannx.walls.data.mergeTagCatalog
import com.dannx.walls.data.primaryTag
import com.dannx.walls.data.isLocal
import com.dannx.walls.R
import com.dannx.walls.util.StringResolver
import com.dannx.walls.util.get
import java.time.LocalDate
import java.util.Locale

/**
 * Feed: primera página, paginación, filtros, búsqueda, clasificación por
 * color y fondo del día. Es el quinto bloque extraído de MainViewModel
 * (docs/designs/main-viewmodel-split.md).
 *
 * MainViewModel sigue exponiendo la misma API pública y delega acá. Los
 * helpers compartidos con otros bloques (colecciones locales, metadata de
 * la recarga completa, catálogo de etiquetas y mensajes de error) se pasan
 * como lambdas. El detalle de un fondo y sus relacionados quedan en el
 * ViewModel.
 */
class FeedController(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<UiState>,
    private val savedState: SavedStateHandle,
    private val prefs: LocalStore,
    private val api: WallpapersRepository,
    private val cache: FeedCacheStore,
    private val strings: StringResolver,
    private val isOnline: () -> Boolean,
    private val now: () -> Long,
    private val today: () -> LocalDate = LocalDate::now,
    private val colorResolver: WallpaperColorResolver?,
    private val colorCacheStore: ColorCacheStore,
    private val ioDispatcher: CoroutineDispatcher,
    private val mergedWithLocal: (List<WallpaperCollection>) -> List<WallpaperCollection>,
    private val pruneLocalCollections: () -> Unit,
    private val loadCollectionsOrKeep: suspend () -> List<WallpaperCollection>,
    private val loadCategoriesOrEmpty:
        suspend (List<WallpaperCategory>) -> List<WallpaperCategory>,
    private val loadTagCategoriesOrEmpty:
        suspend (List<TagCategory>) -> List<TagCategory>,
    private val loadAppSettingsOrFallback: suspend (AppSettings) -> AppSettings,
    private val storeTagCatalog: (List<String>) -> Unit,
    private val userMessage: (Throwable) -> String,
) {
    private var refreshJob: Job? = null
    private var loadMoreJob: Job? = null
    private var loadMoreToken = 0
    private var dailyJob: Job? = null
    private var dailyWallpaperDate: String? = null
    private var dailyActiveDate: String? = null
    private var dailyPending: Pair<LocalDate, String>? = null
    private var filterJob: Job? = null
    private var colorJob: Job? = null
    /** null = se intentó y no se pudo resolver; evita reintentos infinitos. */
    private val colorCache = LinkedHashMap<String, WallpaperColor?>()
    private var colorCacheLoaded = false
    private var clearingColorCache = false
    private var colorCacheGeneration = 0
    private var lastFeedRefreshAt: Long? = null
    /**
     * Filas del servidor ya consumidas por el feed actual. Se reinicia con cada
     * primera página y avanza con [WallpaperPage.nextOffset]; usar el tamaño de
     * la lista visible corría el offset cuando el cliente descartaba fondos.
     */
    private var feedOffset = 0

    /** Cancela la recarga, la página siguiente y el filtro en curso (al cerrar sesión). */
    fun cancelFeedLoads() {
        loadMoreToken += 1
        refreshJob?.cancel()
        loadMoreJob?.cancel()
        filterJob?.cancel()
        state.update { it.copy(loadingMore = false, loadMoreError = null) }
    }

    /**
     * Lee la caché de colores guardada en disco. El archivo puede tener
     * cientos de entradas y no debe retrasar el primer frame; el ViewModel
     * lo lanza en segundo plano, igual que antes.
     */
    suspend fun loadColorCache() {
        val generation = colorCacheGeneration
        val stored = withContext(ioDispatcher) { colorCacheStore.read() }
        // Si mientras se leía se borró la caché, no revivir los colores viejos.
        if (generation != colorCacheGeneration) return
        colorCache.putAll(stored)
        colorCacheLoaded = true
        if (stored.isNotEmpty()) {
            // El filtro por color lee el mapa publicado, no el interno: sin
            // esto, tras reiniciar con el filtro activo todo quedaba oculto.
            state.update { it.copy(wallpaperColors = resolvedColors()) }
        }
        if (state.value.color != null) classifyPendingColors()
    }

    /**
     * Descarta los colores ya resueltos, en memoria y en disco. Se llama al
     * borrar la caché local para que nada quede atado a fondos viejos.
     */
    suspend fun clearColorCache() {
        colorCacheGeneration += 1
        clearingColorCache = true
        try {
            val running = colorJob
            colorJob = null
            running?.cancel()
            // Si el job cancelado escribe su última foto al disco, se espera a que
            // termine antes de borrar para que no reviva entradas viejas.
            running?.join()
            colorCache.clear()
            colorCacheLoaded = true
            state.update {
                it.copy(
                    wallpaperColors = emptyMap(),
                    classifyingColors = false,
                )
            }
            try {
                withContext(ioDispatcher) { colorCacheStore.write(emptyMap()) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // La caché de colores es una optimización: si falla, sigue vacía.
            }
        } finally {
            clearingColorCache = false
        }
        if (state.value.color != null) classifyPendingColors()
    }

    /**
     * Pinta lo guardado en disco. Sin red es lo único que se muestra; con red
     * sirve de contenido provisional mientras llega la primera página. Sin
     * sesión nunca se muestran colecciones privadas cacheadas.
     *
     * @return true si había algo guardado para mostrar.
     */
    suspend fun loadFromCache(): Boolean {
        val online = isOnline()
        // `session` viene de prefs para no parpadear la UI, pero solo es
        // confiable después de refreshSession(): hasta entonces el cache
        // privado podría pertenecer a un token ya rechazado.
        val hasSession = state.value.sessionValidated && state.value.session != null
        // Los dos archivos del caché se leen y decodifican en paralelo: antes
        // el segundo esperaba a que terminara el primero y el arranque pagaba
        // dos accesos a disco y dos parseos de JSON en serie.
        val (cachedWallpapers, cachedRemoteCollections) = coroutineScope {
            val wallpapers = async { cache.readWallpapers() }
            val collections = async { cache.readCollections() }
            wallpapers.await() to collections.await()
        }
        val cachedCollections = mergedWithLocal(cachedRemoteCollections)
            .filter { it.isLocal || hasSession || it.isPublic }
        if (online && cachedWallpapers.isEmpty() && cachedCollections.isEmpty()) {
            return false
        }
        var hydrated = false
        state.update { state ->
            // La red pudo responder antes que el disco: no se pisa contenido.
            if (state.wallpapers.isNotEmpty() || state.collectionItems.isNotEmpty()) {
                return@update state
            }
            hydrated = cachedWallpapers.isNotEmpty()
            state.copy(
                feed = when {
                    cachedWallpapers.isNotEmpty() -> LoadState.Content(cachedWallpapers)
                    online -> state.feed
                    else -> LoadState.Error(
                        message = strings.get(R.string.error_offline),
                        kind = ErrorKind.OFFLINE,
                    )
                },
                collections = when {
                    cachedCollections.isNotEmpty() -> LoadState.Content(cachedCollections)
                    online -> state.collections
                    // Sin nada guardado no mostramos una pantalla vacía: el
                    // primer uso sin internet ofrece reintentar.
                    api.isConfigured -> LoadState.Error(
                        message = strings.get(R.string.error_offline),
                        kind = ErrorKind.OFFLINE,
                    )
                    else -> LoadState.Empty
                },
                wallpapers = cachedWallpapers,
                collectionItems = cachedCollections,
                tagCatalog = if (cachedWallpapers.isEmpty()) {
                    state.tagCatalog
                } else {
                    collectTagValues(cachedWallpapers)
                },
                offline = !online,
                refreshing = false,
                loadingMore = false,
                hasMore = false,
                loadMoreError = null,
            )
        }
        if (hydrated && state.value.color != null) classifyPendingColors()
        return hydrated
    }

    /**
     * Resultado de una carga completa: la página pedida y la metadata que la
     * acompaña. Los campos de metadata son null cuando no se pidieron.
     */
    private data class FeedLoad(
        val page: WallpaperPage,
        val collections: List<WallpaperCollection>? = null,
        val categories: List<WallpaperCategory>? = null,
        val tagCategories: List<TagCategory>? = null,
        val appSettings: AppSettings? = null,
    )

    /**
     * Relee el feed y las colecciones. Si ya hay una recarga en curso, la
     * cancela para no apilar estados ni requests.
     */
    fun refresh() {
        loadDailyWallpaper()
        loadFeed(reloadMeta = true, preserveFeed = true)
    }

    /**
     * Recarga solo la primera página cuando cambia un filtro. No vuelve a
     * pedir colecciones, categorías ni ajustes.
     */
    private fun reloadFeed() {
        if (!isOnline()) {
            // Sin red no se puede pedir la página filtrada al servidor: se
            // vuelve a filtrar en el teléfono sobre la caché completa para que
            // cambiar de filtro no deje la grilla con los resultados viejos.
            reloadFeedOffline()
            return
        }
        loadFeed(reloadMeta = false, preserveFeed = false)
    }

    /**
     * Sin red, la caché conserva el feed sin filtrar de la última carga
     * completa. Se une con lo que ya está en memoria y la pantalla aplica los
     * filtros localmente, igual que hace [UiState.filtered] con el color.
     */
    private fun reloadFeedOffline() {
        loadMoreToken += 1
        refreshJob?.cancel()
        loadMoreJob?.cancel()
        refreshJob = scope.launch {
            val cached = try {
                cache.readWallpapers()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                emptyList()
            }
            state.update { current ->
                val merged = mergeDistinctBy(current.wallpapers, cached) { it.id }
                    .filterNot { it.isArchived || it.isDeleted }
                current.copy(
                    feed = if (merged.isNotEmpty()) {
                        LoadState.Content(merged)
                    } else {
                        current.feed
                    },
                    wallpapers = merged,
                    tagCatalog = if (merged.isEmpty()) {
                        current.tagCatalog
                    } else {
                        mergeTagCatalog(current.tagCatalog, merged)
                    },
                    offline = true,
                    refreshing = false,
                    loadingMore = false,
                    loadMoreError = null,
                    hasMore = false,
                )
            }
            if (state.value.color != null) classifyPendingColors()
        }
    }

    fun loadFeed(
        reloadMeta: Boolean,
        preserveFeed: Boolean,
        silent: Boolean = false,
    ) {
        loadMoreToken += 1
        refreshJob?.cancel()
        loadMoreJob?.cancel()
        val previousOffset = feedOffset
        // La primera página vuelve a empezar: cualquier offset anterior deja de
        // valer, aunque el pedido falle y quede el feed viejo en pantalla.
        feedOffset = 0
        refreshJob = scope.launch {
            val snapshot = state.value
            val filter = snapshot.feedFilter(offset = 0)
            val hasContent = snapshot.wallpapers.isNotEmpty() ||
                (reloadMeta && snapshot.collectionItems.isNotEmpty())
            state.update {
                if (hasContent) {
                    it.copy(
                        feed = if (it.wallpapers.isEmpty()) LoadState.Loading else it.feed,
                        collections = if (reloadMeta && it.collectionItems.isEmpty()) {
                            LoadState.Loading
                        } else {
                            it.collections
                        },
                        refreshing = if (silent) it.refreshing else true,
                        loadingMore = false,
                        loadMoreError = null,
                    )
                } else {
                    it.copy(
                        feed = LoadState.Loading,
                        collections = if (reloadMeta) LoadState.Loading else it.collections,
                        refreshing = false,
                        loadingMore = false,
                        loadMoreError = null,
                    )
                }
            }
            try {
                // La página y la metadata viajan en paralelo: el contenido no
                // espera colecciones, categorías, reglas de etiquetas ni
                // ajustes. Antes eran cuatro viajes en serie después de la
                // primera página.
                val loaded = coroutineScope {
                    val page = async { api.loadWallpapersPage(filter) }
                    val collections = if (reloadMeta) async { loadCollectionsOrKeep() } else null
                    val categories = if (reloadMeta) {
                        async { loadCategoriesOrEmpty(state.value.categories) }
                    } else {
                        null
                    }
                    val tagRules = if (reloadMeta) {
                        async { loadTagCategoriesOrEmpty(state.value.tagCategories) }
                    } else {
                        null
                    }
                    val settings = if (reloadMeta) {
                        async { loadAppSettingsOrFallback(state.value.appSettings) }
                    } else {
                        null
                    }
                    FeedLoad(
                        page = page.await(),
                        collections = collections?.await(),
                        categories = categories?.await(),
                        tagCategories = tagRules?.await(),
                        appSettings = settings?.await(),
                    )
                }
                val current = state.value
                val fresh = loaded.page.items
                    .filterNot { it.isDeleted }
                val collections = mergedWithLocal(
                    loaded.collections ?: current.collectionItems,
                )
                val categories = loaded.categories ?: current.categories
                val tagCategoryRules = loaded.tagCategories ?: current.tagCategories
                val appSettings = loaded.appSettings ?: current.appSettings
                val items = if (preserveFeed) {
                    mergedFirstPage(fresh, current.wallpapers)
                } else {
                    fresh
                }
                val nextCatalog = if (filter.hasActiveFilters) {
                    mergeTagCatalog(current.tagCatalog, items)
                } else {
                    collectTagValues(items)
                }
                if (!filter.hasActiveFilters) {
                    cacheFeed(items)
                }
                if (reloadMeta) {
                    cache.writeCollections(collections.filterNot { it.isLocal })
                }
                val hasMore = loaded.page.hasMore
                feedOffset = loaded.page.nextOffset
                state.update {
                    it.copy(
                        feed = if (items.isEmpty()) LoadState.Empty else LoadState.Content(items),
                        collections = if (reloadMeta) {
                            if (collections.isEmpty()) {
                                LoadState.Empty
                            } else {
                                LoadState.Content(collections)
                            }
                        } else {
                            it.collections
                        },
                        wallpapers = items,
                        categories = categories,
                        tagCategories = tagCategoryRules,
                        collectionItems = collections,
                        appSettings = appSettings,
                        tagCatalog = nextCatalog,
                        isDemo = !api.isConfigured,
                        offline = false,
                        refreshing = false,
                        loadingMore = false,
                        hasMore = hasMore,
                        loadMoreError = null,
                    )
                }
                lastFeedRefreshAt = now()
                storeTagCatalog(nextCatalog)
                if (state.value.color != null) classifyPendingColors()
                if (preserveFeed) {
                    pruneLocalCollections()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val kind = error.kind()
                val expired = error is DannXError.SessionExpired
                val current = state.value
                // También en el camino de error: el feed y las colecciones
                // guardadas se recuperan a la vez cuando hacen falta los dos.
                val cachedWallpapersDeferred = async { cache.readWallpapers() }
                val cachedCollectionsDeferred = if (reloadMeta) {
                    async { cache.readCollections() }
                } else {
                    null
                }
                val cachedWallpapers = cachedWallpapersDeferred.await()
                val cachedCollections = cachedCollectionsDeferred?.await() ?: emptyList()
                val currentCollections = if (expired) {
                    current.collectionItems.filter { it.isLocal || it.isPublic }
                } else {
                    current.collectionItems
                }
                val safeCachedCollections = if (
                    expired || !current.sessionValidated || current.session == null
                ) {
                    cachedCollections.filter { it.isPublic }
                } else {
                    cachedCollections
                }
                // Al cambiar un filtro no se reutiliza el subconjunto viejo:
                // se cae a la caché completa (el filtro nuevo se aplica en el
                // teléfono) o, si no hay nada, a la pantalla de error.
                val fallbackWallpapers = if (preserveFeed) {
                    current.wallpapers.ifEmpty { cachedWallpapers }
                } else {
                    cachedWallpapers
                }
                val fallbackCollections = mergedWithLocal(
                    if (reloadMeta) {
                        currentCollections.ifEmpty { safeCachedCollections }
                    } else {
                        currentCollections
                    },
                )
                // Con contenido en pantalla el fallo no cambia la vista: se
                // avisa por snackbar para que un gesto de actualizar no parezca
                // que no hizo nada. Las recargas silenciosas (al reanudar la
                // app) y el caso offline ya tienen su propio aviso.
                val notify = expired ||
                    (!silent && fallbackWallpapers.isNotEmpty() && kind != ErrorKind.OFFLINE)
                val restoredOffset = if (preserveFeed) previousOffset else 0
                feedOffset = restoredOffset
                state.update {
                    it.copy(
                        feed = if (fallbackWallpapers.isEmpty()) {
                            LoadState.Error(userMessage(error), kind)
                        } else {
                            LoadState.Content(fallbackWallpapers)
                        },
                        collections = if (reloadMeta) {
                            if (fallbackCollections.isEmpty()) {
                                LoadState.Empty
                            } else {
                                LoadState.Content(fallbackCollections)
                            }
                        } else {
                            it.collections
                        },
                        wallpapers = fallbackWallpapers,
                        collectionItems = fallbackCollections,
                        tagCatalog = if (it.tagCatalog.isEmpty()) {
                            collectTagValues(fallbackWallpapers)
                        } else {
                            it.tagCatalog
                        },
                        session = if (expired) null else it.session,
                        sessionValidated = if (expired) false else it.sessionValidated,
                        message = if (notify) userMessage(error) else it.message,
                        offline = fallbackWallpapers.isNotEmpty() && kind == ErrorKind.OFFLINE,
                        refreshing = false,
                        loadingMore = false,
                        hasMore = fallbackWallpapers.isNotEmpty() &&
                            preserveFeed &&
                            current.hasMore &&
                            restoredOffset > 0,
                        loadMoreError = null,
                    )
                }
                if (reloadMeta && expired) {
                    cache.writeCollections(
                        fallbackCollections.filter { it.isPublic && !it.isLocal },
                    )
                }
            }
        }
    }

    /**
     * Une la primera página nueva con lo que ya estaba cargado. Conserva el
     * orden de lo visible para que el scroll no salte al volver a la app.
     */
    private fun mergedFirstPage(
        fresh: List<Wallpaper>,
        current: List<Wallpaper>,
    ): List<Wallpaper> {
        if (current.isEmpty()) return fresh
        val freshById = fresh.associateBy { it.id }
        val currentIds = current.map { it.id }.toSet()
        val updated = current.map { old -> freshById[old.id] ?: old }
        val added = fresh.filterNot { it.id in currentIds }
        return added + updated
    }

    /**
     * Pide la página siguiente del feed actual. Si el usuario cambió de
     * filtro mientras viajaba la respuesta, el resultado se descarta.
     */
    fun loadMore() {
        val snapshot = state.value
        if (!snapshot.hasMore || snapshot.loadingMore || snapshot.refreshing) return
        if (refreshJob?.isActive == true) return
        val filter = snapshot.feedFilter(offset = feedOffset)
        if (filter.offset <= 0) return
        loadMoreJob?.cancel()
        val token = ++loadMoreToken
        loadMoreJob = scope.launch {
            state.update { it.copy(loadingMore = true, loadMoreError = null) }
            try {
                val page = api.loadWallpapersPage(filter)
                if (token != loadMoreToken) return@launch
                val current = state.value
                if (current.query != filter.query ||
                    current.category != filter.category ||
                    current.tag != filter.tag ||
                    current.tags.toList() != filter.tags
                ) {
                    state.update { it.copy(loadingMore = false) }
                    return@launch
                }
                val fresh = page.items.filterNot { it.isDeleted }
                val merged = mergeDistinctBy(current.wallpapers, fresh) { it.id }
                feedOffset = page.nextOffset
                state.update {
                    it.copy(
                        feed = LoadState.Content(merged),
                        wallpapers = merged,
                        tagCatalog = mergeTagCatalog(it.tagCatalog, fresh),
                        loadingMore = false,
                        hasMore = page.hasMore,
                        loadMoreError = null,
                    )
                }
                if (!filter.hasActiveFilters) {
                    cacheFeed(merged)
                }
                // El filtro de color se aplica sobre los fondos cargados. Sin
                // clasificar la página nueva, “cargar más” no podía ampliar
                // los resultados del filtro.
                if (state.value.color != null) classifyPendingColors()
            } catch (error: CancellationException) {
                if (token == loadMoreToken) {
                    state.update { it.copy(loadingMore = false, loadMoreError = null) }
                }
                throw error
            } catch (error: Exception) {
                if (token == loadMoreToken) {
                    state.update {
                        it.copy(
                            loadingMore = false,
                            loadMoreError = userMessage(error),
                        )
                    }
                }
            }
        }
    }

    /**
     * Conserva los fondos viejos que no vinieron en la página nueva para que
     * el modo offline siga teniendo contenido, sin pasar el límite de la caché.
     */
    suspend fun cacheFeed(items: List<Wallpaper>) {
        val cached = cache.readWallpapers()
            .filterNot { it.isArchived || it.isDeleted }
        val fresh = items.filterNot { it.isArchived || it.isDeleted }
        cache.writeWallpapers(
            mergeDistinctBy(fresh, cached) { it.id }.take(FeedCache.MAX_WALLPAPERS),
        )
    }

    /**
     * Refresca al volver de segundo plano sin perder las páginas cargadas ni
     * mover el scroll. Si la persona volvió hace menos de cinco minutos no se
     * consulta de nuevo.
     */
    fun refreshIfOnline() {
        if (!isOnline()) return
        loadDailyWallpaper()
        if (refreshJob?.isActive == true) return
        val last = lastFeedRefreshAt
        if (last != null && now() - last < REFRESH_WINDOW_MS) return
        loadFeed(reloadMeta = false, preserveFeed = true, silent = true)
    }

    fun setQuery(value: String) {
        savedState[KEY_QUERY] = value
        if (value == state.value.query) return
        state.update { it.copy(query = value) }
        filterJob?.cancel()
        // Borrar todo vuelve al feed principal al instante, sin esperar.
        if (value.isBlank()) {
            filterJob = null
            reloadFeed()
            return
        }
        filterJob = scope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            if (state.value.query == value) reloadFeed()
        }
    }

    fun rememberCurrentSearch() {
        val query = state.value.query
        if (query.isBlank()) return
        prefs.rememberSearch(query)
        state.update { it.copy(recentSearches = prefs.recentSearches()) }
    }

    fun clearRecentSearches() {
        prefs.clearRecentSearches()
        state.update { it.copy(recentSearches = emptyList()) }
    }

    fun setCategory(value: String?) {
        savedState[KEY_CATEGORY] = value
        state.update { it.copy(category = value) }
        filterJob?.cancel()
        reloadFeed()
    }

    /**
     * Activa o desactiva una etiqueta del inicio. Varias etiquetas se combinan
     * por unión; `null` limpia el filtro.
     */
    fun toggleTag(value: String?) {
        val clean = value?.trim()?.takeIf { it.isNotBlank() }
        val label = clean?.let { primaryTag(listOf(it)) }
        val current = state.value.tags
        val next: Set<String> = when {
            clean == null || label == null -> emptySet()
            else -> {
                // La clave se calcula una vez y cada etiqueta actual se
                // normaliza una sola vez, en vez de repetir `primaryTag` en el
                // sondeo y otra vez al filtrar.
                val key = label.lowercase(Locale.ROOT)
                val matching = current.filter {
                    primaryTag(listOf(it))?.lowercase(Locale.ROOT) == key
                }
                if (matching.isEmpty()) current + clean else current - matching.toSet()
            }
        }
        savedState[KEY_TAGS] = ArrayList(next)
        savedState[KEY_TAG] = next.firstOrNull()
        if (next == current) return
        state.update { it.copy(tags = next) }
        filterJob?.cancel()
        reloadFeed()
    }

    /**
     * Activa o quita el filtro por color. La clasificación es perezosa: recién
     * al elegir un color se analizan las miniaturas que falten.
     */
    fun setColor(value: WallpaperColor?) {
        savedState[KEY_COLOR] = value?.key
        if (value == state.value.color) return
        if (value == null) {
            savedState[KEY_COLOR_SIMILAR] = false
            colorJob?.cancel()
            colorJob = null
            state.update {
                it.copy(color = null, similarColors = false, classifyingColors = false)
            }
            return
        }
        state.update { it.copy(color = value) }
        classifyPendingColors()
    }

    fun setColorSimilar(enabled: Boolean) {
        if (state.value.color == null) return
        savedState[KEY_COLOR_SIMILAR] = enabled
        if (enabled == state.value.similarColors) return
        state.update { it.copy(similarColors = enabled) }
    }

    private fun classifyPendingColors() {
        val resolver = colorResolver ?: return
        // Mientras se borra la caché o se lee la de disco no se resuelve nada:
        // al terminar se vuelve a intentar si el filtro por color sigue activo.
        if (clearingColorCache || !colorCacheLoaded) return
        if (colorJob?.isActive == true) return
        val pending = state.value.wallpapers.filter { it.id !in colorCache }
        if (pending.isEmpty()) return
        colorJob = scope.launch {
            state.update { it.copy(classifyingColors = true) }
            try {
                var pendingUpdate = false
                var sinceUpdate = 0
                pending.chunked(COLOR_BATCH_SIZE).forEach { chunk ->
                    val resolved = coroutineScope {
                        chunk.map { wallpaper ->
                            async {
                                val color = try {
                                    resolver.resolve(wallpaper)
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (_: Exception) {
                                    null
                                }
                                wallpaper.id to color
                            }
                        }.awaitAll()
                    }
                    var changed = false
                    resolved.forEach { (id, color) ->
                        // Reinsertar mueve la entrada al final y conserva la
                        // antigüedad real para el tope de la caché.
                        colorCache.remove(id)
                        colorCache[id] = color
                        if (color != null) changed = true
                    }
                    if (changed) {
                        pendingUpdate = true
                        sinceUpdate += chunk.size
                    }
                    // Publicar cada pocos lotes: actualizar la grilla cada
                    // cuatro fondos la recomponía varias veces sin necesidad.
                    if (pendingUpdate && sinceUpdate >= COLOR_UI_BATCH) {
                        state.update {
                            it.copy(wallpaperColors = resolvedColors())
                        }
                        pendingUpdate = false
                        sinceUpdate = 0
                    }
                }
                if (pendingUpdate) {
                    state.update {
                        it.copy(wallpaperColors = resolvedColors())
                    }
                }
            } finally {
                val snapshot = colorCache.toMap()
                withContext(NonCancellable + ioDispatcher) {
                    runCatching { colorCacheStore.write(snapshot) }
                }
                // Solo el job vigente limpia el estado: si el filtro cambió y
                // ya hay otro job clasificando, este (cancelado) no debe
                // pisarlo ni lanzar uno extra.
                if (colorJob === coroutineContext[Job]) {
                    state.update { it.copy(classifyingColors = false) }
                    colorJob = null
                    // Pudieron llegar fondos nuevos mientras el lote anterior
                    // estaba en curso: sus intentos de clasificar se descartaron
                    // porque este job seguía activo. Ahora se retoman.
                    if (state.value.color != null) classifyPendingColors()
                }
            }
        }
    }

    private fun resolvedColors(): Map<String, WallpaperColor> = buildMap {
        colorCache.forEach { (id, color) ->
            if (color != null) put(id, color)
        }
    }

    /**
     * Resuelve la tarjeta de fondo del día. Con elección del día ya guardada
     * en el teléfono se muestra esa sin tocar el servidor; si no, se pide al
     * catálogo la posición del día y se guarda acá. Todos los caminos que no
     * encuentran fondo dejan la tarjeta oculta sin avisos.
     */
    fun loadDailyWallpaper() {
        val date = today()
        val dateKey = date.toString()
        if (dailyWallpaperDate == dateKey && state.value.dailyWallpaper != null) return
        if (dailyJob?.isActive == true) {
            // Un refresh puede llegar justo al cambiar la fecha mientras la
            // tarjeta anterior sigue cargando: se encola para no perder el día.
            dailyPending = if (dateKey != dailyActiveDate) date to dateKey else null
            return
        }
        startDailyLoad(date, dateKey)
    }

    private fun startDailyLoad(date: LocalDate, dateKey: String) {
        dailyActiveDate = dateKey
        dailyJob = scope.launch {
            try {
                if (dailyWallpaperDate != dateKey) {
                    state.update { it.copy(dailyWallpaper = null) }
                }
                val saved = prefs.dailyWallpaper(dateKey)
                if (saved != null) {
                    if (dailyPending == null) {
                        dailyWallpaperDate = dateKey
                        state.update { it.copy(dailyWallpaper = saved) }
                    }
                    return@launch
                }
                val picked = api.loadDailyWallpaper(date.toEpochDay()) ?: run {
                    if (dailyPending == null) dailyWallpaperDate = dateKey
                    return@launch
                }
                if (dailyPending == null) {
                    dailyWallpaperDate = dateKey
                    state.update { it.copy(dailyWallpaper = picked) }
                    prefs.rememberDailyWallpaper(dateKey, picked)
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
            } finally {
                dailyActiveDate = null
                dailyJob = null
                val pending = dailyPending
                dailyPending = null
                if (pending != null && scope.isActive) {
                    startDailyLoad(pending.first, pending.second)
                }
            }
        }
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 300L
        private const val REFRESH_WINDOW_MS = 5 * 60 * 1000L
        private const val COLOR_BATCH_SIZE = 4
        /** Colores resueltos antes de tocar el estado de la pantalla. */
        private const val COLOR_UI_BATCH = 16
    }
}

private fun UiState.feedFilter(offset: Int): WallpaperFilter =
    WallpaperFilter(
        query = query,
        category = category,
        tag = tag,
        tags = tags.toList(),
        offset = offset,
    )

internal const val KEY_QUERY = "query"
internal const val KEY_CATEGORY = "category"
internal const val KEY_TAG = "tag"
internal const val KEY_TAGS = "tags"
internal const val KEY_TAG_CATALOG = "tag_catalog"
internal const val KEY_COLOR_SIMILAR = "color_similar"
internal const val KEY_COLOR = "color"
