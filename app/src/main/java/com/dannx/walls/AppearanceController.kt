package com.dannx.walls

import android.app.Application
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.dannx.walls.data.AppCacheStore
import com.dannx.walls.data.LocalStore
import com.dannx.walls.data.AppearanceStore
import com.dannx.walls.data.ColorContrast
import com.dannx.walls.data.ColorPaletteStyle
import com.dannx.walls.data.LiveMotion
import com.dannx.walls.data.ThemeMode
import com.dannx.walls.data.WALLPAPER_COLOR_SEED
import com.dannx.walls.util.GreetingQuotes
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.currentSystemWallpaperId
import com.dannx.walls.data.placeholderColorWith
import com.dannx.walls.R
import com.dannx.walls.util.StringResolver
import com.dannx.walls.util.WallpaperTarget
import com.dannx.walls.util.get

/**
 * Ajustes de apariencia y mantenimiento de caché. Es el primer bloque extraído
 * de MainViewModel (docs/designs/main-viewmodel-split.md): solo toca el store
 * de apariencia, las preferencias y la caché, sin depender del feed.
 *
 * MainViewModel sigue exponiendo la misma API pública y delega acá.
 */
class AppearanceController(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<UiState>,
    private val prefs: LocalStore,
    private val appearance: AppearanceStore,
    private val appCache: AppCacheStore,
    private val strings: StringResolver,
    private val appContext: Application? = null,
    private val onCacheCleared: suspend () -> Unit = {},
) {
    /** Cambia entre tema del sistema, claro u oscuro. */
    fun setThemeMode(mode: ThemeMode) {
        appearance.saveThemeMode(mode)
        state.update { it.copy(themeMode = mode) }
    }

    /** Activa o desactiva las animaciones más pesadas. */
    fun setLiteMode(enabled: Boolean) {
        appearance.saveLiteMode(enabled)
        state.update { it.copy(liteMode = enabled) }
    }

    /** Cuánto se mueve el fondo animado al deslizar entre pantallas. */
    fun setLiveMotion(motion: LiveMotion) {
        appearance.saveLiveMotion(motion)
        state.update { it.copy(liveMotion = motion) }
    }

    /** Define si el botón Aplicar abre primero el editor de fondos. */
    fun setOpenEditorOnApply(enabled: Boolean) {
        appearance.saveOpenEditorOnApply(enabled)
        state.update { it.copy(openEditorOnApply = enabled) }
    }

    /** Elige la semilla del color; vacío usa el fondo de pantalla. */
    fun setColorSeed(seed: String) {
        appearance.saveColorSeed(seed)
        state.update { it.copy(colorSeed = seed) }
    }

    /** Cambia el estilo de la paleta generada. */
    fun setPaletteStyle(style: ColorPaletteStyle) {
        appearance.savePaletteStyle(style)
        state.update { it.copy(paletteStyle = style) }
    }

    /** Sube o baja el contraste del esquema. */
    fun setContrastLevel(level: ColorContrast) {
        appearance.saveContrastLevel(level)
        state.update { it.copy(contrastLevel = level) }
    }

    /** Negro puro para pantallas OLED. */
    fun setAmoled(enabled: Boolean) {
        appearance.saveAmoled(enabled)
        state.update { it.copy(amoled = enabled) }
    }

    /** When on (default) the in-app palette follows the system wallpaper
     *  seed; when off, a fixed seed/default is used regardless of wallpaper
     *  changes outside the app. */
    fun setSyncWithWallpaper(enabled: Boolean) {
        appearance.saveSyncWithWallpaper(enabled)
        state.update { it.copy(syncWithWallpaper = enabled) }
    }

    /**
     * Siguiente índice del pool de frases para la franja actual. Bolsa
     * barajada persistente: no repite hasta agotar la franja, y al abrir
     * otra franja sigue la misma semilla con su propio orden.
     */
    fun nextGreetingIndex(poolSize: Int): Int {
        if (poolSize <= 0) return 0
        val pool = GreetingQuotes.indicesFor(GreetingQuotes.currentBucket(), poolSize)
        if (pool.isEmpty()) return 0
        var seed = appearance.greetingSeed()
        var index = appearance.greetingIndex()
        if (seed == 0L || index >= pool.size) {
            seed = System.nanoTime()
            index = 0
        }
        val picked = GreetingQuotes.shuffledBag(pool, seed)[index]
        appearance.saveGreetingState(seed, index + 1)
        return picked
    }

    /**
     * Guarda el color del fondo recién aplicado desde DannX para que el tema
     * pueda seguirlo. Solo aplica al fondo de la pantalla de inicio: el de
     * bloqueo no cambia el fondo activo. El id del fondo del sistema permite
     * ignorar este color si después se cambió el fondo desde fuera de la app.
     */
    fun onWallpaperApplied(
        wallpaper: Wallpaper,
        target: WallpaperTarget,
        placeholderColor: String? = null,
    ) {
        if (target == WallpaperTarget.LOCK) return
        val color = placeholderColor?.takeIf { it.isNotBlank() }
            ?: wallpaper.placeholderColorWith()
        val systemId = appContext?.let { currentSystemWallpaperId(it) } ?: -1
        appearance.saveActiveWallpaper(color, systemId)
        state.update {
            it.copy(
                activeWallpaperColor = color,
                activeSystemWallpaperId = systemId,
            )
        }
    }

    /** Vuelve la apariencia a los valores de fábrica. */
    fun resetAppearance() {
        appearance.reset()
        state.update {
            it.copy(
                themeMode = ThemeMode.SYSTEM,
                liteMode = false,
                liveMotion = LiveMotion.NORMAL,
                openEditorOnApply = true,
                colorSeed = WALLPAPER_COLOR_SEED,
                paletteStyle = ColorPaletteStyle.TONAL_SPOT,
                contrastLevel = ColorContrast.STANDARD,
                amoled = false,
                syncWithWallpaper = true,
                activeWallpaperColor = "",
                activeSystemWallpaperId = -1,
                message = strings.get(R.string.msg_settings_reset),
                messageAction = null,
            )
        }
    }

    /** Recalcula el espacio que ocupa la caché local. */
    fun refreshCacheSize() {
        scope.launch {
            val size = readCacheSize()
            state.update { it.copy(cacheSizeBytes = size) }
        }
    }

    /** Borra la copia local del feed y las imágenes descargadas. */
    fun clearCache() {
        state.update { it.copy(cacheSizeBytes = 0L) }
        scope.launch {
            try {
                appCache.clear()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Si algo no se pudo borrar, el tamaño real se muestra abajo.
            }
            try {
                // Los colores resueltos también son caché: si quedan en
                // memoria, la próxima carga reutiliza datos viejos.
                onCacheCleared()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // La caché de colores es opcional; no bloquea el aviso.
            }
            val size = readCacheSize()
            state.update {
                it.copy(
                    cacheSizeBytes = size,
                    message = strings.get(R.string.msg_cache_cleared),
                    messageAction = null,
                )
            }
        }
    }

    private suspend fun readCacheSize(): Long = try {
        appCache.sizeBytes()
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        0L
    }

    /**
     * Marca la bienvenida como vista; [UiState.onboardingDone] abre la app.
     */
    fun completeOnboarding() {
        prefs.completeOnboarding()
        state.update { it.copy(onboardingDone = true) }
    }
}
