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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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

/**
 * Bandeja de filtros por color bajo el buscador. Agrupa la paleta y el chip
 * de colores parecidos en una sola pieza tonal: al elegir un color, el
 * contenedor se tiñe suavemente, el círculo se convierte en una píldora con
 * el nombre y el check, y el pie muestra las opciones relacionadas.
 *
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
    val selectedWash = selected?.let(::swatchFor)?.base
    val trayColor by animateColorAsState(
        targetValue = if (selectedWash != null) {
            lerp(trayBase, selectedWash, 0.10f)
        } else {
            trayBase
        },
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
        label = "colorTraySurface",
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(trayColor, trayShape)
            .padding(top = 6.dp, bottom = 4.dp),
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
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
    similarColors: Boolean,
    classifyingColors: Boolean,
    onSimilarChange: (Boolean) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ExpressiveFilterChip(
            selected = similarColors,
            onClick = { onSimilarChange(!similarColors) },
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
    // La píldora activa hereda un tinte del color elegido; el resto queda
    // transparente para que el círculo respire sobre la bandeja.
    val container by animateColorAsState(
        targetValue = if (selected) {
            lerp(MaterialTheme.colorScheme.surfaceContainerHigh, swatch.base, 0.16f)
        } else {
            Color.Transparent
        },
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
        label = "colorSwatchContainer",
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
    // seleccionarse, se encoge dentro de una píldora que conserva ese alto.
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(container)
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
                .padding(start = 6.dp, end = endPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(swatchSize)
                    .clip(CircleShape)
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(swatch.light, swatch.base, swatch.dark),
                        ),
                    )
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f),
                        shape = CircleShape,
                    ),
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
                        color = MaterialTheme.colorScheme.onSurface,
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
        light = Color(0xFF4F4F4F),
        base = Color(0xFF1C1C1F),
        dark = Color(0xFF000000),
    )
    WallpaperColor.GRAY -> SwatchGradient(
        light = Color(0xFFFFFFFF),
        base = Color(0xFFC7C7CE),
        dark = Color(0xFF9A9AA1),
    )
}

private fun checkTintFor(color: WallpaperColor): Color = when (color) {
    WallpaperColor.ORANGE,
    WallpaperColor.YELLOW,
    WallpaperColor.GRAY -> Color(0xFF1B1B1F)
    else -> Color.White
}
