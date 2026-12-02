package com.dannx.walls.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dannx.walls.R
import com.dannx.walls.UiState
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallpaperCategory
import com.dannx.walls.data.WallpaperCollection

@Composable
internal fun StudioSignOutDialog(
    onDismiss: () -> Unit,
    onSignOut: () -> Unit,
) {
    ConfirmDialog(
        title = stringResource(R.string.settings_sign_out_title),
        text = stringResource(R.string.settings_sign_out_body),
        confirm = stringResource(R.string.settings_sign_out),
        onDismiss = onDismiss,
        onConfirm = onSignOut,
    )
}

@Composable
internal fun StudioWallpaperDeleteDialog(
    wallpaper: Wallpaper,
    onDismiss: () -> Unit,
    onDelete: (String) -> Unit,
) {
    ConfirmDialog(
        title = stringResource(R.string.studio_wallpaper_delete_title),
        text = stringResource(R.string.studio_wallpaper_delete_body, wallpaper.title),
        confirm = stringResource(R.string.studio_delete_confirm),
        onDismiss = onDismiss,
        onConfirm = { onDelete(wallpaper.id) },
    )
}

@Composable
internal fun StudioCollectionDeleteDialog(
    collection: WallpaperCollection,
    onDismiss: () -> Unit,
    onDelete: (String) -> Unit,
) {
    ConfirmDialog(
        title = stringResource(R.string.studio_collection_delete_title),
        text = stringResource(R.string.studio_collection_delete_body, collection.name),
        confirm = stringResource(R.string.studio_delete_confirm),
        onDismiss = onDismiss,
        onConfirm = { onDelete(collection.id) },
    )
}

@Composable
internal fun StudioBulkDeleteDialog(
    count: Int,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
) {
    ConfirmDialog(
        title = stringResource(R.string.studio_bulk_delete_title),
        text = stringResource(R.string.studio_bulk_delete_body, count),
        confirm = stringResource(R.string.studio_delete_confirm),
        onDismiss = onDismiss,
        onConfirm = onDelete,
    )
}

@Composable
internal fun StudioPurgeWallpaperDialog(
    wallpaper: Wallpaper,
    onDismiss: () -> Unit,
    onPurge: (String) -> Unit,
) {
    ConfirmDialog(
        title = stringResource(R.string.studio_trash_purge_title),
        text = stringResource(R.string.studio_trash_purge_body, wallpaper.title),
        confirm = stringResource(R.string.studio_trash_purge_confirm),
        onDismiss = onDismiss,
        onConfirm = { onPurge(wallpaper.id) },
    )
}

@Composable
internal fun StudioEmptyTrashDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    ConfirmDialog(
        title = stringResource(R.string.studio_trash_empty_title),
        text = stringResource(R.string.studio_trash_empty_body),
        confirm = stringResource(R.string.studio_trash_empty_confirm),
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}

@Composable
internal fun StudioBulkProgressDialog(done: Int, total: Int) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.studio_bulk_edit_title), modifier = Modifier.semantics { heading() }) },
        text = {
            Column {
                Text(stringResource(R.string.studio_bulk_progress, done, total))
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { done.toFloat() / total.toFloat() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {},
        dismissButton = {},
    )
}

@Composable
internal fun StudioEditWallpaperSheet(
    wallpaper: Wallpaper,
    state: UiState,
    onSave: suspend (String, String, String, String?, String, List<String>, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    WallpaperEditorSheet(
        wallpaper = wallpaper,
        categories = state.categories,
        rules = state.tagCategories,
        onSave = onSave,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun StudioCategoryEditorDialog(
    category: WallpaperCategory,
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
    onUpdate: (String, String) -> Unit,
) {
    CategoryEditDialog(
        category = category,
        isNew = category.id.isBlank(),
        onDismiss = onDismiss,
        onSave = { name ->
            if (category.id.isBlank()) {
                onCreate(name)
            } else {
                onUpdate(category.id, name)
            }
        },
    )
}

@Composable
internal fun StudioCategoryDeleteDialog(
    category: WallpaperCategory,
    state: UiState,
    onDismiss: () -> Unit,
    onDelete: (String, String?) -> Unit,
) {
    val studioWalls = rememberStudioWallpapers(state)
    val affected = remember(category.id, studioWalls) {
        studioWalls.count { it.categoryId == category.id }
    }
    CategoryDeleteDialog(
        category = category,
        categories = state.categories,
        count = affected,
        onDismiss = onDismiss,
        onConfirm = { reassignTo -> onDelete(category.id, reassignTo) },
    )
}

@Composable
internal fun StudioCollectionEditorDialog(
    collection: WallpaperCollection,
    onDismiss: () -> Unit,
    onCreate: (String, String, Boolean) -> Unit,
    onUpdate: (String, String, String, Boolean) -> Unit,
) {
    CollectionEditDialog(
        collection = collection,
        isNew = collection.id.isBlank(),
        onDismiss = onDismiss,
        onSave = { name, description, isPublic ->
            if (collection.id.isBlank()) {
                onCreate(name, description, isPublic)
            } else {
                onUpdate(collection.id, name, description, isPublic)
            }
        },
    )
}

@Composable
internal fun StudioCollectionWallsDialog(
    collection: WallpaperCollection,
    wallpapers: List<Wallpaper>,
    onDismiss: () -> Unit,
    onSave: (Set<String>) -> Unit,
) {
    CollectionWallsDialog(
        collection = collection,
        wallpapers = wallpapers,
        onDismiss = onDismiss,
        onSave = onSave,
    )
}

@Composable
internal fun StudioCollectionOrderDialog(
    collection: WallpaperCollection,
    wallpapers: List<Wallpaper>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
) {
    CollectionOrderDialog(
        collection = collection,
        wallpapers = wallpapers,
        onDismiss = onDismiss,
        onSave = onSave,
    )
}

@Composable
internal fun StudioBulkCategoryDialog(
    categories: List<WallpaperCategory>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    BulkCategoryDialog(
        categories = categories,
        onDismiss = onDismiss,
        onSelect = onSelect,
    )
}

@Composable
internal fun StudioBulkTagsDialog(
    state: UiState,
    selectedIds: List<String>,
    onDismiss: () -> Unit,
    onTags: (List<String>, String, Boolean) -> Unit,
    onCategory: () -> Unit,
) {
    BulkTagsDialog(
        state = state,
        selectedIds = selectedIds,
        onDismiss = onDismiss,
        onTags = onTags,
        onCategory = onCategory,
    )
}

@Composable
internal fun StudioTagEditDialog(
    tag: String,
    state: UiState,
    onDismiss: () -> Unit,
    onSave: (String, String?) -> Unit,
    onClearRule: () -> Unit,
) {
    val studioWalls = rememberStudioWallpapers(state)
    TagEditDialog(
        tag = tag,
        wallpapers = studioWalls,
        categories = state.categories,
        rule = state.tagCategory(tag),
        onDismiss = onDismiss,
        onSave = onSave,
        onClearRule = onClearRule,
    )
}

@Composable
internal fun StudioTagDeleteDialog(
    tag: String,
    wallpapers: List<Wallpaper>,
    onDismiss: () -> Unit,
    onDelete: (String) -> Unit,
) {
    val affected = remember(tag, wallpapers) {
        wallpapers.count { wallpaper ->
            wallpaper.allTagValues.any { it.equals(tag, ignoreCase = true) }
        }
    }
    ConfirmDialog(
        title = stringResource(R.string.studio_tag_delete_title),
        text = pluralStringResource(R.plurals.studio_tag_delete_body_count, affected, tag, affected),
        confirm = stringResource(R.string.studio_delete_confirm),
        onDismiss = onDismiss,
        onConfirm = { onDelete(tag) },
    )
}

@Composable
internal fun StudioTagCreateDialog(
    wallpapers: List<Wallpaper>,
    onDismiss: () -> Unit,
    onSave: (String, List<String>) -> Unit,
) {
    TagCreateDialog(
        wallpapers = wallpapers,
        onDismiss = onDismiss,
        onSave = onSave,
    )
}
