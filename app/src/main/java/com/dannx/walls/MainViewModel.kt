package com.dannx.walls

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dannx.walls.data.AppCache
import com.dannx.walls.data.AppCacheStore
import com.dannx.walls.data.AppSettings
import com.dannx.walls.data.AppearancePrefs
import com.dannx.walls.data.AppearanceStore
import com.dannx.walls.data.BulkTagLimit
import com.dannx.walls.data.CategoryAll
import com.dannx.walls.data.CategoryFeatured
import com.dannx.walls.data.ColorCachePrefs
import com.dannx.walls.data.ColorCacheStore
import com.dannx.walls.data.ColorContrast
import com.dannx.walls.data.ColorPaletteStyle
import com.dannx.walls.data.CoilImageCache
import com.dannx.walls.data.CoilWallpaperColorResolver
import com.dannx.walls.data.CollectionDescriptionLimit
import com.dannx.walls.data.CollectionNameLimit
import com.dannx.walls.data.Connectivity
import com.dannx.walls.data.DannXError
import com.dannx.walls.data.EDITOR_CACHE_FOLDER
import com.dannx.walls.data.EmptyAppCache
import com.dannx.walls.data.FeedCache
import com.dannx.walls.data.FeedCacheStore
import com.dannx.walls.data.FolderCache
import com.dannx.walls.data.InMemoryAppearanceStore
import com.dannx.walls.data.LiveMotion
import com.dannx.walls.data.LOCAL_COLLECTION_OWNER
import com.dannx.walls.data.LOCAL_COLLECTION_PREFIX
import com.dannx.walls.data.LocalStore
import com.dannx.walls.data.NoColorCacheStore
import com.dannx.walls.data.Prefs
import com.dannx.walls.data.SHARED_CACHE_FOLDER
import com.dannx.walls.data.StudioEditException
import com.dannx.walls.data.TagCategory
import com.dannx.walls.data.TagsLimit
import com.dannx.walls.data.ThemeMode
import com.dannx.walls.data.UPLOADS_CACHE_FOLDER
import com.dannx.walls.data.WALLPAPER_TMP_FOLDER
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallpaperActions
import com.dannx.walls.data.WallpaperCategory
import com.dannx.walls.data.WallpaperCollection
import com.dannx.walls.data.WallpaperColor
import com.dannx.walls.data.WallpaperColorResolver
import com.dannx.walls.data.WallpaperFilter
import com.dannx.walls.data.WallpaperPage
import com.dannx.walls.data.WallpapersRepository
import com.dannx.walls.data.WidgetSource
import com.dannx.walls.data.WidgetSettings
import com.dannx.walls.data.InMemoryWidgetConfigStore
import com.dannx.walls.data.WidgetConfigStore
import com.dannx.walls.data.WidgetConfigPrefs
import com.dannx.walls.data.InMemoryRotationStore
import com.dannx.walls.data.RotationStore
import com.dannx.walls.data.RotationSource
import com.dannx.walls.data.RotationSettings
import com.dannx.walls.data.RotationPrefs
import com.dannx.walls.data.RotationInterval
import com.dannx.walls.data.WallsApi
import com.dannx.walls.data.allTags
import com.dannx.walls.data.collectTagValues
import com.dannx.walls.data.isLocal
import com.dannx.walls.data.mergeDistinctBy
import com.dannx.walls.data.mergeTagCatalog
import com.dannx.walls.data.primaryTag
import com.dannx.walls.util.WallpaperFiles
import com.dannx.walls.util.WallpaperTarget
import com.dannx.walls.util.StringResolver
import com.dannx.walls.util.get
import com.dannx.walls.util.stringResolver
import java.io.File
import java.time.LocalDate
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * El estado se expone por StateFlow, asi que la instancia es estable: marcarla
 * evita que Compose recomponga la app entera cuando cambia un dato.
 */
@Stable
class MainViewModel(
    private val savedState: SavedStateHandle,
    private val prefs: LocalStore,
    private val api: WallpapersRepository,
    private val cache: FeedCacheStore,
    private val appCache: AppCacheStore = EmptyAppCache,
    private val actions: WallpaperActions,
    private val isOnline: () -> Boolean = { true },
    private val appearance: AppearanceStore = InMemoryAppearanceStore(),
    private val strings: StringResolver = StringResolver { _, _ -> "" },
    private val now: () -> Long = System::currentTimeMillis,
    private val colorResolver: WallpaperColorResolver? = null,
    private val colorCacheStore: ColorCacheStore = NoColorCacheStore,
    /** Pruebas lo reemplazan por su scheduler; en la app es el IO real. */
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val rotationStore: RotationStore = InMemoryRotationStore(),
    private val widgetConfigStore: WidgetConfigStore = InMemoryWidgetConfigStore(),
    private val appContext: Application? = null,
) : ViewModel() {
    private var refreshJob: Job? = null
    private var loadMoreJob: Job? = null
    private var dailyJob: Job? = null
    private var filterJob: Job? = null
    private var colorJob: Job? = null
    /** null = se intentó y no se pudo resolver; evita reintentos infinitos. */
    private val colorCache = LinkedHashMap<String, WallpaperColor?>()
    private var colorCacheLoaded = false
    private var lastFeedRefreshAt: Long? = null
    /**
     * Filas del servidor ya consumidas por el feed actual. Se reinicia con cada
     * primera página y avanza con [WallpaperPage.nextOffset]; usar el tamaño de
     * la lista visible corría el offset cuando el cliente descartaba fondos.
     */
    private var feedOffset = 0
    private var detailJob: Job? = null
    private var detailToken = 0
    private var relatedJob: Job? = null
    private var studioJob: Job? = null
    private var uploadJob: Job? = null
    private var favoritesJob: Job? = null
    private var downloadsJob: Job? = null
    /** Inicio de sesión y restauración: se cancelan al cerrar sesión. */
    private var authJob: Job? = null
    private val _state = MutableStateFlow(
        UiState(
            favorites = prefs.favorites(),
            session = null,
            sessionRestoring = api.isConfigured,
            isDemo = !api.isConfigured,
            onboardingDone = prefs.onboardingDone(),
            downloadedIds = prefs.downloadedIds(),
            query = savedState.get<String>(KEY_QUERY) ?: "",
            recentSearches = prefs.recentSearches(),
            category = savedState.get<String>(KEY_CATEGORY),
            tags = savedState.get<List<String>>(KEY_TAGS)?.toSet()
                ?: savedState.get<String>(KEY_TAG)?.let { listOf(it) }?.toSet()
                ?: emptySet(),
            tagCatalog = savedState.get<List<String>>(KEY_TAG_CATALOG) ?: emptyList(),
            color = WallpaperColor.fromKey(savedState.get<String>(KEY_COLOR)),
            similarColors = savedState.get<Boolean>(KEY_COLOR_SIMILAR) ?: false,
            selectedUploadUri = savedState.get<String>(KEY_UPLOAD_URI),
            themeMode = appearance.themeMode(),
            liteMode = appearance.liteMode(),
            liveMotion = appearance.liveMotion(),
            openEditorOnApply = appearance.openEditorOnApply(),
            colorSeed = appearance.colorSeed(),
            paletteStyle = appearance.paletteStyle(),
            contrastLevel = appearance.contrastLevel(),
            amoled = appearance.amoled(),
            appSettings = prefs.appSettings(),
            rotation = rotationStore.rotationSettings(),
            widgetSettings = widgetConfigStore.widgetSettings(0),
            syncWithWallpaper = appearance.syncWithWallpaper(),
        ),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()
    private val _actionState = MutableStateFlow(ActionState())
    val actionState: StateFlow<ActionState> = _actionState.asStateFlow()

    // Bloques extraídos de este ViewModel; mantienen la misma API pública.
    private val appearanceController = AppearanceController(
        scope = viewModelScope,
        state = _state,
        prefs = prefs,
        appearance = appearance,
        appCache = appCache,
        strings = strings,
    )
    private val rotationController = RotationController(
        appContext = appContext,
        state = _state,
        rotationStore = rotationStore,
        widgetStore = widgetConfigStore,
    )
    private val backupController: BackupController? = appContext?.let { app ->
        BackupController(
            appContext = app,
            scope = viewModelScope,
            state = _state,
            prefs = prefs,
            appearance = appearance,
            rotationStore = rotationStore,
            widgetStore = widgetConfigStore,
            strings = strings,
            ioDispatcher = ioDispatcher,
            applyImportedFavorites = { imported ->
                _state.update { st ->
                    st.copy(
                        favorites = imported,
                        favoriteExtras = st.favoriteExtras.filter { it.id in imported },
                    )
                }
            },
            reloadCollections = { reloadCollectionsQuietly() },
        )
    }

    private val favoritesController = FavoritesController(
        state = _state,
        prefs = prefs,
        strings = strings,
    )
    private val wallpaperActionsController = WallpaperActionsController(
        scope = viewModelScope,
        state = _state,
        actionState = _actionState,
        prefs = prefs,
        actions = actions,
        strings = strings,
        wallpaperById = { id -> _state.value.wallpaperById(id) },
        userMessage = { error -> error.userMessage() },
    )
    private val collectionsController = CollectionsController(
        scope = viewModelScope,
        state = _state,
        prefs = prefs,
        api = api,
        cache = cache,
        strings = strings,
        cacheFeedItems = { items -> cacheFeed(items) },
        saveLocalCollections = { items -> saveLocalCollections(items) },
        isLocalCollection = { id -> isLocalCollection(id) },
        reloadCollectionsQuietly = { reloadCollectionsQuietly() },
        afterError = { state, error -> state.afterError(error) },
        userMessage = { error -> error.userMessage() },
    )

    init {
        restoreSession()
        viewModelScope.launch {
            // El archivo de colores puede tener cientos de entradas y no debe
            // retrasar el primer frame; se lee en segundo plano.
            val stored = withContext(ioDispatcher) { colorCacheStore.read() }
            colorCache.putAll(stored)
            colorCacheLoaded = true
            if (_state.value.color != null) classifyPendingColors()
        }
        viewModelScope.launch {
            // Lo guardado se pinta en cuanto está listo: en un arranque normal
            // no hay esqueleto de por medio.
            try {
                loadFromCache()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Sin caché legible el arranque sigue por la red.
            }
        }
        viewModelScope.launch {
            // La primera página no espera a que termine de decodificarse el
            // caché: ambos compiten y gana lo que llegue antes. Si la red
            // responde primero, `loadFromCache` ve contenido y no lo pisa.
            loadDailyWallpaper()
            if (isOnline()) {
                loadFeed(reloadMeta = true, preserveFeed = true, silent = true)
            }
        }
    }

    /**
     * Pinta lo guardado en disco. Sin red es lo único que se muestra; con red
     * sirve de contenido provisional mientras llega la primera página. Sin
     * sesión nunca se muestran colecciones privadas cacheadas.
     *
     * @return true si había algo guardado para mostrar.
     */
    private suspend fun loadFromCache(): Boolean {
        val online = isOnline()
        // `session` viene de prefs para no parpadear la UI, pero solo es
        // confiable después de refreshSession(): hasta entonces el cache
        // privado podría pertenecer a un token ya rechazado.
        val hasSession = _state.value.sessionValidated && _state.value.session != null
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
        _state.update { state ->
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
        if (hydrated && _state.value.color != null) classifyPendingColors()
        return hydrated
    }

    /** Une las colecciones guardadas en el teléfono con las del servidor. */
    private fun mergedWithLocal(remote: List<WallpaperCollection>): List<WallpaperCollection> {
        val locals = prefs.localCollections()
            .filter { !api.isConfigured || it.isLocal }
        return mergeDistinctBy(locals, remote) { it.id }
    }

    private fun isLocalCollection(collectionId: String): Boolean =
        collectionId.startsWith(LOCAL_COLLECTION_PREFIX) ||
            _state.value.collectionItems.firstOrNull { it.id == collectionId }?.isLocal == true

    /** En instalaciones reales solo las colecciones locales van al teléfono. */
    private fun saveLocalCollections(items: List<WallpaperCollection>) {
        prefs.saveLocalCollections(
            if (api.isConfigured) items.filter { it.isLocal } else items,
        )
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
        if (!isOnline()) return
        loadFeed(reloadMeta = false, preserveFeed = false)
    }

    private fun loadFeed(
        reloadMeta: Boolean,
        preserveFeed: Boolean,
        silent: Boolean = false,
    ) {
        refreshJob?.cancel()
        loadMoreJob?.cancel()
        // La primera página vuelve a empezar: cualquier offset anterior deja de
        // valer, aunque el pedido falle y quede el feed viejo en pantalla.
        feedOffset = 0
        refreshJob = viewModelScope.launch {
            val snapshot = _state.value
            val filter = snapshot.feedFilter(offset = 0)
            val hasContent = snapshot.wallpapers.isNotEmpty() ||
                (reloadMeta && snapshot.collectionItems.isNotEmpty())
            _state.update {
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
                        async { loadCategoriesOrEmpty(_state.value.categories) }
                    } else {
                        null
                    }
                    val tagRules = if (reloadMeta) {
                        async { loadTagCategoriesOrEmpty(_state.value.tagCategories) }
                    } else {
                        null
                    }
                    val settings = if (reloadMeta) {
                        async { loadAppSettingsOrFallback(_state.value.appSettings) }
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
                val current = _state.value
                val trashedIds = current.trashWallpapers.map { it.id }.toSet()
                val fresh = loaded.page.items
                    .filterNot { it.isDeleted || it.id in trashedIds }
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
                _state.update {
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
                if (_state.value.color != null) classifyPendingColors()
                if (preserveFeed) {
                    pruneLocalCollections()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val kind = error.kind()
                val expired = error is DannXError.SessionExpired
                val current = _state.value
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
                val fallbackWallpapers = current.wallpapers.ifEmpty { cachedWallpapers }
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
                _state.update {
                    it.copy(
                        feed = if (fallbackWallpapers.isEmpty()) {
                            LoadState.Error(error.userMessage(), kind)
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
                        adminWallpapers = if (expired) emptyList() else it.adminWallpapers,
                        trashWallpapers = if (expired) emptyList() else it.trashWallpapers,
                        message = if (notify) error.userMessage() else it.message,
                        offline = fallbackWallpapers.isNotEmpty() && kind == ErrorKind.OFFLINE,
                        refreshing = false,
                        loadingMore = false,
                        hasMore = fallbackWallpapers.isNotEmpty() && current.hasMore,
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
     * Si un fondo local ya no existe en el servidor se quita sin avisar, para
     * que la colección y su contador sigan siendo confiables.
     */
    private fun pruneLocalCollections() {
        if (!api.isConfigured) return
        val current = _state.value
        val locals = current.collectionItems.filter { it.isLocal }
        if (locals.isEmpty()) return
        viewModelScope.launch {
            val known = (current.wallpapers + cache.readWallpapers()).map { it.id }.toSet()
            val missing = locals
                .flatMap { it.wallpaperIds }
                .filterNot { it in known }
                .distinct()
            if (missing.isEmpty()) return@launch
            val loaded = try {
                api.loadWallpapersByIds(missing)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Sin red no se borra nada: el próximo refresco lo reintenta.
                return@launch
            }
            if (loaded.isNotEmpty()) {
                cacheFeed(loaded)
            }
            val available = known + loaded.map { it.id }
            var changed = false
            val pruned = _state.value.collectionItems.map { collection ->
                if (!collection.isLocal) {
                    collection
                } else {
                    val ids = collection.wallpaperIds.filter { it in available }
                    if (ids.size == collection.wallpaperIds.size) {
                        collection
                    } else {
                        changed = true
                        collection.copy(wallpaperIds = ids)
                    }
                }
            }
            if (!changed) return@launch
            saveLocalCollections(pruned)
            _state.update {
                it.copy(
                    collectionItems = pruned,
                    collections = if (pruned.isEmpty()) {
                        LoadState.Empty
                    } else {
                        LoadState.Content(pruned)
                    },
                )
            }
        }
    }

    /**
     * Pide la página siguiente del feed actual. Si el usuario cambió de
     * filtro mientras viajaba la respuesta, el resultado se descarta.
     */
    fun loadMore() {
        val snapshot = _state.value
        if (!snapshot.hasMore || snapshot.loadingMore || snapshot.refreshing) return
        if (refreshJob?.isActive == true) return
        val filter = snapshot.feedFilter(offset = feedOffset)
        if (filter.offset <= 0) return
        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            _state.update { it.copy(loadingMore = true, loadMoreError = null) }
            try {
                val page = api.loadWallpapersPage(filter)
                val current = _state.value
                if (current.query != filter.query ||
                    current.category != filter.category ||
                    current.tag != filter.tag ||
                    current.tags.toList() != filter.tags
                ) {
                    _state.update { it.copy(loadingMore = false) }
                    return@launch
                }
                val trashedIds = current.trashWallpapers.map { it.id }.toSet()
                val fresh = page.items.filterNot { it.isDeleted || it.id in trashedIds }
                val merged = mergeDistinctBy(current.wallpapers, fresh) { it.id }
                feedOffset = page.nextOffset
                _state.update {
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
                if (_state.value.color != null) classifyPendingColors()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        loadingMore = false,
                        loadMoreError = error.userMessage(),
                    )
                }
            }
        }
    }

    /**
     * Resuelve un fondo por id para la pantalla de detalle. Nunca navega ni
     * cierra la pantalla: primero busca en memoria, después en la caché y por
     * último en el servidor.
     */
    fun loadWallpaperDetail(id: String, force: Boolean = false) {
        val wallpaperId = id.trim()
        if (wallpaperId.isBlank()) {
            _state.update {
                it.copy(
                    detailWallpaperId = id,
                    detailWallpaper = LoadState.Error(
                        strings.get(R.string.detail_wallpaper_missing),
                        ErrorKind.UNEXPECTED,
                    ),
                )
            }
            return
        }
        val current = _state.value
        if (current.detailWallpaperId != wallpaperId && current.detailRelated.isNotEmpty()) {
            _state.update { it.copy(detailRelated = emptyList()) }
        }
        if (!force) {
            if (current.detailWallpaperId == wallpaperId &&
                current.detailWallpaper is LoadState.Content
            ) {
                return
            }
            if (current.detailWallpaperId == wallpaperId &&
                current.detailWallpaper is LoadState.Loading &&
                detailJob?.isActive == true
            ) {
                return
            }
            current.wallpaperById(wallpaperId)?.let { wallpaper ->
                detailToken += 1
                detailJob?.cancel()
                _state.update {
                    it.copy(
                        detailWallpaperId = wallpaperId,
                        detailWallpaper = LoadState.Content(wallpaper),
                    )
                }
                return
            }
        }

        val token = ++detailToken
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            _state.update {
                if (detailToken != token) {
                    it
                } else {
                    it.copy(
                        detailWallpaperId = wallpaperId,
                        detailWallpaper = LoadState.Loading,
                    )
                }
            }
            try {
                val cached = cache.readWallpapers().firstOrNull { it.id == wallpaperId }
                if (detailToken != token) return@launch
                if (cached != null) {
                    _state.update {
                        it.copy(
                            detailWallpaperId = wallpaperId,
                            detailWallpaper = LoadState.Content(cached),
                        )
                    }
                    return@launch
                }
                val remote = api.loadWallpaper(wallpaperId)
                if (detailToken != token) return@launch
                if (remote == null) {
                    _state.update {
                        it.copy(
                            detailWallpaperId = wallpaperId,
                            detailWallpaper = LoadState.Error(
                                strings.get(R.string.detail_wallpaper_missing),
                                ErrorKind.UNEXPECTED,
                            ),
                        )
                    }
                    return@launch
                }
                cacheFeed(listOf(remote))
                if (detailToken != token) return@launch
                _state.update {
                    it.copy(
                        detailWallpaperId = wallpaperId,
                        detailWallpaper = LoadState.Content(remote),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (detailToken == token) {
                    _state.update {
                        it.copy(
                            detailWallpaperId = wallpaperId,
                            detailWallpaper = LoadState.Error(error.userMessage(), error.kind()),
                        )
                    }
                }
            }
        }
    }

    fun clearWallpaperDetail() {
        detailToken += 1
        detailJob?.cancel()
        relatedJob?.cancel()
        _state.update {
            it.copy(
                detailWallpaperId = null,
                detailWallpaper = null,
                detailRelated = emptyList(),
            )
        }
    }

    /**
     * Arma la fila de fondos parecidos al que se está viendo. Primero usa lo
     * que ya está en memoria y en la caché; si no alcanza, pregunta al
     * servidor por la misma categoría o por las mismas etiquetas. Nunca incluye
     * al fondo actual y deja como máximo [RELATED_LIMIT] elementos.
     */
    fun loadRelatedWallpapers(current: Wallpaper) {
        relatedJob?.cancel()
        // La base se arma una vez: antes se reconstruía en cada uno de los tres
        // rankings (memoria, caché y servidor).
        val base = relatedCandidates()
        val local = relatedWallpapers(current, base)
        _state.update { it.copy(detailRelated = local) }
        if (local.size >= RELATED_LIMIT) return

        relatedJob = viewModelScope.launch {
            val cached = try {
                cache.readWallpapers()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                emptyList()
            }
            if (_state.value.detailWallpaperId != current.id) return@launch
            val withCache = relatedWallpapers(current, base + cached)
            if (withCache != _state.value.detailRelated) {
                _state.update { it.copy(detailRelated = withCache) }
            }
            if (withCache.size >= RELATED_LIMIT || !isOnline() || !api.isConfigured) {
                return@launch
            }
            val remote = relatedFromServer(current)
            if (_state.value.detailWallpaperId != current.id) return@launch
            val ranked = relatedWallpapers(current, base + cached + remote)
            _state.update { it.copy(detailRelated = ranked) }
        }
    }

    /**
     * Ordena candidatos por parecido: cada etiqueta compartida pesa más que
     * compartir la categoría, porque describe mejor el contenido.
     */
    internal fun relatedWallpapers(
        current: Wallpaper,
        candidates: List<Wallpaper>,
        limit: Int = RELATED_LIMIT,
    ): List<Wallpaper> {
        val currentTags = current.lowerTags.toSet()
        val category = current.category.trim()
        val categoryKey = category.lowercase(Locale.ROOT)
        return candidates.asSequence()
            .filter { it.id != current.id && !it.isDeleted && !it.isArchived }
            .distinctBy { it.id }
            .mapNotNull { candidate ->
                val shared = if (currentTags.isEmpty()) {
                    0
                } else {
                    candidate.lowerTags.count { it in currentTags }
                }
                val sameCategory = categoryKey.isNotEmpty() &&
                    candidate.lowerCategory == categoryKey
                val score = shared * 2 + if (sameCategory) 1 else 0
                // Sin parecido no llega a la lista: se descarta antes de
                // reservar el triple y de ordenar, igual que el filtro
                // posterior pero sin crearlo para cada candidato.
                if (score <= 0) {
                    null
                } else {
                    Triple(
                        candidate,
                        score,
                        candidate.title.lowercase(Locale.ROOT),
                    )
                }
            }
            .sortedWith(
                compareByDescending<Triple<Wallpaper, Int, String>> { it.second }
                    .thenByDescending { it.first.createdAt }
                    .thenBy { it.third },
            )
            .map { it.first }
            .take(limit)
            .toList()
    }

    private fun relatedCandidates(): List<Wallpaper> {
        val state = _state.value
        return buildList {
            addAll(state.wallpapers)
            addAll(state.adminWallpapers)
            state.dailyWallpaper?.let { add(it) }
        }
    }

    private suspend fun relatedFromServer(current: Wallpaper): List<Wallpaper> {
        val collected = mutableListOf<Wallpaper>()
        suspend fun fetch(filter: WallpaperFilter) {
            try {
                collected += api.loadWallpapersPage(filter).items
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // La sección es opcional: si falla, se queda con lo que ya tenía.
            }
        }
        if (current.tags.isNotEmpty()) {
            fetch(WallpaperFilter(tags = current.tags))
        } else if (current.category.isNotBlank()) {
            fetch(WallpaperFilter(category = current.category))
        }
        if (relatedWallpapers(current, collected).size < RELATED_LIMIT &&
            current.tags.isNotEmpty() &&
            current.category.isNotBlank()
        ) {
            fetch(WallpaperFilter(category = current.category))
        }
        return collected
    }
    private fun UiState.wallpaperById(id: String): Wallpaper? =
        (wallpapers + adminWallpapers).firstOrNull { it.id == id }
            ?: (detailWallpaper as? LoadState.Content<Wallpaper>)?.data?.takeIf { it.id == id }

    /**
     * Conserva los fondos viejos que no vinieron en la página nueva para que
     * el modo offline siga teniendo contenido, sin pasar el límite de la caché.
     */
    private suspend fun cacheFeed(items: List<Wallpaper>) {
        val cached = cache.readWallpapers()
            .filterNot { it.isArchived || it.isDeleted }
        val fresh = items.filterNot { it.isArchived || it.isDeleted }
        cache.writeWallpapers(
            mergeDistinctBy(fresh, cached) { it.id }.take(FeedCache.MAX_WALLPAPERS),
        )
    }

    private fun UiState.feedFilter(offset: Int): WallpaperFilter =
        WallpaperFilter(
            query = query,
            category = category,
            tag = tag,
            tags = tags.toList(),
            offset = offset,
        )

    /**
     * Refresca al volver de segundo plano sin perder las páginas cargadas ni
     * mover el scroll. Si la persona volvió hace menos de cinco minutos no se
     * consulta de nuevo.
     */
    fun refreshIfOnline() {
        if (!isOnline()) return
        if (refreshJob?.isActive == true) return
        val last = lastFeedRefreshAt
        if (last != null && now() - last < REFRESH_WINDOW_MS) return
        loadFeed(reloadMeta = false, preserveFeed = true, silent = true)
    }

    fun setQuery(value: String) {
        savedState[KEY_QUERY] = value
        if (value == _state.value.query) return
        _state.update { it.copy(query = value) }
        filterJob?.cancel()
        // Borrar todo vuelve al feed principal al instante, sin esperar.
        if (value.isBlank()) {
            filterJob = null
            reloadFeed()
            return
        }
        filterJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            if (_state.value.query == value) reloadFeed()
        }
    }

    fun rememberCurrentSearch() {
        val query = _state.value.query
        if (query.isBlank()) return
        prefs.rememberSearch(query)
        _state.update { it.copy(recentSearches = prefs.recentSearches()) }
    }

    fun clearRecentSearches() {
        prefs.clearRecentSearches()
        _state.update { it.copy(recentSearches = emptyList()) }
    }

    fun setCategory(value: String?) {
        savedState[KEY_CATEGORY] = value
        _state.update { it.copy(category = value) }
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
        val current = _state.value.tags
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
        _state.update { it.copy(tags = next) }
        filterJob?.cancel()
        reloadFeed()
    }

    /**
     * Activa o quita el filtro por color. La clasificación es perezosa: recién
     * al elegir un color se analizan las miniaturas que falten.
     */
    fun setColor(value: WallpaperColor?) {
        savedState[KEY_COLOR] = value?.key
        if (value == _state.value.color) return
        if (value == null) {
            savedState[KEY_COLOR_SIMILAR] = false
            colorJob?.cancel()
            colorJob = null
            _state.update {
                it.copy(color = null, similarColors = false, classifyingColors = false)
            }
            return
        }
        _state.update { it.copy(color = value) }
        classifyPendingColors()
    }

    /** Amplía el filtro al color elegido y sus vecinos ya cacheados. */
    fun setColorSimilar(enabled: Boolean) {
        if (_state.value.color == null) return
        savedState[KEY_COLOR_SIMILAR] = enabled
        if (enabled == _state.value.similarColors) return
        _state.update { it.copy(similarColors = enabled) }
    }

    private fun classifyPendingColors() {
        val resolver = colorResolver ?: return
        // Mientras se lee la caché de disco no se resuelve nada: al terminar
        // se vuelve a intentar si el filtro por color sigue activo.
        if (!colorCacheLoaded) return
        if (colorJob?.isActive == true) return
        val pending = _state.value.wallpapers.filter { it.id !in colorCache }
        if (pending.isEmpty()) return
        colorJob = viewModelScope.launch {
            _state.update { it.copy(classifyingColors = true) }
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
                        _state.update {
                            it.copy(wallpaperColors = resolvedColors())
                        }
                        pendingUpdate = false
                        sinceUpdate = 0
                    }
                }
                if (pendingUpdate) {
                    _state.update {
                        it.copy(wallpaperColors = resolvedColors())
                    }
                }
            } finally {
                val snapshot = colorCache.toMap()
                withContext(NonCancellable + ioDispatcher) {
                    runCatching { colorCacheStore.write(snapshot) }
                }
                _state.update { it.copy(classifyingColors = false) }
            }
        }
    }

    private fun resolvedColors(): Map<String, WallpaperColor> = buildMap {
        colorCache.forEach { (id, color) ->
            if (color != null) put(id, color)
        }
    }

    fun setSelectedUploadUri(uri: String?) {
        savedState[KEY_UPLOAD_URI] = uri
        _state.update { it.copy(selectedUploadUri = uri) }
    }

    /**
     * Completa la pestaña de Favoritos con los fondos guardados que no están en
     * el feed actual: los que se marcaron desde una búsqueda, un filtro o una
     * página que ya no está en memoria. Se guardan en [UiState.favoriteExtras]
     * para no alterar el feed de Inicio.
     */
    fun loadMissingFavorites() {
        val current = _state.value
        if (current.favorites.isEmpty()) return
        if (!current.isDemo && !isOnline()) return
        if (favoritesJob?.isActive == true) return
        val inMemory = (current.wallpapers + current.favoriteExtras)
            .map { it.id }
            .toSet()
        val missing = current.favorites.filterNot { it in inMemory }
        if (missing.isEmpty()) return
        favoritesJob = viewModelScope.launch {
            _state.update { it.copy(loadingFavorites = true) }
            try {
                val loaded = try {
                    api.loadWallpapersByIds(missing)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // Sin red se reintenta la próxima vez que se abre Favoritos.
                    return@launch
                }
                if (loaded.isEmpty()) return@launch
                cacheFeed(loaded)
                _state.update { state ->
                    val known = (state.wallpapers + state.favoriteExtras)
                        .map { it.id }
                        .toSet()
                    val extras = mergeDistinctBy(
                        state.favoriteExtras,
                        loaded.filterNot { it.id in known },
                    ) { it.id }
                    state.copy(favoriteExtras = extras)
                }
            } finally {
                _state.update { it.copy(loadingFavorites = false) }
            }
        }
    }

    /**
     * Completa la fila de descargas de Inicio con los fondos que la persona
     * guardó en el teléfono, de lo último bajado a lo primero. Los que ya
     * están en memoria no piden red; el resto se pide por id, igual que los
     * favoritos fuera del feed. Sin red queda lo que haya en memoria y se
     * reintenta la próxima vez que se abre Inicio.
     */
    fun loadMissingDownloads() {
        val current = _state.value
        if (current.downloadedIds.isEmpty()) return
        if (downloadsJob?.isActive == true) return
        // El conjunto conserva el orden en que se bajaron (el mapa de Prefs
        // inserta al final cada descarga nueva); al revés queda lo último
        // bajado primero.
        val orderedIds = current.downloadedIds.toList().asReversed()
        val known = (current.wallpapers + current.downloadedExtras)
            .associateBy { it.id }
        val missing = orderedIds.filterNot { it in known }
        if (missing.isEmpty()) {
            val extras = orderedIds.mapNotNull { known[it] }
            if (extras != current.downloadedExtras) {
                _state.update { it.copy(downloadedExtras = extras) }
            }
            return
        }
        if (!current.isDemo && !isOnline()) {
            _state.update { state ->
                val remembered = (state.wallpapers + state.downloadedExtras)
                    .associateBy { it.id }
                state.copy(
                    downloadedExtras = state.downloadedIds.toList().asReversed()
                        .mapNotNull { remembered[it] },
                )
            }
            return
        }
        downloadsJob = viewModelScope.launch {
            val loaded = try {
                api.loadWallpapersByIds(missing)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Sin red se reintenta la próxima vez que se abre Inicio.
                emptyList()
            }
            if (loaded.isNotEmpty()) cacheFeed(loaded)
            _state.update { state ->
                val resolved = (state.wallpapers + state.downloadedExtras + loaded)
                    .associateBy { it.id }
                state.copy(
                    downloadedExtras = state.downloadedIds.toList().asReversed()
                        .mapNotNull { resolved[it] },
                )
            }
        }
    }

    fun signIn(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _state.update { it.copy(message = strings.get(R.string.msg_enter_credentials)) }
            return
        }
        authJob = viewModelScope.launch {
            _state.update { it.copy(authBusy = true) }
            try {
                val session = api.signIn(email, password)
                val collections = loadCollectionsOrEmpty(_state.value.collectionItems)
                _state.update {
                    it.copy(
                        authBusy = false,
                        session = session,
                        sessionValidated = true,
                        collectionItems = collections,
                        collections = if (collections.isEmpty()) {
                            LoadState.Empty
                        } else {
                            LoadState.Content(collections)
                        },
                        message = strings.get(R.string.msg_signed_in, session.email),
                        messageAction = null,
                    )
                }
                // StudioScreen observa el cambio de sesión y dispara la carga
                // del Estudio una sola vez.
            } catch (error: Exception) {
                _state.update { it.afterError(error) }
            }
        }
    }

    /**
     * Señal en la memoria del proceso de que la pantalla señuelo se abrió en
     * esta corrida de la app. Al girar el teléfono el ViewModel sobrevive y la
     * marca sigue en pie; si Android recreó el proceso, arranca en false y la
     * navegación vuelve al Inicio en lugar de restaurar pantallas privadas.
     */
    private var decoyOpenedInThisProcess = false

    val decoyVisited: Boolean
        get() = decoyOpenedInThisProcess

    fun rememberDecoyOpened() {
        decoyOpenedInThisProcess = true
    }

    fun signOut() {
        authJob?.cancel()
        studioJob?.cancel()
        refreshJob?.cancel()
        loadMoreJob?.cancel()
        filterJob?.cancel()
        detailJob?.cancel()
        collectionsController.cancelDetailLoad()
        uploadJob?.cancel()
        favoritesJob?.cancel()
        wallpaperActionsController.cancelAction()
        decoyOpenedInThisProcess = false
        // Revocar en el servidor antes de borrar el token local: un token
        // copiado no debe seguir vivo tras cerrar sesión. El descifrado del
        // Keystore y el borrado de la sesión corren en IO.
        viewModelScope.launch {
            val accessToken = withContext(ioDispatcher) {
                prefs.session()?.token.also { prefs.clearSession() }
            }
            api.revokeSession(accessToken)
        }
        prefs.removeFavorites(prefs.favorites())
        prefs.clearRecentSearches()
        prefs.clearDownloads()
        savedState[KEY_UPLOAD_URI] = null
        val fallback = mergedWithLocal(
            _state.value.collectionItems.filter { it.isLocal || it.isPublic },
        )
        _state.update {
            it.copy(
                session = null,
                sessionValidated = false,
                sessionRestoring = false,
                adminWallpapers = emptyList(),
                trashWallpapers = emptyList(),
                favorites = emptySet(),
                recentSearches = emptyList(),
                downloadedIds = emptySet(),
                downloadedExtras = emptyList(),
                collectionItems = fallback,
                collections = if (fallback.isEmpty()) {
                    LoadState.Empty
                } else {
                    LoadState.Content(fallback)
                },
                selectedUploadUri = null,
                uploading = false,
                refreshing = false,
                authBusy = false,
                studioBusy = false,
                collectionBusy = false,
                message = strings.get(R.string.msg_signed_out),
                messageAction = null,
                downloadPrompt = null,
                detailWallpaperId = null,
                detailWallpaper = null,
                detailRelated = emptyList(),
                detailCollectionId = null,
                detailCollection = null,
            )
        }
        viewModelScope.launch {
            // La caché puede contener colecciones privadas de la sesión que se
            // acaba de cerrar: se limpia antes de volver a cargar las públicas.
            cache.writeCollections(emptyList())
            val collections = loadCollectionsOrEmpty(fallback)
            cache.writeCollections(collections.filter { it.isPublic && !it.isLocal })
            _state.update {
                it.copy(
                    collectionItems = collections,
                    collections = if (collections.isEmpty()) {
                        LoadState.Empty
                    } else {
                        LoadState.Content(collections)
                    },
                )
            }
        }
    }

    fun uploadWallpaper(
        uri: Uri,
        title: String,
        category: String,
        categoryId: String?,
        tags: List<String>,
        collectionId: String?,
    ) {
        uploadJob = viewModelScope.launch {
            _state.update { it.copy(uploading = true) }
            try {
                val outcome = api.uploadWallpaper(
                    uri = uri,
                    title = title,
                    category = category,
                    categoryId = categoryId,
                    tags = tags,
                    collectionId = collectionId,
                )
                if (outcome.alreadyExists) {
                    _state.update {
                        it.copy(
                            uploading = false,
                            message = strings.get(R.string.msg_wallpaper_exists),
                            messageAction = null,
                        )
                    }
                    return@launch
                }
                val created = outcome.wallpaper
                val collections = loadCollectionsOrEmpty(_state.value.collectionItems)
                _state.update {
                    val updatedWallpapers = listOf(created) +
                        it.wallpapers.filterNot { w -> w.id == created.id }
                    it.copy(
                        uploading = false,
                        feed = LoadState.Content(updatedWallpapers),
                        wallpapers = updatedWallpapers,
                        adminWallpapers = listOf(created) +
                            it.adminWallpapers.filterNot { w -> w.id == created.id },
                        tagCatalog = mergeTagCatalog(it.tagCatalog, listOf(created)),
                        collectionItems = collections,
                        collections = if (collections.isEmpty()) {
                            LoadState.Empty
                        } else {
                            LoadState.Content(collections)
                        },
                        uploadSuccessCount = it.uploadSuccessCount + 1,
                        message = if (outcome.warning != null) {
                            strings.get(R.string.msg_uploaded_without_collection)
                        } else {
                            strings.get(R.string.msg_wallpaper_published)
                        },
                        messageAction = null,
                    )
                }
            } catch (error: CancellationException) {
                _state.update { it.copy(uploading = false) }
                throw error
            } catch (error: Exception) {
                Log.w("DannX", "No se pudo subir el wallpaper", error)
                _state.update { it.afterError(error, error.uploadMessage()) }
            }
        }
    }

    /**
     * Carga la lista completa del Estudio, incluyendo fondos archivados.
     */
    fun loadStudio() {
        val current = _state.value
        if (current.isDemo) {
            _state.update { it.copy(adminWallpapers = it.wallpapers) }
            return
        }
        if (current.session == null) return
        studioJob?.cancel()
        studioJob = viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                val walls = api.loadAdminWallpapers()
                val categories = loadCategoriesOrEmpty(_state.value.categories)
                _state.update {
                    it.copy(
                        adminWallpapers = walls.filterNot { w -> w.isDeleted },
                        trashWallpapers = walls.filter { w -> w.isDeleted },
                        categories = categories,
                        studioBusy = false,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _state.update { it.afterError(error) }
            }
        }
    }

    fun saveAppSettings(tagline: String, bannerText: String, bannerEnabled: Boolean) {
        val clean = AppSettings(
            tagline = tagline,
            bannerText = bannerText,
            bannerEnabled = bannerEnabled,
        ).normalized()
        if (_state.value.isDemo) {
            prefs.saveAppSettings(clean)
            _state.update {
                it.copy(
                    appSettings = clean,
                    message = strings.get(R.string.msg_app_settings_saved),
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                val saved = api.saveAppSettings(clean)
                prefs.saveAppSettings(saved)
                _state.update {
                    it.copy(
                        studioBusy = false,
                        appSettings = saved,
                        message = strings.get(R.string.msg_app_settings_saved),
                    )
                }
            } catch (error: Exception) {
                _state.update { it.afterError(error) }
            }
        }
    }

    fun createCategory(name: String) {
        val clean = name.trim().take(40)
        if (clean.isBlank()) {
            _state.update { it.copy(message = strings.get(R.string.msg_category_name_required)) }
            return
        }
        if (isReservedCategoryName(clean)) {
            _state.update { it.copy(message = strings.get(R.string.msg_name_reserved)) }
            return
        }
        val position = (_state.value.categories.maxOfOrNull { it.position } ?: -1) + 1
        if (_state.value.isDemo) {
            val created = WallpaperCategory(
                id = "local-category-${UUID.randomUUID()}",
                name = clean,
                position = position,
            )
            _state.update {
                it.copy(
                    categories = it.categories + created,
                    message = strings.get(R.string.msg_category_created, clean),
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                val created = api.createCategory(clean, position)
                _state.update {
                    it.copy(
                        studioBusy = false,
                        categories = (it.categories + created)
                            .distinctBy { c -> c.id }
                            .sortedWith(compareBy({ c -> c.position }, { c -> c.name })),
                        message = strings.get(R.string.msg_category_created, created.name),
                    )
                }
            } catch (error: Exception) {
                _state.update {
                    it.afterError(error)
                }
            }
        }
    }

    fun updateCategory(categoryId: String, name: String) {
        val category = _state.value.categories.firstOrNull { it.id == categoryId } ?: return
        val clean = name.trim().take(40)
        if (clean.isBlank()) {
            _state.update { it.copy(message = strings.get(R.string.msg_category_name_required)) }
            return
        }
        if (isReservedCategoryName(clean)) {
            _state.update { it.copy(message = strings.get(R.string.msg_name_reserved)) }
            return
        }
        if (_state.value.isDemo) {
            _state.update {
                it.copy(
                    categories = it.categories.map { c ->
                        if (c.id == categoryId) c.copy(name = clean) else c
                    },
                    wallpapers = it.wallpapers.map { w ->
                        if (w.categoryId == categoryId) w.copy(category = clean) else w
                    },
                    adminWallpapers = it.adminWallpapers.map { w ->
                        if (w.categoryId == categoryId) w.copy(category = clean) else w
                    },
                    message = strings.get(R.string.msg_category_updated),
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                val updated = api.updateCategory(categoryId, clean, category.position)
                _state.update {
                    it.copy(
                        studioBusy = false,
                        categories = it.categories.map { c ->
                            if (c.id == categoryId) updated else c
                        },
                        wallpapers = it.wallpapers.map { w ->
                            if (w.categoryId == categoryId) w.copy(category = updated.name) else w
                        },
                        adminWallpapers = it.adminWallpapers.map { w ->
                            if (w.categoryId == categoryId) w.copy(category = updated.name) else w
                        },
                        message = strings.get(R.string.msg_category_renamed),
                    )
                }
            } catch (error: Exception) {
                handleBulkFailure(error)
            }
        }
    }

    fun moveCategory(categoryId: String, direction: Int) {
        if (direction == 0) return
        val ordered = _state.value.categories.sortedBy { it.position }
        val index = ordered.indexOfFirst { it.id == categoryId }
        if (index < 0) return
        val targetIndex = index + direction
        if (targetIndex !in ordered.indices) return

        val reordered = ordered.toMutableList().apply {
            val item = removeAt(index)
            add(targetIndex, item)
        }.mapIndexed { position, category -> category.copy(position = position) }
        val oldPositions = ordered.associate { it.id to it.position }
        val changed = reordered.filter { oldPositions[it.id] != it.position }

        if (_state.value.isDemo) {
            _state.update {
                it.copy(
                    categories = reordered,
                    message = strings.get(R.string.msg_order_updated),
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                changed.forEach { category ->
                    api.updateCategory(category.id, category.name, category.position)
                }
                _state.update {
                    it.copy(
                        studioBusy = false,
                        categories = reordered,
                        message = strings.get(R.string.msg_order_updated),
                    )
                }
            } catch (error: Exception) {
                handleBulkFailure(error)
            }
        }
    }

    fun deleteCategory(categoryId: String, reassignToId: String? = null) {
        val category = _state.value.categories.firstOrNull { it.id == categoryId } ?: return
        val affected = _state.value.studioWallpapers.filter { it.categoryId == categoryId }
        val target = _state.value.categories.firstOrNull { it.id == reassignToId }
        if (affected.isNotEmpty() && target == null) {
            _state.update {
                it.copy(
                    message = strings.get(
                        R.string.msg_category_delete_blocked,
                        category.name,
                        affected.size,
                    ),
                )
            }
            return
        }
        if (_state.value.isDemo) {
            _state.update {
                it.copy(
                    categories = it.categories.filterNot { c -> c.id == categoryId },
                    wallpapers = it.wallpapers.map { w ->
                        if (w.categoryId == categoryId && target != null) {
                            w.copy(categoryId = target.id, category = target.name)
                        } else {
                            w
                        }
                    },
                    adminWallpapers = it.adminWallpapers.map { w ->
                        if (w.categoryId == categoryId && target != null) {
                            w.copy(categoryId = target.id, category = target.name)
                        } else {
                            w
                        }
                    },
                    tagCategories = it.tagCategories.mapNotNull { rule ->
                        when {
                            rule.categoryId != categoryId -> rule
                            target != null -> rule.copy(
                                categoryId = target.id,
                                categoryName = target.name,
                            )
                            else -> null
                        }
                    },
                    message = strings.get(R.string.msg_category_deleted, category.name),
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                api.deleteCategory(
                    id = categoryId,
                    targetId = target?.id,
                    targetName = target?.name,
                )
                _state.update {
                    it.copy(
                        studioBusy = false,
                        categories = it.categories.filterNot { c -> c.id == categoryId },
                        wallpapers = it.wallpapers.map { w ->
                            if (w.categoryId == categoryId && target != null) {
                                w.copy(categoryId = target.id, category = target.name)
                            } else {
                                w
                            }
                        },
                        adminWallpapers = it.adminWallpapers.map { w ->
                            if (w.categoryId == categoryId && target != null) {
                                w.copy(categoryId = target.id, category = target.name)
                            } else {
                                w
                            }
                        },
                        tagCategories = it.tagCategories.mapNotNull { rule ->
                            when {
                                rule.categoryId != categoryId -> rule
                                target != null -> rule.copy(
                                    categoryId = target.id,
                                    categoryName = target.name,
                                )
                                else -> null
                            }
                        },
                        message = strings.get(R.string.msg_category_deleted, category.name),
                    )
                }
            } catch (error: Exception) {
                handleBulkFailure(error)
            }
        }
    }

    fun updateWallpaper(
        wallpaperId: String,
        title: String,
        category: String,
        categoryId: String?,
        author: String,
        tags: List<String>,
        featured: Boolean,
    ) {
        viewModelScope.launch {
            try {
                updateWallpaperNow(
                    wallpaperId = wallpaperId,
                    title = title,
                    categoryInput = category,
                    categoryId = categoryId,
                    author = author,
                    tags = tags,
                    featured = featured,
                )
                _state.update { it.copy(message = strings.get(R.string.msg_wallpaper_updated)) }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _state.update { it.afterError(error) }
            }
        }
    }

    /**
     * Guarda una edición de fondo y devuelve el wallpaper actualizado. La usa
     * la hoja de edición con la pantalla de espera y Reintentar; al confirmar
     * el servidor, esparce los nuevos datos por todas las pantallas y la caché
     * para que no quede ningún dato viejo a la vista.
     */
    suspend fun updateWallpaperNow(
        wallpaperId: String,
        title: String,
        categoryInput: String,
        categoryId: String?,
        author: String,
        tags: List<String>,
        featured: Boolean,
    ): Wallpaper {
        val cleanTags = tags.map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
        val cleanAuthor = author.trim().ifBlank { "DannX" }.take(60)
        val cleanTitle = title.trim().take(120)
        val current = _state.value.studioWallpapers.firstOrNull { it.id == wallpaperId }
            ?: throw StudioEditException(strings.get(R.string.error_unexpected))
        val resolved = resolveCategoryForEdit(current, categoryInput, categoryId)
        val nextFeaturedPosition = when {
            featured && !current.featured ->
                (_state.value.studioWallpapers.filter { it.featured }
                    .maxOfOrNull { it.featuredPosition } ?: -1) + 1
            else -> current.featuredPosition
        }
        if (_state.value.isDemo) {
            val updated = current.copy(
                title = cleanTitle,
                category = resolved.first,
                categoryId = resolved.second,
                author = cleanAuthor,
                tags = cleanTags,
                featured = featured,
                featuredPosition = nextFeaturedPosition,
            )
            applyWallpaperUpdates(listOf(updated))
            return updated
        }
        val updated = api.updateWallpaper(
            wallpaperId = wallpaperId,
            title = cleanTitle,
            category = resolved.first,
            categoryId = resolved.second,
            author = cleanAuthor,
            tags = cleanTags,
            featured = featured,
            featuredPosition = nextFeaturedPosition,
        )
        applyWallpaperUpdates(listOf(updated))
        return updated
    }

    /**
     * Cierra la pareja (nombre, id) de la categoría elegida en el editor:
     * texto que coincide con una de la lista usa su id; texto igual al nombre
     * actual conserva el id previo; texto nuevo crea la categoría antes de
     * tocar el fondo. El texto vacío conserva la categoría que ya tenía.
     */
    private suspend fun resolveCategoryForEdit(
        current: Wallpaper,
        categoryInput: String,
        categoryId: String?,
    ): Pair<String, String?> {
        val typed = categoryInput.trim().take(40)
        if (typed.isBlank()) {
            return current.category to current.categoryId
        }
        val existing = _state.value.categories.firstOrNull {
            it.name.equals(typed, ignoreCase = true)
        }
        if (existing != null) return existing.name to existing.id
        if (categoryId != null && current.category.equals(typed, ignoreCase = true)) {
            return typed to categoryId
        }
        val created = createCategoryNow(typed)
        return created.name to created.id
    }

    /**
     * Crea una categoría y la devuelve sin avisar en pantalla: la llama el
     * editor cuando se guarda con una categoría que todavía no existe. Si
     * falla, la edición entera queda con su error y sin tocar el fondo.
     */
    suspend fun createCategoryNow(name: String): WallpaperCategory {
        val clean = name.trim().take(40)
        if (clean.isBlank()) {
            throw StudioEditException(strings.get(R.string.msg_category_name_required))
        }
        if (isReservedCategoryName(clean)) {
            throw StudioEditException(strings.get(R.string.msg_name_reserved))
        }
        _state.value.categories.firstOrNull { it.name.equals(clean, ignoreCase = true) }
            ?.let { return it }
        val position = (_state.value.categories.maxOfOrNull { it.position } ?: -1) + 1
        if (_state.value.isDemo) {
            val created = WallpaperCategory(
                id = "local-category-" + UUID.randomUUID().toString(),
                name = clean,
                position = position,
            )
            _state.update { it.copy(categories = it.categories + created) }
            return created
        }
        try {
            val created = api.createCategory(clean, position)
            _state.update {
                it.copy(
                    categories = (it.categories + created)
                        .distinctBy { c -> c.id }
                        .sortedWith(compareBy({ c -> c.position }, { c -> c.name })),
                )
            }
            return created
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            throw StudioEditException(error.userMessage())
        }
    }

    /**
     * Esparce wallpapers editados por todo el estado: listas del Estudio y del
     * feed, detalle de fondo, detalle de colección y caché del feed. Es el
     * punto único para que una edición se vea al instante en cada pantalla.
     */
    private suspend fun applyWallpaperUpdates(updates: List<Wallpaper>) {
        if (updates.isEmpty()) return
        val byId = updates.associateBy { it.id }
        _state.update { state ->
            val detailWallpaper = (state.detailWallpaper as? LoadState.Content<Wallpaper>)
                ?.takeIf { it.data.id in byId }
                ?.let { content -> LoadState.Content(byId.getValue(content.data.id)) }
            val detailCollection = (state.detailCollection as? LoadState.Content<CollectionDetailData>)
                ?.takeIf { content -> content.data.wallpapers.any { it.id in byId } }
                ?.let { content ->
                    LoadState.Content(
                        content.data.copy(
                            wallpapers = content.data.wallpapers.map { byId[it.id] ?: it },
                        ),
                    )
                }
            state.copy(
                wallpapers = state.wallpapers.map { byId[it.id] ?: it },
                adminWallpapers = state.adminWallpapers.map { byId[it.id] ?: it },
                tagCatalog = mergeTagCatalog(state.tagCatalog, updates),
                detailWallpaper = detailWallpaper ?: state.detailWallpaper,
                detailCollection = detailCollection ?: state.detailCollection,
            )
        }
        runCatching {
            val cached = cache.readWallpapers()
            if (cached.any { it.id in byId }) {
                cache.writeWallpapers(cached.map { byId[it.id] ?: it })
            }
        }
    }

    /** Cierra el resumen de una corrida de edición de tags en bloque. */
    fun clearBulkResult() {
        _state.update { it.copy(bulkResult = null) }
    }

    /** Reemplaza el tag en las listas del fondo sin repetirlo. */
    private fun Wallpaper.withBulkTag(tag: String, add: Boolean): Wallpaper {
        val lowered = tag.lowercase(Locale.ROOT)
        val without = tags.filterNot { it.lowercase(Locale.ROOT) == lowered }
        return copy(tags = if (add) without + tag else without)
    }

    /**
     * Editar tags de varios fondos a la vez: agrega el tag al final de cada
     * uno (sin repetir) o lo quita. Hace una petición por fondo con a lo sumo
     * tres en paralelo y muestra el progreso en pantalla; ante un fallo, ese
     * fondo queda como está y queda en la lista para reintentarlo.
     */
    fun bulkEditTags(ids: List<String>, tag: String, add: Boolean) {
        // Un índice por id evita comparar cada selección con toda la lista del
        // Estudio, que hasta ahora era O(seleccionados × fondos).
        val studioById = _state.value.studioWallpapers.associateBy { it.id }
        val targets = ids.asSequence()
            .distinct()
            .take(BulkTagLimit)
            .mapNotNull { studioById[it] }
            .toList()
        val cleanTag = tag.trim().trimStart('#').trim().take(24)
        if (targets.isEmpty() || cleanTag.isBlank()) return
        _state.update { it.copy(bulkResult = null, bulkProgress = null) }
        viewModelScope.launch {
            if (_state.value.isDemo) {
                val updated = targets.map { it.withBulkTag(cleanTag, add) }
                applyWallpaperUpdates(updated)
                _state.update {
                    it.copy(
                        bulkResult = BulkTagResult(
                            tag = cleanTag,
                            add = add,
                            saved = updated.size,
                            failed = emptyList(),
                        ),
                    )
                }
                return@launch
            }
            var done = 0
            _state.update { it.copy(bulkProgress = 0 to targets.size) }
            val saved = mutableListOf<Wallpaper>()
            val failed = mutableListOf<String>()
            val semaphore = Semaphore(3)
            val jobs = targets.map { wallpaper ->
                launch {
                    semaphore.withPermit {
                        val newTags = when {
                            add && wallpaper.tags.size >= TagsLimit -> null
                            else -> wallpaper.withBulkTag(cleanTag, add).tags
                        }
                        try {
                            val updated = when (newTags) {
                                null -> null
                                else -> api.updateWallpaper(
                                    wallpaperId = wallpaper.id,
                                    title = wallpaper.title,
                                    category = wallpaper.category,
                                    categoryId = wallpaper.categoryId,
                                    author = wallpaper.author,
                                    tags = newTags,
                                    featured = wallpaper.featured,
                                    featuredPosition = wallpaper.featuredPosition,
                                )
                            }
                            if (updated != null) saved += updated
                        } catch (error: Exception) {
                            if (error is CancellationException) throw error
                            failed += wallpaper.id
                        } finally {
                            done += 1
                            _state.update {
                                it.copy(bulkProgress = done to targets.size)
                            }
                        }
                    }
                }
            }
            jobs.joinAll()
            applyWallpaperUpdates(saved)
            _state.update { state ->
                state.copy(
                    bulkProgress = null,
                    bulkResult = BulkTagResult(
                        tag = cleanTag,
                        add = add,
                        saved = saved.size,
                        failed = failed,
                    ),
                )
            }
        }
    }

    /**
     * Resuelve la tarjeta de fondo del día. Con elección del día ya guardada
     * en el teléfono se muestra esa sin tocar el servidor; si no, se pide al
     * catálogo la posición del día y se guarda acá. Todos los caminos que no
     * encuentran fondo dejan la tarjeta oculta sin avisos.
     */
    fun loadDailyWallpaper() {
        if (dailyJob?.isActive == true) return
        _state.value.dailyWallpaper?.let { return }
        dailyJob = viewModelScope.launch {
            try {
                val today = LocalDate.now().toString()
                prefs.dailyWallpaper(today)?.let { saved ->
                    _state.update { it.copy(dailyWallpaper = saved) }
                    return@launch
                }
                val picked = api.loadDailyWallpaper(LocalDate.now().toEpochDay()) ?: return@launch
                _state.update { it.copy(dailyWallpaper = picked) }
                prefs.rememberDailyWallpaper(today, picked)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
            }
        }
    }

    fun replaceWallpaperImage(wallpaperId: String, uri: Uri) {
        val wallpaper = _state.value.studioWallpapers.firstOrNull { it.id == wallpaperId } ?: return
        if (_state.value.isDemo) {
            _state.update {
                val updated = wallpaper.copy(imageUrl = uri.toString(), thumbUrl = "")
                it.copy(
                    wallpapers = it.wallpapers.map { w -> if (w.id == wallpaperId) updated else w },
                    adminWallpapers = it.adminWallpapers.map { w ->
                        if (w.id == wallpaperId) updated else w
                    },
                    message = strings.get(R.string.msg_image_updated),
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                val updated = api.replaceWallpaperImage(wallpaper, uri)
                removeFromWallpaperCache(setOf(wallpaperId))
                clearDailyIfWithdrawn(setOf(wallpaperId))
                _state.update {
                    it.copy(
                        studioBusy = false,
                        wallpapers = it.wallpapers.map { w ->
                            if (w.id == wallpaperId) updated else w
                        },
                        adminWallpapers = it.adminWallpapers.map { w ->
                            if (w.id == wallpaperId) updated else w
                        },
                        message = strings.get(R.string.msg_image_replaced),
                    )
                }
            } catch (error: Exception) {
                _state.update {
                    it.afterError(error)
                }
            }
        }
    }

    fun archiveWallpaper(wallpaperId: String, archived: Boolean) {
        if (_state.value.isDemo) {
            _state.update {
                val target = it.studioWallpapers.firstOrNull { w -> w.id == wallpaperId }
                    ?: return@update it
                val updated = target.copy(archivedAt = if (archived) "local" else "")
                val adminUpdated = (it.adminWallpapers.filterNot { w -> w.id == wallpaperId } +
                    updated).distinctBy { w -> w.id }
                it.copy(
                    adminWallpapers = adminUpdated,
                    wallpapers = if (archived) {
                        it.wallpapers.filterNot { w -> w.id == wallpaperId }
                    } else {
                        (it.wallpapers.filterNot { w -> w.id == wallpaperId } + updated)
                            .distinctBy { w -> w.id }
                    },
                    message = if (archived) {
                        strings.get(R.string.msg_wallpaper_archived)
                    } else {
                        strings.get(R.string.msg_wallpaper_restored)
                    },
                )
            }
            if (archived) clearDailyIfWithdrawn(setOf(wallpaperId))
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                api.archiveWallpaper(wallpaperId, archived)
                if (archived) {
                    removeFromWallpaperCache(setOf(wallpaperId))
                    clearDailyIfWithdrawn(setOf(wallpaperId))
                }
                _state.update {
                    val adminUpdated = it.adminWallpapers.map { w ->
                        if (w.id == wallpaperId) {
                            w.copy(archivedAt = if (archived) "archivado" else "")
                        } else {
                            w
                        }
                    }
                    it.copy(
                        studioBusy = false,
                        adminWallpapers = adminUpdated,
                        wallpapers = if (archived) {
                            it.wallpapers.filterNot { w -> w.id == wallpaperId }
                        } else {
                            it.wallpapers + adminUpdated.filter { w ->
                                w.id == wallpaperId && !w.isArchived
                            }
                        },
                        message = if (archived) {
                            strings.get(R.string.msg_wallpaper_archived)
                        } else {
                            strings.get(R.string.msg_wallpaper_restored)
                        },
                    )
                }
            } catch (error: Exception) {
                _state.update {
                    it.afterError(error)
                }
            }
        }
    }

    fun deleteWallpaper(wallpaperId: String) {
        softDeleteWallpapers(setOf(wallpaperId))
    }

    fun softDeleteWallpapers(ids: Set<String>) {
        val targets = _state.value.studioWallpapers.filter { it.id in ids }
        if (targets.isEmpty()) return
        val message = if (targets.size == 1) {
            strings.get(R.string.msg_wallpaper_trashed)
        } else {
            strings.get(R.string.msg_wallpapers_trashed)
        }
        if (_state.value.isDemo) {
            _state.update {
                it.withTrash(targets, message)
            }
            viewModelScope.launch {
                removeFromWallpaperCache(ids)
                clearDailyIfWithdrawn(ids)
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                api.softDeleteWallpapers(targets.map { it.id })
                _state.update {
                    it.withTrash(targets, message).copy(studioBusy = false)
                }
                removeFromWallpaperCache(ids)
                clearDailyIfWithdrawn(ids)
            } catch (error: Exception) {
                handleBulkFailure(error)
            }
        }
    }

    fun restoreWallpapers(ids: Set<String>) {
        val targets = _state.value.trashWallpapers.filter { it.id in ids }
        if (targets.isEmpty()) return
        val restored = targets.map { it.copy(deletedAt = "") }
        val message = strings.get(R.string.msg_wallpapers_restored)
        if (_state.value.isDemo) {
            _state.update { it.withRestored(restored, message) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                api.restoreWallpapers(targets.map { it.id })
                _state.update {
                    it.withRestored(restored, message).copy(studioBusy = false)
                }
            } catch (error: Exception) {
                handleBulkFailure(error)
            }
        }
    }

    fun purgeWallpaper(wallpaperId: String) {
        val wallpaper = _state.value.trashWallpapers.firstOrNull { it.id == wallpaperId } ?: return
        purgeWallpapers(listOf(wallpaper))
    }

    fun emptyTrash() {
        purgeWallpapers(_state.value.trashWallpapers)
    }

    /**
     * Borrado definitivo desde la papelera. El registro se borra primero y la
     * imagen después: si el archivo no se pudo borrar, la lista queda
     * consistente y se avisa con un mensaje claro.
     */
    private fun purgeWallpapers(targets: List<Wallpaper>) {
        if (targets.isEmpty()) return
        val ids = targets.map { it.id }.toSet()
        // El registro se borra siempre; lo único que puede fallar es el
        // archivo de imagen, y por eso tiene un mensaje aparte.
        val partialMessage = if (targets.size == 1) {
            strings.get(R.string.msg_image_delete_failed)
        } else {
            strings.get(R.string.msg_image_delete_failed_many)
        }
        if (_state.value.isDemo) {
            viewModelScope.launch {
                cleanupAfterPurge(ids)
                _state.update {
                    it.withPurged(ids, strings.get(R.string.msg_trash_emptied))
                }
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                var imageFailed = false
                targets.forEach { wallpaper ->
                    if (!api.deleteWallpaper(wallpaper)) imageFailed = true
                }
                cleanupAfterPurge(ids)
                _state.update {
                    it.withPurged(
                        ids = ids,
                        message = if (imageFailed) partialMessage else {
                            strings.get(R.string.msg_trash_emptied)
                        },
                    ).copy(studioBusy = false)
                }
            } catch (error: Exception) {
                handleBulkFailure(error)
            }
        }
    }

    /**
     * La caché offline del feed no debe volver a mostrar fondos que ya no
     * están en el catálogo ni en el Estudio.
     */
    private suspend fun removeFromWallpaperCache(ids: Set<String>) {
        runCatching {
            cache.writeWallpapers(
                cache.readWallpapers().filterNot { it.id in ids },
            )
        }
    }

    /**
     * Quita del teléfono los restos de los fondos borrados: favoritos,
     * colecciones locales y la caché del feed, para que ningún contador ni
     * lista queden apuntando a un fondo que ya no existe.
     */
    private suspend fun cleanupAfterPurge(ids: Set<String>) {
        clearDailyIfWithdrawn(ids)
        prefs.removeFavorites(ids)
        saveLocalCollections(
            prefs.localCollections().map { collection ->
                if (collection.wallpaperIds.none { it in ids }) {
                    collection
                } else {
                    collection.copy(
                        wallpaperIds = collection.wallpaperIds.filterNot { it in ids },
                    )
                }
            },
        )
        removeFromWallpaperCache(ids)
        runCatching {
            cache.writeCollections(
                cache.readCollections().map { collection ->
                    if (collection.wallpaperIds.none { it in ids }) {
                        collection
                    } else {
                        collection.copy(
                            wallpaperIds = collection.wallpaperIds.filterNot { it in ids },
                        )
                    }
                },
            )
        }
    }

    /** Si el fondo del día quedó archivado, borrado o purgado, se olvida en memoria y disco. */
    private fun clearDailyIfWithdrawn(ids: Set<String>) {
        if (_state.value.dailyWallpaper?.id !in ids) return
        prefs.clearDailyWallpaper()
        _state.update { it.copy(dailyWallpaper = null) }
    }

    private fun UiState.withPurged(ids: Set<String>, message: String): UiState = copy(
        wallpapers = wallpapers.filterNot { it.id in ids },
        adminWallpapers = adminWallpapers.filterNot { it.id in ids },
        trashWallpapers = trashWallpapers.filterNot { it.id in ids },
        favorites = favorites - ids,
        favoriteExtras = favoriteExtras.filterNot { it.id in ids },
        downloadedExtras = downloadedExtras.filterNot { it.id in ids },
        collectionItems = collectionItems.map { collection ->
            if (collection.wallpaperIds.none { it in ids }) {
                collection
            } else {
                collection.copy(wallpaperIds = collection.wallpaperIds.filterNot { it in ids })
            }
        },
        detailCollection = (detailCollection as? LoadState.Content<CollectionDetailData>)
            ?.let { content ->
                val data = content.data
                if (
                    data.collection.wallpaperIds.none { it in ids } &&
                    data.wallpapers.none { it.id in ids }
                ) {
                    content
                } else {
                    LoadState.Content(
                        data.copy(
                            collection = data.collection.copy(
                                wallpaperIds = data.collection.wallpaperIds
                                    .filterNot { it in ids },
                            ),
                            wallpapers = data.wallpapers.filterNot { it.id in ids },
                        ),
                    )
                }
            } ?: detailCollection,
        dailyWallpaper = if (dailyWallpaper?.id in ids) null else dailyWallpaper,
        message = message,
    )

    fun bulkSetFeatured(ids: Set<String>, featured: Boolean) {
        val targets = _state.value.studioWallpapers.filter { it.id in ids }
        if (targets.isEmpty()) return
        var next = (_state.value.studioWallpapers
            .filter { it.featured && !it.isDeleted }
            .maxOfOrNull { it.featuredPosition } ?: -1) + 1
        val updated = targets.associate { wallpaper ->
            wallpaper.id to wallpaper.copy(
                featured = featured,
                featuredPosition = if (featured && !wallpaper.featured) {
                    next++
                } else {
                    wallpaper.featuredPosition
                },
            )
        }
        val message = strings.get(R.string.msg_wallpapers_updated)
        if (_state.value.isDemo) {
            _state.update {
                it.copy(
                    wallpapers = it.wallpapers.map { w -> updated[w.id] ?: w },
                    adminWallpapers = it.adminWallpapers.map { w -> updated[w.id] ?: w },
                    message = message,
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                api.bulkSetFeatured(targets.map { it.id }, featured)
                _state.update {
                    it.copy(
                        studioBusy = false,
                        wallpapers = it.wallpapers.map { w -> updated[w.id] ?: w },
                        adminWallpapers = it.adminWallpapers.map { w -> updated[w.id] ?: w },
                        message = message,
                    )
                }
            } catch (error: Exception) {
                handleBulkFailure(error)
            }
        }
    }

    fun bulkSetArchived(ids: Set<String>, archived: Boolean) {
        val targets = _state.value.studioWallpapers.filter { it.id in ids }
        if (targets.isEmpty()) return
        if (_state.value.isDemo) {
            _state.update {
                it.withBulkArchived(targets, archived).copy(
                    message = if (archived) {
                        strings.get(R.string.msg_wallpapers_archived)
                    } else {
                        strings.get(R.string.msg_wallpapers_restored)
                    },
                )
            }
            if (archived) {
                clearDailyIfWithdrawn(ids)
                viewModelScope.launch { removeFromWallpaperCache(ids) }
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                api.bulkSetArchived(targets.map { it.id }, archived)
                if (archived) {
                    removeFromWallpaperCache(ids)
                    clearDailyIfWithdrawn(ids)
                }
                _state.update {
                    it.withBulkArchived(targets, archived).copy(
                        studioBusy = false,
                        message = if (archived) {
                            strings.get(R.string.msg_wallpapers_archived)
                        } else {
                            strings.get(R.string.msg_wallpapers_restored)
                        },
                    )
                }
            } catch (error: Exception) {
                handleBulkFailure(error)
            }
        }
    }

    fun bulkDeleteWallpapers(ids: Set<String>) {
        softDeleteWallpapers(ids)
    }

    fun bulkSetCategory(ids: Set<String>, categoryId: String) {
        val category = _state.value.categories.firstOrNull { it.id == categoryId } ?: return
        val targets = _state.value.studioWallpapers.filter { it.id in ids }
        if (targets.isEmpty()) return
        if (_state.value.isDemo) {
            val updated = targets.associate { wallpaper ->
                wallpaper.id to wallpaper.copy(
                    category = category.name,
                    categoryId = category.id,
                )
            }
            _state.update {
                it.copy(
                    wallpapers = it.wallpapers.map { w -> updated[w.id] ?: w },
                    adminWallpapers = it.adminWallpapers.map { w -> updated[w.id] ?: w },
                    message = strings.get(
                        R.string.msg_wallpapers_category_updated,
                        category.name,
                    ),
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                api.bulkSetCategory(targets.map { it.id }, category.id)
                val updated = targets.associate { wallpaper ->
                    wallpaper.id to wallpaper.copy(
                        category = category.name,
                        categoryId = category.id,
                    )
                }
                _state.update {
                    it.copy(
                        studioBusy = false,
                        wallpapers = it.wallpapers.map { w -> updated[w.id] ?: w },
                        adminWallpapers = it.adminWallpapers.map { w -> updated[w.id] ?: w },
                        message = strings.get(
                            R.string.msg_wallpapers_category_updated,
                            category.name,
                        ),
                    )
                }
            } catch (error: Exception) {
                handleBulkFailure(error)
            }
        }
    }

    fun reorderFeatured(orderedIds: List<String>) {
        val ids = orderedIds.distinct()
        if (ids.isEmpty()) return
        if (_state.value.isDemo) {
            _state.update {
                it.withFeaturedOrder(ids).copy(message = strings.get(R.string.msg_order_updated))
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                api.reorderFeatured(ids)
                _state.update {
                    it.withFeaturedOrder(ids).copy(
                        studioBusy = false,
                        message = strings.get(R.string.msg_order_updated),
                    )
                }
            } catch (error: Exception) {
                handleBulkFailure(error)
            }
        }
    }

    fun moveFeatured(wallpaperId: String, direction: Int) {
        if (direction == 0) return
        val ordered = _state.value.studioWallpapers
            .filter { it.featured && !it.isArchived }
            .sortedBy { it.featuredPosition }
        val index = ordered.indexOfFirst { it.id == wallpaperId }
        if (index < 0) return
        val targetIndex = index + direction
        if (targetIndex !in ordered.indices) return
        val ids = ordered.toMutableList().apply {
            val item = removeAt(index)
            add(targetIndex, item)
        }.map { it.id }
        reorderFeatured(ids)
    }

    fun addTag(tag: String, wallpaperIds: List<String>) {
        val clean = tag.trim().take(40)
        if (clean.isBlank() || wallpaperIds.isEmpty()) {
            _state.update {
                it.copy(message = strings.get(R.string.msg_pick_name_and_wallpaper))
            }
            return
        }
        val selected = wallpaperIds.toSet()
        if (_state.value.isDemo) {
            _state.update {
                val updated = it.wallpapers.map { w ->
                    if (w.id in selected) {
                        w.copy(tags = (w.tags + clean).distinctBy { t -> t.lowercase(Locale.ROOT) })
                    } else {
                        w
                    }
                }
                it.copy(
                    wallpapers = updated,
                    adminWallpapers = it.adminWallpapers.map { w ->
                        if (w.id in selected) {
                            w.copy(tags = (w.tags + clean).distinctBy { t -> t.lowercase(Locale.ROOT) })
                        } else {
                            w
                        }
                    },
                    message = strings.get(R.string.msg_tag_applied, clean),
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                api.addTag(clean, wallpaperIds)
                _state.update {
                    it.copy(
                        studioBusy = false,
                        wallpapers = it.wallpapers.map { w ->
                            if (w.id in selected) {
                                w.copy(tags = (w.tags + clean).distinctBy { t -> t.lowercase(Locale.ROOT) })
                            } else {
                                w
                            }
                        },
                        adminWallpapers = it.adminWallpapers.map { w ->
                            if (w.id in selected) {
                                w.copy(tags = (w.tags + clean).distinctBy { t -> t.lowercase(Locale.ROOT) })
                            } else {
                                w
                            }
                        },
                        message = strings.get(R.string.msg_tag_applied, clean),
                    )
                }
            } catch (error: Exception) {
                handleBulkFailure(error)
            }
        }
    }

    /**
     * Cambia el nombre de una etiqueta y, si se elige una categoría, la aplica
     * a todos los fondos que la tienen. Detecta también los tags viejos que
     * guardan varios hashtags juntos y los separa al guardar.
     */
    fun updateTagGroup(oldTag: String, newTag: String, categoryId: String?) {
        val old = oldTag.trim().trimStart('#').trim()
        val new = newTag.trim().trimStart('#').trim().take(40)
        if (old.isBlank() || new.isBlank()) {
            _state.update { it.copy(message = strings.get(R.string.msg_tag_replace_required)) }
            return
        }
        val category = categoryId
            ?.takeIf { it.isNotBlank() }
            ?.let { id -> _state.value.categories.firstOrNull { it.id == id } }
        val previousRule = _state.value.tagCategories.firstOrNull { rule ->
            rule.tag.equals(old, ignoreCase = true) ||
                rule.displayTag.equals(old, ignoreCase = true)
        }
        val targets = _state.value.studioWallpapers.filter { wallpaper ->
            wallpaper.allTagValues.any { it.equals(old, ignoreCase = true) }
        }
        // Un cambio solo de mayúsculas también se aplica: así se fusionan dos
        // etiquetas que se diferenciaban únicamente por cómo estaban escritas.
        val renamed = new != old
        if (!renamed && category == null) return
        if (targets.isEmpty() && category == null) return
        // La regla se guarda aunque no haya fondos todavía: sirve para los que
        // se publiquen después.
        val ruleCategoryId = category?.id ?: previousRule?.categoryId
        val ruleCategoryName = category?.name ?: previousRule?.categoryName.orEmpty()
        val nextRules = if (ruleCategoryId.isNullOrBlank()) {
            _state.value.tagCategories
        } else {
            _state.value.tagCategories
                .filterNot { rule -> rule.tag.equals(new, ignoreCase = true) }
                .let { rules ->
                    rules + TagCategory(
                        tag = new.lowercase(Locale.ROOT),
                        displayTag = new,
                        categoryId = ruleCategoryId,
                        categoryName = ruleCategoryName,
                    )
                }
        }
        val update: (Wallpaper) -> Wallpaper = { wallpaper ->
            val tags = wallpaper.allTagValues
                .map { if (it.equals(old, ignoreCase = true)) new else it }
                .distinctBy { it.lowercase(Locale.ROOT) }
                .take(TagsLimit)
            if (category == null) {
                wallpaper.copy(tags = tags)
            } else {
                wallpaper.copy(tags = tags, category = category.name, categoryId = category.id)
            }
        }
        val updated = targets.map(update)
        if (_state.value.isDemo) {
            val byId = updated.associateBy { it.id }
            _state.update {
                it.copy(
                    wallpapers = it.wallpapers.map { w -> byId[w.id] ?: w },
                    adminWallpapers = it.adminWallpapers.map { w -> byId[w.id] ?: w },
                    tagCategories = nextRules,
                ).withTagCatalog().copy(
                    message = strings.get(
                        R.string.msg_tag_group_updated,
                        new,
                        updated.size,
                    ),
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                if (renamed) api.renameTag(old, new)
                var applied = updated.size
                if (!ruleCategoryId.isNullOrBlank()) {
                    applied = maxOf(applied, api.setTagCategory(listOf(new), ruleCategoryId))
                    if (renamed && previousRule != null) api.deleteTagCategory(old)
                }
                // Los valores guardados como varios hashtags no coinciden con
                // el renombre exacto del servidor: se normalizan y se guardan.
                targets.filter { it.allTagValues != it.tags }.forEach { wallpaper ->
                    val next = update(wallpaper)
                    api.updateWallpaper(
                        wallpaperId = wallpaper.id,
                        title = next.title,
                        category = next.category,
                        categoryId = next.categoryId,
                        author = next.author,
                        tags = next.tags,
                        featured = next.featured,
                        featuredPosition = next.featuredPosition,
                    )
                }
                applyWallpaperUpdates(updated)
                _state.update {
                    it.withTagCatalog().copy(
                        studioBusy = false,
                        tagCategories = nextRules,
                        message = strings.get(
                            R.string.msg_tag_group_updated,
                            new,
                            applied,
                        ),
                    )
                }
            } catch (error: Exception) {
                handleBulkFailure(error)
            }
        }
    }

    fun renameTag(oldTag: String, newTag: String) {
        updateTagGroup(oldTag, newTag, categoryId = null)
    }

    /**
     * Quita la regla de una etiqueta sin tocar la categoría que ya tienen sus
     * fondos: lo aplicado se queda como está.
     */
    fun clearTagRule(tag: String) {
        val clean = tag.trim().trimStart('#').trim()
        if (clean.isBlank()) return
        val current = _state.value.tagCategories
        val rules = current.filterNot { it.tag.equals(clean, ignoreCase = true) }
        if (rules.size == current.size) return
        if (_state.value.isDemo) {
            _state.update {
                it.copy(
                    tagCategories = rules,
                    message = strings.get(R.string.msg_tag_rule_cleared, clean),
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                api.deleteTagCategory(clean)
                _state.update {
                    it.copy(
                        studioBusy = false,
                        tagCategories = rules,
                        message = strings.get(R.string.msg_tag_rule_cleared, clean),
                    )
                }
            } catch (error: Exception) {
                handleBulkFailure(error)
            }
        }
    }

    fun deleteTag(tag: String) {
        val clean = tag.trim()
        if (clean.isBlank()) return
        val remove: (List<String>) -> List<String> = { tags ->
            allTags(tags).filterNot { it.equals(clean, ignoreCase = true) }
        }
        val apply: (Wallpaper) -> Wallpaper = { wallpaper ->
            val next = remove(wallpaper.tags)
            if (next == wallpaper.tags) wallpaper else wallpaper.copy(tags = next)
        }
        if (_state.value.isDemo) {
            _state.update {
                it.copy(
                    wallpapers = it.wallpapers.map(apply),
                    adminWallpapers = it.adminWallpapers.map(apply),
                    tagCategories = it.tagCategories.filterNot { rule ->
                        rule.tag.equals(clean, ignoreCase = true)
                    },
                    message = strings.get(R.string.msg_tag_deleted, clean),
                ).withTagCatalog()
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(studioBusy = true) }
            try {
                api.deleteTag(clean)
                api.deleteTagCategory(clean)
                _state.update {
                    it.copy(
                        studioBusy = false,
                        wallpapers = it.wallpapers.map(apply),
                        adminWallpapers = it.adminWallpapers.map(apply),
                        tagCategories = it.tagCategories.filterNot { rule ->
                            rule.tag.equals(clean, ignoreCase = true)
                        },
                        message = strings.get(R.string.msg_tag_deleted, clean),
                    ).withTagCatalog()
                }
            } catch (error: Exception) {
                handleBulkFailure(error)
            }
        }
    }

    /** Recalcula las etiquetas del inicio a partir de los fondos cargados. */
    private fun UiState.withTagCatalog(): UiState {
        val items = (wallpapers + adminWallpapers).distinctBy { it.id }
        val catalog = collectTagValues(items)
        if (catalog == tagCatalog) return this
        storeTagCatalog(catalog)
        return copy(tagCatalog = catalog)
    }

    /**
     * Guarda el catálogo de etiquetas para que las chips sigan ahí si Android
     * cierra el proceso con un filtro activo.
     */
    private fun storeTagCatalog(catalog: List<String>) {
        if (savedState.get<List<String>>(KEY_TAG_CATALOG) != catalog) {
            savedState[KEY_TAG_CATALOG] = ArrayList(catalog)
        }
    }
    /** Mensaje localizado para el usuario, sin texto crudo del servidor. */
    private fun Throwable.userMessage(): String = when (kind()) {
        ErrorKind.OFFLINE -> strings.get(R.string.error_offline)
        ErrorKind.SERVER -> strings.get(R.string.error_server)
        ErrorKind.SESSION -> strings.get(R.string.error_session)
        ErrorKind.PERMISSION -> strings.get(R.string.error_permission)
        ErrorKind.UNEXPECTED -> strings.get(R.string.error_unexpected)
    }

    /** Los fallos de carga conservan un mensaje específico para el Estudio. */
    private fun Throwable.uploadMessage(): String = when (kind()) {
        ErrorKind.UNEXPECTED -> strings.get(R.string.msg_upload_failed)
        else -> userMessage()
    }

    fun clearMessage() {
        _state.update { it.copy(message = null, messageAction = null) }
    }

    fun notifyFileOpenFailed() {
        _state.update {
            it.copy(
                message = strings.get(R.string.msg_open_file_failed),
                messageAction = null,
            )
        }
    }

    /** Cambia entre tema del sistema, claro u oscuro. */
    fun setThemeMode(mode: ThemeMode) = appearanceController.setThemeMode(mode)

    /** Activa o desactiva las animaciones más pesadas. */
    fun setLiteMode(enabled: Boolean) = appearanceController.setLiteMode(enabled)

    /** Cuánto se mueve el fondo animado al cambiar de pantalla. */
    fun setLiveMotion(motion: LiveMotion) = appearanceController.setLiveMotion(motion)

    /** Define si el botón Aplicar abre primero el editor de fondos. */
    fun setOpenEditorOnApply(enabled: Boolean) =
        appearanceController.setOpenEditorOnApply(enabled)

    /** Color semilla elegido; vacío usa el fondo de pantalla. */
    fun setColorSeed(seed: String) = appearanceController.setColorSeed(seed)

    /** Estilo de paleta Material 3. */
    fun setPaletteStyle(style: ColorPaletteStyle) =
        appearanceController.setPaletteStyle(style)

    /** Contraste del esquema generado. */
    fun setContrastLevel(level: ColorContrast) =
        appearanceController.setContrastLevel(level)

    /** Negro puro para pantallas OLED. */
    fun setAmoled(enabled: Boolean) = appearanceController.setAmoled(enabled)

    /** Vuelve la apariencia a los valores de fábrica. */
    fun resetAppearance() = appearanceController.resetAppearance()
    fun setSyncWithWallpaper(enabled: Boolean) =
        appearanceController.setSyncWithWallpaper(enabled)
    fun setRotationEnabled(enabled: Boolean) = rotationController.setRotationEnabled(enabled)
    fun setRotationInterval(interval: RotationInterval) =
        rotationController.setRotationInterval(interval)
    fun setRotationSource(source: RotationSource) = rotationController.setRotationSource(source)
    fun setRotationCollectionId(collectionId: String) =
        rotationController.setRotationCollectionId(collectionId)
    fun setRotationWifiOnly(enabled: Boolean) = rotationController.setRotationWifiOnly(enabled)
    fun setRotationTarget(target: WallpaperTarget) = rotationController.setRotationTarget(target)
    fun setWidgetSource(source: WidgetSource) = rotationController.setWidgetSource(source)
    fun setWidgetCollectionId(collectionId: String) =
        rotationController.setWidgetCollectionId(collectionId)
    fun exportBackupTo(uri: android.net.Uri) { backupController?.exportToUri(uri) }
    fun importBackupFrom(uri: android.net.Uri) { backupController?.importFromUri(uri) }

    /** Recalcula el espacio que ocupa la caché local. */
    fun refreshCacheSize() = appearanceController.refreshCacheSize()

    /** Borra la copia local del feed y las imágenes descargadas. */
    fun clearCache() = appearanceController.clearCache()

    /**
     * Marca la bienvenida como vista; [UiState.onboardingDone] abre la app.
     */
    fun completeOnboarding() = appearanceController.completeOnboarding()

    /** Marca o desmarca un fondo como favorito. */
    fun toggleFavorite(id: String) = favoritesController.toggleFavorite(id)

    /** Quita varios favoritos de una vez, con un solo aviso al terminar. */
    fun removeFavorites(ids: Set<String>) = favoritesController.removeFavorites(ids)

    /** Descarga un fondo a la galería o pide confirmación si ya está guardado. */
    fun download(wallpaper: Wallpaper) = wallpaperActionsController.download(wallpaper)

    /** Descarta el aviso de descarga ya guardada. */
    fun dismissDownloadPrompt() =
        wallpaperActionsController.dismissDownloadPrompt()

    /** Descarga de nuevo un fondo ya guardado, sin volver a preguntar. */
    fun downloadAgain(wallpaperId: String) =
        wallpaperActionsController.downloadAgain(wallpaperId)

    /** Descarga varios fondos a la galería, con un solo aviso al terminar. */
    fun downloadMany(wallpapers: List<Wallpaper>) =
        wallpaperActionsController.downloadMany(wallpapers)

    /** Comparte varios fondos juntos. */
    fun shareMany(wallpapers: List<Wallpaper>) =
        wallpaperActionsController.shareMany(wallpapers)

    /** Aplica un fondo en el destino elegido (sistema, bloqueo o ambos). */
    fun setWallpaper(wallpaper: Wallpaper, target: WallpaperTarget) =
        wallpaperActionsController.setWallpaper(wallpaper, target)

    /** Deja lista la foto del fondo animado para el selector del sistema. */
    fun prepareLiveWallpaper(wallpaper: Wallpaper) =
        wallpaperActionsController.prepareLiveWallpaper(wallpaper)

    /** El editor aplicó un fondo: muestra el mismo aviso que el flujo directo. */
    fun onWallpaperApplied(target: WallpaperTarget) =
        wallpaperActionsController.onWallpaperApplied(target)

    /** El editor dejó activo el fondo animado del sistema. */
    fun onLiveWallpaperApplied() = wallpaperActionsController.onLiveWallpaperApplied()

    /** Cancela la descarga, el aplicado o la compartida en curso. */
    fun cancelAction() = wallpaperActionsController.cancelAction()

    /** Comparte un fondo. */
    fun share(wallpaper: Wallpaper) = wallpaperActionsController.share(wallpaper)

    /** Carga una colección y sus fondos, desde memoria, caché o red. */
    fun loadCollectionDetail(id: String, force: Boolean = false) =
        collectionsController.loadCollectionDetail(id, force)

    /** Descarta el detalle abierto y cancela su carga. */
    fun clearCollectionDetail() = collectionsController.clearCollectionDetail()

    /** Renombra una colección y actualiza su descripción y visibilidad. */
    fun updateCollection(
        collectionId: String,
        name: String,
        description: String,
        isPublic: Boolean,
    ) = collectionsController.updateCollection(collectionId, name, description, isPublic)

    /** Reordena los fondos de una colección. */
    fun reorderCollection(collectionId: String, wallpaperIds: List<String>) =
        collectionsController.reorderCollection(collectionId, wallpaperIds)

    /** Crea una colección en el teléfono o en la cuenta, según la sesión. */
    fun createCollection(
        name: String,
        description: String,
        isPublic: Boolean,
        onDevice: Boolean = false,
    ) = collectionsController.createCollection(name, description, isPublic, onDevice)

    /** Suma un fondo a una colección. */
    fun addToCollection(collectionId: String, wallpaper: Wallpaper) =
        collectionsController.addToCollection(collectionId, wallpaper)

    /** Quita un fondo de una colección. */
    fun removeFromCollection(collectionId: String, wallpaperId: String) =
        collectionsController.removeFromCollection(collectionId, wallpaperId)

    /** Reemplaza todos los fondos de una colección de una vez. */
    fun setCollectionWallpapers(collectionId: String, wallpaperIds: List<String>) =
        collectionsController.setCollectionWallpapers(collectionId, wallpaperIds)

    /** Borra una colección entera. */
    fun deleteCollection(collectionId: String) =
        collectionsController.deleteCollection(collectionId)

    private fun restoreSession() {
        if (!api.isConfigured) return
        authJob = viewModelScope.launch {
            try {
                // El descifrado del Keystore no va en el hilo principal: se
                // lee la sesión guardada en IO y recién después se publica,
                // sin marcarla validada hasta que el servidor responda.
                val stored = withContext(ioDispatcher) { prefs.session() }
                if (stored != null) {
                    _state.update { it.copy(session = stored) }
                }
                val session = api.refreshSession()
                if (session == null) {
                    // Si el refresh token fue rechazado, la implementación borra
                    // las preferencias; en ese caso tampoco dejamos la sesión
                    // vieja en pantalla ni colecciones privadas cacheadas.
                    val remaining = withContext(ioDispatcher) { prefs.session() }
                    if (remaining == null) {
                        _state.update {
                            val publicCollections = it.collectionItems.filter {
                                c -> c.isLocal || c.isPublic
                            }
                            decoyOpenedInThisProcess = false
                            it.copy(
                                session = null,
                                sessionValidated = false,
                                adminWallpapers = emptyList(),
                                trashWallpapers = emptyList(),
                                collectionItems = publicCollections,
                                collections = if (publicCollections.isEmpty()) {
                                    LoadState.Empty
                                } else {
                                    LoadState.Content(publicCollections)
                                },
                            )
                        }
                    }
                    return@launch
                }
                _state.update { it.copy(session = session, sessionValidated = true) }
            } finally {
                _state.update { it.copy(sessionRestoring = false) }
            }
        }
    }

    /**
     * Una operación masiva puede quedar a medias si falla en el servidor. Se
     * muestra el error y se vuelve a leer el Estudio para no dejar en pantalla
     * un estado que ya no coincide con la base.
     */
    private fun handleBulkFailure(error: Exception) {
        _state.update { it.afterError(error) }
        if (_state.value.session != null) {
            loadStudio()
        }
    }

    /**
     * Relee las colecciones sin pisar el mensaje de error. Si la sesión venció,
     * afterError ya la ocultó y no se pide nada más.
     */
    private suspend fun reloadCollectionsQuietly() {
        if (_state.value.session == null) return
        try {
            val collections = mergedWithLocal(api.loadCollections())
            _state.update {
                it.copy(
                    collectionItems = collections,
                    collections = if (collections.isEmpty()) {
                        LoadState.Empty
                    } else {
                        LoadState.Content(collections)
                    },
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // El error original ya está visible. Si tampoco se puede releer, la
            // próxima acción o el refresco general volverán a intentarlo.
        }
    }

    /**
     * Colecciones para una recarga completa. Un fallo distinto de sesión
     * vencida deja el mensaje visible y conserva lo que ya estaba en pantalla.
     */
    private suspend fun loadCollectionsOrKeep(): List<WallpaperCollection> {
        val fallback = _state.value.collectionItems
        return try {
            api.loadCollections()
        } catch (error: CancellationException) {
            throw error
        } catch (error: DannXError.SessionExpired) {
            throw error
        } catch (error: Exception) {
            _state.update { state -> state.copy(message = error.userMessage()) }
            fallback
        }
    }

    private suspend fun loadCollectionsOrEmpty(
        fallback: List<WallpaperCollection>,
    ): List<WallpaperCollection> =
        mergedWithLocal(
            try {
                api.loadCollections()
            } catch (error: CancellationException) {
                throw error
            } catch (error: DannXError.SessionExpired) {
                throw error
            } catch (error: Exception) {
                fallback
            },
        )

    private suspend fun loadCategoriesOrEmpty(
        fallback: List<WallpaperCategory>,
    ): List<WallpaperCategory> =
        try {
            api.loadCategories().sortedWith(compareBy({ c -> c.position }, { c -> c.name }))
        } catch (error: CancellationException) {
            throw error
        } catch (error: DannXError.SessionExpired) {
            throw error
        } catch (error: Exception) {
            fallback
        }

    /**
     * Las reglas de etiquetas son auxiliares: si fallan, se conservan las que ya
     * estaban y el feed sigue funcionando.
     */
    private suspend fun loadTagCategoriesOrEmpty(
        fallback: List<TagCategory>,
    ): List<TagCategory> =
        try {
            api.loadTagCategories()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            fallback
        }

    private suspend fun loadAppSettingsOrFallback(fallback: AppSettings): AppSettings =
        try {
            val settings = api.loadAppSettings().normalized()
            prefs.saveAppSettings(settings)
            settings
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            fallback
        }

    private fun isReservedCategoryName(name: String): Boolean =
        name.equals("Todos", ignoreCase = true) ||
            name.equals("Destacados", ignoreCase = true) ||
            name.equals("All", ignoreCase = true) ||
            name.equals("Featured", ignoreCase = true) ||
            name == CategoryAll ||
            name == CategoryFeatured

    private fun UiState.withBulkArchived(
        targets: List<Wallpaper>,
        archived: Boolean,
    ): UiState {
        val updated = targets.associate { wallpaper ->
            wallpaper.id to wallpaper.copy(
                archivedAt = if (archived) "archivado" else "",
            )
        }
        val admin = (adminWallpapers.map { updated[it.id] ?: it } +
            updated.values.filter { it.isArchived }).distinctBy { it.id }
        val feed = if (archived) {
            wallpapers.filterNot { it.id in updated.keys }
        } else {
            (wallpapers.filterNot { it.id in updated.keys } +
                updated.values.filter { !it.isArchived }).distinctBy { it.id }
        }
        return copy(adminWallpapers = admin, wallpapers = feed)
    }

    private fun UiState.withTrash(
        targets: List<Wallpaper>,
        message: String,
    ): UiState {
        val ids = targets.map { it.id }.toSet()
        val trashed = targets.map { it.copy(deletedAt = "local") }
        return copy(
            wallpapers = wallpapers.filterNot { it.id in ids },
            adminWallpapers = adminWallpapers.filterNot { it.id in ids },
            favoriteExtras = favoriteExtras.filterNot { it.id in ids },
            downloadedExtras = downloadedExtras.filterNot { it.id in ids },
            trashWallpapers = (trashWallpapers.filterNot { it.id in ids } + trashed)
                .distinctBy { it.id },
            message = message,
        )
    }

    private fun UiState.withRestored(
        restored: List<Wallpaper>,
        message: String,
    ): UiState {
        val ids = restored.map { it.id }.toSet()
        return copy(
            adminWallpapers = (adminWallpapers.filterNot { it.id in ids } + restored)
                .distinctBy { it.id },
            wallpapers = (wallpapers.filterNot { it.id in ids } +
                restored.filter { !it.isArchived && !it.isDeleted }).distinctBy { it.id },
            trashWallpapers = trashWallpapers.filterNot { it.id in ids },
            message = message,
        )
    }

    private fun UiState.withFeaturedOrder(ids: List<String>): UiState {
        val positions = ids.withIndex().associate { (index, id) -> id to index }
        val reorder: (List<Wallpaper>) -> List<Wallpaper> = { list ->
            list.map { wallpaper ->
                positions[wallpaper.id]?.let { wallpaper.copy(featuredPosition = it) } ?: wallpaper
            }
        }
        return copy(
            wallpapers = reorder(wallpapers),
            adminWallpapers = reorder(adminWallpapers),
        )
    }

    /**
     * Deja la app en un estado coherente después de un error. Si la sesión
     * venció, se oculta el Estudio y se quitan las colecciones privadas.
     */
    private fun UiState.afterError(error: Throwable): UiState =
        afterError(error, error.userMessage())

    private fun UiState.afterError(
        error: Throwable,
        message: String,
    ): UiState {
        val expired = error is DannXError.SessionExpired
        if (expired) decoyOpenedInThisProcess = false
        val publicCollections = if (expired) {
            collectionItems.filter { it.isLocal || it.isPublic }
        } else {
            collectionItems
        }
        return copy(
            message = message,
            messageAction = null,
            session = if (expired) null else session,
            sessionValidated = if (expired) false else sessionValidated,
            adminWallpapers = if (expired) emptyList() else adminWallpapers,
            trashWallpapers = if (expired) emptyList() else trashWallpapers,
            collectionItems = publicCollections,
            collections = if (expired) {
                if (publicCollections.isEmpty()) {
                    LoadState.Empty
                } else {
                    LoadState.Content(publicCollections)
                }
            } else {
                collections
            },
            uploading = false,
            authBusy = false,
            collectionBusy = false,
            studioBusy = false,
        )
    }

    companion object {
        private const val KEY_QUERY = "query"
        private const val KEY_CATEGORY = "category"
        private const val KEY_TAG = "tag"
        private const val KEY_TAGS = "tags"
        private const val KEY_TAG_CATALOG = "tag_catalog"
        private const val KEY_COLOR = "color"
        private const val KEY_COLOR_SIMILAR = "color_similar"
        private const val KEY_UPLOAD_URI = "upload_uri"
        private const val SEARCH_DEBOUNCE_MS = 300L
        private const val REFRESH_WINDOW_MS = 5 * 60 * 1000L
        private const val COLOR_BATCH_SIZE = 4
        /** Colores resueltos antes de tocar el estado de la pantalla. */
        private const val COLOR_UI_BATCH = 16
        /** Fondos que muestra la fila de similares en el Detalle. */
        private const val RELATED_LIMIT = 5

        fun factory(application: Application): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val prefs = Prefs(application)
                val feedCache = FeedCache(application)
                MainViewModel(
                    savedState = createSavedStateHandle(),
                    prefs = prefs,
                    api = WallsApi(application, prefs),
                    cache = feedCache,
                    appCache = AppCache(
                        feedCache = feedCache,
                        imageCache = CoilImageCache(application),
                        extraCaches = listOf(
                            FolderCache(File(application.cacheDir, EDITOR_CACHE_FOLDER)),
                            FolderCache(File(application.cacheDir, SHARED_CACHE_FOLDER)),
                            FolderCache(File(application.cacheDir, UPLOADS_CACHE_FOLDER)),
                            FolderCache(File(application.cacheDir, WALLPAPER_TMP_FOLDER)),
                        ),
                    ),
                    actions = WallpaperFiles(application),
                    isOnline = { Connectivity.isOnline(application) },
                    appearance = AppearancePrefs(application),
                    strings = application.stringResolver(),
                    colorResolver = CoilWallpaperColorResolver(application),
                    colorCacheStore = ColorCachePrefs(application),
                    rotationStore = RotationPrefs(application),
                    widgetConfigStore = WidgetConfigPrefs(application),
                    appContext = application,
                )
            }
        }
    }
}

/**
 * Traduce una excepción a un tipo de error de interfaz.
 */
fun Throwable.kind(): ErrorKind = when (this) {
    is DannXError.Offline -> ErrorKind.OFFLINE
    is DannXError.Server -> ErrorKind.SERVER
    is DannXError.SessionExpired -> ErrorKind.SESSION
    is DannXError.Forbidden -> ErrorKind.PERMISSION
    else -> ErrorKind.UNEXPECTED
}
