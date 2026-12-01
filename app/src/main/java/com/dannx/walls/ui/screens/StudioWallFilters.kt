package com.dannx.walls.ui.screens

import com.dannx.walls.data.Wallpaper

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
    return walls
        .filter { it.isArchived == showArchived }
        .filter { categoryId == null || it.categoryId == categoryId }
        .filter { !featuredOnly || it.featured }
        .filter { wallpaper ->
            term.isBlank() ||
                wallpaper.title.contains(term, ignoreCase = true) ||
                wallpaper.tags.any { tag -> tag.contains(term, ignoreCase = true) }
        }
        .let { filtered ->
            when (sort) {
                StudioWallSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
                StudioWallSort.CATEGORY -> filtered.sortedWith(
                    compareBy<Wallpaper> { categoryName(it).lowercase() }
                        .thenBy { it.title.lowercase() },
                )
                StudioWallSort.RECENT -> filtered.sortedByDescending {
                    it.createdAt.ifBlank { it.id }
                }
            }
        }
}
