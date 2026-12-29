package com.dannx.walls

import com.dannx.walls.data.AdminSession
import com.dannx.walls.data.AppCacheStore
import com.dannx.walls.data.AppSettings
import com.dannx.walls.data.FeedCacheStore
import com.dannx.walls.data.LocalStore
import com.dannx.walls.data.ColorCacheStore
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallpaperActions
import com.dannx.walls.data.WallpaperCategory
import com.dannx.walls.data.WallpaperCollection
import com.dannx.walls.data.WallpaperColor
import com.dannx.walls.data.WallpaperFilter
import com.dannx.walls.data.WallpaperPage
import com.dannx.walls.data.WallpapersRepository
import com.dannx.walls.data.filterWallpapers
import com.dannx.walls.util.SharedImage
import com.dannx.walls.util.WallpaperTarget
import kotlinx.coroutines.CompletableDeferred

/**
 * Fakes usados por los tests del ViewModel.
 */
class FakeRepository : WallpapersRepository {
    var wallpapers: List<Wallpaper> = emptyList()
    var similarWallpapers: List<Wallpaper> = emptyList()
    var categories: List<WallpaperCategory> = emptyList()
    var collections: List<WallpaperCollection> = emptyList()
    var failWith: Throwable? = null
    var failTimes: Int = 0
    var pageGate: CompletableDeferred<Unit>? = null
    /** Gate para pedidos por id: simula una respuesta en vuelo. */
    var idsGate: CompletableDeferred<Unit>? = null
    /** Pedidos por id recibidos, en orden. */
    val requestedByIds: MutableList<List<String>> = mutableListOf()
    /** Gate para mutaciones de colecciones: simula una respuesta en vuelo. */
    var collectionGate: CompletableDeferred<Unit>? = null
    /** Id que devuelve createCollection (las pruebas existentes esperan c1). */
    var createdCollectionId: String = "c1"
    /** Fondo del día: simula que el conteo falló (tarjeta oculta). */
    var dailyCountFails: Boolean = false
    /** Fondo del día: lista viva alternativa (simula total cambiado). */
    var dailyWallpapersOverride: List<Wallpaper>? = null
    val dailyCalls: MutableList<Long> = mutableListOf()
    val dailyGates: ArrayDeque<CompletableDeferred<Unit>> = ArrayDeque()
    var loadCalls: Int = 0
    val pageFilters: MutableList<WallpaperFilter> = mutableListOf()
    /** Ids que el API entrega y luego descarta (como los fondos sin `storagePath`). */
    var droppedIds: Set<String> = emptySet()
    var session: AdminSession? = null
    var refreshGate: CompletableDeferred<Unit>? = null
    var lastCollectionWallpapers: Pair<String, List<String>>? = null
    var appSettings = AppSettings()


    override val isConfigured: Boolean = true

    override suspend fun loadWallpapersPage(filter: WallpaperFilter): WallpaperPage {
        loadCalls += 1
        pageFilters += filter
        pageGate?.await()
        val error = failWith
        if (error != null && failTimes > 0) {
            failTimes -= 1
            throw error
        }
        val filtered = filterWallpapers(
            items = wallpapers.filterNot { it.isArchived || it.isDeleted },
            query = filter.query,
            category = filter.category,
            tag = filter.tag,
            tags = filter.tags,
        )
        // Igual que el API real: pide una fila de más, cuenta las filas que
        // devolvió el servidor y recién después descarta lo invisible.
        val rows = filtered.drop(filter.offset).take(filter.limit + 1)
        return WallpaperPage(
            items = rows.take(filter.limit).filterNot { it.id in droppedIds },
            hasMore = rows.size > filter.limit,
            nextOffset = filter.offset + rows.size.coerceAtMost(filter.limit),
        )
    }

    override suspend fun loadCategories(): List<WallpaperCategory> = categories

    override suspend fun loadCollections(): List<WallpaperCollection> {
        val error = failWith
        if (error != null && failTimes > 0) {
            failTimes -= 1
            throw error
        }
        return collections
    }

    override suspend fun loadWallpapersByIds(ids: List<String>): List<Wallpaper> {
        requestedByIds += ids
        idsGate?.await()
        val error = failWith
        if (error != null && failTimes > 0) {
            failTimes -= 1
            throw error
        }
        val selected = ids.toSet()
        return wallpapers.filter { it.id in selected }
    }

    override suspend fun loadSimilarWallpapers(
        wallpaperId: String,
        limit: Int,
    ): List<Wallpaper> {
        val error = failWith
        if (error != null && failTimes > 0) {
            failTimes -= 1
            throw error
        }
        return similarWallpapers.filter { it.id != wallpaperId }.take(limit)
    }

    override suspend fun loadCollection(id: String): WallpaperCollection? {
        val error = failWith
        if (error != null && failTimes > 0) {
            failTimes -= 1
            throw error
        }
        return collections.firstOrNull { it.id == id }
    }

    override suspend fun loadAppSettings(): AppSettings = appSettings

    override suspend fun loadDailyWallpaper(positionSeed: Long): Wallpaper? {
        dailyCalls += positionSeed
        dailyGates.removeFirstOrNull()?.await()
        if (dailyCountFails) return null
        val items = (dailyWallpapersOverride ?: wallpapers)
            .filter { !it.isArchived && !it.isDeleted }
        if (items.isEmpty()) return null
        return items[(positionSeed % items.size).toInt()]
    }

    override suspend fun refreshSession(): AdminSession? {
        refreshGate?.await()
        return session
    }

    var revokedToken: String? = null
        private set

    override suspend fun revokeSession(accessToken: String?) {
        revokedToken = accessToken
    }

    override suspend fun createCollection(
        name: String,
        description: String,
        isPublic: Boolean,
    ): WallpaperCollection {
        collectionGate?.await()
        return WallpaperCollection(id = createdCollectionId, name = name)
    }

    override suspend fun updateCollection(
        id: String,
        name: String,
        description: String,
        isPublic: Boolean,
    ): WallpaperCollection {
        collectionGate?.await()
        return collections.firstOrNull { it.id == id }?.copy(
            name = name,
            description = description,
            isPublic = isPublic,
        ) ?: WallpaperCollection(id = id, name = name)
    }

    override suspend fun addToCollection(collectionId: String, wallpaperId: String) {
        collectionGate?.await()
    }

    override suspend fun removeFromCollection(collectionId: String, wallpaperId: String) {
        collectionGate?.await()
    }

    override suspend fun setCollectionWallpapers(
        collectionId: String,
        wallpaperIds: List<String>,
    ) {
        collectionGate?.await()
        lastCollectionWallpapers = collectionId to wallpaperIds
    }

    override suspend fun reorderCollection(collectionId: String, wallpaperIds: List<String>) {
        collectionGate?.await()
    }

    override suspend fun deleteCollection(id: String) {
        collectionGate?.await()
    }
}

class FakeStore : LocalStore {
    private val favoriteIds = mutableSetOf<String>()
    private val storedSearches = mutableListOf<String>()
    private val downloads = mutableMapOf<String, String>()
    private var collections: List<WallpaperCollection> = emptyList()
    private var storedSession: AdminSession? = null
    private var onboardingDone = false
    private var storedAppSettings = AppSettings()

    override fun favorites(): Set<String> = favoriteIds.toSet()

    override fun toggleFavorite(id: String): Set<String> {
        if (!favoriteIds.add(id)) favoriteIds.remove(id)
        return favoriteIds.toSet()
    }

    override fun saveFavorites(ids: Set<String>) {
        favoriteIds.clear()
        favoriteIds.addAll(ids)
    }

    override fun removeFavorites(ids: Set<String>) {
        favoriteIds.removeAll(ids)
    }

    override fun recentSearches(): List<String> = storedSearches.toList()

    override fun rememberSearch(query: String) {
        val normalized = query.trim()
        if (normalized.isBlank()) return
        storedSearches.removeAll { it.equals(normalized, ignoreCase = true) }
        storedSearches.add(0, normalized)
        while (storedSearches.size > 8) storedSearches.removeAt(storedSearches.lastIndex)
    }

    override fun clearRecentSearches() {
        storedSearches.clear()
    }

    override fun appSettings(): AppSettings = storedAppSettings

    override fun saveAppSettings(settings: AppSettings) {
        storedAppSettings = settings
    }

    override fun session(): AdminSession? = storedSession

    override fun saveSession(email: String, access: String?, refresh: String?, id: String?) {
        storedSession = AdminSession(email, access.orEmpty(), id.orEmpty())
    }

    private var generation = 0

    override val sessionGeneration: Int
        get() = generation

    override fun clearSession() {
        generation += 1
        storedSession = null
    }

    override fun localCollections(): List<WallpaperCollection> = collections

    override fun saveLocalCollections(items: List<WallpaperCollection>) {
        collections = items
    }

    override fun downloadedIds(): Set<String> = downloads.keys.toSet()

    override fun downloadedUri(wallpaperId: String): String? = downloads[wallpaperId]

    override fun rememberDownload(wallpaperId: String, uri: String) {
        downloads.remove(wallpaperId)
        downloads[wallpaperId] = uri
    }

    override fun clearDownloads() {
        downloads.clear()
    }

    override fun onboardingDone(): Boolean = onboardingDone

    override fun completeOnboarding() {
        onboardingDone = true
    }

    private var dailyDate: String? = null
    private var dailySaved: Wallpaper? = null

    override fun dailyWallpaper(date: String): Wallpaper? =
        dailySaved?.takeIf { dailyDate == date }

    override fun rememberDailyWallpaper(date: String, wallpaper: Wallpaper) {
        dailyDate = date
        dailySaved = wallpaper
    }

    override fun clearDailyWallpaper() {
        dailyDate = null
        dailySaved = null
    }
}

class FakeCache : FeedCacheStore {
    private var wallpapers: List<Wallpaper> = emptyList()
    private var collections: List<WallpaperCollection> = emptyList()

    override suspend fun readWallpapers(): List<Wallpaper> = wallpapers

    override suspend fun writeWallpapers(items: List<Wallpaper>) {
        wallpapers = items
    }

    override suspend fun readCollections(): List<WallpaperCollection> = collections

    override suspend fun writeCollections(items: List<WallpaperCollection>) {
        collections = items
    }

    override suspend fun sizeBytes(): Long = 0L

    override suspend fun clear() {
        wallpapers = emptyList()
        collections = emptyList()
    }
}

class FakeAppCache(private var bytes: Long = 0L) : AppCacheStore {
    var cleared = false

    override suspend fun sizeBytes(): Long = bytes

    override suspend fun clear() {
        cleared = true
        bytes = 0L
    }
}

class FakeColorCacheStore(
    initial: Map<String, WallpaperColor?> = emptyMap(),
) : ColorCacheStore {
    var stored: Map<String, WallpaperColor?> = initial.toMap()

    override fun read(): Map<String, WallpaperColor?> = stored

    override fun write(colors: Map<String, WallpaperColor?>) {
        stored = colors.toMap()
    }
}

class FakeActions : WallpaperActions {
    var savedUri: String? = null
    var appliedTarget: WallpaperTarget? = null
    val livePreparedIds: MutableList<String> = mutableListOf()
    var shared: Boolean = false
    var sharedImageCount: Int = 0
    var failWith: Throwable? = null
    var failForIds: Set<String> = emptySet()
    val savedIds: MutableList<String> = mutableListOf()
    var beforeDownload: CompletableDeferred<Unit>? = null
    val downloadGatesById = mutableMapOf<String, CompletableDeferred<Unit>>()
    var beforeApply: CompletableDeferred<Unit>? = null

    override suspend fun saveToGallery(
        wallpaper: Wallpaper,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): String {
        beforeDownload?.await()
        downloadGatesById[wallpaper.id]?.await()
        failWith?.let { throw it }
        if (wallpaper.id in failForIds) {
            throw IllegalStateException("falló ${wallpaper.id}")
        }
        savedIds += wallpaper.id
        onProgress(50, 100)
        onProgress(100, 100)
        return savedUri ?: "content://media/test"
    }

    override suspend fun setAsWallpaper(
        wallpaper: Wallpaper,
        target: WallpaperTarget,
    ): WallpaperTarget {
        beforeApply?.await()
        failWith?.let { throw it }
        appliedTarget = target
        return target
    }

    override suspend fun prepareLiveWallpaper(wallpaper: Wallpaper) {
        beforeApply?.await()
        failWith?.let { throw it }
        livePreparedIds += wallpaper.id
    }

    override suspend fun prepareShare(wallpaper: Wallpaper): SharedImage {
        failWith?.let { throw it }
        return SharedImage("content://test/share", "image/jpeg")
    }

    override fun share(image: SharedImage, title: String) {
        shared = true
        sharedImageCount = 1
    }

    override fun shareMany(images: List<SharedImage>, title: String) {
        shared = true
        sharedImageCount = images.size
    }

    override fun exists(uri: String): Boolean = true
}
