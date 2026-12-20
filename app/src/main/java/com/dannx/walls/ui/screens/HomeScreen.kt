package com.dannx.walls.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.FiberNew
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.carousel.CarouselState
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import com.dannx.walls.BuildConfig
import com.dannx.walls.ErrorKind
import com.dannx.walls.R
import com.dannx.walls.LoadState
import com.dannx.walls.UiState
import com.dannx.walls.matchingSearchSuggestions
import com.dannx.walls.normalizedAuthorSuggestions
import com.dannx.walls.normalizedTagSuggestions
import com.dannx.walls.ui.components.DebugRecompositionCounters
import com.dannx.walls.data.CategoryAll
import com.dannx.walls.data.CategoryFeatured
import com.dannx.walls.data.DefaultCategories
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallpaperColor
import com.dannx.walls.data.update.ReleaseInfo
import com.dannx.walls.ui.components.BackdropGlass
import com.dannx.walls.ui.components.ColorFilterRow
import com.dannx.walls.ui.components.EmptyState
import com.dannx.walls.ui.components.ErrorState
import com.dannx.walls.ui.components.ExpressiveFilterChip
import com.dannx.walls.ui.components.FeaturedCard
import com.dannx.walls.ui.components.FeedSkeleton
import com.dannx.walls.ui.components.HeroHeight
import com.dannx.walls.ui.components.HeroWidthRatio
import com.dannx.walls.ui.components.HomeOrder
import com.dannx.walls.ui.components.OfflineBanner
import com.dannx.walls.ui.components.PullRefreshBox
import com.dannx.walls.ui.components.StaggeredAppear
import com.dannx.walls.ui.components.StatefulImage
import com.dannx.walls.ui.components.UpdateLaunchBanner
import com.dannx.walls.ui.components.WallpaperCard
import com.dannx.walls.ui.components.animateItemMotion
import com.dannx.walls.ui.components.heroPageOffset
import com.dannx.walls.ui.components.orderHomeWallpapers
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion
import com.dannx.walls.ui.theme.MotionDuration
import com.dannx.walls.ui.components.wallpaperThumbRequest
import com.dannx.walls.ui.theme.LocalLiteMode
import com.dannx.walls.ui.LocalDockBottomSpace
import com.dannx.walls.ui.LocalTabScroll
import com.dannx.walls.ui.LocalWindowSizeClass
import kotlin.math.min
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Tiempo que hay que mantener presionado el título para la puerta secreta. */
private const val SECRET_HOLD_MS = 3_000L

/**
 * Miniaturas que se piden por adelantado. Ocho alcanzan para la segunda fila
 * sin competir de lleno con las que ya están en pantalla.
 */
private const val PRECACHE_COUNT = 8

/**
 * Fondos que muestra la fila “Nuevos” antes de la grilla completa. Se mantiene
 * en la misma ventana que se precarga, así casi todas sus miniaturas ya están
 * pedidas cuando el inicio termina de cargar.
 */
private const val NEW_ROW_COUNT = PRECACHE_COUNT

/** Con más puntos que esto no caben objetivos táctiles de 48 dp en pantallas angostas. */
private const val HERO_INDICATOR_MAX_DOTS = 6

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: UiState,
    onQueryChange: (String) -> Unit,
    onCategoryChange: (String?) -> Unit,
    onTagChange: (String?) -> Unit,
    onColorChange: (WallpaperColor?) -> Unit = {},
    onColorSimilarChange: (Boolean) -> Unit = {},
    onRefresh: () -> Unit,
    onOpenWallpaper: (Wallpaper) -> Unit,
    onRandomWallpaper: (Wallpaper) -> Unit = onOpenWallpaper,
    onToggleFavorite: (String) -> Unit,
    onClearFilters: () -> Unit = {
        onQueryChange("")
        onCategoryChange(null)
        onTagChange(null)
        onColorChange(null)
    },
    onOpenStudio: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    updateAvailable: Boolean = false,
    launchPrompt: ReleaseInfo? = null,
    onDownloadUpdate: (ReleaseInfo) -> Unit = {},
    onLaterUpdate: () -> Unit = {},
    onOpenUpdateSettings: () -> Unit = {},
    onSearchSubmit: () -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
    onLoadMore: () -> Unit = {},
    onDownloadsVisible: () -> Unit = {},
) {
    if (BuildConfig.DEBUG) {
        SideEffect { DebugRecompositionCounters.home++ }
    }
    val favorites = state.favorites
    // Se guardan fuera de la lambda de cada tarjeta: así una emisión de estado
    // que no toca ni favoritos ni búsqueda (progreso de descarga, avisos,
    // clasificación de colores) no invalida la composición de las tarjetas
    // visibles. Con el estado entero capturado, cualquier `copy` las rearmaba.
    val highlightQuery = state.query.takeIf { it.isNotBlank() }
    val featured = remember(state.wallpapers) { state.featured }
    // El mapa de colores solo participa del filtro cuando hay un color
    // elegido. Antes se pasaba siempre como clave: mientras se clasificaban
    // fondos en segundo plano, cada lote invalidaba esta lista aunque el
    // usuario no estuviera filtrando por color.
    val colorFilterKey = state.color?.let { state.wallpaperColors }
    val filtered = remember(
        state.wallpapers,
        state.query,
        state.category,
        state.tags,
        state.color,
        state.similarColors,
        colorFilterKey,
    ) {
        state.filtered
    }
    // Orden de la grilla. Vive en la pantalla, como el de Favoritos: no toca el
    // estado global ni pide otra página al servidor.
    var homeOrderName by rememberSaveable { mutableStateOf(HomeOrder.RECENT.name) }
    val homeOrder = HomeOrder.entries.firstOrNull { it.name == homeOrderName }
        ?: HomeOrder.RECENT
    // La semilla cambia al volver a elegir “Aleatorio” para mezclar de nuevo.
    var orderSeed by rememberSaveable { mutableIntStateOf(1) }
    val displayed = remember(filtered, homeOrder, orderSeed) {
        orderHomeWallpapers(filtered, homeOrder, orderSeed)
    }
    val onPickOrder: (HomeOrder) -> Unit = { picked ->
        if (picked == HomeOrder.RANDOM) orderSeed += 1
        homeOrderName = picked.name
    }
    val availableTags = remember(state.tagCatalog, state.wallpapers) { state.availableTags }
    // Referencias estables para la fila de etiquetas: Home se recompone en
    // cada tecla y antes `state::isTagSelected`/`state::tagFilterValue` se
    // recreaban aunque el catálogo y el feed no hubieran cambiado, lo que
    // rearmaba cada chip visible.
    val isTagSelected = remember(state.tags, state.tagCatalog, state.wallpapers) {
        state::isTagSelected
    }
    val tagFilterValue = remember(state.tagCatalog, state.wallpapers) {
        state::tagFilterValue
    }
    // Las sugerencias comparan grupos ya normalizados. Se recuerdan mientras no
    // cambien el catálogo o el feed: teclear solo recorre listas listas, sin
    // repetir NFD ni deduplicar cientos de autores en cada tecla.
    val searching = state.query.trim().length >= 2
    val tagSuggestions = remember(searching, availableTags) {
        if (searching) normalizedTagSuggestions(availableTags) else emptyList()
    }
    val authorSuggestions = remember(searching, state.wallpapers) {
        if (searching) normalizedAuthorSuggestions(state.wallpapers) else emptyList()
    }
    val searchSuggestions = remember(state.query, tagSuggestions, authorSuggestions) {
        matchingSearchSuggestions(state.query, tagSuggestions, authorSuggestions)
    }
    // Clave de la animación de entrada: se arma una vez y no por cada tarjeta
    // que se compone al scrollear.
    val staggerResetKey = remember(
        state.query,
        state.category,
        state.tags,
        state.color,
        state.similarColors,
    ) {
        "${state.query}|${state.category}|${state.tags.joinToString(",")}|${state.color?.key}|${state.similarColors}"
    }
    val context = LocalContext.current
    val liteMode = LocalLiteMode.current
    val reduceMotion = LocalReduceMotion.current
    val focusManager = LocalFocusManager.current
    var searchFocused by remember { mutableStateOf(false) }
    val showColorFilters = searchFocused || state.query.isNotBlank()
    // La fila de descargas se completa al entrar a Inicio, igual que los
    // favoritos fuera del feed al entrar a su pestaña.
    LaunchedEffect(Unit) { onDownloadsVisible() }
    LaunchedEffect(showColorFilters, state.color) {
        if (!showColorFilters && state.color != null) {
            onColorChange(null)
        }
    }
    val gridState = rememberLazyGridState()
    // Espacio de la barra flotante: el contenido pasa por detrás y solo el
    // final de la lista queda libre para no quedar tapado.
    val dockBottomSpace = LocalDockBottomSpace.current
    val tabScroll = LocalTabScroll.current
    // Tocar la pestaña activa en la barra vuelve la cuadrícula al principio.
    LaunchedEffect(tabScroll.tick) {
        if (tabScroll.tick > 0) gridState.animateScrollToItem(0)
    }
    val pullState = rememberPullToRefreshState()
    var lastRandomId by rememberSaveable { mutableStateOf<String?>(null) }
    // Aviso sutil al terminar una recarga manual.
    val haptics = LocalHapticFeedback.current
    var wasRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(state.refreshing) {
        if (wasRefreshing && !state.refreshing) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        wasRefreshing = state.refreshing
    }
    // Balanceo suave del dado de "Sorpréndeme". Con reducir movimiento o en
    // Lite no se anima: así no se piden frames todo el tiempo en la portada.
    // Se entrega el `State` y no el valor: leerlo dentro de `graphicsLayer`
    // ocurre en la fase de dibujo, así la portada entera no se recompone en
    // cada frame que tarda la animación (mismo criterio que el esqueleto del
    // feed y las formas del onboarding).
    val surpriseWiggle: State<Float>? = if (reduceMotion || liteMode) {
        null
    } else {
        rememberInfiniteTransition(label = "surprise").animateFloat(
            initialValue = -4f,
            targetValue = 4f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "surpriseWiggle",
        )
    }
    // Solo se precargan las miniaturas una vez por carga del feed: al volver a
    // la pestaña no se relanza, para no competir con las imagenes visibles.
    // En modo lite no se precarga nada: el ahorro de datos y memoria es el
    // punto del modo.
    //
    // La clave es el primer fondo, no la lista entera: al "cargar más" solo
    // cambia la cola y no tiene sentido volver a encolar las primeras ocho
    // miniaturas mientras la persona sigue scrolleando.
    val precacheKey = state.wallpapers.firstOrNull()?.id
    var precached by rememberSaveable(precacheKey) { mutableStateOf(false) }
    LaunchedEffect(precacheKey, liteMode) {
        if (precached) return@LaunchedEffect
        if (liteMode) {
            precached = true
            return@LaunchedEffect
        }
        delay(300)
        state.wallpapers.take(PRECACHE_COUNT).forEach { wallpaper ->
            SingletonImageLoader.get(context).enqueue(
                wallpaperThumbRequest(context, wallpaper),
            )
        }
        precached = true
    }
    LaunchedEffect(gridState, state.query, state.category, state.tags, state.color) {
        // El filtro por color trabaja con lo que ya está cargado, así que no
        // tiene sentido seguir pidiendo páginas mientras está activo.
        if (state.color != null) return@LaunchedEffect
        snapshotFlow {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            val total = info.totalItemsCount
            total > 0 && last >= total - 4
        }
            .distinctUntilChanged()
            .collect { nearEnd ->
                // Antes se emitía en cada fila que entraba en pantalla aunque
                // faltara media lista por scrollear; ahora solo al cruzar el
                // borde de la última página.
                if (nearEnd) onLoadMore()
            }
    }

    val tagline = state.appSettings.tagline.ifBlank {
        stringResource(R.string.home_tagline)
    }
    val updateLabel = stringResource(R.string.settings_update_available)
    /** Sin búsqueda ni filtro: condición para el hero y la tarjeta del día. */
    val plainFeed = state.query.isBlank() && state.category == null &&
        state.tags.isEmpty() && state.color == null
    val showHero = plainFeed && featured.isNotEmpty()
    // Fila de recién llegados: los primeros del feed, sin repetir lo que ya
    // está arriba en el hero o en la tarjeta del día.
    val heroIds = remember(featured) {
        featured.mapTo(HashSet(featured.size * 2)) { it.id }
    }
    val dailyId = state.dailyWallpaper?.id
    val newWallpapers = remember(state.wallpapers, heroIds, dailyId) {
        // Un recorrido manual con corte temprano evita la cadena de secuencia
        // (iteradores y lambdas por fondo) cuando solo hacen falta unas pocas
        // tarjetas de la cabecera.
        val result = ArrayList<Wallpaper>(NEW_ROW_COUNT)
        for (wallpaper in state.wallpapers) {
            if (wallpaper.isDeleted) continue
            if (wallpaper.id in heroIds || wallpaper.id == dailyId) continue
            result.add(wallpaper)
            if (result.size >= NEW_ROW_COUNT) break
        }
        result
    }
    val categories = remember(state.wallpapers, state.categories) {
        // Un solo recorrido sobre la fuente elegida: descarte de vacíos y
        // deduplicación en el mismo paso, sin `map`, `filter`, `distinct` ni
        // la lista concatenada del prefijo.
        val unique = ArrayList<String>()
        val seen = HashSet<String>()
        fun addName(name: String) {
            if (name.isNotBlank() && seen.add(name)) unique.add(name)
        }
        when {
            state.categories.isNotEmpty() -> state.categories.forEach { addName(it.name) }
            state.categoryNames.isNotEmpty() -> state.categoryNames.forEach(::addName)
            else -> DefaultCategories.forEach(::addName)
        }
        unique.sort()
        ArrayList<String>(unique.size + 2).apply {
            add(CategoryAll)
            add(CategoryFeatured)
            addAll(unique)
        }
    }
    // Se recrea cuando cambia la cantidad de destacados para que el carrusel
    // siempre conozca el total actual.
    val carouselState = key(featured.size) { rememberCarouselState { featured.size } }
    // Centro y ancho del carrusel. Cada página mide contra esto qué tan lejos
    // está mientras se desliza: `CarouselState` no expone su desplazamiento
    // fraccional, así que se mide por posición real en pantalla.
    val carouselCenterX = remember { mutableFloatStateOf(Float.NaN) }
    val carouselWidth = remember { mutableFloatStateOf(0f) }
    val windowWidth = LocalWindowSizeClass.current.widthSizeClass
    val columns = when (windowWidth) {
        WindowWidthSizeClass.Compact -> 2
        WindowWidthSizeClass.Medium -> 3
        else -> 4
    }
    // En pantallas bajas el hero no debe comerse todo el alto: se limita a
    // poco más de la mitad de la ventana.
    val heroHeight = with(LocalDensity.current) {
        min(HeroHeight.toPx(), LocalWindowInfo.current.containerSize.height * 0.55f).toDp()
    }
    // El carrusel usa este ancho para cada página. La foto se pide a este
    // tamaño (más el margen del parallax) en vez del ancho completo de la
    // ventana: en tablets eso evita decodificar y cachear imágenes del doble
    // o triple de píxeles de los que se ven.
    val heroWidth = heroHeight * HeroWidthRatio

    PullRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 10.dp,
                bottom = 28.dp + dockBottomSpace,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val prompt = launchPrompt
            if (prompt != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    UpdateLaunchBanner(
                        release = prompt,
                        onDownload = { onDownloadUpdate(prompt) },
                        onLater = onLaterUpdate,
                        onOpenSettings = onOpenUpdateSettings,
                    )
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            // El título reacciona a una pulsación sostenida que no
                            // se mueve del lugar.
                            val haptics = LocalHapticFeedback.current
                            val refreshLabel = stringResource(R.string.action_refresh)
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .semantics {
                                        heading()
                                        customActions = listOf(
                                            CustomAccessibilityAction(refreshLabel) {
                                                onRefresh()
                                                true
                                            },
                                        )
                                    }
                                    .pointerInput(onOpenStudio) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown()
                                        val slop = viewConfiguration.touchSlop
                                        val deadline = down.uptimeMillis + SECRET_HOLD_MS
                                        var lastUptime = down.uptimeMillis
                                        var triggered = false
                                        var canceled = false
                                        while (!canceled && !triggered) {
                                            val remaining = deadline - lastUptime
                                            val event =
                                                withTimeoutOrNull(remaining) { awaitPointerEvent() }
                                            if (event == null) {
                                                // Llegó la hora y el dedo sigue quieto.
                                                triggered = true
                                                break
                                            }
                                            val change = event.changes.firstOrNull() ?: continue
                                            lastUptime = change.uptimeMillis
                                            val position = change.position
                                            val dx = position.x - down.position.x
                                            val dy = position.y - down.position.y
                                            if (dx * dx + dy * dy > slop * slop) {
                                                canceled = true
                                                break
                                            }
                                            if (!change.pressed) {
                                                canceled = true
                                                break
                                            }
                                        }
                                        if (triggered) {
                                            haptics.performHapticFeedback(
                                                HapticFeedbackType.LongPress,
                                            )
                                            onOpenStudio()
                                        }
                                    }
                                },
                            )
                            Text(
                                text = tagline,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BadgedBox(
                            badge = {
                                if (updateAvailable) {
                                    Badge()
                                }
                            },
                        ) {
                            FilledTonalIconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.semantics {
                                    if (updateAvailable) {
                                        stateDescription = updateLabel
                                    }
                                },
                            ) {
                                Icon(
                                    Icons.Rounded.Settings,
                                    contentDescription = stringResource(R.string.action_settings),
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalIconButton(onClick = onRefresh) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.action_refresh_feed),
                            )
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    val searchLift by animateDpAsState(
                        targetValue = if (searchFocused) 6.dp else 0.dp,
                        animationSpec = Motion.spatial(reduceMotion),
                        label = "searchLift",
                    )
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = { value ->
                            onQueryChange(value)
                            if (value.isEmpty()) {
                                onColorChange(null)
                                focusManager.clearFocus()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(searchLift, CircleShape)
                            .onFocusChanged { searchFocused = it.isFocused },
                        placeholder = { Text(stringResource(R.string.home_search_hint)) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null)
                        },
                        trailingIcon = {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = state.query.isNotEmpty(),
                                enter = fadeIn(Motion.fade(reduceMotion, MotionDuration.Fast)) +
                                    scaleIn(
                                        animationSpec = Motion.bouncy(reduceMotion),
                                        initialScale = 0.6f,
                                    ),
                                exit = fadeOut(Motion.fade(reduceMotion, MotionDuration.Fast)) +
                                    scaleOut(
                                        animationSpec = Motion.fade(reduceMotion, MotionDuration.Fast),
                                        targetScale = 0.6f,
                                    ),
                            ) {
                                IconButton(
                                    onClick = {
                                        onQueryChange("")
                                        onColorChange(null)
                                        focusManager.clearFocus()
                                    },
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.home_clear_search),
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                    )
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showColorFilters,
                        enter = if (reduceMotion) {
                            fadeIn(Motion.fade(reduceMotion, MotionDuration.Fast))
                        } else {
                            expandVertically(
                                animationSpec = Motion.spatial<androidx.compose.ui.unit.IntSize>(reduceMotion),
                            ) + fadeIn(Motion.fade(reduceMotion, MotionDuration.Fast))
                        },
                        exit = if (reduceMotion) {
                            fadeOut(Motion.fade(reduceMotion, MotionDuration.Fast))
                        } else {
                            shrinkVertically(
                                animationSpec = Motion.spatial<androidx.compose.ui.unit.IntSize>(reduceMotion),
                            ) + fadeOut(Motion.fade(reduceMotion, MotionDuration.Fast))
                        },
                    ) {
                        Column {
                            Spacer(Modifier.height(12.dp))
                            ColorFilterRow(
                                selected = state.color,
                                onSelect = { color ->
                                    onColorChange(if (state.color == color) null else color)
                                },
                            )
                            if (state.color != null) {
                                Spacer(Modifier.height(8.dp))
                                ExpressiveFilterChip(
                                    selected = state.similarColors,
                                    onClick = {
                                        onColorSimilarChange(!state.similarColors)
                                    },
                                    label = {
                                        Text(stringResource(R.string.home_color_similar))
                                    },
                                )
                            }
                            if (state.color != null && state.classifyingColors) {
                                Spacer(Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.home_color_filtering),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    AnimatedVisibility(
                        visible = searchFocused &&
                            state.query.isNotBlank() &&
                            searchSuggestions.isNotEmpty(),
                        enter = if (reduceMotion) {
                            fadeIn(Motion.fade(reduceMotion, MotionDuration.Fast))
                        } else {
                            expandVertically(animationSpec = Motion.spatial(reduceMotion)) +
                                fadeIn(Motion.fade(reduceMotion, MotionDuration.Medium))
                        },
                        exit = if (reduceMotion) {
                            fadeOut(Motion.fade(reduceMotion, MotionDuration.Fast))
                        } else {
                            shrinkVertically(animationSpec = Motion.spatial(reduceMotion)) +
                                fadeOut(Motion.fade(reduceMotion, MotionDuration.Medium))
                        },
                    ) {
                        Column {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.home_search_suggestions),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            LazyRow(
                                contentPadding = PaddingValues(end = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(searchSuggestions, key = { "suggestion-$it" }) { suggestion ->
                                    AssistChip(
                                        onClick = {
                                            onQueryChange(suggestion)
                                            onSearchSubmit()
                                            focusManager.clearFocus()
                                        },
                                        label = { Text(suggestion) },
                                        shape = CircleShape,
                                    )
                                }
                            }
                        }
                    }
                    if (
                        state.query.isBlank() &&
                        state.recentSearches.isNotEmpty() &&
                        state.color == null
                    ) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.home_recent_searches),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onClearRecentSearches) {
                                Text(stringResource(R.string.home_clear_recent_searches))
                            }
                        }
                        LazyRow(
                            contentPadding = PaddingValues(end = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(state.recentSearches, key = { "recent-$it" }) { query ->
                                AssistChip(
                                    onClick = {
                                        onQueryChange(query)
                                        onSearchSubmit()
                                    },
                                    label = { Text(query) },
                                    shape = CircleShape,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }

            if (state.appSettings.bannerEnabled && state.appSettings.bannerText.isNotBlank()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = state.appSettings.bannerText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        )
                    }
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(
                    contentPadding = PaddingValues(end = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (filtered.isNotEmpty()) {
                        item(key = "random-wallpaper") {
                            // Acción, no filtro: va como píldora tonal para que
                            // se distinga de los chips de categoría que la siguen.
                            FilledTonalButton(
                                onClick = {
                                    haptics.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove,
                                    )
                                    val candidates = filtered
                                        .filterNot { it.id == lastRandomId }
                                        .ifEmpty { filtered }
                                    val picked = candidates.random()
                                    lastRandomId = picked.id
                                    onRandomWallpaper(picked)
                                },
                                shape = CircleShape,
                                contentPadding = PaddingValues(
                                    horizontal = 16.dp,
                                    vertical = 8.dp,
                                ),
                            ) {
                                Icon(
                                    Icons.Rounded.Casino,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .graphicsLayer {
                                            rotationZ = surpriseWiggle?.value ?: 0f
                                        },
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(
                                        R.string.action_random_wallpaper,
                                    ),
                                    style = MaterialTheme.typography.labelLargeEmphasized,
                                )
                            }
                        }
                    }
                    items(
                        count = categories.size,
                        key = { index -> "category-${categories[index]}" },
                    ) { index ->
                        val value = categories[index]
                        val label = when (value) {
                            CategoryAll -> stringResource(R.string.filter_all)
                            CategoryFeatured -> stringResource(R.string.filter_featured)
                            else -> value
                        }
                        val selected = (state.category ?: CategoryAll) == value
                        ExpressiveFilterChip(
                            selected = selected,
                            onClick = {
                                onCategoryChange(if (value == CategoryAll) null else value)
                            },
                            label = { Text(label) },
                        )
                    }
                }
            }

            if (availableTags.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    HomeTagFilterRow(
                        tags = availableTags,
                        allSelected = state.tags.isEmpty(),
                        isSelected = isTagSelected,
                        filterValue = tagFilterValue,
                        onTagChange = onTagChange,
                    )
                }
            }

            if (plainFeed && state.dailyWallpaper != null) {
                item(key = "daily", span = { GridItemSpan(maxLineSpan) }) {
                    val daily = state.dailyWallpaper
                    if (daily != null) {
                        HomeDailyCard(
                            wallpaper = daily,
                            onTap = { onOpenWallpaper(daily) },
                        )
                    }
                }
            }

            if (state.isDemo) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.home_demo_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        )
                    }
                }
            }

            if (showHero) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(6.dp))
                        HorizontalMultiBrowseCarousel(
                            state = carouselState,
                            preferredItemWidth = heroWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(heroHeight)
                                .onGloballyPositioned { coords ->
                                    val origin = coords.positionInRoot()
                                    carouselCenterX.value =
                                        origin.x + coords.size.width / 2f
                                    carouselWidth.value = coords.size.width.toFloat()
                                },
                            itemSpacing = 12.dp,
                            minSmallItemWidth = 42.dp,
                            maxSmallItemWidth = 84.dp,
                        ) { page ->
                            val wallpaper = featured[page]
                            // Qué tan lejos está esta página del centro: 0 en
                            // reposo y ±1 al borde del carrusel. Es lo que
                            // mueve la foto de la tarjeta detrás de su
                            // contenido mientras se desliza.
                            val pageCenterX = key(page) {
                                remember { mutableFloatStateOf(Float.NaN) }
                            }
                            FeaturedCard(
                                wallpaper = wallpaper,
                                isFavorite = wallpaper.id in favorites,
                                onClick = { onOpenWallpaper(wallpaper) },
                                onToggleFavorite = { onToggleFavorite(wallpaper.id) },
                                pageOffset = {
                                    heroPageOffset(
                                        pageCenterX = pageCenterX.value,
                                        carouselCenterX = carouselCenterX.value,
                                        carouselWidth = carouselWidth.value,
                                    )
                                },
                                heroHeight = heroHeight,
                                heroWidth = heroWidth,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onGloballyPositioned { coords ->
                                        val origin = coords.positionInRoot()
                                        pageCenterX.value =
                                            origin.x + coords.size.width / 2f
                                    },
                            )
                        }
                        HeroPageIndicator(
                            state = carouselState,
                            count = featured.size,
                            reduceMotion = reduceMotion,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }

            if (plainFeed && state.downloadedWallpapers.isNotEmpty()) {
                item(key = "downloads", span = { GridItemSpan(maxLineSpan) }) {
                    HomeWallpaperRow(
                        title = stringResource(R.string.home_section_downloaded),
                        icon = Icons.Rounded.Download,
                        wallpapers = state.downloadedWallpapers,
                        favorites = favorites,
                        onOpen = onOpenWallpaper,
                        onToggleFavorite = onToggleFavorite,
                    )
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (state.query.isBlank() && state.color == null) {
                                stringResource(R.string.home_section_explore)
                            } else {
                                stringResource(R.string.home_section_results)
                            },
                            style = MaterialTheme.typography.headlineSmallEmphasized,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = pluralStringResource(
                                R.plurals.wallpapers_count,
                                filtered.size,
                                filtered.size,
                            ),
                            style = MaterialTheme.typography.labelMediumEmphasized,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (displayed.isNotEmpty()) {
                        Spacer(Modifier.width(12.dp))
                        HomeOrderButton(
                            order = homeOrder,
                            onPick = onPickOrder,
                        )
                    }
                }
            }

            if (plainFeed && newWallpapers.size >= 2) {
                item(key = "new", span = { GridItemSpan(maxLineSpan) }) {
                    HomeWallpaperRow(
                        title = stringResource(R.string.home_section_new),
                        icon = Icons.Rounded.FiberNew,
                        wallpapers = newWallpapers,
                        favorites = favorites,
                        onOpen = onOpenWallpaper,
                        onToggleFavorite = onToggleFavorite,
                    )
                }
            }

            if (state.offline) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    OfflineBanner()
                }
            }

            when {
                state.feed is LoadState.Loading && state.wallpapers.isEmpty() -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        FeedSkeleton()
                    }
                }

                state.feed is LoadState.Error && state.wallpapers.isEmpty() -> {
                    val error = state.feed as LoadState.Error
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        if (error.kind == ErrorKind.OFFLINE) {
                            EmptyState(
                                title = stringResource(R.string.state_offline_title),
                                message = stringResource(R.string.state_offline_body),
                                icon = Icons.Rounded.CloudOff,
                                actionLabel = stringResource(R.string.action_retry),
                                onAction = onRefresh,
                            )
                        } else {
                            ErrorState(
                                message = error.message,
                                onRetry = onRefresh,
                            )
                        }
                    }
                }

                state.wallpapers.isEmpty() -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState(
                            title = stringResource(R.string.state_empty_feed_title),
                            message = stringResource(R.string.state_empty_feed_body),
                            // Sin nada que mostrar, lo único posible es
                            // volver a pedir el feed.
                            actionLabel = stringResource(R.string.action_refresh_feed),
                            onAction = onRefresh,
                        )
                    }
                }

                state.color != null && state.classifyingColors -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.home_color_filtering),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                filtered.isEmpty() -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState(
                            title = stringResource(R.string.state_empty_filter_title),
                            message = stringResource(R.string.state_empty_filter_body),
                            icon = Icons.Rounded.SearchOff,
                            actionLabel = stringResource(R.string.state_clear_filters),
                            onAction = onClearFilters,
                        )
                    }
                }
            }

            if (displayed.isNotEmpty()) {
                itemsIndexed(
                    items = displayed,
                    key = { _, wallpaper -> wallpaper.id },
                    contentType = { _, _ -> "wall" },
                ) { index, wallpaper ->
                    StaggeredAppear(
                        index = index,
                        modifier = animateItemMotion(),
                        resetKey = staggerResetKey,
                    ) {
                        WallpaperCard(
                            wallpaper = wallpaper,
                            isFavorite = wallpaper.id in favorites,
                            onClick = { onOpenWallpaper(wallpaper) },
                            onToggleFavorite = { onToggleFavorite(wallpaper.id) },
                            highlightQuery = highlightQuery,
                            // Mientras la grilla se mueve no se registra la
                            // transición compartida: su seguimiento de límites
                            // compite con el scroll. En reposo se reactiva y el
                            // toque sigue abriendo el detalle con la animación.
                            shareImage = !gridState.isScrollInProgress,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(9f / 16f),
                        )
                    }
                }

                when {
                    state.loadingMore -> {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.feed_loading_more),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    state.loadMoreError != null -> {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = state.loadMoreError.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center,
                                )
                                TextButton(onClick = onLoadMore) {
                                    Text(stringResource(R.string.action_retry))
                                }
                            }
                        }
                    }

                    !state.hasMore -> {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = stringResource(R.string.feed_no_more),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Tarjeta del fondo del día: imagen a todo el ancho con su cartel. */
@Composable
private fun HomeDailyCard(
    wallpaper: Wallpaper,
    onTap: () -> Unit,
) {
    val context = LocalContext.current
    val lite = LocalLiteMode.current
    // La tarjeta del día responde al dedo como las demás tarjetas de la app:
    // se achica un toque al presionarla. En movimiento reducido no hay escala.
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.98f else 1f,
        animationSpec = Motion.press(reduceMotion),
        label = "dailyCardPress",
    )
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = onTap,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
    ) {
        Box {
            StatefulImage(
                model = remember(wallpaper.id, lite) {
                    wallpaperThumbRequest(context, wallpaper, lite)
                },
                contentDescription = wallpaper.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.home_daily_title),
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

/**
 * Fila horizontal con encabezado (recién llegados, descargas): una vista
 * rápida antes de la grilla completa. Usa las mismas miniaturas que ya se
 * precargan, así no pide ninguna imagen extra al abrir el inicio.
 */
@Composable
private fun HomeWallpaperRow(
    title: String,
    icon: ImageVector,
    wallpapers: List<Wallpaper>,
    favorites: Set<String>,
    onOpen: (Wallpaper) -> Unit,
    onToggleFavorite: (String) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLargeEmphasized,
                modifier = Modifier.semantics { heading() },
            )
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(end = 4.dp),
        ) {
            items(items = wallpapers, key = { it.id }) { wallpaper ->
                WallpaperCard(
                    wallpaper = wallpaper,
                    isFavorite = wallpaper.id in favorites,
                    onClick = { onOpen(wallpaper) },
                    onToggleFavorite = { onToggleFavorite(wallpaper.id) },
                    modifier = Modifier
                        .width(132.dp)
                        .aspectRatio(9f / 16f),
                    compact = true,
                )
            }
        }
    }
}

/**
 * Indicador de páginas del hero. El punto activo se estira y cada punto lleva
 * a su página; con muchos destacados se reemplaza por un contador compacto
 * para no llenar la pantalla de bolitas.
 */
@Composable
private fun HeroPageIndicator(
    state: CarouselState,
    count: Int,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    if (count <= 1) return
    val current = state.currentItem.coerceIn(0, count - 1)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (count <= HERO_INDICATOR_MAX_DOTS) {
                repeat(count) { index ->
                    val active = index == current
                    val dotLabel = stringResource(R.string.home_hero_page, index + 1, count)
                    val dotWidth by animateDpAsState(
                        targetValue = if (active) 18.dp else 6.dp,
                        animationSpec = Motion.spatial(reduceMotion),
                        label = "heroDotWidth",
                    )
                    Box(
                        modifier = Modifier
                            // El punto mide 24 dp de alto, pero el objetivo táctil llega a 48 dp.
                            .minimumInteractiveComponentSize()
                            .size(24.dp)
                            .selectable(
                                selected = active,
                                role = Role.Tab,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scope.launch {
                                        state.animateScrollToItem(
                                            index,
                                            Motion.spatial(reduceMotion),
                                        )
                                    }
                                },
                            )
                            .semantics { contentDescription = dotLabel },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(dotWidth, 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = 0.35f,
                                        )
                                    },
                                ),
                        )
                    }
                }
            } else {
                Text(
                    text = "${current + 1} / $count",
                    style = MaterialTheme.typography.labelMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/**
 * Botón del orden de la grilla. Muestra el orden activo y abre un menú con las
 * tres opciones; el menú usa el mismo vidrio que las hojas del resto de la app.
 */
@Composable
private fun HomeOrderButton(
    order: HomeOrder,
    onPick: (HomeOrder) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    Box {
        FilledTonalButton(
            onClick = { expanded = true },
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Sort,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(order.labelRes),
                style = MaterialTheme.typography.labelLargeEmphasized,
            )
        }
        BackdropGlass(enabled = expanded) {
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                HomeOrder.entries.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(option.labelRes),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        },
                        onClick = {
                            expanded = false
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPick(option)
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = option.icon(),
                                contentDescription = null,
                            )
                        },
                        trailingIcon = if (option == order) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = stringResource(
                                        R.string.home_order_selected,
                                    ),
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}

private fun HomeOrder.icon(): ImageVector = when (this) {
    HomeOrder.RECENT -> Icons.Rounded.Schedule
    HomeOrder.TITLE -> Icons.Rounded.SortByAlpha
    HomeOrder.RANDOM -> Icons.Rounded.Shuffle
}

/**
 * Fila de etiquetas del inicio. La selección se resuelve con el estado de la
 * pantalla: la primera opción quita el filtro y cada etiqueta se suma al
 * conjunto.
 */
@Composable
fun HomeTagFilterRow(
    tags: List<String>,
    allSelected: Boolean,
    isSelected: (String) -> Boolean,
    filterValue: (String) -> String?,
    onTagChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tags.isEmpty()) return
    Column(modifier) {
        Text(
            text = stringResource(R.string.home_tags_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        LazyRow(
            contentPadding = PaddingValues(end = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "all-tags") {
                ExpressiveFilterChip(
                    selected = allSelected,
                    onClick = { onTagChange(null) },
                    label = { Text(stringResource(R.string.filter_all_tags)) },
                )
            }
            items(tags, key = { "tag-$it" }) { tag ->
                ExpressiveFilterChip(
                    selected = isSelected(tag),
                    onClick = { onTagChange(filterValue(tag) ?: tag) },
                    label = { Text("#$tag") },
                )
            }
        }
    }
}
