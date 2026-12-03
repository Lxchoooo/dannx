package com.dannx.walls.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dannx.walls.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay

// Igual que las specs de `Motion`: se comparten entre corazones y
// recomposiciones en vez de crear un resorte nuevo cada vez.
private val FavoriteSnap = snap<Float>()
private val FavoritePop = spring<Float>(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = Spring.StiffnessLow,
)
private val FavoriteSettle = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMedium,
)

/**
 * Escala del corazón: hace un pop elástico al marcar y vuelve con un resorte
 * más sutil al desmarcar. No anima al entrar a la pantalla ni con reducir
 * movimiento activo.
 *
 * Se entrega como función para que el estado se lea recién en la fase de
 * dibujo, dentro de `graphicsLayer`: devolver el `Float` lo leería en
 * composición y recompondría la tarjeta o el detalle en cada frame del pop.
 */
@Composable
fun rememberFavoriteBounce(isFavorite: Boolean): () -> Float {
    val reduceMotion = LocalReduceMotion.current
    var pop by remember { mutableStateOf(false) }
    var firstValue by remember { mutableStateOf(true) }

    val spec = when {
        reduceMotion -> FavoriteSnap
        isFavorite -> FavoritePop
        else -> FavoriteSettle
    }
    val scale = animateFloatAsState(
        targetValue = if (pop && !reduceMotion) 1.25f else 1f,
        animationSpec = spec,
        label = "favoriteBounce",
    )

    LaunchedEffect(isFavorite) {
        // El primer valor solo se registra: el corazón no late al abrir.
        if (firstValue) {
            firstValue = false
            return@LaunchedEffect
        }
        if (reduceMotion) return@LaunchedEffect
        pop = true
        delay(220)
        pop = false
    }
    return { scale.value }
}
