package com.dannx.walls.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dannx.walls.R
import com.dannx.walls.ui.components.scallopedBadgeShape
import com.dannx.walls.ui.theme.EmphasizedEasing
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion
import com.dannx.walls.ui.theme.MotionDuration
import com.dannx.walls.util.DannXHaptic
import com.dannx.walls.util.perform
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Bienvenida en cinco pantallas: qué es DannX, cómo descubrir fondos, cómo
 * aplicarlos, personalizarlos y qué esperar de la casa. Sale una sola vez la
 * primera vez que se abre la app.
 */
@Composable
fun OnboardingScreen(
    liteMode: Boolean,
    onFinish: () -> Unit,
    initialPage: Int = 0,
    quoteSeed: Long? = null,
    notificationsGranted: Boolean = true,
    notificationDecided: Boolean = true,
    onEnableNotifications: () -> Unit = {},
) {
    // Lite o animaciones del sistema desactivadas: misma entrada tranquila.
    val motionOff = liteMode || LocalReduceMotion.current
    // Cada instalación ve una selección distinta: cinco frases del pool en
    // orden aleatorio, elegidas una sola vez al entrar. La semilla fija
    // existe solo para que las capturas de prueba sean reproducibles.
    val quoteTexts = stringArrayResource(R.array.onboarding_quotes)
    val quoteAuthors = stringArrayResource(R.array.onboarding_quote_authors)
    val notifTitle = stringResource(R.string.onboarding_notif_title)
    val notifMessage = stringResource(R.string.onboarding_notif_message)
    val quoteIcons = listOf<ImageVector?>(
        null,
        Icons.Rounded.Explore,
        Icons.Rounded.Wallpaper,
        Icons.Rounded.Palette,
        Icons.Rounded.Shield,
    )
    val pages = remember {
        val random = if (quoteSeed != null) Random(quoteSeed) else Random(System.nanoTime())
        val selected = quoteTexts.indices.shuffled(random).take(quoteIcons.size)
        selected.mapIndexed { position, quoteIndex ->
            OnboardingPage(
                title = quoteTexts[quoteIndex],
                message = "",
                author = quoteAuthors[quoteIndex],
                icon = quoteIcons[position],
            )
        } + OnboardingPage(
            title = notifTitle,
            message = notifMessage,
            author = "",
            icon = Icons.Rounded.Notifications,
            permissionPage = true,
        )
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(pages.indices),
        pageCount = { pages.size },
    )
    val scope = rememberCoroutineScope()
    var finishing by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    // Las formas del fondo giran sin parar: al salir de la pantalla se quedan
    // quietas para no seguir consumiendo batería detrás de otra pantalla.
    var active by remember { mutableStateOf(true) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) active = true
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                active = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Entrada en cascada: marca, título y mensaje suben a su turno. En lite o
    // con movimiento reducido arranca terminada, sin capturas a medio camino.
    val intro = remember { Animatable(if (motionOff) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!motionOff) {
            intro.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 760, easing = EmphasizedEasing),
            )
        }
    }

    val scheme = MaterialTheme.colorScheme
    // Los acentos salen del tema y no cambian durante la pantalla: se arma la
    // lista una vez y se reutiliza en las páginas y los indicadores.
    val accents = remember(scheme.primary, scheme.tertiary, scheme.secondary) {
        listOf(scheme.primary, scheme.tertiary, scheme.secondary)
    }
    // El acento del fondo acompaña el cambio de página. Las animaciones
    // recomponen la pantalla en cada frame, así que sus specs se comparten en
    // vez de recrearse con cada pasada.
    val backdropSpec = remember {
        tween<Color>(durationMillis = 520, easing = FastOutSlowInEasing)
    }
    // Se guarda el `State` y se lee dentro de los hijos que lo dibujan: durante
    // el cambio de página solo se recomponen el fondo y el remate, no toda la
    // pantalla con su paginador y sus listas.
    val backdropAccent = animateColorAsState(
        targetValue = accents[pagerState.currentPage % accents.size],
        animationSpec = backdropSpec,
        label = "backdropAccent",
    )

    val contentFadeSpec = remember { tween<Float>(durationMillis = 220) }
    val contentAlpha by animateFloatAsState(
        targetValue = if (finishing) 0f else 1f,
        animationSpec = contentFadeSpec,
        label = "onboardingContent",
    )

    // El remate: el logo aparece, respira y da paso a la app.
    LaunchedEffect(finishing) {
        if (finishing) {
            delay(560)
            onFinish()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        AnimatedBackdrop(accent = backdropAccent, liteMode = motionOff || !active)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = contentAlpha }
                .padding(vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = {
                        haptics.perform(DannXHaptic.Tick)
                        onFinish()
                    },
                    enabled = !finishing,
                    modifier = Modifier.graphicsLayer {
                        val p = stage(intro.value, 0.15f, 0.6f)
                        alpha = p
                        translationY = (1f - p) * -8.dp.toPx()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.onboarding_skip),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                pageSpacing = 18.dp,
                beyondViewportPageCount = 1,
                userScrollEnabled = !finishing,
                key = { it },
            ) { index ->
                PageContent(
                    page = pages[index],
                    index = index,
                    accent = accents[index % accents.size],
                    pagerState = pagerState,
                    liteMode = motionOff || !active,
                    intro = intro,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .graphicsLayer {
                        val p = stage(intro.value, 0.4f, 0.9f)
                        alpha = p
                        translationY = (1f - p) * 12.dp.toPx()
                    },
                horizontalArrangement = Arrangement.Center,
            ) {
                pages.indices.forEach { index ->
                    // El ancho sigue al dedo: el punto crece mientras la página
                    // se acerca, sin esperar al asentamiento.
                    val distance = abs(
                        (pagerState.currentPage - index) + pagerState.currentPageOffsetFraction,
                    ).coerceIn(0f, 1f)
                    val presence = 1f - distance
                    val dotWidth = 8.dp + 22.dp * presence
                    val pageLabel = stringResource(
                        R.string.onboarding_page_of,
                        index + 1,
                        pages.size,
                    )
                    Box(
                        Modifier
                            // El punto mide 8 dp, pero el objetivo táctil llega a 48 dp.
                            .minimumInteractiveComponentSize()
                            .size(width = dotWidth, height = 8.dp)
                            .clip(CircleShape)
                            .background(
                                lerp(
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                    accents[index % accents.size],
                                    presence,
                                ),
                            )
                            // Cada punto lleva a su página sin pasar por el
                            // botón: mismo desplazamiento que al avanzar.
                            .selectable(
                                selected = index == pagerState.currentPage,
                                enabled = !finishing,
                                role = Role.Tab,
                                onClick = {
                                    scope.launch {
                                        pagerState.animateScrollToPage(
                                            page = index,
                                            animationSpec = tween(
                                                durationMillis = 420,
                                                easing = FastOutSlowInEasing,
                                            ),
                                        )
                                    }
                                },
                            )
                            .semantics { contentDescription = pageLabel },
                    )
                }
            }

            val isLast = pagerState.currentPage == pages.lastIndex
            val permissionPending = isLast &&
                pages[pagerState.currentPage].permissionPage &&
                !notificationsGranted &&
                !notificationDecided
            val ctaKind = when {
                permissionPending -> 2
                isLast -> 1
                else -> 0
            }
            // El botón confirma el toque con una escala corta, igual que las
            // tarjetas: el resorte compartido de presión la apaga en Lite.
            val ctaInteraction = remember { MutableInteractionSource() }
            val ctaPressed by ctaInteraction.collectIsPressedAsState()
            val ctaScale by animateFloatAsState(
                targetValue = if (ctaPressed) 0.97f else 1f,
                animationSpec = Motion.press(motionOff),
                label = "onboardingCtaPress",
            )
            Button(
                interactionSource = ctaInteraction,
                onClick = {
                    when {
                        permissionPending -> {
                            haptics.perform(DannXHaptic.Confirm)
                            onEnableNotifications()
                        }
                        isLast && motionOff -> {
                            haptics.perform(DannXHaptic.Tick)
                            onFinish()
                        }
                        isLast -> {
                            haptics.perform(DannXHaptic.Tick)
                            finishing = true
                        }
                        else -> {
                            haptics.perform(DannXHaptic.Tick)
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    page = pagerState.currentPage + 1,
                                    animationSpec = tween(
                                        durationMillis = 420,
                                        easing = FastOutSlowInEasing,
                                    ),
                                )
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .heightIn(min = 56.dp)
                    .graphicsLayer {
                        val p = stage(intro.value, 0.45f, 1f)
                        alpha = p
                        translationY = (1f - p) * 18.dp.toPx()
                        scaleX = ctaScale
                        scaleY = ctaScale
                    },
                enabled = !finishing,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                AnimatedContent(
                    targetState = ctaKind,
                    transitionSpec = {
                        (fadeIn(tween(180)) + slideInVertically { it / 3 })
                            .togetherWith(fadeOut(tween(120)) + slideOutVertically { -it / 3 })
                    },
                    label = "onboardingButtonLabel",
                ) { kind ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(
                                when (kind) {
                                    2 -> R.string.onboarding_notif_enable
                                    1 -> R.string.onboarding_start
                                    else -> R.string.onboarding_next
                                },
                            ),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Icon(
                            imageVector = when (kind) {
                                2 -> Icons.Rounded.Notifications
                                1 -> Icons.Rounded.Check
                                else -> Icons.AutoMirrored.Rounded.ArrowForward
                            },
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            if (permissionPending) {
                TextButton(
                    onClick = {
                        haptics.perform(DannXHaptic.Tick)
                        if (motionOff) {
                            onFinish()
                        } else {
                            finishing = true
                        }
                    },
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .graphicsLayer {
                            val p = stage(intro.value, 0.45f, 1f)
                            alpha = p
                        },
                    enabled = !finishing,
                ) {
                    Text(stringResource(R.string.onboarding_notif_later))
                }
            }
        }

        AnimatedVisibility(
            visible = finishing,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140)),
        ) {
            FinishStage(accent = backdropAccent)
        }
    }
}

private data class OnboardingPage(
    val title: String,
    val message: String,
    val author: String,
    val icon: ImageVector?,
    val permissionPage: Boolean = false,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PageContent(
    page: OnboardingPage,
    index: Int,
    accent: Color,
    pagerState: androidx.compose.foundation.pager.PagerState,
    liteMode: Boolean,
    intro: Animatable<Float, AnimationVector1D>,
) {
    val haptics = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    var showAuthor by remember(index, page.title) { mutableStateOf(false) }
    LaunchedEffect(showAuthor) {
        if (showAuthor) {
            delay(4_000)
            showAuthor = false
        }
    }
    val revealLabel = stringResource(R.string.onboarding_reveal_author)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val offset = (pagerState.currentPage - index) +
                    pagerState.currentPageOffsetFraction
                val distance = abs(offset).coerceIn(0f, 1f)
                alpha = 1f - distance * 0.6f
                translationY = -offset * 38.dp.toPx()
                val scale = 1f - distance * 0.05f
                scaleX = scale
                scaleY = scale
            },
    ) {
        val viewportHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = viewportHeight)
                .padding(horizontal = 30.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (index == 0) {
                Reveal(intro, start = 0f, end = 0.6f, rise = 14f) {
                    WordmarkRow(accent = accent, liteMode = liteMode)
                }
                Spacer(Modifier.height(28.dp))
            } else {
                Reveal(intro, start = 0.06f, end = 0.62f, rise = 22f) {
                    PageBadge(icon = page.icon, accent = accent, liteMode = liteMode)
                }
                Spacer(Modifier.height(22.dp))
            }

            // Cada capa entra a su turno: la insignia primero, el título
            // después y el mensaje al final, como si se posaran. En las
            // páginas de frases, mantener presionado revela el autor en un
            // mini banner que sale desde abajo de la frase; tocarla o
            // esperar unos segundos lo esconde.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (page.author.isNotEmpty()) {
                            Modifier.combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { showAuthor = false },
                                onLongClick = {
                                    showAuthor = !showAuthor
                                    haptics.perform(DannXHaptic.LongPress)
                                },
                            )
                        } else {
                            Modifier
                        },
                    )
                    .semantics {
                        if (page.author.isNotEmpty()) {
                            customActions = listOf(
                                CustomAccessibilityAction(revealLabel) {
                                    showAuthor = !showAuthor
                                    true
                                },
                            )
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Reveal(intro, start = 0.16f, end = 0.76f, rise = 16f) {
                        val pageLabel = stringResource(
                            R.string.onboarding_page_of,
                            index + 1,
                            pagerState.pageCount,
                        )
                        Text(
                            text = page.title,
                            style = MaterialTheme.typography.displayMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics {
                                heading()
                                stateDescription = pageLabel
                                if (page.author.isNotEmpty()) {
                                    contentDescription = "${page.title}. ${page.author}"
                                }
                            },
                        )
                    }
                    if (page.message.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Reveal(intro, start = 0.3f, end = 0.92f, rise = 12f) {
                            Text(
                                text = page.message,
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = showAuthor,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .offset(y = (-10).dp),
                    enter = fadeIn(Motion.fade<Float>(reduceMotion, MotionDuration.Medium)) +
                        slideInVertically(
                            animationSpec = Motion.spatial<IntOffset>(reduceMotion),
                        ) { it / 2 },
                    exit = fadeOut(Motion.fade<Float>(reduceMotion, MotionDuration.Fast)) +
                        slideOutVertically(
                            animationSpec = Motion.spatial<IntOffset>(reduceMotion),
                        ) { it / 2 },
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(50),
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = page.author,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            if (index > 0) {
                Spacer(Modifier.height(24.dp))
                Reveal(intro, start = 0.42f, end = 0.98f, rise = 10f) {
                    PageVisualStrip(index = index, accent = accent, liteMode = liteMode)
                }
            }
        }
    }
}

/**
 * Demostración visual de cada página de descubrimiento: un mini resumen
 * vivo de lo que esa pantalla hace, debajo del texto. En lite queda quieta,
 * igual que la insignia.
 */
@Composable
private fun PageVisualStrip(index: Int, accent: Color, liteMode: Boolean) {
    when (index) {
        1 -> DiscoverStrip(liteMode)
        2 -> ApplyStrip(accent)
        3 -> PersonalizeStrip(accent)
        4 -> PrivacyStrip(accent)
        5 -> NotificationStrip(accent, liteMode)
        else -> Unit
    }
}

@Composable
private fun DiscoverStrip(liteMode: Boolean) {
    val pulse = if (liteMode) {
        null
    } else {
        rememberInfiniteTransition(label = "discoverStrip").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2_800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "discoverPulse",
        )
    }
    val base = logoColors()
    val dots = listOf(
        base[0],
        lerp(base[0], base[1], 0.5f),
        base[1],
        lerp(base[1], base[2], 0.5f),
        base[2],
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(50),
                )
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.home_search_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            dots.forEachIndexed { dotIndex, dotColor ->
                Box(
                    Modifier
                        .size(26.dp)
                        .graphicsLayer {
                            val t = pulse?.value ?: 0f
                            val wave = sin(t * Math.PI.toFloat() * 2f + dotIndex * 0.9f)
                            val s = 1f + wave * 0.12f
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(dotColor)
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                )
            }
        }
    }
}

@Composable
private fun ApplyStrip(accent: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TargetChip(
            icon = Icons.Rounded.Home,
            labelRes = R.string.onboarding_target_home,
            accent = accent,
            selected = false,
        )
        TargetChip(
            icon = Icons.Rounded.Lock,
            labelRes = R.string.onboarding_target_lock,
            accent = accent,
            selected = false,
        )
        TargetChip(
            icon = Icons.Rounded.PhoneAndroid,
            labelRes = R.string.onboarding_target_both,
            accent = accent,
            selected = true,
        )
    }
}

@Composable
private fun TargetChip(
    icon: ImageVector,
    labelRes: Int,
    accent: Color,
    selected: Boolean,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) {
                    accent.copy(alpha = 0.18f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
            )
            .border(
                1.dp,
                if (selected) accent else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(50),
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PersonalizeStrip(accent: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PersonalizeTile(
            icon = Icons.Rounded.Palette,
            labelRes = R.string.onboarding_tile_theme,
            accent = accent,
        )
        PersonalizeTile(
            icon = Icons.Rounded.Widgets,
            labelRes = R.string.onboarding_tile_widget,
            accent = accent,
        )
    }
}

@Composable
private fun PersonalizeTile(icon: ImageVector, labelRes: Int, accent: Color) {
    Column(
        modifier = Modifier
            .width(132.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(30.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun PrivacyStrip(accent: Color) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PrivacyPill(labelRes = R.string.onboarding_chip_no_ads, accent = accent)
        PrivacyPill(labelRes = R.string.onboarding_chip_no_tracking, accent = accent)
        PrivacyPill(labelRes = R.string.onboarding_chip_open_source, accent = accent)
    }
}

@Composable
private fun PrivacyPill(labelRes: Int, accent: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun NotificationStrip(accent: Color, liteMode: Boolean) {
    val pulse = if (liteMode) {
        null
    } else {
        rememberInfiniteTransition(label = "notificationStrip").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2_400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "notificationPulse",
        )
    }
    Box(
        modifier = Modifier
            .size(88.dp)
            .graphicsLayer {
                val t = pulse?.value ?: 0f
                val wave = sin(t * Math.PI.toFloat() * 2f)
                val s = 1f + wave * 0.06f
                scaleX = s
                scaleY = s
            }
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.18f))
            .border(1.dp, accent.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Notifications,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(40.dp),
        )
    }
}

/**
 * Envoltorio de entrada: aparece y sube dentro de la ventana que le toca de la
 * animación global. La lectura ocurre en `graphicsLayer`, así que la capa se
 * actualiza sin recomponer el contenido.
 */
@Composable
private fun Reveal(
    progress: Animatable<Float, AnimationVector1D>,
    start: Float,
    end: Float,
    rise: Float,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier.graphicsLayer {
            val p = stage(progress.value, start, end)
            alpha = p
            translationY = (1f - p) * rise.dp.toPx()
        },
    ) {
        content()
    }
}

/**
 * Insignia de las páginas de descubrimiento: tarjeta con gradiente del acento,
 * borde de luz y una flotación lenta. En lite queda quieta.
 *
 * Sin sombra: la sombra con tinte sobre esta forma cóncava obliga a HWUI a
 * teselar la sombra exacta de la galleta en cada frame, y en algunos
 * teléfonos esa teselación no termina nunca (el RenderThread queda girando
 * en la sombra cóncava y el primer frame de la bienvenida no completa).
 * El borde de luz ya separa la tarjeta del fondo.
 */
@Composable
private fun PageBadge(icon: ImageVector?, accent: Color, liteMode: Boolean) {
    val float = if (liteMode) {
        null
    } else {
        rememberInfiniteTransition(label = "pageBadge").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5_400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pageBadgeFloat",
        )
    }

    val badgeShape = scallopedBadgeShape()
    // Los dos degradados dependen solo del acento de la página: se reutilizan
    // entre recomposiciones en vez de reconstruirse con cada una.
    val badgeFill = remember(accent) {
        Brush.linearGradient(
            listOf(
                accent.copy(alpha = 0.26f),
                accent.copy(alpha = 0.08f),
            ),
        )
    }
    val badgeBorder = remember(accent) {
        Brush.linearGradient(
            listOf(
                accent.copy(alpha = 0.55f),
                Color.Transparent,
                accent.copy(alpha = 0.22f),
            ),
        )
    }
    Box(
        modifier = Modifier
            .size(112.dp)
            .graphicsLayer {
                val t = float?.value ?: 0.5f
                translationY = -(t - 0.5f) * 10.dp.toPx()
                rotationZ = (t - 0.5f) * 3f
            }
            .clip(badgeShape)
            .background(badgeFill)
            .border(
                width = 1.dp,
                brush = badgeBorder,
                shape = badgeShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(70.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)),
        )
        icon?.let {
            Icon(
                imageVector = it,
                contentDescription = null,
                modifier = Modifier.size(52.dp),
                tint = accent,
            )
        }
    }
}

/**
 * Miniaturas del logo. En claro son los containers pastel; en oscuro esos
 * containers son marrones y verdes apagados, así que se usan los acentos
 * claros del tema, que conservan el aire pastel sobre el fondo negro.
 */
@Composable
private fun logoColors(): List<Color> {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    // La paleta depende solo del tema: se memoriza para no recrear la lista
    // en cada pasada de la portada y del remate.
    return remember(
        dark,
        scheme.primary,
        scheme.tertiary,
        scheme.secondary,
        scheme.primaryContainer,
        scheme.tertiaryContainer,
        scheme.secondaryContainer,
    ) {
        if (dark) {
            listOf(scheme.primary, scheme.tertiary, scheme.secondary)
        } else {
            listOf(
                scheme.primaryContainer,
                scheme.tertiaryContainer,
                scheme.secondaryContainer,
            )
        }
    }
}

/** Marca de la primera pantalla: palabra grande y miniaturas decorativas. */
@Composable
private fun WordmarkRow(accent: Color, liteMode: Boolean) {
    if (liteMode) {
        WordmarkContent(accent = accent, drift = null)
    } else {
        val transition = rememberInfiniteTransition(label = "wordmark")
        val drift = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 8_000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "wordmarkDrift",
        )
        WordmarkContent(accent = accent, drift = drift)
    }
}

@Composable
private fun WordmarkContent(accent: Color, drift: State<Float>?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.displayLarge,
            color = accent,
            maxLines = 1,
            softWrap = false,
            autoSize = WordmarkAutoSize,
            modifier = Modifier.graphicsLayer {
                val t = drift?.value ?: 0f
                translationY = -t * 4.dp.toPx()
                val scale = 0.995f + 0.012f * t
                scaleX = scale
                scaleY = scale
            },
        )
        Spacer(Modifier.height(24.dp))
        val colors = logoColors()
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            colors.forEachIndexed { index, color ->
                LogoCard(
                    color = color,
                    modifier = Modifier
                        .size(width = 64.dp, height = 96.dp)
                        .graphicsLayer {
                            val t = drift?.value ?: 0f
                            // Cada tarjeta flota con su propio desfase para que
                            // el grupo no se mueva como un bloque rígido.
                            val bob = sin((t * Math.PI + index * 0.9f).toFloat())
                            rotationZ = -8f + index * 8f + bob * 2.4f
                            translationY = bob * 5.dp.toPx()
                            val scale = 1f + bob * 0.015f
                            scaleX = scale
                            scaleY = scale
                        },
                )
            }
        }
    }
}

/**
 * Tarjeta del logo: gradiente suave de su propio color, filo de luz y una
 * sombra teñida. La usan la portada y el remate para que el cierre se sienta
 * como la misma marca.
 */
@Composable
private fun LogoCard(color: Color, modifier: Modifier = Modifier) {
    val cardFill = remember(color) {
        Brush.verticalGradient(
            listOf(
                lerp(color, Color.White, 0.22f),
                lerp(color, Color.Black, 0.05f),
            ),
        )
    }
    // La forma es fija: una sola instancia para sombra, recorte y borde.
    val shape = remember { RoundedCornerShape(22.dp) }
    Box(
        modifier
            .shadow(
                elevation = 14.dp,
                shape = shape,
                ambientColor = color.copy(alpha = 0.45f),
                spotColor = color.copy(alpha = 0.6f),
            )
            .clip(shape)
            .background(cardFill)
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.24f),
                shape = shape,
            ),
    )
}

/**
 * Remate al terminar la bienvenida: el logo entra, escala y deja ver la app.
 */
@Composable
private fun FinishStage(accent: State<Color>) {
    val accentColor = accent.value
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val progress by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.7f,
            stiffness = 170f,
        ),
        label = "finishStage",
    )
    val halo = remember(accentColor) {
        Brush.radialGradient(
            listOf(accentColor.copy(alpha = 0.3f), Color.Transparent),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.82f)),
        contentAlignment = Alignment.Center,
    ) {
        // Halo del acento: se abre detrás de la marca y da paso a la app.
        Box(
            Modifier
                .size(300.dp)
                .graphicsLayer {
                    alpha = progress * 0.9f
                    val scale = 0.55f + 0.65f * progress
                    scaleX = scale
                    scaleY = scale
                }
                .background(halo),
        )
        Column(
            modifier = Modifier.padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displayLarge,
                color = accentColor,
                maxLines = 1,
                softWrap = false,
                autoSize = WordmarkAutoSize,
                modifier = Modifier.graphicsLayer {
                    alpha = progress
                    translationY = (1f - progress) * 10.dp.toPx()
                },
            )
            Spacer(Modifier.height(26.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                logoColors().forEachIndexed { index, color ->
                    LogoCard(
                        color = color,
                        modifier = Modifier
                            .size(width = 64.dp, height = 96.dp)
                            .graphicsLayer {
                                alpha = progress
                                rotationZ = (index - 1) * 12f * progress
                                translationY = (1f - progress) * (14 + index * 8).dp.toPx()
                                val scale = 0.82f + 0.18f * progress
                                scaleX = scale
                                scaleY = scale
                            },
                    )
                }
            }
        }
    }
}

/**
 * Fondo del setup: formas expresivas que rotan y derivan a distinta velocidad,
 * así nunca se repite el mismo dibujo. En modo lite quedan quietas.
 */
@Composable
private fun AnimatedBackdrop(accent: State<Color>, liteMode: Boolean) {
    val accentColor = accent.value
    if (liteMode) {
        BackdropShapes(
            accent = accentColor,
            spinA = null,
            spinB = null,
            driftA = null,
            driftB = null,
            breathe = null,
        )
    } else {
        val transition = rememberInfiniteTransition(label = "backdrop")
        BackdropShapes(
            accent = accentColor,
            spinA = transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(52_000, easing = LinearEasing),
                    initialStartOffset = StartOffset(0),
                ),
                label = "spinA",
            ),
            spinB = transition.animateFloat(
                initialValue = 0f,
                targetValue = -360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(38_000, easing = LinearEasing),
                    initialStartOffset = StartOffset(3_500),
                ),
                label = "spinB",
            ),
            driftA = transition.animateFloat(
                initialValue = 0f,
                targetValue = (2 * Math.PI).toFloat(),
                animationSpec = infiniteRepeatable(
                    animation = tween(21_000, easing = LinearEasing),
                    initialStartOffset = StartOffset(1_200),
                ),
                label = "driftA",
            ),
            driftB = transition.animateFloat(
                initialValue = 0f,
                targetValue = (2 * Math.PI).toFloat(),
                animationSpec = infiniteRepeatable(
                    animation = tween(29_000, easing = LinearEasing),
                    initialStartOffset = StartOffset(6_000),
                ),
                label = "driftB",
            ),
            breathe = transition.animateFloat(
                initialValue = 0.94f,
                targetValue = 1.06f,
                animationSpec = infiniteRepeatable(
                    animation = tween(9_000, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "breathe",
            ),
        )
    }
}

// La forma del blob no cambia con el acento: se comparte entre pasadas, que
// ahora se suceden en cada frame mientras el acento del fondo se anima.
private val BackdropBlobShape = RoundedCornerShape(58.dp)

// El nombre crece con la fuente del sistema, pero se achica si no cabe a lo
// ancho: con fuente grande o pantallas angostas no se recorta.
private val WordmarkAutoSize = TextAutoSize.StepBased(
    minFontSize = 32.sp,
    maxFontSize = 57.sp,
    stepSize = 2.sp,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BackdropShapes(
    accent: Color,
    spinA: State<Float>?,
    spinB: State<Float>?,
    driftA: State<Float>?,
    driftB: State<Float>?,
    breathe: State<Float>?,
) {
    // El velo cambia con el acento de la página, no con las animaciones: se
    // guarda por color para no recrear el pincel en cada pasada.
    val veil = remember(accent) {
        Brush.radialGradient(
            listOf(accent.copy(alpha = 0.12f), Color.Transparent),
        )
    }
    Box(Modifier.fillMaxSize()) {
        // Velo del acento de la página: el fondo cambia de temperatura al
        // deslizar, sin competir con el texto.
        Box(
            Modifier
                .fillMaxSize()
                .background(veil),
        )

        // Cookie grande arriba a la derecha.
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 78.dp, y = (-46).dp)
                .size(236.dp)
                .graphicsLayer {
                    rotationZ = spinA?.value ?: 0f
                    val phase = driftA?.value ?: 0f
                    translationX = cos(phase) * 9.dp.toPx()
                    translationY = sin(phase) * 9.dp.toPx()
                    val scale = breathe?.value ?: 1f
                    scaleX = scale
                    scaleY = scale
                }
                .clip(scallopedBadgeShape())
                .background(accent.copy(alpha = 0.18f)),
        )

        // Blob redondeado abajo a la izquierda.
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-64).dp, y = 54.dp)
                .size(176.dp)
                .graphicsLayer {
                    rotationZ = (spinB?.value ?: 0f) + 18f
                    val phase = driftB?.value ?: 0f
                    translationX = cos(phase) * 13.dp.toPx()
                    translationY = sin(phase) * 13.dp.toPx()
                    val scale = 1.06f - ((breathe?.value ?: 1f) - 0.94f)
                    scaleX = scale
                    scaleY = scale
                }
                .clip(BackdropBlobShape)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
        )

        // Círculo chico que cruza el medio.
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .offset(x = 30.dp, y = (-150).dp)
                .size(86.dp)
                .graphicsLayer {
                    val phase = (driftA?.value ?: 0f) * 1.6f
                    translationX = cos(phase) * 18.dp.toPx()
                    translationY = sin(phase) * 18.dp.toPx()
                    rotationZ = spinB?.value ?: 0f
                }
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f)),
        )
    }
}

/**
 * Progreso de una etapa concreta dentro de una animación global, en 0..1.
 * Permite escalonar varias capas con un solo valor.
 */
private fun stage(value: Float, start: Float, end: Float): Float =
    ((value - start) / (end - start)).coerceIn(0f, 1f)
