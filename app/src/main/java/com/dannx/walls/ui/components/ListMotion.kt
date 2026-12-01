package com.dannx.walls.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.MotionDuration
import com.dannx.walls.ui.theme.StandardEasing

// Se comparten entre todas las tarjetas: no hace falta crear una animación
// nueva por cada ítem que se compone al scrollear.
private val ItemPlacement = spring<IntOffset>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow,
)
private val ItemFadeOut = tween<Float>(
    durationMillis = MotionDuration.Fast,
    easing = StandardEasing,
)

/**
 * Acomodo animado de los ítems de una lista: al filtrar, borrar o reordenar,
 * las tarjetas se deslizan a su nueva posición en vez de saltar.
 *
 * No se anima el fundido de entrada (`fadeInSpec = null`): en una lista que se
 * desplaza, cada tarjeta que entra en composición empezaría un fundido, y eso
 * encadena animaciones durante todo el scroll. La primera carga ya la cubre
 * `StaggeredAppear`; acá solo importa el acomodo.
 *
 * Con "reducir movimiento" devuelve un modificador vacío: la lista se reacomoda
 * al instante, sin desplazamientos.
 */
@Composable
fun LazyItemScope.animateItemMotion(): Modifier =
    if (LocalReduceMotion.current) {
        Modifier
    } else {
        Modifier.animateItem(
            fadeInSpec = null,
            placementSpec = ItemPlacement,
            fadeOutSpec = ItemFadeOut,
        )
    }

/**
 * Variante para grillas (`LazyVerticalGrid`), que usan su propio scope de ítem
 * pero se comportan igual: acomodo animado salvo con reducir movimiento.
 */
@Composable
fun LazyGridItemScope.animateItemMotion(): Modifier =
    if (LocalReduceMotion.current) {
        Modifier
    } else {
        Modifier.animateItem(
            fadeInSpec = null,
            placementSpec = ItemPlacement,
            fadeOutSpec = ItemFadeOut,
        )
    }
