package com.dannx.walls.ui.screens

import android.net.Uri
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import com.dannx.walls.data.collectAllTags
import com.dannx.walls.data.parseTags
import com.dannx.walls.ui.components.EmptyState
import com.dannx.walls.ui.components.ExpressiveFilterChip
import com.dannx.walls.ui.components.StaggeredAppear
import com.dannx.walls.ui.components.animateItemMotion
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion
import com.dannx.walls.ui.theme.MotionDuration

private enum class StudioSection(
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

private enum class StudioWallSort(@StringRes val labelRes: Int) {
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
private fun StudioOverview(
    state: UiState,
    onOpenPublish: () -> Unit,
    onOpenArchived: () -> Unit,
    onOpenFeatured: () -> Unit,
    onOpenFeaturedOrder: () -> Unit,
    onOpenTrash: () -> Unit,
) {
    val studioWalls = state.studioWallpapers
    val archived = remember(studioWalls) { studioWalls.count { it.isArchived } }
    val published = studioWalls.size - archived
    val featured = remember(studioWalls) { studioWalls.count { it.featured } }
    val collectionsCount = remember(
        state.isDemo,
        state.collectionItems,
        state.session,
    ) { state.myCollections.size }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.studio_overview),
                style = MaterialTheme.typography.titleMediumEmphasized,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StudioStat(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Image,
                    label = stringResource(R.string.studio_published),
                    value = published,
                )
                StudioStat(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Archive,
                    label = stringResource(R.string.studio_archived),
                    value = archived,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StudioStat(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Star,
                    label = stringResource(R.string.studio_featured),
                    value = featured,
                )
                StudioStat(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Folder,
                    label = stringResource(R.string.studio_collections),
                    value = collectionsCount,
                )
            }
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item(key = "overview-publish") {
                    OutlinedButton(
                        onClick = onOpenPublish,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(stringResource(R.string.studio_new_wallpaper))
                    }
                }
                item(key = "overview-archived") {
                    OutlinedButton(
                        onClick = onOpenArchived,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(stringResource(R.string.studio_archived))
                    }
                }
                item(key = "overview-featured") {
                    OutlinedButton(
                        onClick = onOpenFeatured,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(stringResource(R.string.studio_featured))
                    }
                }
                item(key = "overview-featured-order") {
                    OutlinedButton(
                        onClick = onOpenFeaturedOrder,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(stringResource(R.string.studio_order_featured))
                    }
                }
                item(key = "overview-trash") {
                    OutlinedButton(
                        onClick = onOpenTrash,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text(
                            stringResource(
                                R.string.studio_trash_count,
                                state.trashWallpapers.size,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioStat(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    value: Int,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ContentPanel(
    state: UiState,
    onSave: (String, String, Boolean) -> Unit,
) {
    var tagline by rememberSaveable(state.appSettings.tagline) {
        mutableStateOf(state.appSettings.tagline)
    }
    var bannerText by rememberSaveable(state.appSettings.bannerText) {
        mutableStateOf(state.appSettings.bannerText)
    }
    var bannerEnabled by rememberSaveable(state.appSettings.bannerEnabled) {
        mutableStateOf(state.appSettings.bannerEnabled)
    }

    Text(
        stringResource(R.string.studio_content),
        style = MaterialTheme.typography.headlineMediumEmphasized,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.studio_content_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(14.dp))
    OutlinedTextField(
        value = tagline,
        onValueChange = { tagline = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.studio_tagline)) },
        supportingText = { Text(stringResource(R.string.studio_tagline_hint)) },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
    )
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(
        value = bannerText,
        onValueChange = { bannerText = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.studio_banner_text)) },
        supportingText = { Text(stringResource(R.string.studio_banner_hint)) },
        minLines = 3,
        maxLines = 5,
        shape = MaterialTheme.shapes.medium,
    )
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.studio_banner_enabled),
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = bannerEnabled,
            onCheckedChange = { bannerEnabled = it },
        )
    }
    Spacer(Modifier.height(18.dp))
    ContentPreview(
        state = state,
        tagline = tagline,
        bannerText = bannerText,
        bannerEnabled = bannerEnabled,
    )
    Spacer(Modifier.height(14.dp))
    Button(
        onClick = { onSave(tagline, bannerText, bannerEnabled) },
        enabled = !state.studioBusy,
        shape = CircleShape,
    ) {
        Text(stringResource(R.string.studio_save_content))
    }
}

@Composable
private fun ContentPreview(
    state: UiState,
    tagline: String,
    bannerText: String,
    bannerEnabled: Boolean,
) {
    val previewTagline = tagline.ifBlank { stringResource(R.string.home_tagline) }
    val featured = remember(state.wallpapers) { state.featured.take(3) }

    Text(
        text = stringResource(R.string.studio_content_preview),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text = stringResource(R.string.studio_content_preview_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = previewTagline,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            if (bannerEnabled && bannerText.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                ) {
                    Text(
                        text = bannerText,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
            if (featured.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    featured.forEach { wallpaper ->
                        AsyncImage(
                            model = wallpaper.thumbnailUrl,
                            contentDescription = wallpaper.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .height(110.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedOrderPanel(
    state: UiState,
    onMove: (String, Int) -> Unit,
) {
    val featured = remember(state.studioWallpapers) {
        state.studioWallpapers
            .filter { it.featured && !it.isArchived }
            .sortedBy { it.featuredPosition }
    }

    Text(
        stringResource(R.string.studio_featured_order),
        style = MaterialTheme.typography.headlineMediumEmphasized,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.studio_featured_order_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(12.dp))
    if (featured.isEmpty()) {
        Text(
            text = stringResource(R.string.studio_featured_order_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    featured.forEachIndexed { index, wallpaper ->
        Card(
            modifier = Modifier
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
                Text(
                    text = "${index + 1}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(24.dp),
                )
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
                    onClick = { onMove(wallpaper.id, -1) },
                    enabled = index > 0 && !state.studioBusy,
                ) {
                    Icon(
                        Icons.Rounded.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.studio_move_up),
                    )
                }
                IconButton(
                    onClick = { onMove(wallpaper.id, 1) },
                    enabled = index < featured.lastIndex && !state.studioBusy,
                ) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.studio_move_down),
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioTabs(
    selected: StudioSection,
    onSelect: (StudioSection) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(end = 12.dp),
    ) {
        items(StudioSection.entries, key = { it.name }) { section ->
            ExpressiveFilterChip(
                selected = selected == section,
                onClick = { onSelect(section) },
                label = { Text(stringResource(section.labelRes)) },
                leadingIcon = {
                    Icon(
                        imageVector = section.icon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
        }
    }
}

@Composable
private fun SetupCard(onRefresh: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        ),
    ) {
        Column(Modifier.padding(20.dp)) {
            Icon(
                imageVector = Icons.Rounded.CloudUpload,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.studio_setup_title),
                style = MaterialTheme.typography.headlineMediumEmphasized,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.studio_setup_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            Button(onClick = onRefresh, shape = CircleShape) {
                Text(stringResource(R.string.studio_retry_connection))
            }
        }
    }
}

@Composable
private fun LoginCard(
    state: UiState,
    onSignIn: (String, String) -> Unit,
) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        ),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.studio_admin_only),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.studio_login_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.studio_email)) },
                leadingIcon = {
                    Icon(Icons.Rounded.Person, contentDescription = null)
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                shape = MaterialTheme.shapes.medium,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.studio_password)) },
                leadingIcon = {
                    Icon(Icons.Rounded.Lock, contentDescription = null)
                },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = MaterialTheme.shapes.medium,
            )
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = { onSignIn(email, password) },
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                enabled = !state.authBusy,
            ) {
                if (state.authBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.studio_signing_in))
                } else {
                    Text(stringResource(R.string.studio_sign_in))
                }
            }
        }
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

private fun LazyListScope.wallsPanel(
    state: UiState,
    walls: List<Wallpaper>,
    archivedCount: Int,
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
                        val publishedCount = state.studioWallpapers.size - archivedCount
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

private fun LazyListScope.trashPanel(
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
            containerColor = if (selected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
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
                if (wallpaper.tags.isNotEmpty()) {
                    Text(
                        text = wallpaper.tags.joinToString(", "),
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
                                tint = if (wallpaper.featured) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun CategoriesPanel(
    state: UiState,
    onCreate: (String) -> Unit,
    onEdit: (WallpaperCategory) -> Unit,
    onMove: (String, Int) -> Unit,
    onDelete: (WallpaperCategory) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    val counts = remember(state.studioWallpapers) {
        buildMap<String, Int> {
            state.studioWallpapers.forEach { wallpaper ->
                val id = wallpaper.categoryId ?: return@forEach
                this[id] = (this[id] ?: 0) + 1
            }
        }
    }
    Text(
        stringResource(R.string.studio_categories),
        style = MaterialTheme.typography.headlineMediumEmphasized,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.studio_categories_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.weight(1f),
            label = { Text(stringResource(R.string.studio_new_category)) },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
        )
        Spacer(Modifier.width(8.dp))
        IconButton(
            onClick = {
                onCreate(name)
                name = ""
            },
            enabled = name.isNotBlank() && !state.studioBusy,
        ) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = stringResource(R.string.studio_create_category),
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    if (state.categories.isEmpty()) {
        Text(
            text = stringResource(R.string.studio_categories_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    state.categories.forEachIndexed { index, category ->
        val count = counts[category.id] ?: 0
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Category,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(category.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = pluralStringResource(R.plurals.wallpapers_count, count, count),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = { onMove(category.id, -1) },
                enabled = index > 0 && !state.studioBusy,
            ) {
                Icon(
                    Icons.Rounded.KeyboardArrowUp,
                    contentDescription = stringResource(R.string.studio_move_up),
                )
            }
            IconButton(
                onClick = { onMove(category.id, 1) },
                enabled = index < state.categories.lastIndex && !state.studioBusy,
            ) {
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.studio_move_down),
                )
            }
            IconButton(onClick = { onEdit(category) }) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.studio_rename),
                )
            }
            IconButton(onClick = { onDelete(category) }) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
        HorizontalDivider()
    }
}

/**
 * Vista previa de los tags cargados en un formulario. El primero queda
 * destacado porque es el principal: es el que aparece en la fila de Inicio.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagPreviewChips(tags: List<String>) {
    if (tags.isEmpty()) return
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tags.forEachIndexed { index, tag ->
            val primary = index == 0
            Surface(
                shape = CircleShape,
                color = if (primary) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                contentColor = if (primary) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            ) {
                Text(
                    text = "#$tag",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (primary) FontWeight.Bold else null,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun TagsPanel(
    state: UiState,
    onCreate: () -> Unit,
    onEdit: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClearRule: (String) -> Unit,
) {
    val counts = remember(state.studioWallpapers) {
        collectAllTags(state.studioWallpapers)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.studio_section_tags),
            style = MaterialTheme.typography.headlineMediumEmphasized,
            modifier = Modifier.weight(1f),
        )
        Button(onClick = onCreate, shape = CircleShape) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.studio_create_tag))
        }
    }
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.studio_tags_help_section),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(12.dp))
    if (counts.isEmpty() && state.tagCategories.isEmpty()) {
        Text(
            text = stringResource(R.string.studio_tags_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    var tagQuery by rememberSaveable { mutableStateOf("") }
    val visibleTags = counts.filter { (tag, _) ->
        tagQuery.isBlank() || tag.contains(tagQuery.trim(), ignoreCase = true)
    }
    OutlinedTextField(
        value = tagQuery,
        onValueChange = { tagQuery = it },
        label = { Text(stringResource(R.string.studio_tags_search)) },
        leadingIcon = {
            Icon(Icons.Rounded.Search, contentDescription = null)
        },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    if (visibleTags.isEmpty()) {
        Text(
            text = stringResource(R.string.studio_tags_search_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    visibleTags.sortedBy { it.first.lowercase() }.forEach { (tag, count) ->
        val ruleName = state.tagCategory(tag)?.let { rule ->
            rule.categoryName.takeIf { it.isNotBlank() }
                ?: state.categories.firstOrNull { it.id == rule.categoryId }?.name
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.LocalOffer,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(tag, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = pluralStringResource(R.plurals.wallpapers_count, count, count),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (ruleName != null) {
                    Text(
                        text = stringResource(R.string.studio_tag_rule_badge, ruleName),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            IconButton(onClick = { onEdit(tag) }) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.studio_edit_tag),
                )
            }
            IconButton(onClick = { onDelete(tag) }) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
        HorizontalDivider()
    }

    // Reglas que quedaron apuntando a etiquetas que ya no usa ningún fondo.
    val orphanRules = remember(state.tagCategories, counts) {
        state.tagCategories.filter { rule ->
            counts.none { (tag, _) -> tag.equals(rule.displayTag, ignoreCase = true) }
        }
    }
    if (orphanRules.isNotEmpty()) {
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.studio_tag_rules_orphans),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.studio_tag_rules_orphans_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        orphanRules.forEach { rule ->
            val categoryName = rule.categoryName.takeIf { it.isNotBlank() }
                ?: state.categories.firstOrNull { it.id == rule.categoryId }?.name
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(rule.displayTag, style = MaterialTheme.typography.bodyLarge)
                    if (categoryName != null) {
                        Text(
                            text = stringResource(R.string.studio_tag_rule_badge, categoryName),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextButton(onClick = { onClearRule(rule.displayTag) }) {
                    Text(stringResource(R.string.studio_tag_rule_clear))
                }
            }
        }
    }
}

@Composable
private fun CollectionsPanel(
    state: UiState,
    onCreate: () -> Unit,
    onEdit: (WallpaperCollection) -> Unit,
    onDelete: (WallpaperCollection) -> Unit,
    onManageWalls: (WallpaperCollection) -> Unit,
    onOrder: (WallpaperCollection) -> Unit,
    onOpen: (WallpaperCollection) -> Unit,
) {
    val myCollections = remember(
        state.isDemo,
        state.collectionItems,
        state.session,
    ) { state.myCollections }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.studio_collections),
            style = MaterialTheme.typography.headlineMediumEmphasized,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        Button(onClick = onCreate, shape = CircleShape) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_create))
        }
    }
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.studio_collections_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(12.dp))
    if (myCollections.isEmpty()) {
        Text(
            text = stringResource(R.string.studio_collections_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    myCollections.forEach { collection ->
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(collection.name, style = MaterialTheme.typography.titleMedium)
                        val visibility = if (collection.isPublic) {
                            stringResource(R.string.collection_public)
                        } else {
                            stringResource(R.string.collection_private_badge)
                        }
                        Text(
                            text = pluralStringResource(
                                R.plurals.collection_meta,
                                collection.wallpaperIds.size,
                                collection.wallpaperIds.size,
                                visibility,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onEdit(collection) }) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.studio_edit),
                        )
                    }
                    IconButton(onClick = { onDelete(collection) }) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                if (collection.description.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = collection.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onManageWalls(collection) }) {
                        Text(stringResource(R.string.studio_walls))
                    }
                    OutlinedButton(onClick = { onOrder(collection) }) {
                        Text(stringResource(R.string.studio_order))
                    }
                    OutlinedButton(onClick = { onOpen(collection) }) {
                        Text(stringResource(R.string.studio_open))
                    }
                }
            }
        }
    }
}
