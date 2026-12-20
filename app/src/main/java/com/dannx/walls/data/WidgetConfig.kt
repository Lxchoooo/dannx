package com.dannx.walls.data

import android.content.Context
import androidx.core.content.edit

/** What the home-screen widget shows. */
enum class WidgetSource { DAILY, RANDOM, COLLECTION }

/** Persisted widget settings, keyed by app widget id; 0 = default slot. */
data class WidgetSettings(
    val source: WidgetSource = WidgetSource.DAILY,
    val collectionId: String = "",
) {
    companion object {
        val DEFAULT = WidgetSettings()
    }
}

interface WidgetConfigStore {
    fun widgetSettings(widgetId: Int = 0): WidgetSettings
    fun saveWidgetSettings(widgetId: Int, settings: WidgetSettings)
    fun removeWidgetSettings(widgetId: Int)
}

class WidgetConfigPrefs(context: Context) : WidgetConfigStore {
    private val prefs =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun widgetSettings(widgetId: Int): WidgetSettings {
        val prefix = prefix(widgetId)
        return WidgetSettings(
            source = runCatching {
                WidgetSource.valueOf(
                    prefs.getString(prefix + KEY_SOURCE, null)
                        ?: WidgetSource.DAILY.name,
                )
            }.getOrDefault(WidgetSource.DAILY),
            collectionId = prefs.getString(prefix + KEY_COLLECTION_ID, null).orEmpty(),
        )
    }

    override fun saveWidgetSettings(widgetId: Int, settings: WidgetSettings) {
        val prefix = prefix(widgetId)
        prefs.edit {
            putString(prefix + KEY_SOURCE, settings.source.name)
            putString(prefix + KEY_COLLECTION_ID, settings.collectionId)
        }
    }

    override fun removeWidgetSettings(widgetId: Int) {
        val prefix = prefix(widgetId)
        prefs.edit {
            remove(prefix + KEY_SOURCE)
            remove(prefix + KEY_COLLECTION_ID)
        }
    }

    private fun prefix(widgetId: Int): String = "w${widgetId}_"

    companion object {
        const val PREFS_NAME = "dannx_widget"
        private const val KEY_SOURCE = "source"
        private const val KEY_COLLECTION_ID = "collection_id"
    }
}

/** In-memory store for tests. */
class InMemoryWidgetConfigStore : WidgetConfigStore {
    private val values = mutableMapOf<Int, WidgetSettings>()

    override fun widgetSettings(widgetId: Int): WidgetSettings =
        values[widgetId] ?: WidgetSettings.DEFAULT

    override fun saveWidgetSettings(widgetId: Int, settings: WidgetSettings) {
        values[widgetId] = settings
    }

    override fun removeWidgetSettings(widgetId: Int) {
        values.remove(widgetId)
    }
}
