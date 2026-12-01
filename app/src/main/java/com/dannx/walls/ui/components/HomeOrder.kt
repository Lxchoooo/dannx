package com.dannx.walls.ui.components

import androidx.annotation.StringRes
import com.dannx.walls.R
import com.dannx.walls.data.Wallpaper

/**
 * Orden de la grilla del inicio. No cambia lo que se pide al servidor: trabaja
 * sobre los fondos que ya están cargados para que el orden se sienta inmediato.
 */
internal enum class HomeOrder(@StringRes val labelRes: Int) {
    RECENT(R.string.home_order_recent),
    FEATURED(R.string.home_order_featured),
    RANDOM(R.string.home_order_random),
}

/**
 * Acomoda la lista del feed sin pedir otra página.
 *
 * - [HomeOrder.RECENT] conserva el orden del servidor (`created_at.desc`).
 * - [HomeOrder.FEATURED] pone primero los destacados por su posición y deja el
 *   resto por fecha.
 * - [HomeOrder.RANDOM] mezcla de forma estable con el id y una semilla. Al
 *   llegar una página nueva no se desordena lo que ya se estaba viendo: cada
 *   fondo cae siempre en el mismo lugar para esa semilla.
 */
internal fun orderHomeWallpapers(
    items: List<Wallpaper>,
    order: HomeOrder,
    seed: Int,
): List<Wallpaper> = when (order) {
    HomeOrder.RECENT -> items
    HomeOrder.FEATURED -> items.sortedWith(
        compareByDescending<Wallpaper> { it.featured }
            .thenBy { it.featuredPosition }
            .thenByDescending { it.createdAt },
    )
    HomeOrder.RANDOM -> items.sortedBy { item -> shuffleKey(item.id.hashCode(), seed) }
}

/**
 * Reparte el hash del id con la semilla. Se mezclan los bits para que dos ids
 * parecidos no queden siempre en posiciones vecinas y el resultado se vea
 * realmente aleatorio, no solo distinto del orden reciente.
 */
private fun shuffleKey(hash: Int, seed: Int): Int {
    var value = hash xor seed
    value = value xor (value ushr 16)
    value *= 0x7feb352d
    value = value xor (value ushr 15)
    value *= 0x846ca68b.toInt()
    value = value xor (value ushr 16)
    return value
}
