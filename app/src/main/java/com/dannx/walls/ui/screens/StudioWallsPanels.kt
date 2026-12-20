package com.dannx.walls.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.dannx.walls.R
import com.dannx.walls.UiState
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.ui.components.EmptyState
import com.dannx.walls.ui.components.ExpressiveFilterChip
import com.dannx.walls.ui.components.StaggeredAppear
import com.dannx.walls.ui.components.animateItemMotion
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion
import com.dannx.walls.ui.theme.MotionDuration


internal fun LazyListScope.wallsPanel(
    state: UiState,
    walls: List<Wallpaper>,
    archivedCount: Int,
    totalWallsCount: Int,
    showArchived: Boolean,
    onToggleArchived: () -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    categoryId: String?,
    onCategoryChange: (String?) -> Unit,
    featuredOnly: Boolean,
    onFeaturedOnlyChange: (Boolean) -> Unit,
    sort: StudioWallSort,
    onSortChange: (StudioWallSort) -> Unit,
    onClearFilters: () -> Unit,
    onPublish: () -> Unit,
    onToggleFeatured: (Wallpaper) -> Unit,
    selectionMode: Boolean,
    selectedIds: Set<String>,
    onToggleSelectionMode: () -> Unit,
    onToggleSelected: (String) -> Unit,
    onSelectAll: (Set<String>) -> Unit,
    onClearSelection: () -> Unit,
    onBulkFeature: (Boolean) -> Unit,
    onBulkArchive: (Boolean) -> Unit,
    onBulkCategory: () -> Unit,
    onBulkTagsDialog: () -> Unit,
    onBulkDelete: () -> Unit,
    onEdit: (Wallpaper) -> Unit,
    onReplace: (Wallpaper) -> Unit,
    onArchive: (String, Boolean) -> Unit,
    onDelete: (Wallpaper) -> Unit,
    onStartSelection: (String) -> Unit,
) {
    val hasFilters = query.isNotBlank() || categoryId != null || featuredOnly

    item(key = "walls-header") {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.studio_my_walls),
                    style = MaterialTheme.typography.headlineMediumEmphasized,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                )
                ExpressiveFilterChip(
                    selected = showArchived,
                    onClick = onToggleArchived,
                    label = {
                        Text(
                            if (showArchived) {
                                stringResource(R.string.studio_archived)
                            } else {
                                stringResource(R.string.studio_published)
                            },
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (showArchived) {
                                Icons.Rounded.Archive
                            } else {
                                Icons.Rounded.Image
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
                val reduceMotion = LocalReduceMotion.current
                IconButton(onClick = onToggleSelectionMode) {
                    // El ícono de selección se cambia con un pop corto en vez
                    // de saltar de una forma a la otra.
                    AnimatedContent(
                        targetState = selectionMode,
                        transitionSpec = {
                            if (reduceMotion) {
                                fadeIn(tween(MotionDuration.Fast)) togetherWith
                                    fadeOut(tween(MotionDuration.Fast))
                            } else {
                                (
                                    fadeIn(tween(MotionDuration.Fast)) +
                                        scaleIn(tween(MotionDuration.Medium), initialScale = 0.6f)
                                    ) togetherWith (
                                    fadeOut(tween(MotionDuration.Fast)) +
                                        scaleOut(tween(MotionDuration.Medium), targetScale = 0.6f)
                                    )
                            }
                        },
                        label = "studioSelectionMode",
                    ) { selecting ->
                        Icon(
                            imageVector = if (selecting) {
                                Icons.Rounded.Close
                            } else {
                                Icons.Rounded.Check
                            },
                            contentDescription = stringResource(R.string.studio_select),
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    hasFilters -> pluralStringResource(
                        R.plurals.wallpapers_count,
                        walls.size,
                        walls.size,
                    )
                    showArchived -> pluralStringResource(
                        R.plurals.studio_archived_count,
                        archivedCount,
                        archivedCount,
                    )
                    else -> {
                        val publishedCount = totalWallsCount - archivedCount
                        pluralStringResource(
                            R.plurals.studio_published_count,
                            publishedCount,
                            publishedCount,
                        )
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
        }
    }

    if (selectionMode) {
        item(key = "walls-bulk") {
            Column(modifier = animateItemMotion()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(
                                    R.string.studio_selected_count,
                                    selectedIds.size,
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onClearSelection) {
                                Text(stringResource(R.string.studio_clear_selection))
                            }
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            item(key = "bulk-select-all") {
                                TextButton(
                                    onClick = { onSelectAll(walls.map { it.id }.toSet()) },
                                    enabled = walls.isNotEmpty() && !state.studioBusy,
                                ) {
                                    Text(stringResource(R.string.studio_select_all))
                                }
                            }
                            item(key = "bulk-edit-tags") {
                                TextButton(
                                    onClick = onBulkTagsDialog,
                                    enabled = selectedIds.isNotEmpty() && !state.studioBusy,
                                ) {
                                    Text(stringResource(R.string.studio_bulk_edit))
                                }
                            }
                            item(key = "bulk-feature") {
                                TextButton(
                                    onClick = { onBulkFeature(true) },
                                    enabled = selectedIds.isNotEmpty() && !state.studioBusy,
                                ) {
                                    Text(stringResource(R.string.studio_feature))
                                }
                            }
                            item(key = "bulk-unfeature") {
                                TextButton(
                                    onClick = { onBulkFeature(false) },
                                    enabled = selectedIds.isNotEmpty() && !state.studioBusy,
                                ) {
                                    Text(stringResource(R.string.studio_unfeature))
                                }
                            }
                            item(key = "bulk-archive") {
                                TextButton(
                                    onClick = { onBulkArchive(true) },
                                    enabled = selectedIds.isNotEmpty() && !state.studioBusy,
                                ) {
                                    Text(stringResource(R.string.studio_archive))
                                }
                            }
                            item(key = "bulk-restore") {
                                TextButton(
                                    onClick = { onBulkArchive(false) },
                                    enabled = selectedIds.isNotEmpty() && !state.studioBusy,
                                ) {
                                    Text(stringResource(R.string.studio_restore))
                                }
                            }
                            if (state.categories.isNotEmpty()) {
                                item(key = "bulk-category") {
                                    TextButton(
                                        onClick = onBulkCategory,
                                        enabled = selectedIds.isNotEmpty() && !state.studioBusy,
                                    ) {
                                        Text(stringResource(R.string.studio_bulk_category))
                                    }
                                }
                            }
                            item(key = "bulk-delete") {
                                TextButton(
                                    onClick = onBulkDelete,
                                    enabled = selectedIds.isNotEmpty() && !state.studioBusy,
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_delete),
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    item(key = "walls-filters") {
        Column {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.studio_search_walls)) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.home_clear_search),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 12.dp),
            ) {
                item(key = "walls-featured-filter") {
                    ExpressiveFilterChip(
                        selected = featuredOnly,
                        onClick = { onFeaturedOnlyChange(!featuredOnly) },
                        label = { Text(stringResource(R.string.studio_featured)) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Star,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }
                if (state.categories.isNotEmpty()) {
                    item(key = "walls-all-categories") {
                        ExpressiveFilterChip(
                            selected = categoryId == null,
                            onClick = { onCategoryChange(null) },
                            label = { Text(stringResource(R.string.studio_all)) },
                        )
                    }
                    items(
                        items = state.categories,
                        key = { "walls-category-${it.id}" },
                    ) { category ->
                        ExpressiveFilterChip(
                            selected = categoryId == category.id,
                            onClick = {
                                onCategoryChange(
                                    if (categoryId == category.id) null else category.id,
                                )
                            },
                            label = { Text(category.name) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 12.dp),
            ) {
                item(key = "walls-sort-label") {
                    Text(
                        text = stringResource(R.string.studio_sort),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(
                    items = StudioWallSort.entries,
                    key = { "walls-sort-${it.name}" },
                ) { option ->
                    ExpressiveFilterChip(
                        selected = sort == option,
                        onClick = { onSortChange(option) },
                        label = { Text(stringResource(option.labelRes)) },
                    )
                }
            }
            if (hasFilters) {
                TextButton(onClick = onClearFilters) {
                    Text(stringResource(R.string.state_clear_filters))
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (walls.isEmpty()) {
        item(key = "walls-empty") {
            EmptyState(
                title = when {
                    hasFilters -> stringResource(R.string.studio_no_results)
                    showArchived -> stringResource(R.string.studio_walls_empty_archived)
                    else -> stringResource(R.string.studio_walls_empty)
                },
                message = null,
                icon = Icons.Rounded.Image,
                actionLabel = when {
                    hasFilters -> stringResource(R.string.state_clear_filters)
                    showArchived -> stringResource(R.string.studio_published)
                    else -> stringResource(R.string.studio_new_wallpaper)
                },
                onAction = when {
                    hasFilters -> onClearFilters
                    showArchived -> onToggleArchived
                    else -> onPublish
                },
            )
        }
    } else {
        itemsIndexed(
            items = walls,
            key = { _, wall -> wall.id },
            contentType = { _, _ -> "wall" },
        ) { index, wallpaper ->
            StaggeredAppear(index = index, modifier = animateItemMotion()) {
                StudioWallpaperRow(
                    wallpaper = wallpaper,
                    categoryName = state.categoryNameFor(wallpaper),
                    selectable = selectionMode,
                    selected = wallpaper.id in selectedIds,
                    onToggleSelected = { onToggleSelected(wallpaper.id) },
                    onStartSelection = { onStartSelection(wallpaper.id) },
                    onEdit = { onEdit(wallpaper) },
                    onReplace = { onReplace(wallpaper) },
                    onToggleFeatured = { onToggleFeatured(wallpaper) },
                    onArchive = { onArchive(wallpaper.id, !wallpaper.isArchived) },
                    onDelete = { onDelete(wallpaper) },
                )
            }
        }
    }
}

internal fun LazyListScope.trashPanel(
    state: UiState,
    onRestore: (String) -> Unit,
    onPurge: (Wallpaper) -> Unit,
    onEmptyTrash: () -> Unit,
) {
    val trash = state.trashWallpapers
    item(key = "trash-header") {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.studio_trash),
                    style = MaterialTheme.typography.headlineMediumEmphasized,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                )
                if (trash.isNotEmpty()) {
                    TextButton(
                        onClick = onEmptyTrash,
                        enabled = !state.studioBusy,
                    ) {
                        Text(
                            text = stringResource(R.string.studio_trash_empty_action),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.studio_trash_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.studio_trash_count, trash.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
        }
    }

    if (trash.isEmpty()) {
        item(key = "trash-empty") {
            EmptyState(
                title = stringResource(R.string.studio_trash_empty),
                message = null,
                icon = Icons.Rounded.Delete,
            )
        }
        return
    }

    items(
        items = trash,
        key = { "trash-${it.id}" },
        contentType = { "trash" },
    ) { wallpaper ->
        Card(
            modifier = animateItemMotion()
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = wallpaper.thumbnailUrl,
                    contentDescription = wallpaper.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 52.dp, height = 72.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = wallpaper.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.categoryNameFor(wallpaper),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = { onRestore(wallpaper.id) },
                    enabled = !state.studioBusy,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Unarchive,
                        contentDescription = stringResource(R.string.studio_restore),
                    )
                }
                IconButton(
                    onClick = { onPurge(wallpaper) },
                    enabled = !state.studioBusy,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.studio_trash_purge_confirm),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun StudioWallpaperRow(
    wallpaper: Wallpaper,
    categoryName: String,
    selectable: Boolean,
    selected: Boolean,
    onToggleSelected: () -> Unit,
    onStartSelection: () -> Unit,
    onEdit: () -> Unit,
    onReplace: () -> Unit,
    onToggleFeatured: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.98f else 1f,
        animationSpec = Motion.press(reduceMotion),
        label = "studioRowPress",
    )
    // El fondo de la fila se funde al marcar/desmarcar en vez de cambiar de
    // golpe entre `surfaceContainerLow` y `secondaryContainer`.
    val rowContainer by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
        label = "studioRowContainer",
    )
    // La fila se recompone al marcar la casilla o al actualizar el Estudio;
    // unir las etiquetas cada vez asignaba una cadena nueva por fila visible.
    val tagsLabel = remember(wallpaper.tags) {
        if (wallpaper.tags.isEmpty()) null else wallpaper.tags.joinToString(", ")
    }
    // La estrella de destacado confirma el toque con un pop elástico al
    // marcar y un resorte suave al desmarcar; no late al entrar a la lista.
    // Se entrega como función para leerla en dibujo sin recomponer la fila.
    var featuredPop by remember { mutableStateOf(false) }
    var featuredSeen by remember { mutableStateOf(true) }
    val featuredSpec = when {
        reduceMotion -> androidx.compose.animation.core.snap<Float>()
        wallpaper.featured -> Motion.bouncy(reduceMotion)
        else -> Motion.spatial(reduceMotion)
    }
    val featuredScale = animateFloatAsState(
        targetValue = if (featuredPop && !reduceMotion) 1.3f else 1f,
        animationSpec = featuredSpec,
        label = "studioFeaturedStar",
    )
    LaunchedEffect(wallpaper.featured) {
        if (featuredSeen) {
            featuredSeen = false
            return@LaunchedEffect
        }
        if (reduceMotion) return@LaunchedEffect
        featuredPop = true
        kotlinx.coroutines.delay(220)
        featuredPop = false
    }
    val featuredTint by animateColorAsState(
        targetValue = if (wallpaper.featured) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
        label = "studioFeaturedTint",
    )
    Card(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .padding(bottom = 10.dp)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = { if (selectable) onToggleSelected() },
                onLongClick = { if (!selectable) onStartSelection() },
            ),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = rowContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectable) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onToggleSelected() },
                )
            }
            AsyncImage(
                model = wallpaper.thumbnailUrl,
                contentDescription = wallpaper.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 66.dp, height = 88.dp)
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        MaterialTheme.shapes.medium,
                    ),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = wallpaper.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = categoryName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (tagsLabel != null) {
                    Text(
                        text = tagsLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (wallpaper.isArchived) {
                    Text(
                        text = stringResource(R.string.studio_archived_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
            if (!selectable) {
                Column(horizontalAlignment = Alignment.End) {
                    Row {
                        IconButton(onClick = onEdit) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.studio_edit),
                            )
                        }
                        IconButton(onClick = onReplace) {
                            Icon(
                                Icons.Rounded.AddPhotoAlternate,
                                contentDescription = stringResource(R.string.studio_image),
                            )
                        }
                        IconButton(onClick = onToggleFeatured) {
                            Icon(
                                imageVector = if (wallpaper.featured) {
                                    Icons.Rounded.Star
                                } else {
                                    Icons.Rounded.StarBorder
                                },
                                contentDescription = stringResource(
                                    if (wallpaper.featured) {
                                        R.string.studio_unfeature
                                    } else {
                                        R.string.studio_feature
                                    },
                                ),
                                tint = featuredTint,
                                modifier = Modifier.graphicsLayer {
                                    scaleX = featuredScale.value
                                    scaleY = featuredScale.value
                                },
                            )
                        }
                    }
                    Row {
                        IconButton(onClick = onArchive) {
                            Icon(
                                imageVector = if (wallpaper.isArchived) {
                                    Icons.Rounded.Unarchive
                                } else {
                                    Icons.Rounded.Archive
                                },
                                contentDescription = if (wallpaper.isArchived) {
                                    stringResource(R.string.studio_restore)
                                } else {
                                    stringResource(R.string.studio_archive)
                                },
                            )
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}
