package com.dannx.walls.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Prefs(
    context: Context,
) : LocalStore {
    private val prefs = context.getSharedPreferences("dannx", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    init {
        clearLegacySession(context)
    }

    /**
     * Removes session values left by older versions, which could be stored
     * both in plain `dannx` keys and in the dedicated `dannx_session` file.
     * The app no longer manages a session and never reads these values.
     */
    private fun clearLegacySession(context: Context) {
        prefs.edit {
            remove(KEY_ACCESS_TOKEN)
            remove(KEY_REFRESH_TOKEN)
            remove(KEY_ADMIN_EMAIL)
            remove(KEY_USER_ID)
        }
        context.deleteSharedPreferences(SESSION_PREFS_NAME)
    }

    override fun favorites(): Set<String> =
        prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet()

    override fun toggleFavorite(id: String): Set<String> {
        val updated = favorites().toMutableSet()
        if (!updated.add(id)) {
            updated.remove(id)
        }
        prefs.edit { putStringSet(KEY_FAVORITES, updated) }
        return updated
    }

    override fun saveFavorites(ids: Set<String>) {
        prefs.edit { putStringSet(KEY_FAVORITES, ids) }
    }

    override fun removeFavorites(ids: Set<String>) {
        if (ids.isEmpty()) return
        prefs.edit { putStringSet(KEY_FAVORITES, favorites() - ids) }
    }

    override fun recentSearches(): List<String> {
        recentSearchesCache?.let { return it }
        val raw = prefs.getString(KEY_RECENT_SEARCHES, null)
        val loaded = raw?.let { stored ->
            runCatching { json.decodeFromString<List<String>>(stored) }
                .getOrDefault(emptyList())
        } ?: emptyList()
        recentSearchesCache = loaded
        return loaded
    }

    override fun rememberSearch(query: String) {
        val normalized = query.trim()
        if (normalized.isBlank()) return
        val updated = (listOf(normalized) + recentSearches()
            .filterNot { it.equals(normalized, ignoreCase = true) })
            .take(MAX_RECENT_SEARCHES)
        recentSearchesCache = updated
        prefs.edit { putString(KEY_RECENT_SEARCHES, json.encodeToString(updated)) }
    }

    override fun clearRecentSearches() {
        // También se descarta la copia en memoria: si no, el próximo
        // `recentSearches()` devolvería búsquedas que el usuario ya borró.
        recentSearchesCache = emptyList()
        prefs.edit { remove(KEY_RECENT_SEARCHES) }
    }

    override fun appSettings(): AppSettings = AppSettings(
        tagline = prefs.getString(KEY_APP_TAGLINE, null).orEmpty(),
        bannerText = prefs.getString(KEY_APP_BANNER_TEXT, null).orEmpty(),
        bannerEnabled = prefs.getBoolean(KEY_APP_BANNER_ENABLED, false),
    )

    override fun saveAppSettings(settings: AppSettings) {
        prefs.edit {
            putString(KEY_APP_TAGLINE, settings.tagline)
            putString(KEY_APP_BANNER_TEXT, settings.bannerText)
            putBoolean(KEY_APP_BANNER_ENABLED, settings.bannerEnabled)
        }
    }

    // Estas listas se leen al arrancar y en cada fusión del feed; decodificar
    // el JSON en cada llamada era trabajo repetido sobre datos que solo cambian
    // cuando la app los guarda. Las escrituras mantienen la copia al día.
    @Volatile private var localCollectionsCache: List<WallpaperCollection>? = null
    @Volatile private var downloadsCache: Map<String, String>? = null
    @Volatile private var recentSearchesCache: List<String>? = null
    // El fondo del día se consulta al arrancar y al reanudar; se guarda con la
    // fecha que lo respalda para no reutilizarlo cuando cambia el día.
    @Volatile private var dailyWallpaperCache: Wallpaper? = null
    @Volatile private var dailyWallpaperDate: String? = null
    @Volatile private var dailyWallpaperLoaded: Boolean = false

    override fun localCollections(): List<WallpaperCollection> {
        localCollectionsCache?.let { return it }
        val loaded = runCatching {
            val raw = prefs.getString(KEY_LOCAL_COLLECTIONS, null)
                ?: return@runCatching emptyList()
            json.decodeFromString<List<WallpaperCollection>>(raw)
        }.getOrDefault(emptyList())
        localCollectionsCache = loaded
        return loaded
    }

    override fun saveLocalCollections(items: List<WallpaperCollection>) {
        localCollectionsCache = items
        prefs.edit { putString(KEY_LOCAL_COLLECTIONS, json.encodeToString(items)) }
    }

    override fun downloadedUri(wallpaperId: String): String? =
        runCatching { downloads()[wallpaperId] }.getOrNull()

    override fun downloadedIds(): Set<String> =
        runCatching { downloads().keys.toSet() }.getOrDefault(emptySet())

    override fun rememberDownload(wallpaperId: String, uri: String) {
        // Borrar antes de insertar deja la descarga al final del mapa: el
        // orden guardado es el orden en que se bajaron, y re-bajar un fondo
        // lo vuelve el más reciente.
        val updated = downloads().toMutableMap().apply {
            remove(wallpaperId)
            put(wallpaperId, uri)
        }
        downloadsCache = updated
        prefs.edit { putString(KEY_DOWNLOADS, json.encodeToString(updated)) }
    }

    override fun clearDownloads() {
        downloadsCache = emptyMap()
        prefs.edit { remove(KEY_DOWNLOADS) }
    }

    override fun onboardingDone(): Boolean = prefs.getBoolean(KEY_ONBOARDING_DONE, false)

    override fun completeOnboarding() {
        prefs.edit { putBoolean(KEY_ONBOARDING_DONE, true) }
    }

    override fun dailyWallpaper(date: String): Wallpaper? {
        // La copia vale solo para la fecha consultada: al cambiar el día se
        // vuelve a leer, así no se sirve el fondo de ayer.
        if (dailyWallpaperLoaded && dailyWallpaperDate == date) {
            return dailyWallpaperCache
        }
        val stored = prefs.getString(KEY_DAILY_DATE, null)
        val loaded = if (stored == date) {
            prefs.getString(KEY_DAILY_WALLPAPER, null)?.let { raw ->
                runCatching {
                    // Se guarda con el mismo formato serializable de la caché
                    // del feed: Wallpaper tiene propiedades calculadas que no
                    // deben formar parte del JSON.
                    json.decodeFromString<CachedWallpaper>(raw).toWallpaper()
                }.getOrNull()
            }
        } else {
            null
        }
        dailyWallpaperDate = date
        dailyWallpaperCache = loaded
        dailyWallpaperLoaded = true
        return loaded
    }

    override fun rememberDailyWallpaper(date: String, wallpaper: Wallpaper) {
        dailyWallpaperDate = date
        dailyWallpaperCache = wallpaper
        dailyWallpaperLoaded = true
        prefs.edit {
            putString(KEY_DAILY_DATE, date)
            putString(KEY_DAILY_WALLPAPER, json.encodeToString(CachedWallpaper.from(wallpaper)))
        }
    }

    override fun clearDailyWallpaper() {
        dailyWallpaperCache = null
        dailyWallpaperLoaded = false
        prefs.edit {
            remove(KEY_DAILY_DATE)
            remove(KEY_DAILY_WALLPAPER)
        }
    }

    private fun downloads(): Map<String, String> {
        downloadsCache?.let { return it }
        val loaded = runCatching {
            val raw = prefs.getString(KEY_DOWNLOADS, null)
                ?: return@runCatching emptyMap()
            json.decodeFromString<Map<String, String>>(raw)
        }.getOrDefault(emptyMap())
        downloadsCache = loaded
        return loaded
    }

    private companion object {
        const val KEY_FAVORITES = "favorites"
        const val KEY_RECENT_SEARCHES = "recent_searches"
        const val KEY_APP_TAGLINE = "app_tagline"
        const val KEY_APP_BANNER_TEXT = "app_banner_text"
        const val KEY_APP_BANNER_ENABLED = "app_banner_enabled"
        const val SESSION_PREFS_NAME = "dannx_session"
        const val KEY_ACCESS_TOKEN = "access_token"
        const val KEY_REFRESH_TOKEN = "refresh_token"
        const val KEY_ADMIN_EMAIL = "admin_email"
        const val KEY_USER_ID = "user_id"
        const val KEY_LOCAL_COLLECTIONS = "local_collections"
        const val KEY_DOWNLOADS = "downloads"
        const val KEY_ONBOARDING_DONE = "onboarding_done"
        const val KEY_DAILY_DATE = "daily_date"
        const val KEY_DAILY_WALLPAPER = "daily_wallpaper"
        const val MAX_RECENT_SEARCHES = 8
    }
}
