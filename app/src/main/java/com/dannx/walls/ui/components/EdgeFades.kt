package com.dannx.walls.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion
import com.dannx.walls.ui.theme.MotionDuration

/**
 * Desvanece los bordes de una fila horizontal mientras queda contenido por
 * recorrer en ese lado. Necesita una capa fuera de pantalla para que el
 * `DstIn` borre solo el contenido y no el fondo de la pantalla.
 */
@Composable
fun Modifier.edgeFaded(
    listState: LazyListState,
    fadeWidth: Dp = 24.dp,
    label: String = "edgeFade",
): Modifier {
    val reduceMotion = LocalReduceMotion.current
    val leftFade by animateFloatAsState(
        targetValue = if (listState.canScrollBackward) 1f else 0f,
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Fast),
        label = "${label}Left",
    )
    val rightFade by animateFloatAsState(
        targetValue = if (listState.canScrollForward) 1f else 0f,
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Fast),
        label = "${label}Right",
    )
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        // Las brochas se arman una vez por tamaño: esta fila se dibuja en
        // cada frame del scroll y crearlas ahí adentro asignaba shaders
        // por frame.
        .drawWithCache {
            val fade = fadeWidth.toPx()
            val leftBrush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, Color.Black),
                startX = 0f,
                endX = fade,
            )
            val rightBrush = Brush.horizontalGradient(
                colors = listOf(Color.Black, Color.Transparent),
                startX = size.width - fade,
                endX = size.width,
            )
            onDrawWithContent {
                drawContent()
                if (leftFade > 0f) {
                    drawRect(
                        brush = leftBrush,
                        size = Size(fade, size.height),
                        alpha = leftFade,
                        blendMode = BlendMode.DstIn,
                    )
                }
                if (rightFade > 0f) {
                    drawRect(
                        brush = rightBrush,
                        topLeft = Offset(size.width - fade, 0f),
                        size = Size(fade, size.height),
                        alpha = rightFade,
                        blendMode = BlendMode.DstIn,
                    )
                }
            }
        }
}
