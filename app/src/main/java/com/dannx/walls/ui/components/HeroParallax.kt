package com.dannx.walls.ui.components

/** Holgura de la foto del hero para que su desplazamiento no descubra el fondo. */
internal const val HeroParallaxScale = 1.18f

/**
 * Desplazamiento máximo de la foto del hero, como fracción de su ancho. Al ser
 * proporcional, deja siempre el mismo margen con la holgura de arriba sea cual
 * sea el ancho de la tarjeta.
 */
internal const val HeroParallaxShift = 0.06f

/**
 * Qué tan lejos está una página del centro del carrusel: 0 en reposo y ±1 al
 * llegar al borde. Todavía sin medir devuelve 0, así la foto arranca quieta en
 * vez de saltar al primer frame.
 */
internal fun heroPageOffset(
    pageCenterX: Float,
    carouselCenterX: Float,
    carouselWidth: Float,
): Float {
    if (carouselWidth <= 0f || pageCenterX.isNaN() || carouselCenterX.isNaN()) {
        return 0f
    }
    return ((pageCenterX - carouselCenterX) / (carouselWidth / 2f))
        .coerceIn(-1f, 1f)
}
