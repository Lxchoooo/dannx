package com.dannx.walls.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dannx.walls.R
import com.dannx.walls.data.Wallpaper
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
