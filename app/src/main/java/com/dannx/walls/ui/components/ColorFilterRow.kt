package com.dannx.walls.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dannx.walls.R
import com.dannx.walls.data.WallpaperColor
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion
import com.dannx.walls.ui.theme.MotionDuration
import com.dannx.walls.ui.theme.StandardEasing

/**
 * Fila de círculos para filtrar el feed por color. Tocar el color activo lo
 * deselecciona; la decisión vive en la pantalla para que el filtro se combine
 * con la búsqueda y las categorías.
 */
@Composable
fun ColorFilterRow(
    selected: WallpaperColor?,
    onSelect: (WallpaperColor) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(end = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(WallpaperColor.entries, key = { "color-filter-${it.key}" }) { color ->
            val label = stringResource(labelFor(color))
            val description = stringResource(R.string.home_color_filter_description, label)
            val isSelected = selected == color
            val reduceMotion = LocalReduceMotion.current
            // El círculo elegido crece con rebote corto al activarse: el
            // filtro activo se lee por tamaño además del borde y el check.
            // La presión le da una respuesta inmediata al dedo (0.92) que
            // compite con el énfasis sin perder la lectura de selección.
            val emphasisScale by animateFloatAsState(
                targetValue = if (isSelected && !reduceMotion) 1.18f else 1f,
                animationSpec = Motion.bouncy(reduceMotion),
                label = "colorFilterEmphasis",
            )
            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            val pressScale by animateFloatAsState(
                targetValue = if (pressed && !reduceMotion) 0.9f else 1f,
                animationSpec = Motion.press(reduceMotion),
                label = "colorFilterPress",
            )
            val ringWidth by animateDpAsState(
                targetValue = if (isSelected) 3.dp else 1.dp,
                animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
                label = "colorFilterRingWidth",
            )
            val ringColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
                label = "colorFilterRingColor",
            )
            // El objetivo táctil mide 48 dp, pero el círculo visible es de
            // 38 dp: la escala se aplica solo al círculo, no al objetivo.
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        interactionSource = interactionSource,
                        onClick = { onSelect(color) },
                    )
                    .semantics { contentDescription = description },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = emphasisScale * pressScale
                            scaleY = emphasisScale * pressScale
                        }
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(swatchFor(color))
                        .border(
                            width = ringWidth,
                            color = ringColor,
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedVisibility(
                        visible = isSelected,
                        enter = fadeIn(
                            tween(MotionDuration.Fast, easing = StandardEasing),
                        ) + scaleIn(
                            animationSpec = Motion.bouncy(reduceMotion),
                            initialScale = 0.5f,
                        ) +
                            slideInVertically(
                                animationSpec = Motion.spatial<androidx.compose.ui.unit.IntOffset>(reduceMotion),
                                initialOffsetY = { it / 3 },
                            ),
                        exit = fadeOut(
                            tween(MotionDuration.Fast, easing = StandardEasing),
                        ) + scaleOut(
                            animationSpec = Motion.fade(reduceMotion, MotionDuration.Fast),
                            targetScale = 0.5f,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = checkTintFor(color),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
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

private fun swatchFor(color: WallpaperColor): Color = when (color) {
    WallpaperColor.RED -> Color(0xFFE53935)
    WallpaperColor.ORANGE -> Color(0xFFFB8C00)
    WallpaperColor.YELLOW -> Color(0xFFFDD835)
    WallpaperColor.GREEN -> Color(0xFF43A047)
    WallpaperColor.BLUE -> Color(0xFF1E88E5)
    WallpaperColor.PURPLE -> Color(0xFF8E24AA)
    WallpaperColor.PINK -> Color(0xFFEC407A)
    WallpaperColor.BLACK -> Color(0xFF111111)
    WallpaperColor.GRAY -> Color(0xFFBDBDBD)
}

private fun checkTintFor(color: WallpaperColor): Color = when (color) {
    WallpaperColor.YELLOW, WallpaperColor.GRAY -> Color(0xFF1B1B1B)
    else -> Color.White
}
