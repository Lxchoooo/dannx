package com.dannx.walls

import android.content.Context
import android.net.Uri
import com.dannx.walls.data.AppSettings
import com.dannx.walls.data.AppearanceStore
import com.dannx.walls.data.BackupCodec
import com.dannx.walls.data.ColorContrast
import com.dannx.walls.data.ColorPaletteStyle
import com.dannx.walls.data.DannXBackup
import com.dannx.walls.data.LiveMotion
import com.dannx.walls.data.LocalStore
import com.dannx.walls.data.RotationInterval
import com.dannx.walls.data.RotationSettings
import com.dannx.walls.data.RotationSource
import com.dannx.walls.data.RotationStore
import com.dannx.walls.data.ThemeMode
import com.dannx.walls.data.WidgetSettings
import com.dannx.walls.data.WidgetShape
import com.dannx.walls.data.WidgetSource
import com.dannx.walls.data.WidgetConfigStore
import com.dannx.walls.data.isLocal
import com.dannx.walls.rotation.RotationScheduler
import com.dannx.walls.util.WallpaperTarget
import com.dannx.walls.util.get
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Export/import of a portable JSON backup. Session tokens are never
 * included. Import is additive for favorites (union) and replaces local
 * collections, appearance, rotation and widget settings.
 */
class BackupController(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<UiState>,
    private val prefs: LocalStore,
    private val appearance: AppearanceStore,
    private val rotationStore: RotationStore,
    private val widgetStore: WidgetConfigStore,
    private val strings: com.dannx.walls.util.StringResolver,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val applyImportedFavorites: (Set<String>) -> Unit = {},
    private val reloadCollections: suspend () -> Unit = {},
) {
    /** Writes the current backup JSON to [output]. Runs on IO. */
    suspend fun exportTo(output: OutputStream) {
        withContext(ioDispatcher) {
            val backup = BackupCodec.build(
                favorites = prefs.favorites(),
                localCollections = prefs.localCollections()
                    .filter { it.isLocal },
                appearance = com.dannx.walls.data.BackupAppearance(
                    themeMode = appearance.themeMode().name,
                    liteMode = appearance.liteMode(),
                    liveMotion = appearance.liveMotion().name,
                    openEditorOnApply = appearance.openEditorOnApply(),
                    colorSeed = appearance.colorSeed(),
                    paletteStyle = appearance.paletteStyle().name,
                    contrastLevel = appearance.contrastLevel().name,
                    amoled = appearance.amoled(),
                    syncWithWallpaper = appearance.syncWithWallpaper(),
                ),
                rotation = rotationStore.rotationSettings().let {
                    com.dannx.walls.data.BackupRotation(
                        enabled = it.enabled,
                        interval = it.interval.name,
                        source = it.source.name,
                        collectionId = it.collectionId,
                        wifiOnly = it.wifiOnly,
                        target = it.target.name,
                    )
                },
                widget = widgetStore.widgetSettings(0).let {
                    com.dannx.walls.data.BackupWidget(
                        source = it.source.name,
                        collectionId = it.collectionId,
                        shape = it.shape.name,
                    )
                },
                recentSearches = prefs.recentSearches(),
                appSettings = prefs.appSettings().let {
                    com.dannx.walls.data.BackupAppSettings(
                        tagline = it.tagline,
                        bannerText = it.bannerText,
                        bannerEnabled = it.bannerEnabled,
                    )
                },
                exportedAt = Instant.now().toString(),
            )
            output.write(BackupCodec.encode(backup).toByteArray(Charsets.UTF_8))
            output.flush()
        }
    }

    /** Launches export to [uri] chosen by the system file picker. */
    fun exportToUri(uri: Uri) {
        scope.launch {
            try {
                val stream = appContext.contentResolver.openOutputStream(uri, "wt")
                    ?: throw IllegalStateException("Cannot open output stream")
                stream.use { exportTo(it) }
                state.update {
                    it.copy(message = strings.get(R.string.msg_backup_exported))
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                state.update {
                    it.copy(message = strings.get(R.string.msg_backup_failed))
                }
            }
        }
    }

    /**
     * Reads and applies a backup from [input] with a byte cap, so a huge or
     * endless file picked by mistake fails instead of exhausting memory.
     * Returns true on success.
     */
    suspend fun importFrom(input: InputStream): Boolean {
        val text = withContext(ioDispatcher) {
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            input.use { stream ->
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_BACKUP_IMPORT_BYTES) return@withContext null
                    out.write(buffer, 0, read)
                }
            }
            out.toString("UTF-8")
        } ?: return false
        val backup = BackupCodec.decode(text).getOrElse { return false }
        applyBackup(backup)
        return true
    }

    fun importFromUri(uri: Uri) {
        scope.launch {
            val ok = try {
                val stream = appContext.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Cannot open input stream")
                stream.use { importFrom(it) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                false
            }
            state.update {
                it.copy(
                    message = strings.get(
                        if (ok) R.string.msg_backup_imported else R.string.msg_backup_failed,
                    ),
                )
            }
        }
    }

    private suspend fun applyBackup(backup: DannXBackup) {
        // Favorites: union so existing favorites are never lost.
        val mergedFavorites = prefs.favorites() + backup.favorites
        withContext(ioDispatcher) {
            prefs.saveFavorites(mergedFavorites)
        }
        applyImportedFavorites(mergedFavorites)

        val localCollections = backup.localCollections.filter { it.isLocal }
        // Un backup sin colecciones locales no borra las del teléfono: el
        // archivo puede venir de otro dispositivo (o ser mínimo a propósito).
        if (localCollections.isNotEmpty()) {
            prefs.saveLocalCollections(localCollections)
            // Sin sesión remota no hay nada que relea las colecciones: se
            // publican en el estado al instante para no esperar a reiniciar.
            state.update { current ->
                val remote = current.collectionItems.filterNot { it.isLocal }
                val merged = localCollections + remote
                current.copy(
                    collectionItems = merged,
                    collections = if (merged.isEmpty()) {
                        LoadState.Empty
                    } else {
                        LoadState.Content(merged)
                    },
                )
            }
        }

        val a = backup.appearance
        appearance.saveThemeMode(
            runCatching { ThemeMode.valueOf(a.themeMode) }.getOrDefault(ThemeMode.SYSTEM),
        )
        appearance.saveLiteMode(a.liteMode)
        appearance.saveLiveMotion(
            runCatching { LiveMotion.valueOf(a.liveMotion) }.getOrDefault(LiveMotion.NORMAL),
        )
        appearance.saveOpenEditorOnApply(a.openEditorOnApply)
        appearance.saveColorSeed(a.colorSeed)
        appearance.savePaletteStyle(ColorPaletteStyle.fromName(a.paletteStyle))
        appearance.saveContrastLevel(ColorContrast.fromName(a.contrastLevel))
        appearance.saveAmoled(a.amoled)
        appearance.saveSyncWithWallpaper(a.syncWithWallpaper)

        val r = backup.rotation
        val rotationSettings = RotationSettings(
            enabled = r.enabled,
            interval = RotationInterval.fromName(r.interval) ?: RotationInterval.DAILY,
            source = runCatching { RotationSource.valueOf(r.source) }
                .getOrDefault(RotationSource.FEED),
            collectionId = r.collectionId.take(120),
            wifiOnly = r.wifiOnly,
            target = runCatching { WallpaperTarget.valueOf(r.target) }
                .getOrDefault(WallpaperTarget.BOTH),
            lastWallpaperId = rotationStore.rotationSettings().lastWallpaperId,
        )
        rotationStore.saveRotationSettings(rotationSettings)
        RotationScheduler.apply(appContext, rotationSettings)

        widgetStore.saveWidgetSettings(
            0,
            WidgetSettings(
                source = runCatching { WidgetSource.valueOf(backup.widget.source) }
                    .getOrDefault(WidgetSource.DAILY),
                collectionId = backup.widget.collectionId.take(120),
                shape = runCatching { WidgetShape.valueOf(backup.widget.shape) }
                    .getOrDefault(WidgetShape.ROUNDED),
            ),
        )

        if (backup.appSettings.tagline.isNotBlank() ||
            backup.appSettings.bannerText.isNotBlank()
        ) {
            prefs.saveAppSettings(
                AppSettings(
                    tagline = backup.appSettings.tagline,
                    bannerText = backup.appSettings.bannerText,
                    bannerEnabled = backup.appSettings.bannerEnabled,
                ).normalized(),
            )
        }

        if (backup.recentSearches.isNotEmpty()) {
            prefs.clearRecentSearches()
            backup.recentSearches.forEach { prefs.rememberSearch(it) }
        }

        state.update {
            it.copy(
                favorites = mergedFavorites,
                themeMode = appearance.themeMode(),
                liteMode = appearance.liteMode(),
                liveMotion = appearance.liveMotion(),
                openEditorOnApply = appearance.openEditorOnApply(),
                colorSeed = appearance.colorSeed(),
                paletteStyle = appearance.paletteStyle(),
                contrastLevel = appearance.contrastLevel(),
                amoled = appearance.amoled(),
                syncWithWallpaper = appearance.syncWithWallpaper(),
                rotation = rotationSettings,
                widgetSettings = widgetStore.widgetSettings(0),
                recentSearches = prefs.recentSearches(),
                appSettings = prefs.appSettings(),
            )
        }
        // Se relee al final para que una respuesta lenta no pise el resto del
        // estado recién importado; con sesión, además, fusiona las locales.
        reloadCollections()
    }
}

/** Tope de importación de backup: un backup legítimo entra en unos cientos de KB. */
internal const val MAX_BACKUP_IMPORT_BYTES = 2 * 1024 * 1024
