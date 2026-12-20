package com.dannx.walls.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dannx.walls.R
import com.dannx.walls.ui.theme.EmphasizedEasing
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.MotionDuration

/**
 * Marcador de carga liviano: bloques que simulan la grilla y una banda de luz
 * que los recorre. Con modo lite o "reducir movimiento" queda estático, sin
 * animación, para no gastar CPU en equipos lentos.
 */
@Composable
fun FeedSkeleton(modifier: Modifier = Modifier) {
    val reduceMotion = LocalReduceMotion.current
    val base = MaterialTheme.colorScheme.surfaceVariant
    // Se entrega como función para leer el estado recién en la fase de dibujo:
    // así el esqueleto no se recompone en cada frame.
    val sweep: (() -> Float)? = if (reduceMotion) {
        null
    } else {
        val transition = rememberInfiniteTransition(label = "feedSkeleton")
        val value = transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1350, easing = LinearEasing),
            ),
            label = "feedSkeletonSweep",
        )
        val provider: () -> Float = { value.value }
        provider
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SkeletonHeights.forEach { (left, right) ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SkeletonBlock(
                    modifier = Modifier
                        .weight(1f)
                        .height(left),
                    base = base,
                    sweep = sweep,
                )
                SkeletonBlock(
                    modifier = Modifier
                        .weight(1f)
                        .height(right),
                    base = base,
                    sweep = sweep,
                )
            }
        }
    }
}

// Alturas desparejas para que el esqueleto se parezca a la grilla real.
// Viven fuera de la composición: antes se armaba la lista en cada pasada.
private val SkeletonHeights = listOf(
    230.dp to 190.dp,
    200.dp to 240.dp,
    220.dp to 200.dp,
)

// La forma es la misma para todos los bloques: una sola instancia compartida.
private val SkeletonShape = RoundedCornerShape(22.dp)

/**
 * Un bloque del esqueleto. La banda de luz se dibuja con un degradado
 * transparente → claro → transparente que se corre de izquierda a derecha y
 * se reinicia fuera de los bordes, por eso no se ve el salto.
 */
@Composable
private fun SkeletonBlock(
    modifier: Modifier,
    base: Color,
    sweep: (() -> Float)?,
) {
    val highlight = if (base.luminance() > 0.5f) {
        Color.White.copy(alpha = 0.55f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }
    // La banda se redibuja en cada frame; la paleta del degradado no cambia.
    // Se guarda una vez para no crear una lista nueva por bloque y por frame.
    val shimmerColors = remember(highlight) {
        listOf(Color.Transparent, highlight, Color.Transparent)
    }
    val shimmer = sweep?.let { progressOf ->
        Modifier.drawWithCache {
            val band = size.width * 0.9f
            val travel = size.width + band * 2f
            // El degradado se crea una vez por tamaño y cada frame solo se
            // traslada el lienzo: antes se armaba un pincel y su shader nuevo
            // por bloque y por frame mientras duraba el esqueleto.
            val brush = Brush.linearGradient(
                colors = shimmerColors,
                start = Offset.Zero,
                end = Offset(band * 2f, 0f),
            )
            onDrawBehind {
                val shift = -2f * band + progressOf() * travel
                translate(left = shift) {
                    drawRect(brush = brush)
                }
            }
        }
    } ?: Modifier
    Box(
        modifier = modifier
            .clip(SkeletonShape)
            .background(base)
            .then(shimmer),
    )
}

/**
 * Estado vacío con texto útil.
 */
@Composable
fun EmptyState(
    title: String,
    message: String?,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.Wallpaper,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyStateStage(index = 0) {
            ExpressiveIconBadge(
                icon = icon,
                size = 64.dp,
                iconSize = 30.dp,
                idleBreathing = true,
            )
        }
        EmptyStateStage(index = 1) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
            }
        }
        if (message != null) {
            EmptyStateStage(index = 2) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        if (actionLabel != null && onAction != null) {
            EmptyStateStage(index = 3) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onAction) {
                        Text(actionLabel)
                    }
                }
            }
        }
    }
}

/**
 * Entrada escalonada de las partes de un estado vacío: aparecen de arriba
 * abajo con un desplazamiento corto. Con "reducir movimiento" se muestran de
 * una, ya en su posición final.
 */
@Composable
private fun EmptyStateStage(
    index: Int,
    content: @Composable () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    if (reduceMotion) {
        content()
        return
    }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(
            durationMillis = MotionDuration.Slow,
            delayMillis = index * 55,
            easing = EmphasizedEasing,
        ),
        label = "emptyStateStage",
    )
    Box(
        modifier = Modifier.graphicsLayer {
            alpha = progress
            translationY = (1f - progress) * 16.dp.toPx()
        },
    ) {
        content()
    }
}

/**
 * Estado de error con botón de reintento.
 */
@Composable
fun ErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyStateStage(index = 0) {
            ExpressiveIconBadge(
                icon = Icons.Rounded.CloudOff,
                size = 64.dp,
                iconSize = 30.dp,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
        EmptyStateStage(index = 1) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.state_error_title),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
            }
        }
        EmptyStateStage(index = 2) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        EmptyStateStage(index = 3) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(16.dp))
                Button(onClick = onRetry) {
                    Text(stringResource(R.string.state_retry))
                }
            }
        }
    }
}

/**
 * Aviso discreto de que se está mostrando contenido guardado. La nube
 * respira despacio (una opacidad suave que va y vuelve): el aviso se siente
 * vivo sin distraer. Con movimiento reducido queda quieta.
 */
@Composable
fun OfflineBanner(modifier: Modifier = Modifier) {
    val reduceMotion = LocalReduceMotion.current
    // Se lee dentro de graphicsLayer: la respiración no recompone la fila en
    // cada frame, solo redibuja el ícono.
    val cloudAlpha = if (reduceMotion) {
        null
    } else {
        rememberInfiniteTransition(label = "offlineBanner").animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "offlineCloudBreath",
        )
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.CloudOff,
            contentDescription = null,
            modifier = Modifier
                .size(16.dp)
                .graphicsLayer { alpha = cloudAlpha?.value ?: 1f },
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = stringResource(R.string.state_offline),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
