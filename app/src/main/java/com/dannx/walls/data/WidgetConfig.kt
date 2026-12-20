package com.dannx.walls.data

import android.content.Context
import androidx.core.content.edit

/** What the home-screen widget shows. */
enum class WidgetSource { DAILY, RANDOM, COLLECTION }

/** Silueta del widget: el rectángulo redondeado clásico o una forma M3 Expressive. */
enum class WidgetShape {
    ROUNDED,
    CIRCLE,
    COOKIE_4,
    COOKIE_9,
    COOKIE_12,
    CLOVER_4,
    FLOWER,
    SUNNY,
    GEM,
}

/** Persisted widget settings, keyed by app widget id; 0 = default slot. */
data class WidgetSettings(
    val source: WidgetSource = WidgetSource.DAILY,
    val collectionId: String = "",
    val shape: WidgetShape = WidgetShape.ROUNDED,
) {
    companion object {
        val DEFAULT = WidgetSettings()
    }
}

interface WidgetConfigStore {
    fun widgetSettings(widgetId: Int = 0): WidgetSettings
    fun hasWidgetSettings(widgetId: Int): Boolean
    fun saveWidgetSettings(widgetId: Int, settings: WidgetSettings)
    fun removeWidgetSettings(widgetId: Int)
}

class WidgetConfigPrefs(context: Context) : WidgetConfigStore {
    private val prefs =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun widgetSettings(widgetId: Int): WidgetSettings {
        val prefix = prefix(widgetId)
        // Un widget sin configuración propia hereda los valores por defecto
        // que Ajustes guarda en el slot 0. El slot 0 nunca se hereda a sí mismo.
        val readPrefix = if (widgetId == 0 || prefs.contains(prefix + KEY_SOURCE)) {
            prefix
        } else {
            prefix(0)
        }
        return WidgetSettings(
            source = runCatching {
                WidgetSource.valueOf(
                    prefs.getString(readPrefix + KEY_SOURCE, null)
                        ?: WidgetSource.DAILY.name,
                )
            }.getOrDefault(WidgetSource.DAILY),
            collectionId = prefs.getString(readPrefix + KEY_COLLECTION_ID, null).orEmpty(),
            shape = runCatching {
                WidgetShape.valueOf(
                    prefs.getString(readPrefix + KEY_SHAPE, null)
                        ?: WidgetShape.ROUNDED.name,
                )
            }.getOrDefault(WidgetShape.ROUNDED),
        )
    }

    override fun hasWidgetSettings(widgetId: Int): Boolean =
        prefs.contains(prefix(widgetId) + KEY_SOURCE)

    override fun saveWidgetSettings(widgetId: Int, settings: WidgetSettings) {
        val prefix = prefix(widgetId)
        prefs.edit {
            putString(prefix + KEY_SOURCE, settings.source.name)
            putString(prefix + KEY_COLLECTION_ID, settings.collectionId)
            putString(prefix + KEY_SHAPE, settings.shape.name)
        }
    }

    override fun removeWidgetSettings(widgetId: Int) {
        val prefix = prefix(widgetId)
        prefs.edit {
            remove(prefix + KEY_SOURCE)
            remove(prefix + KEY_COLLECTION_ID)
            remove(prefix + KEY_SHAPE)
        }
    }

    private fun prefix(widgetId: Int): String = "w${widgetId}_"

    companion object {
        const val PREFS_NAME = "dannx_widget"
        private const val KEY_SOURCE = "source"
        private const val KEY_COLLECTION_ID = "collection_id"
        private const val KEY_SHAPE = "shape"
    }
}

/** In-memory store for tests. */
class InMemoryWidgetConfigStore : WidgetConfigStore {
    private val values = mutableMapOf<Int, WidgetSettings>()

    override fun widgetSettings(widgetId: Int): WidgetSettings =
        values[widgetId] ?: WidgetSettings.DEFAULT

    override fun hasWidgetSettings(widgetId: Int): Boolean = values.containsKey(widgetId)

    override fun saveWidgetSettings(widgetId: Int, settings: WidgetSettings) {
        values[widgetId] = settings
    }

    override fun removeWidgetSettings(widgetId: Int) {
        values.remove(widgetId)
    }
}
