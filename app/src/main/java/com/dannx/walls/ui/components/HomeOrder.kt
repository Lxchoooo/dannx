package com.dannx.walls.ui.components

import androidx.annotation.StringRes
import com.dannx.walls.R
import com.dannx.walls.data.Wallpaper
import java.util.Locale

/**
 * Orden de la grilla del inicio. No cambia lo que se pide al servidor: trabaja
 * sobre los fondos que ya están cargados para que el orden se sienta inmediato.
 *
 * “Destacados” no aparece acá a propósito: ya vive como chip de filtro en la
 * fila de categorías, así que repetirlo como orden confundía dos acciones
 * distintas. En su lugar está el orden alfabético, que sí suma.
 */
internal enum class HomeOrder(@StringRes val labelRes: Int) {
    RECENT(R.string.home_order_recent),
    TITLE(R.string.favorites_sort_name),
    RANDOM(R.string.home_order_random),
}

/**
 * Acomoda la lista del feed sin pedir otra página.
 *
 * - [HomeOrder.RECENT] conserva el orden del servidor (`created_at.desc`).
 * - [HomeOrder.TITLE] ordena por título con las reglas del idioma del sistema.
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
    // Se calcula la clave una vez por fondo: el comparador solo compara
    // strings ya listos en vez de repetir `lowercase` en cada comparación.
    HomeOrder.TITLE -> items
        .map { it to it.title.lowercase(Locale.ROOT) }
        .sortedBy { it.second }
        .map { it.first }

    // Igual que TITLE: la clave aleatoria se calcula una vez por fondo. Con
    // `sortedBy` directo el comparador llamaba a `shuffleKey` en cada
    // comparación, así que mezclar N fondos pagaba N log N mezclas de bits.
    HomeOrder.RANDOM -> items
        .map { item -> shuffleKey(item.id.hashCode(), seed) to item }
        .sortedBy { it.first }
        .map { it.second }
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
