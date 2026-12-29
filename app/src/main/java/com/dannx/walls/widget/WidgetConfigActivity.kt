package com.dannx.walls.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.dannx.walls.R
import com.dannx.walls.data.FeedCache
import com.dannx.walls.data.Prefs
import com.dannx.walls.data.WallpaperCollection
import com.dannx.walls.data.WidgetConfigPrefs
import com.dannx.walls.data.WidgetSettings
import com.dannx.walls.data.WidgetShape
import com.dannx.walls.data.WidgetSource
import com.dannx.walls.data.mergeDistinctBy
import com.dannx.walls.ui.theme.DannXTheme
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion
import com.dannx.walls.ui.theme.MotionDuration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * System widget-configuration screen: pick the source and the silhouette for
 * one widget instance, preview it, then trigger its first update. Launched by
 * the launcher when the widget is added (see daily_widget_info.xml).
 */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)
        val widgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val manager = AppWidgetManager.getInstance(this)
        val expectedProvider = ComponentName(this, DailyWallpaperWidget::class.java)
        if (manager.getAppWidgetInfo(widgetId)?.provider != expectedProvider) {
            finish()
            return
        }
        val store = WidgetConfigPrefs(this)
        val initial = store.widgetSettings(widgetId)
        val isEditing = store.hasWidgetSettings(widgetId)
        val options = manager.getAppWidgetOptions(widgetId)
        val portrait = resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val previewSizeDp = currentWidgetSizeDp(options, portrait)
        setContent {
            DannXTheme {
                WidgetConfigScreen(
                    initial = initial,
                    isEditing = isEditing,
                    widgetId = widgetId,
                    previewSizeDp = previewSizeDp,
                    onSave = { settings ->
                        store.saveWidgetSettings(widgetId, settings)
                        val update = Intent(
                            this@WidgetConfigActivity,
                            DailyWallpaperWidget::class.java,
                        ).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                            .putExtra(
                                AppWidgetManager.EXTRA_APPWIDGET_IDS,
                                intArrayOf(widgetId),
                            )
                        sendBroadcast(update)
                        setResult(
                            Activity.RESULT_OK,
                            Intent().putExtra(
                                AppWidgetManager.EXTRA_APPWIDGET_ID,
                                widgetId,
                            ),
                        )
                        finish()
                    },
                    onCancel = { finish() },
                )
            }
        }
    }
}

private sealed interface CollectionsUiState {
    data object Loading : CollectionsUiState
    data object Failed : CollectionsUiState
    data class Ready(val items: List<WallpaperCollection>) : CollectionsUiState
}

/**
 * Colecciones elegibles para el widget: las locales guardadas en Prefs y las
 * remotas de la caché del feed. Si la caché falla pero hay locales, se
 * muestran igual; null indica que no se pudo leer ninguna de las dos.
 */
internal suspend fun loadWidgetCollections(context: Context): List<WallpaperCollection>? =
    withContext(Dispatchers.IO) {
        var failed = false
        val cached = try {
            FeedCache(context).readCollections()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            failed = true
            emptyList()
        }
        val local = try {
            Prefs(context).localCollections()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            failed = true
            emptyList()
        }
        val merged = mergeDistinctBy(local, cached) { it.id }
        if (merged.isEmpty() && failed) null else merged
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetConfigScreen(
    initial: WidgetSettings,
    isEditing: Boolean,
    widgetId: Int,
    previewSizeDp: Pair<Int, Int>,
    onSave: (WidgetSettings) -> Unit,
    onCancel: () -> Unit,
) {
    var source by rememberSaveable { mutableStateOf(initial.source) }
    var collectionId by rememberSaveable { mutableStateOf(initial.collectionId) }
    var shape by rememberSaveable { mutableStateOf(initial.shape) }
    val context = LocalContext.current
    var collectionsState by remember {
        mutableStateOf<CollectionsUiState>(CollectionsUiState.Loading)
    }
    var collectionsReload by remember { mutableIntStateOf(0) }
    var previewBase by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(source, collectionsReload) {
        if (source != WidgetSource.COLLECTION) return@LaunchedEffect
        collectionsState = CollectionsUiState.Loading
        collectionsState = loadWidgetCollections(context)
            ?.let { CollectionsUiState.Ready(it) }
            ?: CollectionsUiState.Failed
    }

    LaunchedEffect(collectionsState, source) {
        if (source != WidgetSource.COLLECTION) return@LaunchedEffect
        val items = (collectionsState as? CollectionsUiState.Ready)?.items
            ?: return@LaunchedEffect
        if (items.none { it.id == collectionId }) {
            collectionId = items.firstOrNull()?.id.orEmpty()
        }
    }

    LaunchedEffect(source, collectionId) {
        previewBase = null
        if (source == WidgetSource.COLLECTION && collectionId.isBlank()) {
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                loadWidgetWallpaper(
                    context,
                    WidgetSettings(source = source, collectionId = collectionId),
                    widgetId,
                )?.let { loadWidgetBitmap(context, it) }
            }.onFailure { error ->
                if (error is CancellationException) throw error
            }.getOrNull()
        }
        previewBase = loaded
    }
    // La foto base se reemplaza o se cierra la pantalla: soltarla.
    DisposableEffect(previewBase) {
        val held = previewBase
        onDispose {
            if (held != null && !held.isRecycled) held.recycle()
        }
    }

    val collections = (collectionsState as? CollectionsUiState.Ready)?.items
    val hasUsableCollection = !collections.isNullOrEmpty() && collectionId.isNotBlank()
    // Sin red, una colección ya configurada se conserva: el guardado no debe
    // quedar bloqueado porque no se pudo releer la lista.
    val keepsSavedCollection = collections == null &&
        collectionId.isNotBlank() &&
        collectionId == initial.collectionId
    val canSave = source != WidgetSource.COLLECTION ||
        hasUsableCollection ||
        keepsSavedCollection
    val previewTitle = if (shape == WidgetShape.ROUNDED) {
        stringResource(widgetTitleRes(source))
    } else {
        stringResource(widgetShapeTitleRes(source))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.widget_configure_title),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        modifier = Modifier.semantics { heading() },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_cancel),
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "preview") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(stringResource(R.string.widget_preview))
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(144.dp)
                                .padding(12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            WidgetPreviewImage(
                                shape = shape,
                                title = previewTitle,
                                base = previewBase,
                                widthDp = previewSizeDp.first,
                                heightDp = previewSizeDp.second,
                            )
                        }
                    }
                }
            }
            item(key = "source") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    WidgetSource.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = source == option,
                            onClick = { source = option },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = WidgetSource.entries.size,
                            ),
                            label = { Text(stringResource(option.labelRes())) },
                        )
                    }
                }
            }
            if (source == WidgetSource.COLLECTION) {
                item(key = "collection_label") {
                    SectionLabel(stringResource(R.string.widget_pick_collection))
                }
                when (val state = collectionsState) {
                    CollectionsUiState.Loading -> item(key = "collections_loading") {
                        Text(
                            text = stringResource(R.string.widget_collections_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    CollectionsUiState.Failed -> item(key = "collections_failed") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.widget_collections_error),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = { collectionsReload++ }) {
                                Text(stringResource(R.string.action_retry))
                            }
                        }
                    }
                    is CollectionsUiState.Ready -> if (state.items.isEmpty()) {
                        item(key = "collections_empty") {
                            Text(
                                text = stringResource(R.string.widget_no_collections),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        items(state.items, key = { it.id }) { collection ->
                            CollectionRow(
                                collection = collection,
                                selected = collectionId == collection.id,
                                onSelect = { collectionId = collection.id },
                            )
                        }
                    }
                }
            }
            item(key = "shape") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionLabel(stringResource(R.string.widget_shape_section))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        items(WidgetShape.entries, key = { it.name }) { option ->
                            ShapeOption(
                                shape = option,
                                selected = shape == option,
                                onClick = { shape = option },
                            )
                        }
                    }
                }
            }
            item(key = "save") {
                Button(
                    onClick = {
                        onSave(
                            WidgetSettings(
                                source = source,
                                collectionId = collectionId,
                                shape = shape,
                            ),
                        )
                    },
                    enabled = canSave,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                ) {
                    Text(
                        stringResource(
                            if (isEditing) {
                                R.string.widget_configure_apply
                            } else {
                                R.string.widget_configure_save
                            },
                        ),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            item(key = "cancel") {
                TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun WidgetPreviewImage(
    shape: WidgetShape,
    title: String,
    base: Bitmap?,
    widthDp: Int,
    heightDp: Int,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val scheme = MaterialTheme.colorScheme
    val shapeLabel = stringResource(shape.labelRes())
    val description = stringResource(R.string.widget_preview_description, shapeLabel, title)
    val typeface = remember(context) {
        ResourcesCompat.getFont(context, R.font.google_sans_flex_body_bold)
    }
    val gradient = remember(scheme.primary, scheme.secondary, scheme.tertiary) {
        intArrayOf(
            scheme.primary.toArgb(),
            scheme.secondary.toArgb(),
            scheme.tertiary.toArgb(),
        )
    }
    val bitmap = remember(shape, title, gradient, density, base, widthDp, heightDp, typeface) {
        // Mismo aspecto y presupuesto que el widget real, según el tamaño
        // que informó el launcher para esta instancia.
        val (widthPx, heightPx) = WidgetShapeArt.sizePx(
            widthDp = widthDp.toFloat(),
            heightDp = heightDp.toFloat(),
            density = density,
        )
        WidgetShapeArt.render(
            shape = shape,
            widthPx = widthPx,
            heightPx = heightPx,
            base = base,
            title = title,
            density = widthPx.toFloat() / widthDp.toFloat(),
            gradient = gradient,
            titleTypeface = typeface,
        )
    }
    DisposableEffect(bitmap) {
        val held = bitmap
        onDispose {
            if (!held.isRecycled) held.recycle()
        }
    }
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = description,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun ShapeOption(shape: WidgetShape, selected: Boolean, onClick: () -> Unit) {
    val reduceMotion = LocalReduceMotion.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var focused by remember { mutableStateOf(false) }
    val emphasis by animateFloatAsState(
        targetValue = if (selected && !reduceMotion) 1.06f else 1f,
        animationSpec = Motion.bouncy(reduceMotion),
        label = "shapeEmphasis",
    )
    val press by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.93f else 1f,
        animationSpec = Motion.press(reduceMotion),
        label = "shapePress",
    )
    val outline = remember(shape) { WidgetShapeOutline(shape) }
    val fill by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
        label = "shapeFill",
    )
    val content by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
        label = "shapeContent",
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
        label = "shapeLabel",
    )
    val focusRing = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.primary
    }
    val label = stringResource(shape.labelRes())
    Column(
        modifier = Modifier.width(72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .graphicsLayer {
                    scaleX = emphasis * press
                    scaleY = emphasis * press
                }
                .clip(outline)
                .background(fill)
                .border(
                    width = 2.dp,
                    color = if (focused) focusRing else Color.Transparent,
                    shape = outline,
                )
                .onFocusChanged { focused = it.isFocused }
                .selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    interactionSource = interaction,
                    onClick = onClick,
                )
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = selected,
                enter = fadeIn(Motion.fade(reduceMotion, MotionDuration.Fast)) +
                    scaleIn(
                        animationSpec = Motion.bouncy(reduceMotion),
                        initialScale = 0.4f,
                    ),
                exit = fadeOut(Motion.fade(reduceMotion, MotionDuration.Fast)) +
                    scaleOut(
                        animationSpec = Motion.fade(reduceMotion, MotionDuration.Fast),
                        targetScale = 0.4f,
                    ),
            ) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CollectionRow(
    collection: WallpaperCollection,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val container by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
        label = "collectionRow",
    )
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(container)
            .border(
                width = 2.dp,
                color = if (focused) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = shape,
            )
            .onFocusChanged { focused = it.isFocused }
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                interactionSource = interaction,
                onClick = onSelect,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(
            text = collection.name,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Forma Compose derivada del mismo contorno que usa el bitmap del widget. */
private class WidgetShapeOutline(private val shape: WidgetShape) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        if (size.width <= 0f || size.height <= 0f) {
            return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
        }
        val path = WidgetShapeArt.shapePath(shape, size.width, size.height).asComposePath()
        return Outline.Generic(path)
    }
}

@StringRes
private fun WidgetSource.labelRes(): Int = when (this) {
    WidgetSource.DAILY -> R.string.widget_source_daily
    WidgetSource.RANDOM -> R.string.widget_source_random
    WidgetSource.COLLECTION -> R.string.widget_source_collection
}

@StringRes
private fun WidgetShape.labelRes(): Int = when (this) {
    WidgetShape.ROUNDED -> R.string.widget_shape_rounded
    WidgetShape.CIRCLE -> R.string.widget_shape_circle
    WidgetShape.COOKIE_4 -> R.string.widget_shape_cookie_4
    WidgetShape.COOKIE_9 -> R.string.widget_shape_cookie_9
    WidgetShape.COOKIE_12 -> R.string.widget_shape_cookie_12
    WidgetShape.CLOVER_4 -> R.string.widget_shape_clover
    WidgetShape.FLOWER -> R.string.widget_shape_flower
    WidgetShape.SUNNY -> R.string.widget_shape_sunny
    WidgetShape.GEM -> R.string.widget_shape_gem
}
