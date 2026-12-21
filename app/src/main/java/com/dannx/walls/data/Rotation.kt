package com.dannx.walls.data

import android.content.Context
import androidx.core.content.edit
import com.dannx.walls.util.WallpaperTarget
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/** Source the rotation worker draws from. */
enum class RotationSource { FEED, FAVORITES, COLLECTION }

/** How often the worker runs. Null interval = disabled. */
enum class RotationInterval(val minutes: Long) {
    EVERY_HOUR(TimeUnit.HOURS.toMinutes(1)),
    EVERY_6_HOURS(TimeUnit.HOURS.toMinutes(6)),
    EVERY_12_HOURS(TimeUnit.HOURS.toMinutes(12)),
    DAILY(TimeUnit.DAYS.toMinutes(1));

    companion object {
        fun fromName(name: String?): RotationInterval? =
            entries.firstOrNull { it.name == name }
    }
}

/** Persisted rotation settings. */
data class RotationSettings(
    val enabled: Boolean = false,
    val interval: RotationInterval = RotationInterval.DAILY,
    val source: RotationSource = RotationSource.FEED,
    val collectionId: String = "",
    val wifiOnly: Boolean = false,
    val target: WallpaperTarget = WallpaperTarget.BOTH,
    val lastWallpaperId: String = "",
)

/** Ids actually applied by the worker (not ids already filtered out). */
interface RotationHistoryStore {
    fun rotationHistory(): List<String>
    fun recordRotation(wallpaperId: String)
}

/** Local persistence for rotation settings and recent rotation history. */
interface RotationStore : RotationHistoryStore {
    fun rotationSettings(): RotationSettings
    fun saveRotationSettings(settings: RotationSettings)
}

class RotationPrefs(context: Context) : RotationStore {
    private val prefs =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun rotationSettings(): RotationSettings = RotationSettings(
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        interval = RotationInterval.fromName(prefs.getString(KEY_INTERVAL, null))
            ?: RotationInterval.DAILY,
        source = runCatching {
            RotationSource.valueOf(
                prefs.getString(KEY_SOURCE, null) ?: RotationSource.FEED.name,
            )
        }.getOrDefault(RotationSource.FEED),
        collectionId = prefs.getString(KEY_COLLECTION_ID, null).orEmpty(),
        wifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, false),
        target = runCatching {
            WallpaperTarget.valueOf(
                prefs.getString(KEY_TARGET, null) ?: WallpaperTarget.BOTH.name,
            )
        }.getOrDefault(WallpaperTarget.BOTH),
        lastWallpaperId = prefs.getString(KEY_LAST_ID, null).orEmpty(),
    )

    override fun saveRotationSettings(settings: RotationSettings) {
        prefs.edit {
            putBoolean(KEY_ENABLED, settings.enabled)
            putString(KEY_INTERVAL, settings.interval.name)
            putString(KEY_SOURCE, settings.source.name)
            putString(KEY_COLLECTION_ID, settings.collectionId)
            putBoolean(KEY_WIFI_ONLY, settings.wifiOnly)
            putString(KEY_TARGET, settings.target.name)
            putString(KEY_LAST_ID, settings.lastWallpaperId)
        }
    }

    override fun rotationHistory(): List<String> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return raw.split(',').filter { it.isNotBlank() }
    }

    override fun recordRotation(wallpaperId: String) {
        if (wallpaperId.isBlank()) return
        val updated = (listOf(wallpaperId) + rotationHistory()
            .filterNot { it == wallpaperId })
            .take(MAX_HISTORY)
        prefs.edit { putString(KEY_HISTORY, updated.joinToString(",")) }
    }

    companion object {
        const val PREFS_NAME = "dannx_rotation"
        const val MAX_HISTORY = 50

        private const val KEY_ENABLED = "enabled"
        private const val KEY_INTERVAL = "interval"
        private const val KEY_SOURCE = "source"
        private const val KEY_COLLECTION_ID = "collection_id"
        private const val KEY_WIFI_ONLY = "wifi_only"
        private const val KEY_TARGET = "target"
        private const val KEY_LAST_ID = "last_wallpaper_id"
        private const val KEY_HISTORY = "history"
    }
}

/** In-memory store for tests and previews. */
class InMemoryRotationStore(
    initial: RotationSettings = RotationSettings(),
) : RotationStore {
    private var settings = initial
    private val history = mutableListOf<String>()

    override fun rotationSettings(): RotationSettings = settings

    override fun saveRotationSettings(settings: RotationSettings) {
        this.settings = settings
    }

    override fun rotationHistory(): List<String> = history.toList()

    override fun recordRotation(wallpaperId: String) {
        if (wallpaperId.isBlank()) return
        history.remove(wallpaperId)
        history.add(0, wallpaperId)
        while (history.size > RotationPrefs.MAX_HISTORY) {
            history.removeAt(history.lastIndex)
        }
    }
}

/**
 * Picks the next wallpaper to apply. Pure logic: the worker supplies
 * candidate ids and the applier.
 */
object RotationPicker {
    /**
     * Returns a random id from [candidates], or null when empty.
     * [lastWallpaperId] is excluded when at least one other candidate exists,
     * so the same image is not applied twice in a row.
     */
    fun pick(
        candidates: List<String>,
        lastWallpaperId: String,
        random: Random = Random.Default,
    ): String? {
        val pool = candidates.filter { it.isNotBlank() }.distinct()
        if (pool.isEmpty()) return null
        if (pool.size == 1) return pool.first()
        val filtered = pool.filterNot { it == lastWallpaperId }
        val choice = if (filtered.isEmpty()) pool else filtered
        return choice[random.nextInt(choice.size)]
    }

    /**
     * Elección estable entre [candidates]: la misma semilla devuelve siempre
     * el mismo id y semillas distintas reparten entre todo el conjunto.
     */
    fun pickSeeded(candidates: List<String>, seed: Long): String? {
        val pool = candidates.filter { it.isNotBlank() }.distinct()
        if (pool.isEmpty()) return null
        val index = ((seed % pool.size) + pool.size) % pool.size
        return pool[index.toInt()]
    }

    /** Resolves candidate ids for [settings] from local state. */
    fun candidates(
        settings: RotationSettings,
        favorites: Set<String>,
        collectionWallpaperIds: List<String>,
        feedIds: List<String>,
    ): List<String> = when (settings.source) {
        RotationSource.FAVORITES -> favorites.toList()
        RotationSource.COLLECTION -> collectionWallpaperIds
        RotationSource.FEED -> feedIds
    }
}
