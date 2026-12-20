package com.dannx.walls.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dannx.walls.R
import com.dannx.walls.data.WallpaperColor
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion
import com.dannx.walls.ui.theme.MotionDuration
import kotlinx.coroutines.delay

private val TrayEdgeFade = 10.dp
private val TrayContentPadding = 10.dp

/**
 * Bandeja de filtros por color bajo el buscador. Agrupa la paleta y el chip
 * de colores parecidos en una sola pieza tonal: al elegir un color, el
 * contenedor se tiñe suavemente, el círculo se convierte en una píldora con
 * el nombre y el check, y el pie muestra las opciones relacionadas.
 *
 * La fila se desvanece en los bordes cuando queda contenido por recorrer y
 * lleva el color activo a la vista para que su nombre no quede cortado.
 * Tocar el color activo lo deselecciona; el filtro sigue viviendo en la
 * pantalla para combinarse con la búsqueda y las categorías.
 */
@Composable
fun ColorFilterTray(
    selected: WallpaperColor?,
    similarColors: Boolean,
    classifyingColors: Boolean,
    onSelect: (WallpaperColor) -> Unit,
    onSimilarChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val trayShape = MaterialTheme.shapes.large
    val trayBase = MaterialTheme.colorScheme.surfaceContainer
    val selectedSwatch = selected?.let(::swatchFor)
    val trayColor by animateColorAsState(
        targetValue = if (selectedSwatch != null) {
            lerp(trayBase, selectedSwatch.base, 0.09f)
        } else {
            trayBase
        },
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
        label = "colorTraySurface",
    )
    val listState = rememberLazyListState()
    val selectedIndex = selected?.let { WallpaperColor.entries.indexOf(it) } ?: -1
    // La píldora activa crece hacia la derecha: se ancla su inicio a la
    // izquierda para que el nombre se vea. Se repite tras la expansión porque
    // los últimos colores solo pueden alinearse contra el final de la fila.
    LaunchedEffect(selected) {
        if (selectedIndex < 0) return@LaunchedEffect
        if (reduceMotion) {
            listState.scrollToItem(selectedIndex)
            withFrameNanos { }
            listState.scrollToItem(selectedIndex)
        } else {
            listState.animateScrollToItem(selectedIndex)
            delay(MotionDuration.ExtraSlow.toLong())
            listState.animateScrollToItem(selectedIndex)
        }
    }
    val leftFade by animateFloatAsState(
        targetValue = if (listState.canScrollBackward) 1f else 0f,
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Fast),
        label = "colorTrayLeftFade",
    )
    val rightFade by animateFloatAsState(
        targetValue = if (listState.canScrollForward) 1f else 0f,
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Fast),
        label = "colorTrayRightFade",
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(trayColor, trayShape)
            .clip(trayShape)
            .padding(top = 4.dp, bottom = 4.dp),
    ) {
        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val fade = TrayEdgeFade.toPx()
                    if (leftFade > 0f) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.Black),
                                startX = 0f,
                                endX = fade,
                            ),
                            size = Size(fade, size.height),
                            alpha = leftFade,
                            blendMode = BlendMode.DstIn,
                        )
                    }
                    if (rightFade > 0f) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                startX = size.width - fade,
                                endX = size.width,
                            ),
                            topLeft = Offset(size.width - fade, 0f),
                            size = Size(fade, size.height),
                            alpha = rightFade,
                            blendMode = BlendMode.DstIn,
                        )
                    }
                },
            contentPadding = PaddingValues(horizontal = TrayContentPadding),
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(WallpaperColor.entries, key = { "color-filter-${it.key}" }) { color ->
                ColorSwatchItem(
                    color = color,
                    selected = selected == color,
                    onSelect = { onSelect(color) },
                )
            }
        }
        AnimatedVisibility(
            visible = selected != null,
            enter = expandVertically(
                animationSpec = Motion.spatial(reduceMotion),
            ) + fadeIn(Motion.fade(reduceMotion, MotionDuration.Fast)),
            exit = shrinkVertically(
                animationSpec = Motion.spatial(reduceMotion),
            ) + fadeOut(Motion.fade(reduceMotion, MotionDuration.Fast)),
        ) {
            ColorFilterFooter(
                accent = selectedSwatch?.base,
                similarColors = similarColors,
                classifyingColors = classifyingColors,
                onSimilarChange = onSimilarChange,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorFilterFooter(
    accent: Color?,
    similarColors: Boolean,
    classifyingColors: Boolean,
    onSimilarChange: (Boolean) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val neutral = MaterialTheme.colorScheme.surfaceContainerHighest
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = if (accent != null) lerp(neutral, accent, 0.18f) else neutral,
        selectedLabelColor = MaterialTheme.colorScheme.onSurface,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onSurface,
    )
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = TrayContentPadding, end = TrayContentPadding, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ExpressiveFilterChip(
            selected = similarColors,
            onClick = { onSimilarChange(!similarColors) },
            colors = chipColors,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.BlurOn,
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                )
            },
            label = { Text(stringResource(R.string.home_color_similar)) },
        )
        AnimatedVisibility(
            visible = classifyingColors,
            enter = fadeIn(Motion.fade(reduceMotion, MotionDuration.Fast)),
            exit = fadeOut(Motion.fade(reduceMotion, MotionDuration.Fast)),
        ) {
            Row(
                modifier = Modifier.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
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

@Composable
private fun ColorSwatchItem(
    color: WallpaperColor,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val haptics = LocalHapticFeedback.current
    val swatch = swatchFor(color)
    val label = stringResource(labelFor(color))
    val description = stringResource(R.string.home_color_filter_description, label)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.94f else 1f,
        animationSpec = Motion.press(reduceMotion),
        label = "colorSwatchPress",
    )
    val colorScheme = MaterialTheme.colorScheme
    // La píldora activa hereda un tinte del color elegido y un borde neutro
    // que la separa de la bandeja; el resto queda transparente para que el
    // círculo respire.
    val container by animateColorAsState(
        targetValue = if (selected) {
            lerp(colorScheme.surfaceContainerHighest, swatch.base, 0.22f)
        } else {
            Color.Transparent
        },
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
        label = "colorSwatchContainer",
    )
    val pillBorder by animateColorAsState(
        targetValue = if (selected) {
            colorScheme.outline.copy(alpha = 0.42f)
        } else {
            Color.Transparent
        },
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
        label = "colorSwatchBorder",
    )
    val swatchSize by animateDpAsState(
        targetValue = if (selected) 28.dp else 36.dp,
        animationSpec = Motion.spatial(reduceMotion),
        label = "colorSwatchSize",
    )
    val endPadding by animateDpAsState(
        targetValue = if (selected) 14.dp else 6.dp,
        animationSpec = Motion.spatial(reduceMotion),
        label = "colorSwatchEndPadding",
    )
    // El objetivo táctil mide 48 dp; el círculo visible es más chico y, al
    // seleccionarse, se encoge dentro de una píldora de 40 dp de alto.
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                interactionSource = interactionSource,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelect()
                },
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .height(40.dp)
                .clip(CircleShape)
                .background(container)
                .border(1.dp, pillBorder, CircleShape)
                .padding(start = 6.dp, end = endPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(swatchSize)
                    .clip(CircleShape)
                    .drawWithCache {
                        val brush = Brush.radialGradient(
                            colors = listOf(
                                lerp(swatch.base, swatch.light, 0.9f),
                                swatch.base,
                                lerp(swatch.base, swatch.dark, 0.55f),
                            ),
                            center = Offset(size.width * 0.34f, size.height * 0.28f),
                            radius = size.minDimension * 1.18f,
                        )
                        onDrawBehind { drawCircle(brush = brush) }
                    }
                    .border(1.dp, swatchBorder(color, colorScheme), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                SwatchCheck(
                    visible = selected,
                    tint = checkTintFor(color),
                    reduceMotion = reduceMotion,
                )
            }
            AnimatedVisibility(
                visible = selected,
                enter = expandHorizontally(
                    animationSpec = Motion.spatial(reduceMotion),
                    expandFrom = Alignment.Start,
                ) + fadeIn(Motion.fade(reduceMotion, MotionDuration.Fast)),
                exit = shrinkHorizontally(
                    animationSpec = Motion.spatial(reduceMotion),
                    shrinkTowards = Alignment.Start,
                ) + fadeOut(Motion.fade(reduceMotion, MotionDuration.Fast)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        // El nombre ya viaja en la descripción accesible.
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
            }
        }
    }
}

@Composable
private fun SwatchCheck(
    visible: Boolean,
    tint: Color,
    reduceMotion: Boolean,
) {
    AnimatedVisibility(
        visible = visible,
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
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
    }
}

private fun labelFor(color: WallpaperColor): Int = when (color) {
    WallpaperColor.RED -> R.string.home_color_filter_red
    WallpaperColor.ORANGE -> R.string.home_color_filter_orange
    WallpaperColor.YELLOW -> R.string.home_color_filter_yellow
    WallpaperColor.GREEN -> R.string.home_color_filter_green
    WallpaperColor.BLUE -> R.string.home_color_filter_blue
    WallpaperColor.PURPLE -> R.string.home_color_filter_purple
    WallpaperColor.PINK -> R.string.home_color_filter_pink
    WallpaperColor.BLACK -> R.string.home_color_filter_black
    WallpaperColor.GRAY -> R.string.home_color_filter_gray
}

private data class SwatchGradient(
    val light: Color,
    val base: Color,
    val dark: Color,
)

private fun swatchFor(color: WallpaperColor): SwatchGradient = when (color) {
    WallpaperColor.RED -> SwatchGradient(
        light = Color(0xFFFF8A80),
        base = Color(0xFFE53935),
        dark = Color(0xFFB71C1C),
    )
    WallpaperColor.ORANGE -> SwatchGradient(
        light = Color(0xFFFFB74D),
        base = Color(0xFFFB8C00),
        dark = Color(0xFFE65100),
    )
    WallpaperColor.YELLOW -> SwatchGradient(
        light = Color(0xFFFFF176),
        base = Color(0xFFFDD835),
        dark = Color(0xFFF9A825),
    )
    WallpaperColor.GREEN -> SwatchGradient(
        light = Color(0xFF81C784),
        base = Color(0xFF43A047),
        dark = Color(0xFF2E7D32),
    )
    WallpaperColor.BLUE -> SwatchGradient(
        light = Color(0xFF64B5F6),
        base = Color(0xFF1E88E5),
        dark = Color(0xFF1565C0),
    )
    WallpaperColor.PURPLE -> SwatchGradient(
        light = Color(0xFFBA68C8),
        base = Color(0xFF8E24AA),
        dark = Color(0xFF6A1B9A),
    )
    WallpaperColor.PINK -> SwatchGradient(
        light = Color(0xFFF48FB1),
        base = Color(0xFFEC407A),
        dark = Color(0xFFC2185B),
    )
    WallpaperColor.BLACK -> SwatchGradient(
        light = Color(0xFF5A5A5F),
        base = Color(0xFF1C1C1F),
        dark = Color(0xFF000000),
    )
    WallpaperColor.GRAY -> SwatchGradient(
        light = Color(0xFFFFFFFF),
        base = Color(0xFFC7C7CE),
        dark = Color(0xFF9A9AA1),
    )
}

private fun swatchBorder(color: WallpaperColor, scheme: ColorScheme): Color =
    if (color == WallpaperColor.BLACK) {
        // En oscuro el negro necesita un aro claro; en claro, uno sutil.
        scheme.onSurface.copy(alpha = 0.28f)
    } else {
        scheme.outlineVariant.copy(alpha = 0.85f)
    }

/**
 * El check busca contraste real sobre el degradado del círculo (mínimo 3:1):
 * oscuro sobre los tonos luminosos y blanco solo en morado y negro.
 */
private fun checkTintFor(color: WallpaperColor): Color = when (color) {
    WallpaperColor.PURPLE,
    WallpaperColor.BLACK -> Color.White
    else -> Color(0xFF1B1B1F)
}
