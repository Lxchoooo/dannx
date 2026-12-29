package com.dannx.walls

import android.app.Application
import android.net.Uri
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
import com.dannx.walls.data.ColorCachePrefs
import com.dannx.walls.data.ColorCacheStore
import com.dannx.walls.data.ColorContrast
import com.dannx.walls.data.ColorPaletteStyle
import com.dannx.walls.data.CoilImageCache
import com.dannx.walls.data.CoilWallpaperColorResolver
import com.dannx.walls.data.Connectivity
import com.dannx.walls.data.DannXError
import com.dannx.walls.data.EDITOR_CACHE_FOLDER
import com.dannx.walls.data.EmptyAppCache
import com.dannx.walls.data.FeedCache
import com.dannx.walls.data.FeedCacheStore
import com.dannx.walls.data.FolderCache
import com.dannx.walls.data.InMemoryAppearanceStore
import com.dannx.walls.data.LiveMotion
import com.dannx.walls.data.LOCAL_COLLECTION_PREFIX
import com.dannx.walls.data.LocalStore
import com.dannx.walls.data.NoColorCacheStore
import com.dannx.walls.data.Prefs
import com.dannx.walls.data.SHARED_CACHE_FOLDER
import com.dannx.walls.data.TagCategory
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
import com.dannx.walls.data.WallpapersRepository
import com.dannx.walls.data.WidgetSource
import com.dannx.walls.data.InMemoryWidgetConfigStore
import com.dannx.walls.data.WidgetConfigStore
import com.dannx.walls.data.WidgetConfigPrefs
import com.dannx.walls.data.InMemoryRotationStore
import com.dannx.walls.data.RotationStore
import com.dannx.walls.data.RotationSource
import com.dannx.walls.data.RotationPrefs
import com.dannx.walls.data.RotationInterval
import com.dannx.walls.data.WallsApi
import com.dannx.walls.data.isLocal
import com.dannx.walls.data.mergeDistinctBy
import com.dannx.walls.util.WallpaperFiles
import com.dannx.walls.util.WallpaperTarget
import com.dannx.walls.util.StringResolver
import com.dannx.walls.util.get
import com.dannx.walls.util.stringResolver
import java.io.File
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
    private val today: () -> LocalDate = LocalDate::now,
    private val colorResolver: WallpaperColorResolver? = null,
    private val colorCacheStore: ColorCacheStore = NoColorCacheStore,
    /** Pruebas lo reemplazan por su scheduler; en la app es el IO real. */
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val rotationStore: RotationStore = InMemoryRotationStore(),
    private val widgetConfigStore: WidgetConfigStore = InMemoryWidgetConfigStore(),
    private val appContext: Application? = null,
) : ViewModel() {
    private var detailJob: Job? = null
    private var detailToken = 0
    private var relatedJob: Job? = null
    private var favoritesJob: Job? = null
    private var downloadsJob: Job? = null
    /** Sube al cerrar sesión para descartar respuestas de carga ya obsoletas. */
    private var dataToken = 0
    /** Descargas que el servidor ya no devuelve: no se reintentan en cada apertura. */
    private val unavailableDownloadIds = mutableSetOf<String>()
    /** Inicio de sesión y restauración: se cancelan al cerrar sesión. */
    private var authJob: Job? = null
    /** Recarga de colecciones públicas posterior a cerrar sesión. */
    private var signOutJob: Job? = null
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
            themeMode = appearance.themeMode(),
            liteMode = appearance.liteMode(),
            liveMotion = appearance.liveMotion(),
            openEditorOnApply = appearance.openEditorOnApply(),
            colorSeed = appearance.colorSeed(),
            activeWallpaperColor = appearance.activeWallpaperColor(),
            activeSystemWallpaperId = appearance.activeSystemWallpaperId(),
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
        appContext = appContext,
        onCacheCleared = { feedController.clearColorCache() },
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
        onWallpaperApplied = { wallpaper, target ->
            appearanceController.onWallpaperApplied(wallpaper, target)
        },
    )
    private val feedController = FeedController(
        scope = viewModelScope,
        state = _state,
        savedState = savedState,
        prefs = prefs,
        api = api,
        cache = cache,
        strings = strings,
        isOnline = isOnline,
        now = now,
        today = today,
        colorResolver = colorResolver,
        colorCacheStore = colorCacheStore,
        ioDispatcher = ioDispatcher,
        mergedWithLocal = { remote -> mergedWithLocal(remote) },
        pruneLocalCollections = { pruneLocalCollections() },
        loadCollectionsOrKeep = { loadCollectionsOrKeep() },
        loadCategoriesOrEmpty = { fallback -> loadCategoriesOrEmpty(fallback) },
        loadTagCategoriesOrEmpty = { fallback -> loadTagCategoriesOrEmpty(fallback) },
        loadAppSettingsOrFallback = { fallback -> loadAppSettingsOrFallback(fallback) },
        storeTagCatalog = { catalog -> storeTagCatalog(catalog) },
        userMessage = { error -> error.userMessage() },
    )
    private val collectionsController = CollectionsController(
        scope = viewModelScope,
        state = _state,
        prefs = prefs,
        api = api,
        cache = cache,
        strings = strings,
        cacheFeedItems = { items -> feedController.cacheFeed(items) },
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
            feedController.loadColorCache()
        }
        viewModelScope.launch {
            // Lo guardado se pinta en cuanto está listo: en un arranque normal
            // no hay esqueleto de por medio.
            try {
                feedController.loadFromCache()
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
            feedController.loadDailyWallpaper()
            if (isOnline()) {
                feedController.loadFeed(reloadMeta = true, preserveFeed = true, silent = true)
            }
        }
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
     * Si un fondo local ya no existe en el servidor se quita sin avisar, para
     * que la colección y su contador sigan siendo confiables.
     */
    private fun pruneLocalCollections() {
        if (!api.isConfigured) return
        val current = _state.value
        val locals = current.collectionItems.filter { it.isLocal }
        if (locals.isEmpty()) return
        val token = dataToken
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
            if (token != dataToken) return@launch
            if (loaded.isNotEmpty()) {
                feedController.cacheFeed(loaded)
            }
            if (token != dataToken) return@launch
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
            _state.update {
                it.copy(
                    detailRelated = emptyList(),
                    detailRelatedSimilarIds = emptySet(),
                )
            }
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
                // Una recarga forzada debe consultar al servidor: la copia en
                // caché puede tener datos viejos aunque siga en memoria.
                val cached = if (force) {
                    null
                } else {
                    cache.readWallpapers().firstOrNull { it.id == wallpaperId }
                }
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
                feedController.cacheFeed(listOf(remote))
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
                detailRelatedSimilarIds = emptySet(),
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
        _state.update {
            it.copy(
                detailRelated = local,
                detailRelatedSimilarIds = emptySet(),
            )
        }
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
                _state.update {
                    it.copy(
                        detailRelated = withCache,
                        detailRelatedSimilarIds = emptySet(),
                    )
                }
            }
            if (withCache.size >= RELATED_LIMIT || !isOnline() || !api.isConfigured) {
                return@launch
            }
            val remote = relatedFromServer(current)
            if (_state.value.detailWallpaperId != current.id) return@launch
            val ranked = relatedWallpapers(
                current,
                base + cached + remote.items,
                preferredIds = remote.visualIds,
            )
            val rankedIds = ranked.mapTo(HashSet()) { it.id }
            val similarIds = remote.visualIds.filterTo(HashSet()) { it in rankedIds }
            _state.update {
                it.copy(
                    detailRelated = ranked,
                    detailRelatedSimilarIds = similarIds,
                )
            }
        }
    }

    private data class RelatedRemote(
        val items: List<Wallpaper>,
        val visualIds: Set<String>,
    )

    /**
     * Ordena candidatos por parecido: cada etiqueta compartida pesa más que
     * compartir la categoría, porque describe mejor el contenido.
     */
    internal fun relatedWallpapers(
        current: Wallpaper,
        candidates: List<Wallpaper>,
        limit: Int = RELATED_LIMIT,
        preferredIds: Set<String> = emptySet(),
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
                val visual = if (candidate.id in preferredIds) 100 else 0
                val score = visual + shared * 2 + if (sameCategory) 1 else 0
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
            state.dailyWallpaper?.let { add(it) }
        }
    }

    private suspend fun relatedFromServer(current: Wallpaper): RelatedRemote {
        val visual = try {
            api.loadSimilarWallpapers(current.id, RELATED_LIMIT)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Sección opcional: si falla, quedan las etiquetas y la categoría.
            emptyList()
        }
        val visualIds = visual.map { it.id }.toSet()
        if (visual.size >= RELATED_LIMIT) {
            return RelatedRemote(visual, visualIds)
        }
        val collected = visual.toMutableList()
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
        if (relatedWallpapers(current, collected, preferredIds = visualIds).size < RELATED_LIMIT &&
            current.tags.isNotEmpty() &&
            current.category.isNotBlank()
        ) {
            fetch(WallpaperFilter(category = current.category))
        }
        return RelatedRemote(collected, visualIds)
    }
    private fun UiState.wallpaperById(id: String): Wallpaper? =
        wallpapers.firstOrNull { it.id == id }
            ?: (detailWallpaper as? LoadState.Content<Wallpaper>)?.data?.takeIf { it.id == id }
            ?: favoriteExtras.firstOrNull { it.id == id }
            ?: downloadedExtras.firstOrNull { it.id == id }
            ?: (detailCollection as? LoadState.Content<CollectionDetailData>)
                ?.data?.wallpapers?.firstOrNull { it.id == id }
            ?: dailyWallpaper?.takeIf { it.id == id }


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
        val token = dataToken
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
                if (token != dataToken) return@launch
                if (loaded.isEmpty()) return@launch
                feedController.cacheFeed(loaded)
                if (token != dataToken) return@launch
                _state.update { state ->
                    // Si la sesión se cerró mientras viajaba la respuesta, los
                    // favoritos ya no existen y no hay que resucitarlos.
                    if (state.favorites.isEmpty()) return@update state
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
                if (token == dataToken) {
                    _state.update { it.copy(loadingFavorites = false) }
                }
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
        unavailableDownloadIds.retainAll(current.downloadedIds)
        if (current.downloadedIds.isEmpty()) return
        if (downloadsJob?.isActive == true) return
        // El conjunto conserva el orden en que se bajaron (el mapa de Prefs
        // inserta al final cada descarga nueva); al revés queda lo último
        // bajado primero.
        val orderedIds = current.downloadedIds.toList().asReversed()
        val known = (current.wallpapers + current.downloadedExtras)
            .associateBy { it.id }
        val missing = orderedIds.filterNot {
            it in known || it in unavailableDownloadIds
        }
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
        val token = dataToken
        downloadsJob = viewModelScope.launch {
            var fetched = false
            val loaded = try {
                api.loadWallpapersByIds(missing).also { fetched = true }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Sin red se reintenta la próxima vez que se abre Inicio.
                emptyList()
            }
            if (token != dataToken) return@launch
            if (fetched) {
                // Los ids que el servidor ya no devuelve no se vuelven a pedir
                // en cada apertura de Inicio; un fallo de red sí reintenta.
                val returned = loaded.mapTo(HashSet()) { it.id }
                unavailableDownloadIds += missing.filterNot { it in returned }
            }
            if (loaded.isNotEmpty()) feedController.cacheFeed(loaded)
            if (token != dataToken) return@launch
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

    fun signOut() {
        authJob?.cancel()
        signOutJob?.cancel()
        dataToken += 1
        unavailableDownloadIds.clear()
        feedController.cancelFeedLoads()
        detailJob?.cancel()
        relatedJob?.cancel()
        relatedJob = null
        collectionsController.cancelDetailLoad()
        collectionsController.cancelCollectionMutations()
        favoritesJob?.cancel()
        favoritesJob = null
        downloadsJob?.cancel()
        downloadsJob = null
        wallpaperActionsController.cancelAction()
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
        val fallback = mergedWithLocal(
            _state.value.collectionItems.filter { it.isLocal || it.isPublic },
        )
        _state.update {
            it.copy(
                session = null,
                sessionValidated = false,
                sessionRestoring = false,
                favorites = emptySet(),
                favoriteExtras = emptyList(),
                loadingFavorites = false,
                recentSearches = emptyList(),
                downloadedIds = emptySet(),
                downloadedExtras = emptyList(),
                collectionItems = fallback,
                collections = if (fallback.isEmpty()) {
                    LoadState.Empty
                } else {
                    LoadState.Content(fallback)
                },
                refreshing = false,
                loadingMore = false,
                loadMoreError = null,
                collectionBusy = false,
                message = strings.get(R.string.msg_signed_out),
                messageAction = null,
                downloadPrompt = null,
                detailWallpaperId = null,
                detailWallpaper = null,
                detailRelated = emptyList(),
                detailRelatedSimilarIds = emptySet(),
                detailCollectionId = null,
                detailCollection = null,
            )
        }
        signOutJob = viewModelScope.launch {
            // La caché puede contener colecciones privadas de la sesión que se
            // acaba de cerrar: se limpia antes de volver a cargar las públicas.
            cache.writeCollections(emptyList())
            val collections = try {
                loadCollectionsOrEmpty(fallback)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // La sesión ya está cerrada localmente: si falla la lectura
                // pública, quedan las colecciones que ya estaban en pantalla.
                fallback
            }
            // Si mientras viajaba la respuesta ya se abrió otra sesión, esta
            // lista de invitado no debe pisar la de la cuenta nueva.
            if (_state.value.session != null) return@launch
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

    /** Mensaje localizado para el usuario, sin texto crudo del servidor. */
    private fun Throwable.userMessage(): String = when (kind()) {
        ErrorKind.OFFLINE -> strings.get(R.string.error_offline)
        ErrorKind.SERVER -> strings.get(R.string.error_server)
        ErrorKind.SESSION -> strings.get(R.string.error_session)
        ErrorKind.PERMISSION -> strings.get(R.string.error_permission)
        ErrorKind.UNEXPECTED -> strings.get(R.string.error_unexpected)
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
    fun nextGreetingIndex(poolSize: Int): Int =
        appearanceController.nextGreetingIndex(poolSize)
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

    /** El editor aplicó un fondo: guarda también su color para el tema activo. */
    fun onWallpaperApplied(
        wallpaper: Wallpaper,
        target: WallpaperTarget,
        placeholderColor: String? = null,
    ) {
        appearanceController.onWallpaperApplied(wallpaper, target, placeholderColor)
        wallpaperActionsController.onWallpaperApplied(target)
    }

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

    /** Relee el fondo del día y la primera página del feed. */
    fun refresh() = feedController.refresh()

    /** Pide la página siguiente del feed actual. */
    fun loadMore() = feedController.loadMore()

    /** Refresca al volver de segundo plano, con ventana de cinco minutos. */
    fun refreshIfOnline() = feedController.refreshIfOnline()

    /** Actualiza la búsqueda del feed; borrar todo vuelve al instante. */
    fun setQuery(value: String) = feedController.setQuery(value)

    /** Guarda la búsqueda actual entre las recientes. */
    fun rememberCurrentSearch() = feedController.rememberCurrentSearch()

    /** Borra el historial de búsquedas recientes. */
    fun clearRecentSearches() = feedController.clearRecentSearches()

    /** Cambia la categoría del feed y recarga la primera página. */
    fun setCategory(value: String?) = feedController.setCategory(value)

    /** Activa o desactiva una etiqueta del inicio; `null` limpia el filtro. */
    fun toggleTag(value: String?) = feedController.toggleTag(value)

    /** Activa o quita el filtro por color; la clasificación es perezosa. */
    fun setColor(value: WallpaperColor?) = feedController.setColor(value)

    fun setColorSimilar(enabled: Boolean) = feedController.setColorSimilar(enabled)

    /** Resuelve la tarjeta de fondo del día. */
    fun loadDailyWallpaper() = feedController.loadDailyWallpaper()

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
                            it.copy(
                                session = null,
                                sessionValidated = false,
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

    private fun storeTagCatalog(catalog: List<String>) {
        if (savedState.get<List<String>>(KEY_TAG_CATALOG) != catalog) {
            savedState[KEY_TAG_CATALOG] = ArrayList(catalog)
        }
    }

    /**
     * Deja la app en un estado coherente después de un error. Si la sesión
     * venció, se quitan las colecciones privadas.
     */
    private fun UiState.afterError(error: Throwable): UiState =
        afterError(error, error.userMessage())

    private fun UiState.afterError(
        error: Throwable,
        message: String,
    ): UiState {
        val expired = error is DannXError.SessionExpired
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
            collectionBusy = false,
        )
    }

    companion object {
        private const val KEY_COLOR = "color"
        private const val KEY_COLOR_SIMILAR = "color_similar"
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
