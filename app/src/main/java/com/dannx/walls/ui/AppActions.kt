package com.dannx.walls.ui

import androidx.compose.runtime.Immutable
import com.dannx.walls.MainViewModel

/**
 * Acciones del [MainViewModel] listas para pasar a las pantallas.
 *
 * Cada `viewModel::accion` crea un objeto nuevo al evaluarse. Como las rutas
 * del [AppRoot] se recomponen con cada emisión de estado, esas referencias
 * cambiaban de identidad aunque el ViewModel fuera el mismo, y las pantallas
 * y sus listas se rearmaban sin necesidad. Guardarlas una vez por ViewModel
 * deja callbacks estables para todo el árbol y el skipping de Compose puede
 * saltarse el trabajo cuando nada visible cambió.
 *
 * No guarda estado: solo reenvía al ViewModel original.
 */
@Immutable
internal class AppActions(viewModel: MainViewModel) {
    val clearCache = viewModel::clearCache
    val clearRecentSearches = viewModel::clearRecentSearches
    val completeOnboarding = viewModel::completeOnboarding
    val downloadMany = viewModel::downloadMany
    val loadMissingDownloads = viewModel::loadMissingDownloads
    val loadMissingFavorites = viewModel::loadMissingFavorites
    val loadMore = viewModel::loadMore
    val onLiveWallpaperApplied = viewModel::onLiveWallpaperApplied
    val refresh = viewModel::refresh
    val refreshCacheSize = viewModel::refreshCacheSize
    val rememberCurrentSearch = viewModel::rememberCurrentSearch
    val removeFavorites = viewModel::removeFavorites
    val resetAppearance = viewModel::resetAppearance
    val setAmoled = viewModel::setAmoled
    val setCategory = viewModel::setCategory
    val setColor = viewModel::setColor
    val setColorSeed = viewModel::setColorSeed
    val setColorSimilar = viewModel::setColorSimilar
    val setContrastLevel = viewModel::setContrastLevel
    val setLiteMode = viewModel::setLiteMode
    val setLiveMotion = viewModel::setLiveMotion
    val setOpenEditorOnApply = viewModel::setOpenEditorOnApply
    val setPaletteStyle = viewModel::setPaletteStyle
    val setQuery = viewModel::setQuery
    val setThemeMode = viewModel::setThemeMode
    val shareMany = viewModel::shareMany
    val toggleFavorite = viewModel::toggleFavorite
    val toggleTag = viewModel::toggleTag
    val exportBackupTo = viewModel::exportBackupTo
    val importBackupFrom = viewModel::importBackupFrom
    val setRotationEnabled = viewModel::setRotationEnabled
    val setRotationInterval = viewModel::setRotationInterval
    val setRotationSource = viewModel::setRotationSource
    val setRotationCollectionId = viewModel::setRotationCollectionId
    val setRotationWifiOnly = viewModel::setRotationWifiOnly
    val setRotationTarget = viewModel::setRotationTarget
    val setWidgetSource = viewModel::setWidgetSource
    val setWidgetCollectionId = viewModel::setWidgetCollectionId
    val setSyncWithWallpaper = viewModel::setSyncWithWallpaper
    val setGreetingPhrasesEnabled = viewModel::setGreetingPhrasesEnabled
    val nextGreetingIndex = viewModel::nextGreetingIndex
}
