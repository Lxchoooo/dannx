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
    val addTag = viewModel::addTag
    val archiveWallpaper = viewModel::archiveWallpaper
    val bulkDeleteWallpapers = viewModel::bulkDeleteWallpapers
    val bulkEditTags = viewModel::bulkEditTags
    val bulkSetArchived = viewModel::bulkSetArchived
    val bulkSetCategory = viewModel::bulkSetCategory
    val bulkSetFeatured = viewModel::bulkSetFeatured
    val clearBulkResult = viewModel::clearBulkResult
    val clearCache = viewModel::clearCache
    val clearRecentSearches = viewModel::clearRecentSearches
    val clearTagRule = viewModel::clearTagRule
    val completeOnboarding = viewModel::completeOnboarding
    val createCategory = viewModel::createCategory
    val deleteCategory = viewModel::deleteCategory
    val deleteCollection = viewModel::deleteCollection
    val deleteTag = viewModel::deleteTag
    val deleteWallpaper = viewModel::deleteWallpaper
    val downloadMany = viewModel::downloadMany
    val emptyTrash = viewModel::emptyTrash
    val loadMissingDownloads = viewModel::loadMissingDownloads
    val loadMissingFavorites = viewModel::loadMissingFavorites
    val loadMore = viewModel::loadMore
    val loadStudio = viewModel::loadStudio
    val moveCategory = viewModel::moveCategory
    val moveFeatured = viewModel::moveFeatured
    val onLiveWallpaperApplied = viewModel::onLiveWallpaperApplied
    val purgeWallpaper = viewModel::purgeWallpaper
    val refresh = viewModel::refresh
    val refreshCacheSize = viewModel::refreshCacheSize
    val rememberCurrentSearch = viewModel::rememberCurrentSearch
    val removeFavorites = viewModel::removeFavorites
    val reorderCollection = viewModel::reorderCollection
    val replaceWallpaperImage = viewModel::replaceWallpaperImage
    val resetAppearance = viewModel::resetAppearance
    val restoreWallpapers = viewModel::restoreWallpapers
    val saveAppSettings = viewModel::saveAppSettings
    val setAmoled = viewModel::setAmoled
    val setCategory = viewModel::setCategory
    val setCollectionWallpapers = viewModel::setCollectionWallpapers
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
    val signIn = viewModel::signIn
    val signOut = viewModel::signOut
    val toggleFavorite = viewModel::toggleFavorite
    val toggleTag = viewModel::toggleTag
    val updateCategory = viewModel::updateCategory
    val updateCollection = viewModel::updateCollection
    val updateTagGroup = viewModel::updateTagGroup
    val updateWallpaper = viewModel::updateWallpaper
    val uploadWallpaper = viewModel::uploadWallpaper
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
}
