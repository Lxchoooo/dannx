package com.dannx.walls.ui.screens

import com.dannx.walls.data.Wallpaper
import java.util.Locale

internal fun filterStudioWalls(
    walls: List<Wallpaper>,
    showArchived: Boolean,
    categoryId: String?,
    featuredOnly: Boolean,
    query: String,
    sort: StudioWallSort,
    categoryName: (Wallpaper) -> String,
): List<Wallpaper> {
    val term = query.trim()
    // `isBlank` se resuelve una vez por consulta, no una vez por fondo.
    val hasQuery = term.isNotBlank()
    // Una sola pasada: cuatro `filter` encadenados creaban tres listas
    // intermedias por cada tecla del buscador del Estudio.
    val filtered = walls.filter { wallpaper ->
        wallpaper.isArchived == showArchived &&
            (categoryId == null || wallpaper.categoryId == categoryId) &&
            (!featuredOnly || wallpaper.featured) &&
            (!hasQuery ||
                wallpaper.title.contains(term, ignoreCase = true) ||
                wallpaper.tags.any { tag -> tag.contains(term, ignoreCase = true) })
    }
    // Antes cada comparación del orden volvía a pasar título y categoría a
    // minúsculas (O(n log n) asignaciones por tecla). Ahora se calcula cada
    // clave una sola vez y el comparador solo compara strings ya listos. Lo
    // mismo vale para la fecha: el selector de `sortedByDescending` se evalúa
    // en cada comparación, no una vez por fondo.
    return when (sort) {
        StudioWallSort.TITLE -> filtered
            .map { it to it.title.lowercase(Locale.ROOT) }
            .sortedBy { it.second }
            .map { it.first }

        StudioWallSort.CATEGORY -> filtered
            .map {
                Triple(
                    it,
                    categoryName(it).lowercase(Locale.ROOT),
                    it.title.lowercase(Locale.ROOT),
                )
            }
            .sortedWith(
                compareBy<Triple<Wallpaper, String, String>> { it.second }
                    .thenBy { it.third },
            )
            .map { it.first }

        StudioWallSort.RECENT -> filtered
            .map { it to it.createdAt.ifBlank { it.id } }
            .sortedByDescending { it.second }
            .map { it.first }
    }
}
