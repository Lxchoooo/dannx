package com.dannx.walls.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Prefs(
    context: Context,
    private val cipher: SessionCipher = KeystoreSessionCipher(),
    migrationDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : LocalStore {
    private val prefs = context.getSharedPreferences("dannx", Context.MODE_PRIVATE)
    private val sessionPrefs =
        context.getSharedPreferences("dannx_session", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val sessionLock = Any()

    init {
        migrateSession()
        // El cifrado de lo que quedó en claro corre fuera del hilo principal:
        // la primera apertura tras actualizar no espera al almacén de claves
        // para dibujar el primer frame. Las lecturas saben leer ambos
        // formatos, así que nada cambia mientras la migración termina.
        CoroutineScope(migrationDispatcher).launch { encryptStoredTokens() }
    }

    /**
     * Mueve los tokens que versiones anteriores guardaban en "dannx" al archivo
     * "dannx_session", que queda excluido de los backups del dispositivo.
     */
    private fun migrateSession() {
        val legacyAccess = prefs.getString(KEY_ACCESS_TOKEN, null)
        val legacyRefresh = prefs.getString(KEY_REFRESH_TOKEN, null)
        val legacyEmail = prefs.getString(KEY_ADMIN_EMAIL, null)
        val legacyUser = prefs.getString(KEY_USER_ID, null)
        if (legacyAccess == null && legacyRefresh == null &&
            legacyEmail == null && legacyUser == null
        ) {
            return
        }
        if (legacyAccess != null || legacyRefresh != null) {
            // Mover es barato y sincrónico: la sesión queda disponible al
            // instante. El cifrado corre enseguida fuera del hilo principal
            // (ver init); hasta que termina, los valores quedan solo en este
            // archivo, que no entra en respaldos.
            sessionPrefs.edit {
                putString(KEY_ACCESS_TOKEN, legacyAccess)
                putString(KEY_REFRESH_TOKEN, legacyRefresh)
                putString(KEY_ADMIN_EMAIL, legacyEmail)
                putString(KEY_USER_ID, legacyUser)
            }
        }
        // Los datos viejos salen de "dannx" aunque no haya tokens: ese archivo
        // sí entra en el respaldo y el correo no tiene por qué viajar en él.
        prefs.edit {
            remove(KEY_ACCESS_TOKEN)
            remove(KEY_REFRESH_TOKEN)
            remove(KEY_ADMIN_EMAIL)
            remove(KEY_USER_ID)
        }
    }

    /**
     * Cifra en el lugar los valores que una versión anterior dejó en claro en
     * `dannx_session`. Si el cifrado falla al arrancar, los valores quedan
     * como están y se reintenta en el próximo inicio: arrancar la app no
     * depende de que el almacén de claves responda.
     */
    private fun encryptStoredTokens() {
        try {
            val plains = SESSION_KEYS.mapNotNull { key ->
                sessionPrefs.getString(key, null)
                    ?.takeUnless(KeystoreSessionCipher::isEncrypted)
                    ?.let { key to it }
            }.toMap()
            if (plains.isEmpty()) return
            val encrypted = plains.mapValues { (_, plain) -> cipher.encrypt(plain) }
            // Solo se reemplaza lo que sigue teniendo el mismo valor en
            // claro que leímos: si mientras tanto hubo un inicio de sesión,
            // sus valores ya cifrados no se pisan con los viejos.
            synchronized(sessionLock) {
                val changed = encrypted.filter { (key, _) ->
                    sessionPrefs.getString(key, null) == plains[key]
                }
                if (changed.isEmpty()) return@synchronized
                sessionPrefs.edit {
                    changed.forEach { (key, value) -> putString(key, value) }
                }
            }
        } catch (_: Exception) {
            // Quedan en claro hasta el próximo arranque; ver el comentario
            // de esta función.
        }
    }

    private fun readSecret(key: String): String? {
        val stored = sessionPrefs.getString(key, null) ?: return null
        if (KeystoreSessionCipher.isEncrypted(stored)) {
            return cipher.decrypt(stored)
        }
        // Valor legado en claro: se cifra en el acto para que no quede una
        // ventana hasta el próximo arranque. Si el cifrado falla se devuelve
        // igual y el arranque lo reintenta, como antes.
        runCatching {
            val encrypted = cipher.encrypt(stored)
            synchronized(sessionLock) {
                if (sessionPrefs.getString(key, null) == stored) {
                    sessionPrefs.edit { putString(key, encrypted) }
                }
            }
        }
        return stored
    }

    private fun storeSecret(key: String, value: String?) {
        val encrypted = value?.let(cipher::encrypt)
        synchronized(sessionLock) {
            sessionPrefs.edit {
                if (value == null) remove(key) else putString(key, encrypted)
            }
        }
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

    var accessToken: String?
        get() = readSecret(KEY_ACCESS_TOKEN)
        set(value) = storeSecret(KEY_ACCESS_TOKEN, value)

    var refreshToken: String?
        get() = readSecret(KEY_REFRESH_TOKEN)
        set(value) = storeSecret(KEY_REFRESH_TOKEN, value)

    var adminEmail: String?
        get() = readSecret(KEY_ADMIN_EMAIL)
        set(value) = storeSecret(KEY_ADMIN_EMAIL, value)

    var userId: String?
        get() = readSecret(KEY_USER_ID)
        set(value) = storeSecret(KEY_USER_ID, value)

    override fun session(): AdminSession? {
        val email = adminEmail ?: return null
        val token = accessToken ?: return null
        return AdminSession(email, token, userId.orEmpty())
    }

    override fun saveSession(
        email: String,
        access: String?,
        refresh: String?,
        id: String?,
    ) {
        // Una sola transacción para que una interrupción no deje una sesión
        // mezclada entre dos inicios de sesión. El cifrado va antes de la
        // escritura: si falla, no se guarda nada a medias ni en claro.
        val encryptedAccess = access?.let(cipher::encrypt)
        val encryptedRefresh = refresh?.let(cipher::encrypt)
        val encryptedEmail = cipher.encrypt(email)
        val encryptedUserId = id?.let(cipher::encrypt)
        synchronized(sessionLock) {
            sessionPrefs.edit {
                putString(KEY_ADMIN_EMAIL, encryptedEmail)
                if (access == null) remove(KEY_ACCESS_TOKEN) else putString(KEY_ACCESS_TOKEN, encryptedAccess)
                if (refresh == null) remove(KEY_REFRESH_TOKEN) else putString(KEY_REFRESH_TOKEN, encryptedRefresh)
                if (id == null) remove(KEY_USER_ID) else putString(KEY_USER_ID, encryptedUserId)
            }
        }
    }

    // Época de la sesión: sube al borrarla para que una respuesta de red
    // capturada antes del cierre no vuelva a guardar tokens después.
    @Volatile
    private var generation = 0

    override val sessionGeneration: Int
        get() = generation

    override fun clearSession() {
        generation += 1
        synchronized(sessionLock) {
            sessionPrefs.edit {
                remove(KEY_ACCESS_TOKEN)
                remove(KEY_REFRESH_TOKEN)
                remove(KEY_ADMIN_EMAIL)
                remove(KEY_USER_ID)
            }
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
        const val KEY_ACCESS_TOKEN = "access_token"
        const val KEY_REFRESH_TOKEN = "refresh_token"
        const val KEY_ADMIN_EMAIL = "admin_email"
        const val KEY_USER_ID = "user_id"
        val SESSION_KEYS = listOf(KEY_ACCESS_TOKEN, KEY_REFRESH_TOKEN, KEY_ADMIN_EMAIL, KEY_USER_ID)
        const val KEY_LOCAL_COLLECTIONS = "local_collections"
        const val KEY_DOWNLOADS = "downloads"
        const val KEY_ONBOARDING_DONE = "onboarding_done"
        const val KEY_DAILY_DATE = "daily_date"
        const val KEY_DAILY_WALLPAPER = "daily_wallpaper"
        const val MAX_RECENT_SEARCHES = 8
    }
}
