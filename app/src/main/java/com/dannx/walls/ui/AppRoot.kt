package com.dannx.walls.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.annotation.StringRes
import com.dannx.walls.BuildConfig
import com.dannx.walls.LoadState
import com.dannx.walls.MainViewModel
import com.dannx.walls.MessageAction
import com.dannx.walls.R
import com.dannx.walls.UiState
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallpaperCollection
import com.dannx.walls.data.colorFromTags
import com.dannx.walls.ui.components.BackdropGlassState
import com.dannx.walls.ui.components.DebugFpsOverlay
import com.dannx.walls.ui.components.DockItem
import com.dannx.walls.ui.components.EmptyState
import com.dannx.walls.ui.components.ErrorState
import com.dannx.walls.ui.components.FloatingDock
import com.dannx.walls.ui.components.FloatingDockHeight
import com.dannx.walls.ui.components.UpdateDialog
import com.dannx.walls.ui.components.LocalBackdropGlass
import com.dannx.walls.ui.components.LocalLastAccent
import com.dannx.walls.ui.components.LocalSharedTransitionScope
import com.dannx.walls.ui.components.ProvideSharedVisibilityScope
import com.dannx.walls.ui.components.backdropGlass
import com.dannx.walls.ui.editor.WallpaperEditorScreen
import com.dannx.walls.ui.screens.AboutScreen
import com.dannx.walls.ui.screens.CollectionDetailScreen
import com.dannx.walls.ui.screens.CollectionsScreen
import com.dannx.walls.ui.screens.DecoyScreen
import com.dannx.walls.ui.screens.DetailScreen
import com.dannx.walls.ui.screens.FavoritesScreen
import com.dannx.walls.ui.screens.HomeScreen
import com.dannx.walls.ui.screens.OnboardingScreen
import com.dannx.walls.ui.screens.SettingsScreen
import com.dannx.walls.ui.screens.StudioScreen
import com.dannx.walls.ui.theme.EmphasizedEasing
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion
import com.dannx.walls.ui.theme.MotionDuration
import com.dannx.walls.ui.theme.StandardEasing
import com.dannx.walls.ui.update.UpdateState
import com.dannx.walls.update.UpdateNotifier
import com.dannx.walls.ui.update.UpdateViewModel
import com.dannx.walls.util.AppLinks
import com.dannx.walls.util.WallpaperFiles
import com.dannx.walls.util.openUrl

private data class TopLevelTab(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
)

private val tabs = listOf(
    TopLevelTab(
        "home",
        R.string.home_section_explore,
        Icons.Outlined.Explore,
        Icons.Rounded.Explore,
    ),
    TopLevelTab(
        "collections",
        R.string.collections_title,
        Icons.Outlined.CollectionsBookmark,
        Icons.Rounded.CollectionsBookmark,
    ),
    TopLevelTab(
        "favorites",
        R.string.favorites_title,
        Icons.Rounded.FavoriteBorder,
        Icons.Rounded.Favorite,
    ),
)

private val topTabRoutes: Set<String?> = tabs.map { it.route }.toSet()

@Composable
fun AppRoot(
    viewModel: MainViewModel,
    state: UiState,
    startTab: String = "home",
    startWallpaperId: String = "",
) {
    // El estado llega desde MainActivity, que ya lo colecciona para el tema:
    // una sola suscripción alcanza y evita recomponer dos veces por emisión.
    // Las acciones se guardan una vez por ViewModel: las referencias de método
    // se recreaban en cada emisión y rompían el skipping.
    val actions = remember(viewModel) { AppActions(viewModel) }
    AnimatedContent(
        targetState = state.onboardingDone,
        transitionSpec = {
            (fadeIn(tween(380, easing = FastOutSlowInEasing)) +
                scaleIn(
                    initialScale = 0.97f,
                    animationSpec = tween(380, easing = FastOutSlowInEasing),
                ))
                .togetherWith(fadeOut(tween(240)))
        },
        label = "appRoot",
    ) { done ->
        if (done) {
            MainApp(
                viewModel = viewModel,
                state = state,
                startTab = startTab,
                startWallpaperId = startWallpaperId,
                actions = actions,
            )
        } else {
            OnboardingScreen(
                liteMode = state.liteMode,
                onFinish = actions.completeOnboarding,
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun MainApp(
    viewModel: MainViewModel,
    state: UiState,
    startTab: String,
    startWallpaperId: String,
    actions: AppActions,
) {
    val navController = rememberNavController()
    // Callbacks sin estado propio: reutilizarlos evita recrear una lambda por
    // recomposición en cada pantalla que solo navega.
    val popBack: () -> Unit = remember(navController) { { navController.popBackStack() } }
    val openSettings: () -> Unit = remember(navController) { { navController.navigate("settings") } }
    val openAbout: () -> Unit = remember(navController) { { navController.navigate("about") } }
    val context = LocalContext.current
    val application = context.applicationContext as android.app.Application
    val updateViewModel: UpdateViewModel = viewModel(
        factory = UpdateViewModel.factory(application),
    )
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()
    val updateAvailable = updateState is UpdateState.Available
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            UpdateNotifier.setEnabled(application, true)
        } else {
            updateViewModel.setNotificationsEnabled(false)
            UpdateNotifier.setEnabled(application, false)
        }
    }
    // En Android 13+ el permiso se pide una vez, sin insistir si se rechaza.
    LaunchedEffect(Unit) {
        if (
            UpdateNotifier.needsNotificationPermission(application) &&
            updateViewModel.notificationsEnabled.value &&
            !updateViewModel.notificationPermissionAsked()
        ) {
            updateViewModel.markNotificationPermissionAsked()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    // Se revalida al abrir la app y cada vez que vuelve a primer plano, con
    // un margen corto para no repetir la consulta en cada recreación.
    LifecycleResumeEffect(updateViewModel) {
        if (updateViewModel.notificationsEnabled.value) {
            UpdateNotifier.schedule(application)
        }
        UpdateNotifier.clear(application)
        updateViewModel.checkOnLaunch(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
        onPauseOrDispose { }
    }
    // El widget del día abre la app directo en ese fondo: el detalle se
    // resuelve por id como cualquier otra ruta, sin cargar nada acá.
    LaunchedEffect(startWallpaperId) {
        if (startWallpaperId.isNotBlank()) {
            navController.navigate("detail/$startWallpaperId") {
                launchSingleTop = true
            }
        }
    }
    val wallpaperFiles = remember(context) { WallpaperFiles(context) }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // El Estudio no aparece en la barra: se entra con el gesto secreto de la
    // pantalla de Explorar (mantener presionado el título).
    val showBar = currentRoute in topTabRoutes
    val startDestination = remember(startTab) {
        if (startTab in topTabRoutes) startTab else "home"
    }
    val reduceMotion = LocalReduceMotion.current
    // Vidrio: el fondo se difumina detrás de las hojas y los menús que se
    // abran por encima. Vive acá para que lo alcance todo el NavHost.
    val backdropGlass = remember { BackdropGlassState() }
    // Última pestaña visitada: da dirección al contenido de la siguiente. Se
    // actualiza después de componer para no pisar la entrada en curso.
    var previousTabRoute by remember { mutableStateOf(currentRoute) }
    LaunchedEffect(currentRoute) {
        if (currentRoute in topTabRoutes) previousTabRoute = currentRoute
    }
    // La barra vive acá, una sola vez para toda la app, y no dentro de cada
    // pestaña: así el dedo puede arrastrar de una a otra sin que la barra se
    // destruya con la pantalla que se va. La pestaña marcada la da la ruta
    // actual y el gesto de arrastre navega por su cuenta.
    val tabScroll = remember { TabScrollBus() }
    val currentRouteState = rememberUpdatedState(currentRoute)
    // Resolver las etiquetas con la configuración actual una vez por cambio de
    // recursos: antes se pedía un `stringResource` por pestaña en cada
    // recomposición del root.
    val resources = LocalResources.current
    val dockLabels = remember(resources) {
        tabs.map { resources.getString(it.labelRes) }
    }
    val dockItems = remember(dockLabels) {
        tabs.mapIndexed { index, tab ->
            DockItem(
                route = tab.route,
                icon = tab.icon,
                selectedIcon = tab.selectedIcon,
                label = dockLabels[index],
            )
        }
    }
    // Limpiar filtros se dispara desde Inicio, pero la lambda vive en el root:
    // recordarla evita rearmar la pantalla cuando solo cambió el estado.
    val clearFilters: () -> Unit = remember(actions) {
        {
            actions.setQuery("")
            actions.setCategory(null)
            actions.toggleTag(null)
            actions.setColor(null)
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalHapticFeedback.current
    // Tacto de confirmación cuando el fondo terminó de aplicarse. Se guarda el
    // último aviso visto para que no vibre al volver a entrar a la pantalla.
    var seenApplyTick by remember { mutableIntStateOf(state.applyTick) }
    LaunchedEffect(state.applyTick) {
        if (state.applyTick > seenApplyTick) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            seenApplyTick = state.applyTick
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshIfOnline()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.message) {
        val message = state.message
        if (message != null) {
            val action = state.messageAction
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = action?.label,
                withDismissAction = action == null,
            )
            var openFailed = false
            if (result == SnackbarResult.ActionPerformed && action != null) {
                when (action) {
                    is MessageAction.OpenFile -> {
                        openFailed = !wallpaperFiles.open(action.uri)
                    }

                    is MessageAction.RetryDownload -> {
                        viewModel.downloadAgain(action.wallpaperId)
                    }
                }
            }
            if (openFailed) {
                viewModel.notifyFileOpenFailed()
            } else {
                viewModel.clearMessage()
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        // La barra se dibuja arriba de todo, una sola vez para toda la app;
        // acá solo se reserva el espacio que ocupa. El snackbar se corre hacia
        // arriba cuando hay barra para no taparla.
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = if (showBar) 96.dp else 0.dp),
            ) { data ->
                // Misma información que el snackbar de Material, con la forma
                // grande del tema en vez del rectángulo por defecto.
                val visuals = data.visuals
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(
                            start = 16.dp,
                            end = 4.dp,
                            top = 6.dp,
                            bottom = 6.dp,
                        ),
                    ) {
                        Text(
                            text = visuals.message,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .padding(end = 8.dp),
                        )
                        visuals.actionLabel?.let { label ->
                            TextButton(
                                onClick = { data.performAction() },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.inversePrimary,
                                ),
                            ) {
                                Text(label)
                            }
                        }
                        if (visuals.withDismissAction) {
                            IconButton(onClick = { data.dismiss() }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .backdropGlass(
                    state = backdropGlass,
                    enabled = !state.liteMode,
                    reduceMotion = reduceMotion,
                ),
        ) {
            SharedTransitionLayout(Modifier.fillMaxSize()) {
                // El último acento extraído vive acá, por encima del NavHost:
                // así, al pasar de un fondo a otro, la pantalla nueva arranca
                // desde el color anterior y lo transforma en el suyo.
                val lastAccent = remember { mutableStateOf<Color?>(null) }
                CompositionLocalProvider(
                    LocalSharedTransitionScope provides this,
                    LocalLastAccent provides lastAccent,
                    LocalBackdropGlass provides backdropGlass,
                    LocalTabScroll provides tabScroll,
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = startDestination,
                        enterTransition = {
                            val targetRoute = targetState.destination.route
                            val initialRoute = initialState.destination.route
                            val randomDetail = isDetailRoute(targetRoute) &&
                                targetState.arguments?.getBoolean("random") == true
                            val detailToDetail = isDetailRoute(initialRoute) && isDetailRoute(targetRoute)
                            when {
                                reduceMotion -> fadeIn(tween(MotionDuration.Fast))
                                randomDetail -> fadeIn(tween(340))
                                detailToDetail -> fadeIn(tween(300))
                                isDetailRoute(targetRoute) -> {
                                    // La foto viaja sola de la tarjeta al detalle;
                                    // el resto de la pantalla solo aparece.
                                    fadeIn(tween(MotionDuration.Medium))
                                }

                                isSecondaryRoute(targetRoute) -> {
                                    // Ajustes, colecciones y editor: aparecen sin empujar.
                                    fadeIn(tween(MotionDuration.Medium)) +
                                        scaleIn(
                                            animationSpec = Motion.spatial<Float>(reduceMotion),
                                            initialScale = 0.95f,
                                        )
                                }

                                else -> {
                                    fadeIn(tween(MotionDuration.Medium)) +
                                        slideInHorizontally(
                                            animationSpec = Motion.spatial<androidx.compose.ui.unit.IntOffset>(reduceMotion),
                                        ) { it / 14 } +
                                        scaleIn(
                                            animationSpec = Motion.spatial<Float>(reduceMotion),
                                            initialScale = 0.985f,
                                        )
                                }
                            }
                        },
                        exitTransition = {
                            val targetRoute = targetState.destination.route
                            val randomDetail = isDetailRoute(targetRoute) &&
                                targetState.arguments?.getBoolean("random") == true
                            val detailToDetail = isDetailRoute(initialState.destination.route) &&
                                isDetailRoute(targetRoute)
                            when {
                                reduceMotion -> fadeOut(tween(MotionDuration.Fast))
                                // Al pasar de un fondo a otro el anterior se
                                // aleja mientras el nuevo se asienta, para que
                                // la foto se transforme y no se funda en seco.
                                detailToDetail -> {
                                    fadeOut(tween(300)) +
                                        scaleOut(
                                            animationSpec = Motion.spatial<Float>(reduceMotion),
                                            targetScale = 1.04f,
                                        )
                                }
                                randomDetail -> fadeOut(tween(300))
                                isDetailRoute(targetRoute) -> fadeOut(
                                    tween(MotionDuration.Fast, easing = StandardEasing),
                                )
                                isSecondaryRoute(targetRoute) -> {
                                    fadeOut(tween(MotionDuration.Fast)) +
                                        scaleOut(
                                            animationSpec = Motion.spatial<Float>(reduceMotion),
                                            targetScale = 0.98f,
                                        )
                                }

                                else -> {
                                    fadeOut(tween(MotionDuration.Fast)) +
                                        scaleOut(
                                            animationSpec = Motion.spatial<Float>(reduceMotion),
                                            targetScale = 0.99f,
                                        )
                                }
                            }
                        },
                        popEnterTransition = {
                            when {
                                reduceMotion -> fadeIn(tween(MotionDuration.Fast))
                                targetState.destination.route in topTabRoutes -> {
                                    // La pantalla de atrás ya está quieta y visible; la
                                    // que sale es la que hace el movimiento.
                                    EnterTransition.None
                                }

                                isSecondaryRoute(initialState.destination.route) -> {
                                    fadeIn(tween(MotionDuration.Medium)) +
                                        scaleIn(
                                            animationSpec = Motion.spatial<Float>(reduceMotion),
                                            initialScale = 0.98f,
                                        )
                                }

                                else -> EnterTransition.None
                            }
                        },
                        popExitTransition = {
                            val leaving = initialState.destination.route
                            when {
                                reduceMotion -> fadeOut(tween(MotionDuration.Fast))
                                isDetailRoute(leaving) -> {
                                    // La foto vuelve a la tarjeta; el detalle se apaga.
                                    fadeOut(tween(MotionDuration.Medium))
                                }

                                isSecondaryRoute(leaving) -> {
                                    fadeOut(tween(MotionDuration.Fast)) +
                                        scaleOut(
                                            animationSpec = Motion.spatial<Float>(reduceMotion),
                                            targetScale = 0.97f,
                                        )
                                }

                                else -> {
                                    scaleOut(
                                        animationSpec = Motion.spatial<Float>(reduceMotion),
                                        targetScale = 0.9f,
                                        transformOrigin = TransformOrigin.Center,
                                    )
                                }
                            }
                        },
                        predictivePopEnterTransition = {
                            if (targetState.destination.route in topTabRoutes) {
                                // Volver a una pestaña no mueve la barra.
                                EnterTransition.None
                            } else if (reduceMotion) {
                                fadeIn(tween(120))
                            } else {
                                EnterTransition.None
                            }
                        },
                        predictivePopExitTransition = {
                            val leaving = initialState.destination.route
                            when {
                                leaving in topTabRoutes -> {
                                    // Salir de una pestaña hacia otra no escala la barra.
                                    ExitTransition.None
                                }

                                reduceMotion -> fadeOut(tween(MotionDuration.Fast))
                                isDetailRoute(leaving) -> {
                                    fadeOut(tween(MotionDuration.Medium))
                                }

                                isSecondaryRoute(leaving) -> {
                                    fadeOut(tween(MotionDuration.Fast)) +
                                        scaleOut(
                                            animationSpec = Motion.spatial<Float>(reduceMotion),
                                            targetScale = 0.97f,
                                        )
                                }

                                else -> {
                                    scaleOut(
                                        animationSpec = Motion.spatial<Float>(reduceMotion),
                                        targetScale = 0.9f,
                                        transformOrigin = TransformOrigin.Center,
                                    )
                                }
                            }
                        },
                    ) {
                    composable(
                        route = "home",
                        // La barra de cada pestaña no se anima al cambiar de pestaña:
                        // se queda quieta y solo cambia el ítem marcado.
                        enterTransition = { EnterTransition.None },
                        exitTransition = { ExitTransition.None },
                        popEnterTransition = { EnterTransition.None },
                        popExitTransition = { ExitTransition.None },
                    ) {
                        ProvideSharedVisibilityScope {
                            TopLevelScaffold(
                                enterFrom = tabDirection(previousTabRoute, "home"),
                            ) {
                                HomeScreen(
                                    state = state,
                                    onClearFilters = clearFilters,
                                    onQueryChange = actions.setQuery,
                                    onCategoryChange = actions.setCategory,
                                    onTagChange = actions.toggleTag,
                                    onColorChange = actions.setColor,
                                    onColorSimilarChange = actions.setColorSimilar,
                                    onRefresh = actions.refresh,
                                    onOpenWallpaper = { wallpaper ->
                                        actions.rememberCurrentSearch()
                                        navController.navigate("detail/${wallpaper.id}") {
                                            launchSingleTop = true
                                        }
                                    },
                                    onRandomWallpaper = { wallpaper ->
                                        actions.rememberCurrentSearch()
                                        navController.navigate("detail/${wallpaper.id}?random=true") {
                                            launchSingleTop = true
                                        }
                                    },
                                    onToggleFavorite = actions.toggleFavorite,
                                    onOpenStudio = {
                                        if (state.session != null || state.isDemo) {
                                            navController.navigateTopLevel("studio")
                                        } else {
                                            viewModel.rememberDecoyOpened()
                                            navController.navigate("decoy") {
                                                launchSingleTop = true
                                            }
                                        }
                                    },
                                    onOpenSettings = openSettings,
                                    updateAvailable = updateAvailable,
                                    onSearchSubmit = actions.rememberCurrentSearch,
                                    onClearRecentSearches = actions.clearRecentSearches,
                                    onLoadMore = actions.loadMore,
                                    onDownloadsVisible = actions.loadMissingDownloads,
                                )
                            }
                        }
                    }
                    composable(
                        route = "favorites",
                        enterTransition = { EnterTransition.None },
                        exitTransition = { ExitTransition.None },
                        popEnterTransition = { EnterTransition.None },
                        popExitTransition = { ExitTransition.None },
                    ) {
                        ProvideSharedVisibilityScope {
                            TopLevelScaffold(
                                enterFrom = tabDirection(previousTabRoute, "favorites"),
                            ) {
                                FavoritesScreen(
                                    state = state,
                                    onRefresh = actions.refresh,
                                    onOpenWallpaper = { wallpaper ->
                                        navController.navigate("detail/${wallpaper.id}") {
                                            launchSingleTop = true
                                        }
                                    },
                                    onToggleFavorite = actions.toggleFavorite,
                                    onExplore = { navController.navigateTopLevel("home") },
                                    onDownloadMany = actions.downloadMany,
                                    onShareMany = actions.shareMany,
                                    onRemoveFavorites = actions.removeFavorites,
                                    onEnsureLoaded = actions.loadMissingFavorites,
                                )
                            }
                        }
                    }
                    composable(
                        route = "collections",
                        enterTransition = { EnterTransition.None },
                        exitTransition = { ExitTransition.None },
                        popEnterTransition = { EnterTransition.None },
                        popExitTransition = { ExitTransition.None },
                    ) {
                        // En tablets la pestaña se parte en dos: la lista queda a
                        // la izquierda y el detalle de la colección a la derecha,
                        // sin perder la barra flotante. En el teléfono se sigue
                        // navegando a la ruta de detalle de siempre. Medium cubre
                        // las tablets en vertical y Expanded las apaisadas.
                        val widthSizeClass = LocalWindowSizeClass.current.widthSizeClass
                        val twoPane = widthSizeClass != WindowWidthSizeClass.Compact
                        var paneCollectionId by rememberSaveable { mutableStateOf<String?>(null) }
                        val closePane = {
                            paneCollectionId = null
                            viewModel.clearCollectionDetail()
                        }
                        BackHandler(enabled = twoPane && paneCollectionId != null) {
                            closePane()
                        }
                        TopLevelScaffold(
                            enterFrom = tabDirection(previousTabRoute, "collections"),
                        ) {
                            ProvideSharedVisibilityScope {
                                if (!twoPane) {
                                    CollectionsScreen(
                                        state = state,
                                        onRefresh = actions.refresh,
                                        onOpenCollection = { collection ->
                                            navController.navigate("collection/${collection.id}") {
                                                launchSingleTop = true
                                            }
                                        },
                                        onCreateCollection = { name, description, isPublic, onDevice ->
                                            viewModel.createCollection(
                                                name,
                                                description,
                                                isPublic,
                                                onDevice,
                                            )
                                        },
                                    )
                                } else {
                                    // La lista conserva un ancho parecido al de un
                                    // teléfono en lugar de estirarse; el detalle se
                                    // queda con el resto de la ventana.
                                    val listPaneWidth =
                                        if (widthSizeClass == WindowWidthSizeClass.Expanded) {
                                            360.dp
                                        } else {
                                            280.dp
                                        }
                                    Row(Modifier.fillMaxSize()) {
                                        Box(Modifier.width(listPaneWidth)) {
                                            CollectionsScreen(
                                                state = state,
                                                onRefresh = actions.refresh,
                                                columnsOverride = 1,
                                                onOpenCollection = { collection ->
                                                    paneCollectionId = collection.id
                                                },
                                                onCreateCollection = { name, description, isPublic, onDevice ->
                                                    viewModel.createCollection(
                                                        name,
                                                        description,
                                                        isPublic,
                                                        onDevice,
                                                    )
                                                },
                                            )
                                        }
                                        VerticalDivider(
                                            modifier = Modifier.fillMaxHeight(),
                                            color = MaterialTheme.colorScheme.outlineVariant
                                                .copy(alpha = 0.6f),
                                        )
                                        Box(Modifier.weight(1f)) {
                                            val paneId = paneCollectionId
                                            if (paneId == null) {
                                                CollectionsPanePlaceholder()
                                            } else {
                                                BoxWithConstraints {
                                                    // Las columnas dependen del ancho
                                                    // del panel, no del de la ventana.
                                                    val paneColumns = when {
                                                        maxWidth < 520.dp -> 2
                                                        maxWidth < 760.dp -> 3
                                                        else -> 4
                                                    }
                                                    CollectionDetailRoute(
                                                        state = state,
                                                        id = paneId,
                                                        load = { force ->
                                                            viewModel.loadCollectionDetail(
                                                                paneId,
                                                                force,
                                                            )
                                                        },
                                                        onBack = closePane,
                                                        onOpenWallpaper = { wallpaper ->
                                                            navController.navigate(
                                                                "detail/${wallpaper.id}",
                                                            ) {
                                                                launchSingleTop = true
                                                            }
                                                        },
                                                        onToggleFavorite =
                                                            actions.toggleFavorite,
                                                        onRemove = { collection, wallpaperId ->
                                                            viewModel.removeFromCollection(
                                                                collection.id,
                                                                wallpaperId,
                                                            )
                                                        },
                                                        onDelete = { collection ->
                                                            viewModel.deleteCollection(collection.id)
                                                            closePane()
                                                        },
                                                        onExplore = {
                                                            closePane()
                                                            navController.navigateTopLevel("home")
                                                        },
                                                        onDownloadMany = actions.downloadMany,
                                                        onShareMany = actions.shareMany,
                                                        onRemoveMany = { collection, ids ->
                                                            viewModel.setCollectionWallpapers(
                                                                collection.id,
                                                                collection.wallpaperIds
                                                                    .filterNot { it in ids },
                                                            )
                                                        },
                                                        columnsOverride = paneColumns,
                                                        dockInset = true,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    composable(
                        route = "collection/{id}",
                        arguments = listOf(
                            navArgument("id") { type = NavType.StringType },
                        ),
                    ) { entry ->
                        ProvideSharedVisibilityScope {
                            val id = entry.arguments?.getString("id").orEmpty()
                            CollectionDetailRoute(
                                state = state,
                                id = id,
                                load = { force -> viewModel.loadCollectionDetail(id, force) },
                                onBack = {
                                    viewModel.clearCollectionDetail()
                                    navController.popBackStack()
                                },
                                onOpenWallpaper = { wallpaper ->
                                    navController.navigate("detail/${wallpaper.id}") {
                                        launchSingleTop = true
                                    }
                                },
                                onToggleFavorite = actions.toggleFavorite,
                                onRemove = { collection, wallpaperId ->
                                    viewModel.removeFromCollection(collection.id, wallpaperId)
                                },
                                onDelete = { collection ->
                                    viewModel.deleteCollection(collection.id)
                                },
                                onExplore = {
                                    viewModel.clearCollectionDetail()
                                    navController.navigateTopLevel("home")
                                },
                                onDownloadMany = actions.downloadMany,
                                onShareMany = actions.shareMany,
                                onRemoveMany = { collection, ids ->
                                    viewModel.setCollectionWallpapers(
                                        collection.id,
                                        collection.wallpaperIds.filterNot { it in ids },
                                    )
                                },
                            )
                        }
                    }
                    composable("settings") {
                        SettingsScreen(
                            state = state,
                            updateViewModel = updateViewModel,
                            onBack = popBack,
                            onThemeModeChange = actions.setThemeMode,
                            onLiteModeChange = actions.setLiteMode,
                            onLiveMotionChange = actions.setLiveMotion,
                            onOpenEditorOnApplyChange = actions.setOpenEditorOnApply,
                            onColorSeedChange = actions.setColorSeed,
                            onPaletteStyleChange = actions.setPaletteStyle,
                            onContrastLevelChange = actions.setContrastLevel,
                            onAmoledChange = actions.setAmoled,
                            onRefreshCacheSize = actions.refreshCacheSize,
                            onClearCache = actions.clearCache,
                            onOpenAbout = openAbout,
                            onResetAppearance = actions.resetAppearance,
                            onSignOut = {
                                viewModel.signOut()
                                navController.popBackStack()
                            },
                            onSyncWithWallpaperChange = actions.setSyncWithWallpaper,
                            rotation = state.rotation,
                            onRotationEnabledChange = actions.setRotationEnabled,
                            onRotationIntervalChange = actions.setRotationInterval,
                            onRotationSourceChange = actions.setRotationSource,
                            onRotationCollectionIdChange = actions.setRotationCollectionId,
                            onRotationWifiOnlyChange = actions.setRotationWifiOnly,
                            onRotationTargetChange = actions.setRotationTarget,
                            widgetSource = state.widgetSettings.source,
                            onWidgetSourceChange = actions.setWidgetSource,
                            widgetCollectionId = state.widgetSettings.collectionId,
                            onWidgetCollectionIdChange = actions.setWidgetCollectionId,
                            collections = state.myCollections,
                            onExportBackup = actions.exportBackupTo,
                            onImportBackup = actions.importBackupFrom,
                        )
                    }
                    composable("about") {
                        AboutScreen(onBack = popBack)
                    }
                    composable("decoy") {
                        if (viewModel.decoyVisited) {
                            DecoyScreen(
                                onBack = popBack,
                                onOpenStudio = {
                                    navController.navigate("studio") {
                                        launchSingleTop = true
                                    }
                                },
                            )
                        } else {
                            // Restaurada desde estado guardado de un proceso anterior:
                            // el señuelo nunca se restaura, siempre vuelve al Inicio.
                            LaunchedEffect(Unit) {
                                navController.popBackStack("home", inclusive = false)
                            }
                        }
                    }
                    composable("studio") {
                        // Al restaurar la app el Estudio se conserva solo con sesión
                        // iniciada o si se entró por el señuelo durante esta corrida
                        // del proceso. Sin eso, se vuelve al Inicio.
                        val enteredThroughDecoy = viewModel.decoyVisited
                        if (!state.isDemo && state.session == null &&
                            !state.sessionRestoring && !enteredThroughDecoy
                        ) {
                            LaunchedEffect(Unit) {
                                navController.popBackStack("home", inclusive = false)
                            }
                        } else {
                            StudioScreen(
                                state = state,
                                onSignIn = actions.signIn,
                                onSignOut = actions.signOut,
                                onUpload = actions.uploadWallpaper,
                                onRefresh = actions.refresh,
                                onSelectUploadUri = { uri -> viewModel.setSelectedUploadUri(uri?.toString()) },
                                onBack = popBack,
                                onLoadStudio = actions.loadStudio,
                                onCreateCategory = actions.createCategory,
                                onUpdateCategory = actions.updateCategory,
                                onMoveCategory = actions.moveCategory,
                                onDeleteCategory = actions.deleteCategory,
                                onUpdateWallpaper = actions.updateWallpaper,
                                onUpdateWallpaperNow = { wallpaperId, title, category, categoryId, author, tags, featured ->
                                    viewModel.updateWallpaperNow(
                                        wallpaperId = wallpaperId,
                                        title = title,
                                        categoryInput = category,
                                        categoryId = categoryId,
                                        author = author,
                                        tags = tags,
                                        featured = featured,
                                    )
                                    Unit
                                },
                                onBulkEditTags = actions.bulkEditTags,
                                onClearBulkResult = actions.clearBulkResult,
                                onReplaceImage = actions.replaceWallpaperImage,
                                onArchiveWallpaper = actions.archiveWallpaper,
                                onDeleteWallpaper = actions.deleteWallpaper,
                                onRestoreWallpapers = actions.restoreWallpapers,
                                onPurgeWallpaper = actions.purgeWallpaper,
                                onEmptyTrash = actions.emptyTrash,
                                onBulkSetFeatured = actions.bulkSetFeatured,
                                onBulkSetArchived = actions.bulkSetArchived,
                                onBulkDeleteWallpapers = actions.bulkDeleteWallpapers,
                                onBulkSetCategory = actions.bulkSetCategory,
                                onSaveAppSettings = actions.saveAppSettings,
                                onMoveFeatured = actions.moveFeatured,
                                onCreateCollection = { name, description, isPublic ->
                                    viewModel.createCollection(name, description, isPublic, onDevice = false)
                                },
                                onUpdateCollection = actions.updateCollection,
                                onDeleteCollection = actions.deleteCollection,
                                onSetCollectionWallpapers = actions.setCollectionWallpapers,
                                onReorderCollection = actions.reorderCollection,
                                onAddTag = actions.addTag,
                                onUpdateTagGroup = actions.updateTagGroup,
                                onClearTagRule = actions.clearTagRule,
                                onDeleteTag = actions.deleteTag,
                                onOpenCollection = { collection ->
                                    navController.navigate("collection/${collection.id}") {
                                        launchSingleTop = true
                                    }
                                },
                            )
                        }
                    }
                    composable(
                        route = "detail/{id}?random={random}",
                        arguments = listOf(
                            navArgument("id") { type = NavType.StringType },
                            navArgument("random") {
                                type = NavType.BoolType
                                defaultValue = false
                            },
                        ),
                    ) { entry ->
                        ProvideSharedVisibilityScope {
                            val id = entry.arguments?.getString("id").orEmpty()
                            LaunchedEffect(id) {
                                viewModel.loadWallpaperDetail(id)
                            }
                            val resolved = state.detailWallpaper
                                ?.takeIf { state.detailWallpaperId == id }
                            // La pantalla que sale conserva su foto mientras la
                            // nueva resuelve: si no, la anterior se reemplaza por
                            // el indicador de carga a mitad de la transición y el
                            // cambio de fondo se corta en seco.
                            var latched by remember(id) {
                                mutableStateOf<LoadState.Content<Wallpaper>?>(null)
                            }
                            LaunchedEffect(resolved) {
                                if (resolved is LoadState.Content) latched = resolved
                            }
                            val detail = resolved ?: latched
                            when (detail) {
                                is LoadState.Content -> {
                                    val wallpaper = detail.data
                                    LaunchedEffect(wallpaper.id) {
                                        viewModel.loadRelatedWallpapers(wallpaper)
                                    }
                                    // Se resuelve una vez por feed y fondo: antes
                                    // cada recomposición del detalle (favorito,
                                    // progreso, avisos) recorría el feed entero.
                                    val (previous, next) = remember(
                                        state.wallpapers,
                                        wallpaper.id,
                                    ) {
                                        val index = state.wallpapers
                                            .indexOfFirst { it.id == wallpaper.id }
                                        state.wallpapers.getOrNull(index - 1) to
                                            state.wallpapers.getOrNull(index + 1)
                                    }
                                    val detailDestinationId = entry.destination.id
                                    val detailCollections = remember(
                                        state.isDemo,
                                        state.collectionItems,
                                        state.session,
                                    ) { state.myCollections }
                                    // El progreso de descarga emite muchas veces
                                    // por segundo. Se colecciona dentro del
                                    // destino para que no recomponga todo el
                                    // NavHost, y solo se observa `active` aquí:
                                    // el porcentaje viaja como lambda y lo lee
                                    // su propio bloque, sin rehacer el detalle.
                                    val actionState = viewModel.actionState
                                        .collectAsStateWithLifecycle()
                                    val actionActive by remember(actionState) {
                                        derivedStateOf { actionState.value.active }
                                    }
                                    val actionProgress = remember(actionState) {
                                        { actionState.value.progress }
                                    }
                                    DetailScreen(
                                        wallpaper = wallpaper,
                                        isFavorite = wallpaper.id in state.favorites,
                                        collections = detailCollections,
                                        canManageCollections = true,
                                        canChooseCollectionDestination = state.session != null,
                                        collectionBusy = state.collectionBusy,
                                        actionActive = actionActive,
                                        actionProgress = actionProgress,
                                        applySuccessTick = state.applyTick,
                                        downloadPrompt = state.downloadPrompt
                                            ?.takeIf { it.wallpaperId == wallpaper.id },
                                        alreadyDownloaded = wallpaper.id in state.downloadedIds,
                                        offline = state.offline,
                                        openEditorOnApply = state.openEditorOnApply,
                                        liveReadyTick = state.liveReadyTick,
                                        onBack = {
                                            viewModel.clearWallpaperDetail()
                                            navController.popBackStack()
                                        },
                                        onToggleFavorite = { viewModel.toggleFavorite(wallpaper.id) },
                                        onDownload = { viewModel.download(wallpaper) },
                                        onOpenEditor = {
                                            navController.navigate("editor/${wallpaper.id}") {
                                                launchSingleTop = true
                                            }
                                        },
                                        onSetWallpaper = { target -> viewModel.setWallpaper(wallpaper, target) },
                                        onSetLiveWallpaper = { viewModel.prepareLiveWallpaper(wallpaper) },
                                        onLiveWallpaperApplied = actions.onLiveWallpaperApplied,
                                        onShare = { viewModel.share(wallpaper) },
                                        onCancelAction = { viewModel.cancelAction() },
                                        onOpenFile = { uri ->
                                            if (!wallpaperFiles.open(uri)) {
                                                viewModel.notifyFileOpenFailed()
                                            }
                                        },
                                        onDownloadAgain = { id -> viewModel.downloadAgain(id) },
                                        onDismissDownloadPrompt = { viewModel.dismissDownloadPrompt() },
                                        onAddToCollection = { collectionId ->
                                            viewModel.addToCollection(collectionId, wallpaper)
                                        },
                                        onCreateCollection = { name, description, isPublic, onDevice ->
                                            viewModel.createCollection(
                                                name,
                                                description,
                                                isPublic,
                                                onDevice,
                                            )
                                        },
                                        onPrevious = previous?.let { target ->
                                            {
                                                navController.navigate("detail/${target.id}") {
                                                    launchSingleTop = true
                                                    popUpTo(detailDestinationId) { inclusive = true }
                                                }
                                            }
                                        },
                                        onNext = next?.let { target ->
                                            {
                                                navController.navigate("detail/${target.id}") {
                                                    launchSingleTop = true
                                                    popUpTo(detailDestinationId) { inclusive = true }
                                                }
                                            }
                                        },
                                        related = state.detailRelated,
                                        dominantColor = state.wallpaperColors[wallpaper.id]
                                            ?: colorFromTags(wallpaper.tags),
                                        onOpenColorFilter = { color ->
                                            viewModel.setColor(color)
                                            navController.popBackStack("home", inclusive = false)
                                        },
                                        onOpenRelated = { target ->
                                            navController.navigate("detail/${target.id}") {
                                                launchSingleTop = true
                                                popUpTo(detailDestinationId) { inclusive = true }
                                            }
                                        },
                                    )
                                }

                                is LoadState.Error -> RouteError(
                                    message = detail.message,
                                    onRetry = { viewModel.loadWallpaperDetail(id, force = true) },
                                    onBack = popBack,
                                )

                                else -> RouteLoading()
                            }
                        }
                    }
                    composable(
                        route = "editor/{id}",
                        arguments = listOf(
                            navArgument("id") { type = NavType.StringType },
                        ),
                    ) { entry ->
                        val id = entry.arguments?.getString("id").orEmpty()
                        LaunchedEffect(id) {
                            viewModel.loadWallpaperDetail(id)
                        }
                        val detail = state.detailWallpaper
                            ?.takeIf { state.detailWallpaperId == id }
                        when (detail) {
                            is LoadState.Content -> {
                                WallpaperEditorScreen(
                                    wallpaper = detail.data,
                                    onBack = popBack,
                                    onApplied = { target ->
                                        viewModel.onWallpaperApplied(target)
                                        navController.popBackStack()
                                    },
                                    onAppliedLive = {
                                        viewModel.onLiveWallpaperApplied()
                                        navController.popBackStack()
                                    },
                                )
                            }

                            is LoadState.Error -> RouteError(
                                message = detail.message,
                                onRetry = { viewModel.loadWallpaperDetail(id, force = true) },
                                onBack = popBack,
                            )

                            else -> RouteLoading()
                        }
                    }
                }
                }
            }
            // La barra se dibuja acá, por encima del NavHost y fuera de las
            // pantallas: no se destruye al cambiar de pestaña, así que el
            // dedo puede arrastrar de una a otra sin soltarla.
            if (showBar) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 22.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    FloatingDock(
                        items = dockItems,
                        selectedRoute = currentRoute.orEmpty(),
                        onNavigate = { route ->
                            if (route != currentRouteState.value) {
                                navController.navigateTopLevel(route)
                            } else {
                                tabScroll.requestScrollToTop()
                            }
                        },
                    )
                }
            }
            DebugFpsOverlay(Modifier.fillMaxSize())
        }
    }

    // El diálogo del actualizador vive acá, por encima de todas las rutas:
    // también es el aviso al abrir la app, esté en la pantalla que esté.
    if (updateState !is UpdateState.Idle) {
        UpdateDialog(
            state = updateState,
            onDismiss = updateViewModel::dismiss,
            onDownload = updateViewModel::download,
            onCancelDownload = updateViewModel::cancelDownload,
            onRetry = updateViewModel::retry,
            onInstall = { updateViewModel.install(context) },
            onOpenRelease = { release ->
                openUrl(context, release.htmlUrl.ifBlank { AppLinks.Releases })
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RouteLoading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LoadingIndicator()
    }
}

@Composable
private fun RouteError(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ErrorState(message = message, onRetry = onRetry)
        TextButton(onClick = onBack) {
            Text(stringResource(R.string.action_back))
        }
    }
}

/**
 * Contenido del detalle de una colección, compartido por la ruta de teléfono
 * y por el panel derecho de la tablet. La carga inicial y el reintento se
 * delegan para que el llamador decida qué estado limpiar al salir.
 */
@Composable
private fun CollectionDetailRoute(
    state: UiState,
    id: String,
    load: (force: Boolean) -> Unit,
    onBack: () -> Unit,
    onOpenWallpaper: (Wallpaper) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onRemove: (WallpaperCollection, String) -> Unit,
    onDelete: (WallpaperCollection) -> Unit,
    onExplore: () -> Unit,
    onDownloadMany: (List<Wallpaper>) -> Unit,
    onShareMany: (List<Wallpaper>) -> Unit,
    onRemoveMany: (WallpaperCollection, Set<String>) -> Unit,
    columnsOverride: Int? = null,
    dockInset: Boolean = false,
) {
    LaunchedEffect(id) { load(false) }
    val detail = state.detailCollection
        ?.takeIf { state.detailCollectionId == id }
    when (detail) {
        is LoadState.Content -> {
            val data = detail.data
            CollectionDetailScreen(
                state = state,
                collection = data.collection,
                items = data.wallpapers,
                onBack = onBack,
                onOpenWallpaper = onOpenWallpaper,
                onToggleFavorite = onToggleFavorite,
                onRemove = { wallpaperId -> onRemove(data.collection, wallpaperId) },
                onDelete = { onDelete(data.collection) },
                onExplore = onExplore,
                onDownloadMany = onDownloadMany,
                onShareMany = onShareMany,
                onRemoveMany = { ids -> onRemoveMany(data.collection, ids) },
                onRefresh = { load(true) },
                columnsOverride = columnsOverride,
                dockInset = dockInset,
            )
        }

        is LoadState.Error -> RouteError(
            message = detail.message,
            onRetry = { load(true) },
            onBack = onBack,
        )

        else -> RouteLoading()
    }
}

/** Panel derecho vacío de Colecciones en tablets. */
@Composable
private fun CollectionsPanePlaceholder() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(
            title = stringResource(R.string.collections_title),
            message = stringResource(R.string.collections_pane_placeholder),
            icon = Icons.Rounded.CollectionsBookmark,
        )
    }
}

@Composable
private fun TopLevelScaffold(
    enterFrom: Int = 0,
    content: @Composable () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    // Entrada direccional del contenido: la barra se queda quieta y el cuerpo
    // se desliza desde el lado de la pestaña que se dejó atrás.
    val appear = remember { Animatable(if (enterFrom == 0 || reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (appear.value < 1f) {
            appear.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = MotionDuration.Medium,
                    easing = EmphasizedEasing,
                ),
            )
        }
    }
    // La capa de entrada solo hace falta mientras dura la animación. En
    // reposo, dejar el feed entero dentro de un `graphicsLayer` de pantalla
    // completa suma un RenderNode que se actualiza en cada frame de scroll.
    // `derivedStateOf` cambia una sola vez al empezar y otra al terminar, así
    // que la animación sigue leyendo el valor en la fase de dibujo.
    val entering by remember { derivedStateOf { appear.value < 1f } }
    // El espacio de la píldora no se reserva con un bottomBar: eso dejaba una
    // franja pintada abajo que tapaba el contenido. Cada pestaña suma este
    // valor al final de su lista, así el último elemento queda por encima de la
    // barra y el resto se sigue viendo por detrás.
    val dockBottomSpace = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding() + FloatingDockHeight + 24.dp
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        CompositionLocalProvider(LocalDockBottomSpace provides dockBottomSpace) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (entering) {
                                Modifier.graphicsLayer {
                                    val remaining = 1f - appear.value
                                    translationX =
                                        enterFrom * size.width * 0.08f * remaining
                                    alpha = 0.82f + 0.18f * appear.value
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    content()
                }
            }
        }
    }
}

/** Pantallas que se abren desde una pestaña y vuelven con gesto de atrás. */
private fun isDetailRoute(route: String?): Boolean = route?.startsWith("detail") == true

/** Posición de la pestaña en la barra, o -1 si la ruta no es una pestaña. */
private fun tabOrder(route: String?): Int = tabs.indexOfFirst { it.route == route }

/**
 * Sentido del cambio de pestaña: 1 cuando la nueva está a la derecha de la
 * anterior y -1 al revés. 0 para el primer arranque o cuando no hay cambio.
 */
private fun tabDirection(from: String?, to: String?): Int {
    val start = tabOrder(from)
    val end = tabOrder(to)
    return when {
        start < 0 || end < 0 || start == end -> 0
        end > start -> 1
        else -> -1
    }
}

/** Ajustes, colecciones, editor y Estudio: aparecen con fade + escala. */
private fun isSecondaryRoute(route: String?): Boolean =
    route == "settings" ||
        route == "decoy" ||
        route == "studio" ||
        route?.startsWith("editor/") == true ||
        route?.startsWith("collection/") == true

private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
