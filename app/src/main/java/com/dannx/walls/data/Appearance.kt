package com.dannx.walls.data

import android.app.WallpaperManager
import android.content.Context
import androidx.core.content.edit

/** Forma de elegir entre tema claro y oscuro. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Cuánto se mueve el fondo animado al deslizar entre pantallas. */
enum class LiveMotion { SUBTLE, NORMAL, STILL }

/**
 * Preferencias visuales de la app. Se guardan aparte del resto para que los
 * ajustes no dependan de la sesión ni del feed.
 */
interface AppearanceStore {
    fun themeMode(): ThemeMode
    fun liteMode(): Boolean
    fun liveMotion(): LiveMotion
    fun openEditorOnApply(): Boolean
    fun colorSeed(): String
    fun paletteStyle(): ColorPaletteStyle
    fun contrastLevel(): ColorContrast
    fun amoled(): Boolean
    fun syncWithWallpaper(): Boolean
    fun greetingPhrasesEnabled(): Boolean
    fun greetingSeed(): Long
    fun greetingIndex(): Int
    /** Color dominante del último fondo aplicado desde DannX. */
    fun activeWallpaperColor(): String

    /**
     * Id del fondo del sistema que quedó al aplicar el último fondo desde
     * DannX. Sirve para descartar el color guardado si el fondo cambió afuera.
     */
    fun activeSystemWallpaperId(): Int
    fun saveThemeMode(mode: ThemeMode)
    fun saveLiteMode(enabled: Boolean)
    fun saveLiveMotion(motion: LiveMotion)
    fun saveOpenEditorOnApply(enabled: Boolean)
    fun saveColorSeed(seed: String)
    fun savePaletteStyle(style: ColorPaletteStyle)
    fun saveContrastLevel(level: ColorContrast)
    fun saveAmoled(enabled: Boolean)
    fun saveSyncWithWallpaper(enabled: Boolean)
    fun saveGreetingPhrasesEnabled(enabled: Boolean)
    fun saveGreetingState(seed: Long, index: Int)    fun saveActiveWallpaper(color: String, systemWallpaperId: Int)
    fun clearActiveWallpaper()
    fun reset()
}

/** Id del fondo de pantalla principal actual, o -1 si el sistema no lo expone. */
fun currentSystemWallpaperId(context: Context): Int =
    runCatching {
        WallpaperManager.getInstance(context)
            .getWallpaperId(WallpaperManager.FLAG_SYSTEM)
    }.getOrDefault(-1)

/** Guarda las preferencias en el teléfono. */
class AppearancePrefs(context: Context) : AppearanceStore {
    private val prefs =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun themeMode(): ThemeMode = runCatching {
        ThemeMode.valueOf(
            prefs.getString(KEY_THEME, null) ?: ThemeMode.SYSTEM.name,
        )
    }.getOrDefault(ThemeMode.SYSTEM)

    override fun liteMode(): Boolean = prefs.getBoolean(KEY_LITE, false)

    override fun liveMotion(): LiveMotion = runCatching {
        LiveMotion.valueOf(
            prefs.getString(KEY_LIVE_MOTION, null) ?: LiveMotion.NORMAL.name,
        )
    }.getOrDefault(LiveMotion.NORMAL)

    override fun openEditorOnApply(): Boolean = prefs.getBoolean(KEY_OPEN_EDITOR, true)

    override fun colorSeed(): String = prefs.getString(KEY_COLOR_SEED, null).orEmpty()

    override fun paletteStyle(): ColorPaletteStyle =
        ColorPaletteStyle.fromName(prefs.getString(KEY_PALETTE_STYLE, null))

    override fun contrastLevel(): ColorContrast =
        ColorContrast.fromName(prefs.getString(KEY_CONTRAST, null))

    override fun amoled(): Boolean = prefs.getBoolean(KEY_AMOLED, false)

    override fun syncWithWallpaper(): Boolean = prefs.getBoolean(KEY_SYNC_WALLPAPER, true)

    override fun greetingPhrasesEnabled(): Boolean =
        prefs.getBoolean(KEY_GREETING_PHRASES, true)

    override fun greetingSeed(): Long = prefs.getLong(KEY_GREETING_SEED, 0L)

    override fun greetingIndex(): Int = prefs.getInt(KEY_GREETING_INDEX, 0)

    override fun activeWallpaperColor(): String =
        prefs.getString(KEY_ACTIVE_WALLPAPER_COLOR, null).orEmpty()

    override fun activeSystemWallpaperId(): Int =
        prefs.getInt(KEY_ACTIVE_SYSTEM_WALLPAPER_ID, -1)

    override fun saveThemeMode(mode: ThemeMode) {
        prefs.edit { putString(KEY_THEME, mode.name) }
    }

    override fun saveLiteMode(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_LITE, enabled) }
    }

    override fun saveLiveMotion(motion: LiveMotion) {
        prefs.edit { putString(KEY_LIVE_MOTION, motion.name) }
    }

    override fun saveOpenEditorOnApply(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_OPEN_EDITOR, enabled) }
    }

    override fun saveColorSeed(seed: String) {
        prefs.edit { putString(KEY_COLOR_SEED, seed) }
    }

    override fun savePaletteStyle(style: ColorPaletteStyle) {
        prefs.edit { putString(KEY_PALETTE_STYLE, style.name) }
    }

    override fun saveContrastLevel(level: ColorContrast) {
        prefs.edit { putString(KEY_CONTRAST, level.name) }
    }

    override fun saveAmoled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AMOLED, enabled) }
    }

    override fun saveSyncWithWallpaper(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_SYNC_WALLPAPER, enabled) }
    }

    override fun saveGreetingPhrasesEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_GREETING_PHRASES, enabled) }
    }

    override fun saveGreetingState(seed: Long, index: Int) {
        prefs.edit {
            putLong(KEY_GREETING_SEED, seed)
            putInt(KEY_GREETING_INDEX, index)
        }
    }

    override fun saveActiveWallpaper(color: String, systemWallpaperId: Int) {
        prefs.edit {
            putString(KEY_ACTIVE_WALLPAPER_COLOR, color)
            putInt(KEY_ACTIVE_SYSTEM_WALLPAPER_ID, systemWallpaperId)
        }
    }

    override fun clearActiveWallpaper() {
        prefs.edit {
            remove(KEY_ACTIVE_WALLPAPER_COLOR)
            remove(KEY_ACTIVE_SYSTEM_WALLPAPER_ID)
        }
    }

    override fun reset() {
        prefs.edit { clear() }
    }

    companion object {
        /** El servicio del fondo animado lee estas mismas preferencias. */
        const val PREFS_NAME = "dannx_appearance"
        const val KEY_LIVE_MOTION = "live_motion"
        const val KEY_LITE = "lite_mode"

        private const val KEY_THEME = "theme_mode"
        private const val KEY_OPEN_EDITOR = "open_editor_on_apply"
        private const val KEY_COLOR_SEED = "color_seed"
        private const val KEY_PALETTE_STYLE = "palette_style"
        private const val KEY_CONTRAST = "contrast_level"
        private const val KEY_AMOLED = "amoled"
        private const val KEY_SYNC_WALLPAPER = "sync_with_wallpaper"
        private const val KEY_GREETING_PHRASES = "greeting_phrases"
        private const val KEY_GREETING_SEED = "greeting_seed"
        private const val KEY_GREETING_INDEX = "greeting_index"
        private const val KEY_ACTIVE_WALLPAPER_COLOR = "active_wallpaper_color"
        private const val KEY_ACTIVE_SYSTEM_WALLPAPER_ID = "active_system_wallpaper_id"
    }
}

/** Versión en memoria: sirve para pruebas y vistas previas. */
class InMemoryAppearanceStore(
    private var theme: ThemeMode = ThemeMode.SYSTEM,
    private var lite: Boolean = false,
    private var openEditor: Boolean = true,
    private var seed: String = WALLPAPER_COLOR_SEED,
    private var style: ColorPaletteStyle = ColorPaletteStyle.TONAL_SPOT,
    private var contrast: ColorContrast = ColorContrast.STANDARD,
    private var pureBlack: Boolean = false,
    private var motion: LiveMotion = LiveMotion.NORMAL,
    private var syncWallpaper: Boolean = true,
    private var greetingEnabled: Boolean = true,
    private var greetingSeed: Long = 0L,
    private var greetingIndex: Int = 0,
    private var activeColor: String = "",
    private var activeSystemId: Int = -1,
) : AppearanceStore {
    override fun themeMode(): ThemeMode = theme

    override fun liteMode(): Boolean = lite

    override fun liveMotion(): LiveMotion = motion

    override fun openEditorOnApply(): Boolean = openEditor

    override fun colorSeed(): String = seed

    override fun paletteStyle(): ColorPaletteStyle = style

    override fun contrastLevel(): ColorContrast = contrast

    override fun amoled(): Boolean = pureBlack

    override fun syncWithWallpaper(): Boolean = syncWallpaper

    override fun greetingPhrasesEnabled(): Boolean = greetingEnabled

    override fun greetingSeed(): Long = greetingSeed

    override fun greetingIndex(): Int = greetingIndex

    override fun activeWallpaperColor(): String = activeColor

    override fun activeSystemWallpaperId(): Int = activeSystemId

    override fun saveThemeMode(mode: ThemeMode) {
        theme = mode
    }

    override fun saveLiteMode(enabled: Boolean) {
        lite = enabled
    }

    override fun saveLiveMotion(motion: LiveMotion) {
        this.motion = motion
    }

    override fun saveOpenEditorOnApply(enabled: Boolean) {
        openEditor = enabled
    }

    override fun saveColorSeed(seed: String) {
        this.seed = seed
    }

    override fun savePaletteStyle(style: ColorPaletteStyle) {
        this.style = style
    }

    override fun saveContrastLevel(level: ColorContrast) {
        contrast = level
    }

    override fun saveAmoled(enabled: Boolean) {
        pureBlack = enabled
    }

    override fun saveSyncWithWallpaper(enabled: Boolean) {
        syncWallpaper = enabled
    }

    override fun saveGreetingPhrasesEnabled(enabled: Boolean) {
        greetingEnabled = enabled
    }

    override fun saveGreetingState(seed: Long, index: Int) {
        greetingSeed = seed
        greetingIndex = index
    }

    override fun saveActiveWallpaper(color: String, systemWallpaperId: Int) {
        activeColor = color
        activeSystemId = systemWallpaperId
    }

    override fun clearActiveWallpaper() {
        activeColor = ""
        activeSystemId = -1
    }

    override fun reset() {
        theme = ThemeMode.SYSTEM
        lite = false
        openEditor = true
        seed = WALLPAPER_COLOR_SEED
        style = ColorPaletteStyle.TONAL_SPOT
        contrast = ColorContrast.STANDARD
        pureBlack = false
        motion = LiveMotion.NORMAL
        syncWallpaper = true
        greetingEnabled = true
        greetingSeed = 0L
        greetingIndex = 0
        activeColor = ""
        activeSystemId = -1
    }
}
