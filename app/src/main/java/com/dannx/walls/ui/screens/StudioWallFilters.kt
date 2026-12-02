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
    val filtered = walls
        .filter { it.isArchived == showArchived }
        .filter { categoryId == null || it.categoryId == categoryId }
        .filter { !featuredOnly || it.featured }
        .filter { wallpaper ->
            term.isBlank() ||
                wallpaper.title.contains(term, ignoreCase = true) ||
                wallpaper.tags.any { tag -> tag.contains(term, ignoreCase = true) }
        }
    // Antes cada comparación del orden volvía a pasar título y categoría a
    // minúsculas (O(n log n) asignaciones por tecla). Ahora se calcula cada
    // clave una sola vez y el comparador solo compara strings ya listos.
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

        StudioWallSort.RECENT -> filtered.sortedByDescending {
            it.createdAt.ifBlank { it.id }
        }
    }
}
