package com.dannx.walls

import android.content.Context
import com.dannx.walls.data.RotationInterval
import com.dannx.walls.data.RotationSettings
import com.dannx.walls.data.RotationSource
import com.dannx.walls.data.RotationStore
import com.dannx.walls.rotation.RotationScheduler
import com.dannx.walls.util.WallpaperTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Owns rotation settings; persists and (re)schedules the periodic worker.
 * Mirrors [AppearanceController]: delegates from MainViewModel, same
 * public API, state lives in the shared [UiState] flow.
 */
class RotationController(
    private val appContext: Context?,
    private val state: MutableStateFlow<UiState>,
    private val rotationStore: RotationStore,
    private val widgetStore: com.dannx.walls.data.WidgetConfigStore,
    private val scheduler: (Context, RotationSettings) -> Unit = { ctx, s ->
        RotationScheduler.apply(ctx, s)
    },
) {
    fun setRotationEnabled(enabled: Boolean) {
        val next = rotationStore.rotationSettings().copy(enabled = enabled)
        rotationStore.saveRotationSettings(next)
        appContext?.let { scheduler(it, next) }
        state.update { it.copy(rotation = next) }
    }

    fun setRotationInterval(interval: RotationInterval) {
        val next = rotationStore.rotationSettings().copy(interval = interval)
        rotationStore.saveRotationSettings(next)
        appContext?.let { scheduler(it, next) }
        state.update { it.copy(rotation = next) }
    }

    fun setRotationSource(source: RotationSource) {
        val next = rotationStore.rotationSettings().copy(source = source)
        rotationStore.saveRotationSettings(next)
        appContext?.let { scheduler(it, next) }
        state.update { it.copy(rotation = next) }
    }

    fun setRotationCollectionId(collectionId: String) {
        val next = rotationStore.rotationSettings().copy(collectionId = collectionId)
        rotationStore.saveRotationSettings(next)
        appContext?.let { scheduler(it, next) }
        state.update { it.copy(rotation = next) }
    }

    fun setRotationWifiOnly(enabled: Boolean) {
        val next = rotationStore.rotationSettings().copy(wifiOnly = enabled)
        rotationStore.saveRotationSettings(next)
        appContext?.let { scheduler(it, next) }
        state.update { it.copy(rotation = next) }
    }

    fun setRotationTarget(target: WallpaperTarget) {
        val next = rotationStore.rotationSettings().copy(target = target)
        rotationStore.saveRotationSettings(next)
        appContext?.let { scheduler(it, next) }
        state.update { it.copy(rotation = next) }
    }

    fun setWidgetSource(source: com.dannx.walls.data.WidgetSource) {
        val current = widgetStore.widgetSettings(0)
        val next = current.copy(source = source)
        widgetStore.saveWidgetSettings(0, next)
        state.update { it.copy(widgetSettings = next) }
    }

    fun setWidgetCollectionId(collectionId: String) {
        val current = widgetStore.widgetSettings(0)
        val next = current.copy(collectionId = collectionId)
        widgetStore.saveWidgetSettings(0, next)
        state.update { it.copy(widgetSettings = next) }
    }
}
