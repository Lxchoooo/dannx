package com.dannx.walls.ui.screens

import android.net.Uri
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.dannx.walls.R
import com.dannx.walls.UiState
import com.dannx.walls.data.DefaultCategories
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallpaperCategory
import com.dannx.walls.data.WallpaperCollection
import com.dannx.walls.data.allTags
import com.dannx.walls.data.parseTags
import com.dannx.walls.ui.components.ExpressiveFilterChip

internal enum class StudioSection(
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    PUBLISH(R.string.studio_section_publish, Icons.Rounded.AddPhotoAlternate),
    WALLS(R.string.studio_my_walls, Icons.Rounded.Image),
    TRASH(R.string.studio_trash, Icons.Rounded.Delete),
    CATEGORIES(R.string.studio_categories, Icons.Rounded.Category),
    TAGS(R.string.studio_section_tags, Icons.Rounded.LocalOffer),
    COLLECTIONS(R.string.studio_collections, Icons.Rounded.Folder),
    CONTENT(R.string.studio_content, Icons.Rounded.Edit),
    FEATURED(R.string.studio_featured_order, Icons.Rounded.Star),
}

internal enum class StudioWallSort(@StringRes val labelRes: Int) {
    RECENT(R.string.studio_sort_recent),
    TITLE(R.string.studio_sort_title),
    CATEGORY(R.string.studio_sort_category),
}

@Composable
fun StudioScreen(
    state: UiState,
    onSignIn: (String, String) -> Unit,
    onSignOut: () -> Unit,
    onUpload: (Uri, String, String, String?, List<String>, String?) -> Unit,
    onRefresh: () -> Unit,
    onSelectUploadUri: (Uri?) -> Unit = {},
    onBack: () -> Unit = {},
    onLoadStudio: () -> Unit = {},
    onCreateCategory: (String) -> Unit = {},
    onUpdateCategory: (String, String) -> Unit = { _, _ -> },
    onMoveCategory: (String, Int) -> Unit = { _, _ -> },
    onDeleteCategory: (String, String?) -> Unit = { _, _ -> },
    onUpdateWallpaper: (String, String, String, String?, String, List<String>, Boolean) -> Unit =
        { _, _, _, _, _, _, _ -> },
    /** Guardado de la hoja de edición: corre dentro del editor y avisa ahí. */
    onUpdateWallpaperNow: suspend (String, String, String, String?, String, List<String>, Boolean) -> Unit =
        { _, _, _, _, _, _, _ -> },
    /** Edición de tags en bloque: ids seleccionados, tag y alta/baja. */
    onBulkEditTags: (List<String>, String, Boolean) -> Unit = { _, _, _ -> },
    /** Cierra el resumen de la edición de tags en bloque. */
    onClearBulkResult: () -> Unit = {},
    onReplaceImage: (String, Uri) -> Unit = { _, _ -> },
    onArchiveWallpaper: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteWallpaper: (String) -> Unit = {},
    onRestoreWallpapers: (Set<String>) -> Unit = {},
    onPurgeWallpaper: (String) -> Unit = {},
    onEmptyTrash: () -> Unit = {},
    onBulkSetFeatured: (Set<String>, Boolean) -> Unit = { _, _ -> },
    onBulkSetArchived: (Set<String>, Boolean) -> Unit = { _, _ -> },
    onBulkDeleteWallpapers: (Set<String>) -> Unit = {},
    onBulkSetCategory: (Set<String>, String) -> Unit = { _, _ -> },
    onSaveAppSettings: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onMoveFeatured: (String, Int) -> Unit = { _, _ -> },
    onCreateCollection: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onUpdateCollection: (String, String, String, Boolean) -> Unit = { _, _, _, _ -> },
    onDeleteCollection: (String) -> Unit = {},
    onSetCollectionWallpapers: (String, List<String>) -> Unit = { _, _ -> },
    onReorderCollection: (String, List<String>) -> Unit = { _, _ -> },
    onAddTag: (String, List<String>) -> Unit = { _, _ -> },
    onUpdateTagGroup: (String, String, String?) -> Unit = { _, _, _ -> },
    onClearTagRule: (String) -> Unit = {},
    onDeleteTag: (String) -> Unit = {},
    onOpenCollection: (WallpaperCollection) -> Unit = {},
) {
    var sectionName by rememberSaveable { mutableStateOf(StudioSection.PUBLISH.name) }
    val section = StudioSection.entries.firstOrNull { it.name == sectionName }
        ?: StudioSection.PUBLISH
    var editWallpaper by remember { mutableStateOf<Wallpaper?>(null) }
    var deleteWallpaper by remember { mutableStateOf<Wallpaper?>(null) }
    var categoryEditor by remember { mutableStateOf<WallpaperCategory?>(null) }
    var categoryToDelete by remember { mutableStateOf<WallpaperCategory?>(null) }
    var collectionEditor by remember { mutableStateOf<WallpaperCollection?>(null) }
    var collectionToDelete by remember { mutableStateOf<WallpaperCollection?>(null) }
    var collectionWalls by remember { mutableStateOf<WallpaperCollection?>(null) }
    var collectionOrder by remember { mutableStateOf<WallpaperCollection?>(null) }
    var tagEdit by remember { mutableStateOf<String?>(null) }
    var tagToDelete by remember { mutableStateOf<String?>(null) }
    var showTagCreate by remember { mutableStateOf(false) }
    var showArchivedWalls by rememberSaveable { mutableStateOf(false) }
    var wallsQuery by rememberSaveable { mutableStateOf("") }
    var wallsCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var wallsFeaturedOnly by rememberSaveable { mutableStateOf(false) }
    var wallsSortName by rememberSaveable { mutableStateOf(StudioWallSort.RECENT.name) }
    val wallsSort = StudioWallSort.entries.firstOrNull { it.name == wallsSortName }
        ?: StudioWallSort.RECENT
    // El filtrado y la ordenación del panel de paredes son O(n) sobre todo el
    // estudio; se memoizan acá (donde hay `remember`) y no dentro de la
    // extensión de `LazyListScope`, que se re-evalúa en cada recomposición.
    val studioWalls = state.studioWallpapers
    val archivedCount = remember(studioWalls) { studioWalls.count { it.isArchived } }
    val visibleWalls = remember(
        studioWalls,
        showArchivedWalls,
        wallsCategoryId,
        wallsFeaturedOnly,
        wallsQuery,
        wallsSort,
        state.categories,
    ) {
        val term = wallsQuery.trim()
        studioWalls
            .filter { it.isArchived == showArchivedWalls }
            .filter { wallsCategoryId == null || it.categoryId == wallsCategoryId }
            .filter { !wallsFeaturedOnly || it.featured }
            .filter { wallpaper ->
                term.isBlank() ||
                    wallpaper.title.contains(term, ignoreCase = true) ||
                    wallpaper.tags.any { tag -> tag.contains(term, ignoreCase = true) }
            }
            .let { filtered ->
                when (wallsSort) {
                    StudioWallSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
                    StudioWallSort.CATEGORY -> filtered.sortedWith(
                        compareBy<Wallpaper> { state.categoryNameFor(it).lowercase() }
                            .thenBy { it.title.lowercase() },
                    )
                    StudioWallSort.RECENT -> filtered.sortedByDescending {
                        it.createdAt.ifBlank { it.id }
                    }
                }
            }
    }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    var bulkCategoryDialog by remember { mutableStateOf(false) }
    var bulkTagsDialog by remember { mutableStateOf(false) }
    var bulkDeleteConfirm by remember { mutableStateOf(false) }
    var emptyTrashConfirm by remember { mutableStateOf(false) }
    var wallpaperToPurge by remember { mutableStateOf<Wallpaper?>(null) }
    var replacingWallpaperId by remember { mutableStateOf<String?>(null) }
    val replacePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val id = replacingWallpaperId
        if (uri != null && id != null) onReplaceImage(id, uri)
        replacingWallpaperId = null
    }

    val session = state.session
    LaunchedEffect(session?.userId) {
        if (session != null) onLoadStudio()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    ) {
        item(key = "studio-header") {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_back), style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.weight(1f))
                    if (session != null) {
                        Text(
                            text = session.email,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        FilledTonalIconButton(onClick = onLoadStudio) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.studio_refresh),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalIconButton(onClick = { confirmSignOut = true }) {
                            Icon(
                                Icons.Rounded.Logout,
                                contentDescription = stringResource(R.string.settings_sign_out),
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.studio_title),
                    style = MaterialTheme.typography.displayMediumEmphasized,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = if (session == null) {
                        stringResource(R.string.studio_subtitle)
                    } else {
                        stringResource(R.string.studio_subtitle_admin)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(18.dp))
            }
        }

        when {
            state.isDemo -> item(key = "studio-setup") {
                SetupCard(onRefresh = onRefresh)
            }

            session == null -> item(key = "studio-login") {
                LoginCard(state = state, onSignIn = onSignIn)
            }

            else -> {
                item(key = "studio-overview") {
                    Column {
                        StudioOverview(
                            state = state,
                            onOpenPublish = { sectionName = StudioSection.PUBLISH.name },
                            onOpenArchived = {
                                showArchivedWalls = true
                                wallsQuery = ""
                                wallsCategoryId = null
                                wallsFeaturedOnly = false
                                sectionName = StudioSection.WALLS.name
                            },
                            onOpenFeatured = {
                                showArchivedWalls = false
                                wallsQuery = ""
                                wallsCategoryId = null
                                wallsFeaturedOnly = true
                                sectionName = StudioSection.WALLS.name
                            },
                            onOpenFeaturedOrder = {
                                sectionName = StudioSection.FEATURED.name
                            },
                            onOpenTrash = {
                                sectionName = StudioSection.TRASH.name
                            },
                        )
                        Spacer(Modifier.height(14.dp))
                    }
                }
                item(key = "studio-tabs") {
                    Column {
                        StudioTabs(
                            selected = section,
                            onSelect = { sectionName = it.name },
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                }
                if (state.studioBusy) {
                    item(key = "studio-busy") {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.studio_saving),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }
                when (section) {
                    StudioSection.PUBLISH -> item(key = "studio-publish") {
                        PublishPanel(
                            state = state,
                            onUpload = onUpload,
                            onSelectUploadUri = onSelectUploadUri,
                        )
                    }

                    StudioSection.WALLS -> wallsPanel(
                        state = state,
                        walls = visibleWalls,
                        archivedCount = archivedCount,
                        showArchived = showArchivedWalls,
                        onToggleArchived = {
                            showArchivedWalls = !showArchivedWalls
                            wallsFeaturedOnly = false
                        },
                        query = wallsQuery,
                        onQueryChange = { wallsQuery = it },
                        categoryId = wallsCategoryId,
                        onCategoryChange = { wallsCategoryId = it },
                        featuredOnly = wallsFeaturedOnly,
                        onFeaturedOnlyChange = { wallsFeaturedOnly = it },
                        sort = wallsSort,
                        onSortChange = { wallsSortName = it.name },
                        onClearFilters = {
                            wallsQuery = ""
                            wallsCategoryId = null
                            wallsFeaturedOnly = false
                            wallsSortName = StudioWallSort.RECENT.name
                        },
                        onPublish = { sectionName = StudioSection.PUBLISH.name },
                        onToggleFeatured = { wallpaper ->
                            onUpdateWallpaper(
                                wallpaper.id,
                                wallpaper.title,
                                wallpaper.category,
                                wallpaper.categoryId,
                                wallpaper.author,
                                wallpaper.tags,
                                !wallpaper.featured,
                            )
                        },
                        selectionMode = selectionMode,
                        selectedIds = selectedIds,
                        onToggleSelectionMode = {
                            selectionMode = !selectionMode
                            if (!selectionMode) selectedIds = emptySet()
                        },
                        onToggleSelected = { id ->
                            selectedIds = if (id in selectedIds) {
                                selectedIds - id
                            } else {
                                selectedIds + id
                            }
                        },
                        onStartSelection = { id ->
                            selectionMode = true
                            selectedIds = selectedIds + id
                        },
                        onSelectAll = { ids -> selectedIds = ids },
                        onClearSelection = { selectedIds = emptySet() },
                        onBulkFeature = { value ->
                            onBulkSetFeatured(selectedIds, value)
                            selectionMode = false
                            selectedIds = emptySet()
                        },
                        onBulkArchive = { value ->
                            onBulkSetArchived(selectedIds, value)
                            selectionMode = false
                            selectedIds = emptySet()
                        },
                        onBulkCategory = { bulkCategoryDialog = true },
                        onBulkTagsDialog = { bulkTagsDialog = true },
                        onBulkDelete = { bulkDeleteConfirm = true },
                        onEdit = { editWallpaper = it },
                        onReplace = { wallpaper ->
                            replacingWallpaperId = wallpaper.id
                            replacePicker.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly,
                                ),
                            )
                        },
                        onArchive = onArchiveWallpaper,
                        onDelete = { deleteWallpaper = it },
                    )

                    StudioSection.TRASH -> trashPanel(
                        state = state,
                        onRestore = { id -> onRestoreWallpapers(setOf(id)) },
                        onPurge = { wallpaper -> wallpaperToPurge = wallpaper },
                        onEmptyTrash = { emptyTrashConfirm = true },
                    )

                    StudioSection.CATEGORIES -> item(key = "studio-categories") {
                        CategoriesPanel(
                            state = state,
                            onCreate = onCreateCategory,
                            onEdit = { categoryEditor = it },
                            onMove = onMoveCategory,
                            onDelete = { categoryToDelete = it },
                        )
                    }

                    StudioSection.TAGS -> item(key = "studio-tags") {
                        TagsPanel(
                            state = state,
                            onCreate = { showTagCreate = true },
                            onEdit = { tagEdit = it },
                            onDelete = { tagToDelete = it },
                            onClearRule = onClearTagRule,
                        )
                    }

                    StudioSection.COLLECTIONS -> item(key = "studio-collections") {
                        CollectionsPanel(
                            state = state,
                            onCreate = {
                                collectionEditor = WallpaperCollection(id = "", name = "")
                            },
                            onEdit = { collectionEditor = it },
                            onDelete = { collectionToDelete = it },
                            onManageWalls = { collectionWalls = it },
                            onOrder = { collectionOrder = it },
                            onOpen = onOpenCollection,
                        )
                    }

                    StudioSection.CONTENT -> item(key = "studio-content") {
                        ContentPanel(
                            state = state,
                            onSave = onSaveAppSettings,
                        )
                    }

                    StudioSection.FEATURED -> item(key = "studio-featured-order") {
                        FeaturedOrderPanel(
                            state = state,
                            onMove = onMoveFeatured,
                        )
                    }
                }
            }
        }
        item(key = "studio-bottom") {
            Spacer(Modifier.height(32.dp))
        }
    }

    if (confirmSignOut) {
        ConfirmDialog(
            title = stringResource(R.string.settings_sign_out_title),
            text = stringResource(R.string.settings_sign_out_body),
            confirm = stringResource(R.string.settings_sign_out),
            onDismiss = { confirmSignOut = false },
            onConfirm = {
                confirmSignOut = false
                onSignOut()
            },
        )
    }

    editWallpaper?.let { wallpaper ->
        WallpaperEditorSheet(
            wallpaper = wallpaper,
            categories = state.categories,
            rules = state.tagCategories,
            onSave = onUpdateWallpaperNow,
            onDismiss = { editWallpaper = null },
        )
    }
    deleteWallpaper?.let { wallpaper ->
        ConfirmDialog(
            title = stringResource(R.string.studio_wallpaper_delete_title),
            text = stringResource(R.string.studio_wallpaper_delete_body, wallpaper.title),
            confirm = stringResource(R.string.studio_delete_confirm),
            onDismiss = { deleteWallpaper = null },
            onConfirm = {
                onDeleteWallpaper(wallpaper.id)
                deleteWallpaper = null
            },
        )
    }
    categoryEditor?.let { category ->
        CategoryEditDialog(
            category = category,
            isNew = category.id.isBlank(),
            onDismiss = { categoryEditor = null },
            onSave = { name ->
                if (category.id.isBlank()) {
                    onCreateCategory(name)
                } else {
                    onUpdateCategory(category.id, name)
                }
                categoryEditor = null
            },
        )
    }
    categoryToDelete?.let { category ->
        val affected = remember(category.id, state.studioWallpapers) {
            state.studioWallpapers.count { it.categoryId == category.id }
        }
        CategoryDeleteDialog(
            category = category,
            categories = state.categories,
            count = affected,
            onDismiss = { categoryToDelete = null },
            onConfirm = { reassignTo ->
                onDeleteCategory(category.id, reassignTo)
                categoryToDelete = null
            },
        )
    }
    collectionEditor?.let { collection ->
        CollectionEditDialog(
            collection = collection,
            isNew = collection.id.isBlank(),
            onDismiss = { collectionEditor = null },
            onSave = { name, description, isPublic ->
                if (collection.id.isBlank()) {
                    onCreateCollection(name, description, isPublic)
                } else {
                    onUpdateCollection(collection.id, name, description, isPublic)
                }
                collectionEditor = null
            },
        )
    }
    collectionToDelete?.let { collection ->
        ConfirmDialog(
            title = stringResource(R.string.studio_collection_delete_title),
            text = stringResource(R.string.studio_collection_delete_body, collection.name),
            confirm = stringResource(R.string.studio_delete_confirm),
            onDismiss = { collectionToDelete = null },
            onConfirm = {
                onDeleteCollection(collection.id)
                collectionToDelete = null
            },
        )
    }
    collectionWalls?.let { collection ->
        CollectionWallsDialog(
            collection = collection,
            wallpapers = state.studioWallpapers,
            onDismiss = { collectionWalls = null },
            onSave = { selectedIds ->
                onSetCollectionWallpapers(collection.id, selectedIds.toList())
                collectionWalls = null
            },
        )
    }
    collectionOrder?.let { collection ->
        CollectionOrderDialog(
            collection = collection,
            wallpapers = state.studioWallpapers,
            onDismiss = { collectionOrder = null },
            onSave = { ids ->
                onReorderCollection(collection.id, ids)
                collectionOrder = null
            },
        )
    }
    if (bulkCategoryDialog) {
        BulkCategoryDialog(
            categories = state.categories,
            onDismiss = { bulkCategoryDialog = false },
            onSelect = { categoryId ->
                onBulkSetCategory(selectedIds, categoryId)
                bulkCategoryDialog = false
                selectionMode = false
                selectedIds = emptySet()
            },
        )
    }
    if (bulkDeleteConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.studio_bulk_delete_title),
            text = stringResource(
                R.string.studio_bulk_delete_body,
                selectedIds.size,
            ),
            confirm = stringResource(R.string.studio_delete_confirm),
            onDismiss = { bulkDeleteConfirm = false },
            onConfirm = {
                onBulkDeleteWallpapers(selectedIds)
                bulkDeleteConfirm = false
                selectionMode = false
                selectedIds = emptySet()
            },
        )
    }
    if (bulkTagsDialog) {
        BulkTagsDialog(
            state = state,
            selectedIds = selectedIds.toList(),
            onDismiss = { bulkTagsDialog = false },
            onTags = { ids, tag, add ->
                onBulkEditTags(ids, tag, add)
                bulkTagsDialog = false
            },
            onCategory = {
                bulkTagsDialog = false
                bulkCategoryDialog = true
            },
        )
    }
    state.bulkProgress?.let { (done, total) ->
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
    state.bulkResult?.let { result ->
        BulkTagsResultDialog(
            result = result,
            onDismiss = onClearBulkResult,
            onRetry = { failedIds ->
                onClearBulkResult()
                onBulkEditTags(failedIds, result.tag, result.add)
            },
        )
    }
    wallpaperToPurge?.let { wallpaper ->
        ConfirmDialog(
            title = stringResource(R.string.studio_trash_purge_title),
            text = stringResource(R.string.studio_trash_purge_body, wallpaper.title),
            confirm = stringResource(R.string.studio_trash_purge_confirm),
            onDismiss = { wallpaperToPurge = null },
            onConfirm = {
                onPurgeWallpaper(wallpaper.id)
                wallpaperToPurge = null
            },
        )
    }
    if (emptyTrashConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.studio_trash_empty_title),
            text = stringResource(R.string.studio_trash_empty_body),
            confirm = stringResource(R.string.studio_trash_empty_confirm),
            onDismiss = { emptyTrashConfirm = false },
            onConfirm = {
                onEmptyTrash()
                emptyTrashConfirm = false
            },
        )
    }
    tagEdit?.let { tag ->
        TagEditDialog(
            tag = tag,
            wallpapers = state.studioWallpapers,
            categories = state.categories,
            rule = state.tagCategory(tag),
            onDismiss = { tagEdit = null },
            onSave = { next, categoryId ->
                onUpdateTagGroup(tag, next, categoryId)
                tagEdit = null
            },
            onClearRule = {
                onClearTagRule(tag)
                tagEdit = null
            },
        )
    }
    tagToDelete?.let { tag ->
        val affected = remember(tag, state.studioWallpapers) {
            state.studioWallpapers.count { wallpaper ->
                allTags(wallpaper.tags).any { it.equals(tag, ignoreCase = true) }
            }
        }
        ConfirmDialog(
            title = stringResource(R.string.studio_tag_delete_title),
            text = pluralStringResource(R.plurals.studio_tag_delete_body_count, affected, tag, affected),
            confirm = stringResource(R.string.studio_delete_confirm),
            onDismiss = { tagToDelete = null },
            onConfirm = {
                onDeleteTag(tag)
                tagToDelete = null
            },
        )
    }
    if (showTagCreate) {
        TagCreateDialog(
            wallpapers = state.studioWallpapers,
            onDismiss = { showTagCreate = false },
            onSave = { tag, ids ->
                onAddTag(tag, ids)
                showTagCreate = false
            },
        )
    }
}

@Composable
private fun PublishPanel(
    state: UiState,
    onUpload: (Uri, String, String, String?, List<String>, String?) -> Unit,
    onSelectUploadUri: (Uri?) -> Unit,
) {
    val selectedUri = state.selectedUploadUri?.let(Uri::parse)
    val categories = remember(state.categories, state.wallpapers) {
        state.categoryOptions.ifEmpty {
            DefaultCategories.mapIndexed { index, name ->
                WallpaperCategory(id = "", name = name, position = index)
            }
        }
    }
    val myCollections = remember(
        state.isDemo,
        state.collectionItems,
        state.session,
    ) { state.myCollections }
    var title by rememberSaveable { mutableStateOf("") }
    var selectedCategoryId by rememberSaveable { mutableStateOf(categories.firstOrNull()?.id.orEmpty()) }
    var categoryTouched by rememberSaveable { mutableStateOf(false) }
    var tagsText by rememberSaveable { mutableStateOf("") }
    var selectedCollectionId by rememberSaveable { mutableStateOf("") }
    val haptics = LocalHapticFeedback.current
    val selectedCategory = categories.firstOrNull { it.id == selectedCategoryId }
        ?: categories.firstOrNull()
    val defaultCategory = stringResource(R.string.field_default_category)

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) onSelectUploadUri(uri)
    }

    LaunchedEffect(state.uploadSuccessCount) {
        if (state.uploadSuccessCount > 0) {
            onSelectUploadUri(null)
            title = ""
            tagsText = ""
            categoryTouched = false
        }
    }

    // Si la etiqueta principal ya tiene una categoría asignada y el
    // administrador no eligió otra a mano, se propone esa.
    val tagRuleCategory = remember(tagsText, state.tagCategories) {
        state.categoryForTags(parseTags(tagsText))
    }
    LaunchedEffect(tagRuleCategory?.id, categoryTouched) {
        if (!categoryTouched && tagRuleCategory != null) {
            selectedCategoryId = tagRuleCategory.id
        }
    }

    Text(
        text = stringResource(R.string.studio_new_wallpaper),
        style = MaterialTheme.typography.headlineMediumEmphasized,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(12.dp))
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.large,
                    )
                    .clickable {
                        picker.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly,
                            ),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (selectedUri == null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(42.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.studio_choose_image),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.studio_image_hint),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    AsyncImage(
                        model = selectedUri,
                        contentDescription = stringResource(R.string.studio_preview),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    TextButton(
                        onClick = {
                            picker.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly,
                                ),
                            )
                        },
                    ) {
                        Text(stringResource(R.string.studio_change_image))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.field_title)) },
                placeholder = { Text(stringResource(R.string.studio_title_hint)) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
            )
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.field_category), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 12.dp),
            ) {
                items(categories, key = { it.id.ifBlank { it.name } }) { option ->
                    ExpressiveFilterChip(
                        selected = selectedCategory?.name == option.name,
                        onClick = {
                            selectedCategoryId = option.id
                            categoryTouched = true
                        },
                        label = { Text(option.name) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = tagsText,
                onValueChange = { tagsText = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.studio_section_tags)) },
                placeholder = { Text(stringResource(R.string.studio_tags_hint)) },
                supportingText = {
                    Text(stringResource(R.string.studio_tags_help))
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
            )
            TagPreviewChips(parseTags(tagsText))
            Spacer(Modifier.height(14.dp))
            Text(
                stringResource(R.string.studio_collection_optional),
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.height(6.dp))
            if (myCollections.isEmpty()) {
                Text(
                    text = stringResource(R.string.studio_no_collections_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 12.dp),
                ) {
                    item(key = "no-collection") {
                        ExpressiveFilterChip(
                            selected = selectedCollectionId.isBlank(),
                            onClick = { selectedCollectionId = "" },
                            label = { Text(stringResource(R.string.studio_no_collection)) },
                        )
                    }
                    items(
                        items = myCollections,
                        key = { it.id },
                        contentType = { "collection" },
                    ) { collection ->
                        ExpressiveFilterChip(
                            selected = selectedCollectionId == collection.id,
                            onClick = { selectedCollectionId = collection.id },
                            label = { Text(collection.name) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = {
                    selectedUri?.let { uri ->
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onUpload(
                            uri,
                            title,
                            selectedCategory?.name ?: defaultCategory,
                            selectedCategory?.id?.ifBlank { null },
                            parseTags(tagsText),
                            selectedCollectionId.ifBlank { null },
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                enabled = selectedUri != null && !state.uploading,
            ) {
                AnimatedContent(
                    targetState = state.uploading,
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.9f))
                            .togetherWith(
                                fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.95f),
                            )
                    },
                    label = "uploadAction",
                ) { uploading ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        if (uploading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.studio_uploading))
                        } else {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.studio_publish))
                        }
                    }
                }
            }
        }
    }
}
