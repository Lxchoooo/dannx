package com.dannx.walls.ui.screens

import android.net.Uri
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dannx.walls.R
import com.dannx.walls.UiState
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallpaperCategory
import com.dannx.walls.data.WallpaperCollection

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
    val studioWalls = rememberStudioWallpapers(state)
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
        filterStudioWalls(
            walls = studioWalls,
            showArchived = showArchivedWalls,
            categoryId = wallsCategoryId,
            featuredOnly = wallsFeaturedOnly,
            query = wallsQuery,
            sort = wallsSort,
            categoryName = state::categoryNameFor,
        )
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
            StudioHeader(
                state = state,
                onBack = onBack,
                onRefresh = onLoadStudio,
                onSignOutRequest = { confirmSignOut = true },
            )
        }

        when {
            state.isDemo -> item(key = "studio-setup") {
                SetupCard(onRefresh = onRefresh)
            }

            session == null && state.sessionRestoring -> item(key = "studio-restoring") {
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
                        text = stringResource(R.string.studio_restoring_session),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            session == null -> item(key = "studio-login") {
                LoginCard(state = state, onSignIn = onSignIn)
            }

            else -> {
                studioOverviewItem(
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
                studioTabsItem(
                    selected = section,
                    onSelect = { sectionName = it.name },
                )
                if (state.studioBusy) {
                    studioBusyItem()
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
                        totalWallsCount = studioWalls.size,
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
        StudioSignOutDialog(
            onDismiss = { confirmSignOut = false },
            onSignOut = {
                confirmSignOut = false
                onSignOut()
            },
        )
    }

    editWallpaper?.let { wallpaper ->
        StudioEditWallpaperSheet(
            wallpaper = wallpaper,
            state = state,
            onSave = onUpdateWallpaperNow,
            onDismiss = { editWallpaper = null },
        )
    }
    deleteWallpaper?.let { wallpaper ->
        StudioWallpaperDeleteDialog(
            wallpaper = wallpaper,
            onDismiss = { deleteWallpaper = null },
            onDelete = { id ->
                onDeleteWallpaper(id)
                deleteWallpaper = null
            },
        )
    }
    categoryEditor?.let { category ->
        StudioCategoryEditorDialog(
            category = category,
            onDismiss = { categoryEditor = null },
            onCreate = onCreateCategory,
            onUpdate = onUpdateCategory,
        )
    }
    categoryToDelete?.let { category ->
        StudioCategoryDeleteDialog(
            category = category,
            state = state,
            onDismiss = { categoryToDelete = null },
            onDelete = { id, reassignTo ->
                onDeleteCategory(id, reassignTo)
                categoryToDelete = null
            },
        )
    }
    collectionEditor?.let { collection ->
        StudioCollectionEditorDialog(
            collection = collection,
            onDismiss = { collectionEditor = null },
            onCreate = onCreateCollection,
            onUpdate = onUpdateCollection,
        )
    }
    collectionToDelete?.let { collection ->
        StudioCollectionDeleteDialog(
            collection = collection,
            onDismiss = { collectionToDelete = null },
            onDelete = { id ->
                onDeleteCollection(id)
                collectionToDelete = null
            },
        )
    }
    collectionWalls?.let { collection ->
        StudioCollectionWallsDialog(
            collection = collection,
            wallpapers = studioWalls,
            onDismiss = { collectionWalls = null },
            onSave = { selectedIds ->
                onSetCollectionWallpapers(collection.id, selectedIds.toList())
                collectionWalls = null
            },
        )
    }
    collectionOrder?.let { collection ->
        StudioCollectionOrderDialog(
            collection = collection,
            wallpapers = studioWalls,
            onDismiss = { collectionOrder = null },
            onSave = { ids ->
                onReorderCollection(collection.id, ids)
                collectionOrder = null
            },
        )
    }
    if (bulkCategoryDialog) {
        StudioBulkCategoryDialog(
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
        StudioBulkDeleteDialog(
            count = selectedIds.size,
            onDismiss = { bulkDeleteConfirm = false },
            onDelete = {
                onBulkDeleteWallpapers(selectedIds)
                bulkDeleteConfirm = false
                selectionMode = false
                selectedIds = emptySet()
            },
        )
    }
    if (bulkTagsDialog) {
        StudioBulkTagsDialog(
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
        StudioBulkProgressDialog(done = done, total = total)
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
        StudioPurgeWallpaperDialog(
            wallpaper = wallpaper,
            onDismiss = { wallpaperToPurge = null },
            onPurge = { id ->
                onPurgeWallpaper(id)
                wallpaperToPurge = null
            },
        )
    }
    if (emptyTrashConfirm) {
        StudioEmptyTrashDialog(
            onDismiss = { emptyTrashConfirm = false },
            onConfirm = {
                onEmptyTrash()
                emptyTrashConfirm = false
            },
        )
    }
    tagEdit?.let { tag ->
        StudioTagEditDialog(
            tag = tag,
            state = state,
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
        StudioTagDeleteDialog(
            tag = tag,
            wallpapers = studioWalls,
            onDismiss = { tagToDelete = null },
            onDelete = { deletedTag ->
                onDeleteTag(deletedTag)
                tagToDelete = null
            },
        )
    }
    if (showTagCreate) {
        StudioTagCreateDialog(
            wallpapers = studioWalls,
            onDismiss = { showTagCreate = false },
            onSave = { tag, ids ->
                onAddTag(tag, ids)
                showTagCreate = false
            },
        )
    }
}
