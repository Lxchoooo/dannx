package com.dannx.walls.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Portable backup file (version 1). Never contains session tokens. */
@Serializable
data class DannXBackup(
    // Sin valores por defecto: un objeto vacío o incompleto debe fallar en
    // decode en vez de importarse como un backup con todo vacío y borrar los
    // datos locales.
    val version: Int,
    val exportedAt: String,
    val favorites: List<String>,
    val localCollections: List<WallpaperCollection>,
    val appearance: BackupAppearance,
    val rotation: BackupRotation,
    val widget: BackupWidget,
    val recentSearches: List<String>,
    val appSettings: BackupAppSettings,
)

@Serializable
data class BackupAppearance(
    val themeMode: String = ThemeMode.SYSTEM.name,
    val liteMode: Boolean = false,
    val liveMotion: String = LiveMotion.NORMAL.name,
    val openEditorOnApply: Boolean = true,
    val colorSeed: String = "",
    val paletteStyle: String = ColorPaletteStyle.TONAL_SPOT.name,
    val contrastLevel: String = ColorContrast.STANDARD.name,
    val amoled: Boolean = false,
    val syncWithWallpaper: Boolean = true,
)

@Serializable
data class BackupRotation(
    val enabled: Boolean = false,
    val interval: String = RotationInterval.DAILY.name,
    val source: String = RotationSource.FEED.name,
    val collectionId: String = "",
    val wifiOnly: Boolean = false,
    val target: String = "BOTH",
)

@Serializable
data class BackupWidget(
    val source: String = WidgetSource.DAILY.name,
    val collectionId: String = "",
    val shape: String = WidgetShape.ROUNDED.name,
)

@Serializable
data class BackupAppSettings(
    val tagline: String = "",
    val bannerText: String = "",
    val bannerEnabled: Boolean = false,
)

const val BACKUP_VERSION = 1
const val BACKUP_MAX_FAVORITES = 10_000
const val BACKUP_MAX_COLLECTIONS = 200
const val BACKUP_MAX_WALLPAPER_IDS = 10_000
const val BACKUP_MAX_RECENT_SEARCHES = 8

/** Builds and parses backup payloads. Pure logic, no Android dependencies. */
object BackupCodec {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(backup: DannXBackup): String = json.encodeToString(backup)

    fun decode(text: String): Result<DannXBackup> = runCatching {
        val backup = json.decodeFromString<DannXBackup>(text)
        require(backup.version in 1..BACKUP_VERSION) {
            "Unsupported backup version: ${backup.version}"
        }
        backup.copy(
            favorites = backup.favorites
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(BACKUP_MAX_FAVORITES),
            localCollections = sanitizeCollections(backup.localCollections),
            recentSearches = backup.recentSearches
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
                .take(BACKUP_MAX_RECENT_SEARCHES),
        )
    }

    private fun sanitizeCollections(
        items: List<WallpaperCollection>,
    ): List<WallpaperCollection> = items
        .filter { it.id.isNotBlank() && it.name.isNotBlank() }
        .take(BACKUP_MAX_COLLECTIONS)
        .map { collection ->
            collection.copy(
                // Toda colección del backup es local por definición: un id
                // ajeno (p. ej. el uuid de una colección remota real) no
                // puede pasar por local ni tapar a la original al mezclar.
                id = collection.id.trim().take(120).let { id ->
                    if (id.startsWith(LOCAL_COLLECTION_PREFIX)) id
                    else LOCAL_COLLECTION_PREFIX + id
                },
                ownerId = LOCAL_COLLECTION_OWNER,
                name = collection.name.trim().take(CollectionNameLimit),
                description = collection.description.take(CollectionDescriptionLimit),
                wallpaperIds = collection.wallpaperIds
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(BACKUP_MAX_WALLPAPER_IDS),
            )
        }

    fun build(
        favorites: Set<String>,
        localCollections: List<WallpaperCollection>,
        appearance: BackupAppearance,
        rotation: BackupRotation,
        widget: BackupWidget,
        recentSearches: List<String>,
        appSettings: BackupAppSettings,
        exportedAt: String,
    ): DannXBackup = DannXBackup(
        version = BACKUP_VERSION,
        exportedAt = exportedAt,
        favorites = favorites.toList(),
        localCollections = localCollections,
        appearance = appearance,
        rotation = rotation,
        widget = widget,
        recentSearches = recentSearches,
        appSettings = appSettings,
    )
}
