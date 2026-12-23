package com.dannx.walls.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.LocalIndication
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion
import com.dannx.walls.R
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dannx.walls.LoadState
import com.dannx.walls.UiState
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallpaperCollection
import com.dannx.walls.data.placeholderColorWith
import com.dannx.walls.data.isLocal
import com.dannx.walls.ui.LocalDockBottomSpace
import com.dannx.walls.ui.LocalTabScroll
import com.dannx.walls.ui.LocalWindowSizeClass
import com.dannx.walls.ui.components.EmptyState
import com.dannx.walls.ui.components.ErrorState
import com.dannx.walls.ui.components.FeedSkeleton
import com.dannx.walls.ui.components.OfflineBanner
import com.dannx.walls.ui.components.PullRefreshBox
import com.dannx.walls.ui.components.StaggeredAppear
import com.dannx.walls.ui.components.StatefulImage
import com.dannx.walls.ui.components.animateItemMotion
import com.dannx.walls.ui.components.subtleCardBorder
import com.dannx.walls.ui.components.wallpaperThumbRequest
import com.dannx.walls.ui.theme.LocalLiteMode

@Composable
fun CollectionsScreen(
    state: UiState,
    onOpenCollection: (WallpaperCollection) -> Unit,
    onCreateCollection: (String, String, Boolean, Boolean) -> Unit,
    onRefresh: () -> Unit = {},
    /** Una sola columna cuando la lista vive en el panel izquierdo de una tablet. */
    columnsOverride: Int? = null,
) {
    var showCreate by rememberSaveable { mutableStateOf(false) }
    // Un solo índice para todas las tarjetas: antes cada colección recorría el
    // feed completo con `associateBy`, y con muchas colecciones eso se pagaba
    // una vez por tarjeta en cada cambio de fondos. También se sacan de la
    // lambda los datos que no cambian seguido, para que una emisión de estado
    // ajena (avisos, progreso, sesión) no recomponga cada tarjeta visible.
    val wallpapersById = remember(state.wallpapers) {
        // Índice pre-dimensionado y sin orden: solo se consulta por id, y con
        // HashMap se evita el LinkedHashMap que `associateBy` reserva por si
        // alguien itera el resultado.
        val index = HashMap<String, Wallpaper>(state.wallpapers.size * 2)
        state.wallpapers.forEach { index[it.id] = it }
        index
    }
    val isDemo = state.isDemo
    val sessionUserId = state.session?.userId
    val haptics = LocalHapticFeedback.current
    // Confirma con un toque suave cuando la colección quedó creada de verdad.
    var seenCreatedTick by remember { mutableIntStateOf(state.collectionCreatedTick) }
    LaunchedEffect(state.collectionCreatedTick) {
        if (state.collectionCreatedTick > seenCreatedTick) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            seenCreatedTick = state.collectionCreatedTick
        }
    }

    // En pantallas anchas las colecciones van en dos columnas; en celulares,
    // una lista. El ancho de la tarjeta se adapta sola por fillMaxWidth.
    val gridColumns = columnsOverride ?: when (LocalWindowSizeClass.current.widthSizeClass) {
        WindowWidthSizeClass.Compact -> 1
        else -> 2
    }
    val gridState = rememberLazyGridState()
    val tabScroll = LocalTabScroll.current
    // Espacio de la barra flotante: el contenido pasa por detrás y solo el
    // final de la lista queda libre para no quedar tapado.
    val dockBottomSpace = LocalDockBottomSpace.current
    // Tocar la pestaña activa en la barra vuelve la cuadrícula al principio.
    LaunchedEffect(tabScroll.tick) {
        if (tabScroll.tick > 0) gridState.animateScrollToItem(0)
    }

    PullRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(gridColumns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 14.dp,
                bottom = 28.dp + dockBottomSpace,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(gridColumns) }) {
                Column(Modifier.fillMaxWidth()) {
                    val refreshLabel = stringResource(R.string.action_refresh)
                    Text(
                        text = stringResource(R.string.collections_title),
                        style = MaterialTheme.typography.displayMediumEmphasized,
                        modifier = Modifier.semantics {
                            heading()
                            customActions = listOf(
                                CustomAccessibilityAction(refreshLabel) {
                                    onRefresh()
                                    true
                                },
                            )
                        },
                    )
                    Text(
                        text = stringResource(R.string.collections_subtitle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { showCreate = true },
                        shape = CircleShape,
                        enabled = !state.collectionBusy,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.collections_create))
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            if (state.offline) {
                item(span = { GridItemSpan(gridColumns) }) { OfflineBanner() }
            }

            when {
                state.collections is LoadState.Loading && state.collectionItems.isEmpty() -> {
                    item(span = { GridItemSpan(gridColumns) }) {
                        FeedSkeleton()
                    }
                }

                state.collections is LoadState.Error && state.collectionItems.isEmpty() -> {
                    item(span = { GridItemSpan(gridColumns) }) {
                        ErrorState(
                            message = (state.collections as LoadState.Error).message,
                            onRetry = onRefresh,
                        )
                    }
                }

                state.collectionItems.isEmpty() -> {
                    item(span = { GridItemSpan(gridColumns) }) {
                        EmptyState(
                            title = stringResource(R.string.state_empty_collections_title),
                            message = stringResource(R.string.state_empty_collections_body),
                            icon = Icons.Rounded.CollectionsBookmark,
                            // La acción obvia de esta pantalla: sin colecciones,
                            // lo que quiere el usuario es crear la primera.
                            actionLabel = stringResource(R.string.collections_create),
                            onAction = { showCreate = true },
                        )
                    }
                }
            }

            if (state.collectionItems.isNotEmpty()) {
                itemsIndexed(
                    items = state.collectionItems,
                    key = { _, collection -> collection.id },
                    contentType = { _, _ -> "collection" },
                ) { index, collection ->
                    StaggeredAppear(index = index, modifier = animateItemMotion()) {
                        CollectionCard(
                            collection = collection,
                            wallpapersById = wallpapersById,
                            isDemo = isDemo,
                            sessionUserId = sessionUserId,
                            onClick = { onOpenCollection(collection) },
                        )
                    }
                }
            }
        }
    }

    if (showCreate) {
        CreateCollectionDialog(
            busy = state.collectionBusy,
            canChooseDestination = state.session != null,
            onDismiss = { showCreate = false },
            onCreate = { name, description, isPublic, onDevice ->
                onCreateCollection(name, description, isPublic, onDevice)
                showCreate = false
            },
        )
    }
}

@Composable
private fun CollectionCard(
    collection: WallpaperCollection,
    wallpapersById: Map<String, Wallpaper>,
    isDemo: Boolean,
    sessionUserId: String?,
    onClick: () -> Unit,
) {
    // La tarjeta solo necesita la portada y cuántos fondos siguen visibles.
    // Antes se materializaba la lista completa por cada colección en cada
    // cambio del feed; ahora se resuelve en una pasada y se corta en la
    // primera coincidencia.
    val (cover, visibleCount) = remember(
        collection.id,
        collection.wallpaperIds,
        wallpapersById,
    ) {
        var visible = 0
        var first: Wallpaper? = null
        collection.wallpaperIds.forEach { id ->
            val wallpaper = wallpapersById[id] ?: return@forEach
            visible++
            if (first == null) first = wallpaper
        }
        first to visible
    }
    // Misma condición que `UiState.canEdit`, sin arrastrar todo el estado.
    val mine = !isDemo &&
        (collection.isLocal || sessionUserId == collection.ownerId)
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.98f else 1f,
        animationSpec = Motion.press(reduceMotion),
        label = "collectionPress",
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            // La escala se lee en la fase de dibujo, no al armar el modificador.
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = subtleCardBorder(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (cover != null) {
                val context = LocalContext.current
                val lite = LocalLiteMode.current
                // La portada reutiliza la miniatura estándar del feed (misma
                // URL y misma clave de memoria). Antes se pedía a medida del
                // ancho de la ventana, así que Coil decodificaba otra copia de
                // la misma foto y no había acierto de caché al abrir la
                // colección ni al volver a Inicio.
                val coverRequest = remember(cover.id, cover.thumbnailUrl, lite) {
                    wallpaperThumbRequest(context, cover, lite)
                }
                StatefulImage(
                    model = coverRequest,
                    // La tarjeta ya anuncia el nombre de la colección: la
                    // portada es decorativa y evita la lectura duplicada.
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    placeholderColor = cover.placeholderColorWith(),
                    // La portada es un tile de grilla: el giro y el fundido
                    // se reservan para imágenes grandes en primer plano.
                    animateLoading = false,
                    crossfadeMillis = 0,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CollectionsBookmark,
                        contentDescription = null,
                        modifier = Modifier.size(42.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            val collectionScrim = remember {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.2f),
                        Color.Black.copy(alpha = 0.82f),
                    ),
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(collectionScrim),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!collection.isPublic) {
                    Badge(icon = Icons.Rounded.Lock, label = stringResource(R.string.collection_private_badge))
                }
                if (mine) {
                    Badge(icon = null, label = stringResource(R.string.collection_yours_badge))
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp),
            ) {
                Text(
                    text = collection.name,
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val total = collection.wallpaperIds.size
                val visible = visibleCount
                val countText = if (visible == total) {
                    pluralStringResource(
                        R.plurals.collection_meta,
                        total,
                        total,
                        collection.ownerName,
                    )
                } else {
                    stringResource(
                        R.string.collection_meta_visible,
                        visible,
                        total,
                        collection.ownerName,
                    )
                }
                Text(
                    text = countText,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.82f),
                )
            }
        }
    }
}

@Composable
private fun Badge(icon: androidx.compose.ui.graphics.vector.ImageVector?, label: String) {
    Surface(
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.22f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = Color.White,
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMediumEmphasized,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun CreateCollectionDialog(
    busy: Boolean,
    canChooseDestination: Boolean,
    onDismiss: () -> Unit,
    onCreate: (String, String, Boolean, Boolean) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var isPublic by rememberSaveable { mutableStateOf(false) }
    var onDevice by rememberSaveable { mutableStateOf(!canChooseDestination) }
    // Una colección local no puede ser pública: no existe en el servidor.
    val accountDestination = canChooseDestination && !onDevice

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.collection_new), modifier = Modifier.semantics { heading() }) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.field_name)) },
                    placeholder = { Text(stringResource(R.string.collection_name_hint)) },
                    singleLine = true,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.field_description)) },
                    placeholder = { Text(stringResource(R.string.field_optional)) },
                    minLines = 2,
                )
                if (canChooseDestination) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.collection_destination),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = onDevice,
                                role = Role.RadioButton,
                                onClick = { onDevice = true },
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = onDevice, onClick = null)
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.collection_destination_device),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                text = stringResource(R.string.collection_destination_device_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = !onDevice,
                                role = Role.RadioButton,
                                onClick = { onDevice = false },
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = !onDevice, onClick = null)
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.collection_destination_account),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                text = stringResource(R.string.collection_destination_account_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.collection_destination_device_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (accountDestination) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (isPublic) {
                                    stringResource(R.string.collection_public)
                                } else {
                                    stringResource(R.string.collection_private_badge)
                                },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = if (isPublic) {
                                    stringResource(R.string.collection_public_hint)
                                } else {
                                    stringResource(R.string.collection_private_hint)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = isPublic, onCheckedChange = { isPublic = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, description, accountDestination && isPublic, onDevice) },
                enabled = name.isNotBlank() && !busy,
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(stringResource(R.string.action_create))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
