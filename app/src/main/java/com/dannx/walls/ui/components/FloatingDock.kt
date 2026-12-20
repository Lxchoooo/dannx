package com.dannx.walls.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion
import com.dannx.walls.ui.theme.MotionDuration

/** Una pestaña de la barra flotante. */
data class DockItem(
    val route: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
    val label: String,
)

/** Alto de la píldora. La pantalla lo usa para dejar el contenido detrás. */
internal val FloatingDockHeight = 60.dp

/**
 * Barra inferior flotante al estilo Expressive: una píldora con contorno que
 * deja ver el fondo de la app y agranda solo la pestaña activa.
 *
 * Además del toque, se puede cambiar de apartado **arrastrando el dedo** por
 * la barra: cada vez que el dedo cruza a otra pestaña se navega al momento,
 * con la píldora siguiéndolo y el contenido de la pantalla cambiando detrás.
 *
 * No usa los inset del sistema: la pantalla que la coloca se encarga del
 * `navigationBarsPadding` para que la píldora quede separada del borde.
 */
@Composable
fun FloatingDock(
    items: List<DockItem>,
    selectedRoute: String,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val haptics = LocalHapticFeedback.current
    // Límites de cada pestaña en coordenadas de raíz: con ellos el dedo sabe
    // en cuál está, aunque el ancho cambie al abrirse la etiqueta activa.
    val entryBounds = remember { mutableStateMapOf<String, Rect>() }
    var rowOrigin by remember { mutableStateOf(Offset.Zero) }
    // Pestaña que el dedo lleva tomada mientras arrastra; se pinta pulsada.
    var dragRoute by remember { mutableStateOf<String?>(null) }
    val colors = MaterialTheme.colorScheme
    val isLight = colors.surface.luminance() > 0.5f
    // Vidrio: el tinte se aclara en el borde superior y se apaga en el inferior,
    // así la píldora tiene volumen sin perder legibilidad sobre el contenido.
    val dockTop = lerp(
        colors.surfaceContainerHigh,
        Color.White,
        if (isLight) 0.16f else 0.10f,
    )
    val dockBottom = lerp(
        colors.surfaceContainerHigh,
        Color.Black,
        if (isLight) 0.05f else 0.14f,
    )
    val dockFill = remember(dockTop, dockBottom) {
        Brush.verticalGradient(listOf(dockTop, dockBottom))
    }
    val dockEdge = remember(colors.outlineVariant, isLight) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (isLight) 0.85f else 0.22f),
                colors.outlineVariant.copy(alpha = if (isLight) 0.45f else 0.35f),
            ),
        )
    }
    Surface(
        // Sombra tintada con el color primario en vez de gris: el mismo recurso
        // de las superficies flotantes de la referencia, adaptado al color
        // dinámico. En versiones sin sombras de color cae a la neutral.
        modifier = modifier.shadow(
            elevation = 16.dp,
            shape = CircleShape,
            clip = false,
            ambientColor = colors.primary.copy(alpha = 0.16f),
            spotColor = colors.primary.copy(alpha = 0.24f),
        ),
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = colors.onSurface,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .height(FloatingDockHeight)
                .background(dockFill, CircleShape)
                .border(1.dp, dockEdge, CircleShape)
                .animateContentSize(animationSpec = Motion.spatial(reduceMotion))
                .onGloballyPositioned { rowOrigin = it.positionInRoot() }
                .pointerInput(items) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downPosition = down.position
                        dragRoute = hitTest(downPosition + rowOrigin, entryBounds)
                        var lastRoute = dragRoute
                        var dragged = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change =
                                    event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val route =
                                    hitTest(change.position + rowOrigin, entryBounds)
                                var crossed = false
                                if (route != null && route != lastRoute) {
                                    // Cruzar a otra pestaña cambia de apartado en
                                    // el momento, con el dedo todavía en la barra.
                                    crossed = true
                                    lastRoute = route
                                    dragRoute = route
                                    haptics.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove,
                                    )
                                    onNavigate(route)
                                }
                                // El gesto es nuestro desde que el dedo pasa el
                                // slop o cruza de pestaña: se consume para que el
                                // toque simple no se dispare al soltar y no
                                // devuelva la navegación al sitio de partida.
                                if (!dragged &&
                                    (crossed ||
                                        change.position.minus(downPosition).getDistance() >
                                            viewConfiguration.touchSlop)
                                ) {
                                    dragged = true
                                }
                                if (dragged) change.consume()
                            }
                        } finally {
                            dragRoute = null
                        }
                    }
                }
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                DockEntry(
                    item = item,
                    selected = selectedRoute == item.route,
                    dragging = dragRoute == item.route,
                    onClick = { onNavigate(item.route) },
                    onPositioned = { entryBounds[item.route] = it },
                )
            }
        }
    }
}

/** Pestaña cuyo rectángulo contiene al punto, o `null` si cae en un hueco. */
private fun hitTest(position: Offset, bounds: Map<String, Rect>): String? =
    bounds.entries.firstOrNull { position in it.value }?.key

@Composable
private fun DockEntry(
    item: DockItem,
    selected: Boolean,
    dragging: Boolean,
    onClick: () -> Unit,
    onPositioned: (Rect) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if ((pressed || dragging) && !reduceMotion) 0.94f else 1f,
        animationSpec = Motion.press(reduceMotion),
        label = "dockPress",
    )
    // La pestaña activa crece levemente: jerarquía por tamaño, no solo por
    // color. Con el dedo arrastrando se agranda también la que lleva el gesto.
    val emphasisScale by animateFloatAsState(
        targetValue = if ((selected || dragging) && !reduceMotion) 1.12f else 1f,
        animationSpec = Motion.bouncy(reduceMotion),
        label = "dockEmphasis",
    )
    // La etiqueta no solo aparece: entra con un paso corto desde el ícono.
    val labelDx by animateFloatAsState(
        targetValue = if (selected) 0f else -8f,
        animationSpec = Motion.spatial(reduceMotion),
        label = "dockLabelDx",
    )
    val spec = Motion.fade<Color>(reduceMotion, MotionDuration.Medium)
    val container by animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else Color.Transparent,
        animationSpec = spec,
        label = "dockContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        animationSpec = spec,
        label = "dockContent",
    )
    Surface(
        selected = selected,
        onClick = onClick,
        shape = CircleShape,
        color = container,
        contentColor = contentColor,
        interactionSource = interactionSource,
        modifier = Modifier
            // La escala se lee en la fase de dibujo, no al armar el modificador.
            .graphicsLayer {
                scaleX = pressScale * emphasisScale
                scaleY = pressScale * emphasisScale
            }
            .onGloballyPositioned { onPositioned(it.boundsInRoot()) }
            .semantics { role = Role.Tab },
    ) {
        Row(
            modifier = Modifier
                .height(48.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Relleno solo en la pestaña activa; outlined en el resto.
            Crossfade(
                targetState = selected,
                animationSpec = Motion.fade(reduceMotion, MotionDuration.Fast),
                label = "dockIcon",
            ) { isSelected ->
                Icon(
                    imageVector = if (isSelected) item.selectedIcon else item.icon,
                    // Con la etiqueta a la vista, TalkBack ya la lee del texto.
                    contentDescription = if (isSelected) null else item.label,
                    modifier = Modifier.size(22.dp),
                )
            }
            AnimatedVisibility(
                visible = selected,
                enter = fadeIn(Motion.fade(reduceMotion, MotionDuration.Fast)) +
                    expandHorizontally(
                        animationSpec = Motion.spatial(reduceMotion),
                        expandFrom = Alignment.Start,
                    ),
                exit = fadeOut(Motion.fade(reduceMotion, MotionDuration.Fast)) +
                    shrinkHorizontally(
                        animationSpec = Motion.spatial(reduceMotion),
                        shrinkTowards = Alignment.Start,
                    ),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer {
                            translationX = labelDx.dp.toPx()
                        },
                    )
                }
            }
        }
    }
}
