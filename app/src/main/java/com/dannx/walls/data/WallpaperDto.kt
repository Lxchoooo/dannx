package com.dannx.walls.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class WallpaperDto(
    val id: String,
    val title: String = "",
    val category: String = "Abstracto",
    @SerialName("storage_path") val storagePath: String = "",
    val author: String = "DannX",
    val width: Int = 0,
    val height: Int = 0,
    val featured: Boolean = false,
    @SerialName("featured_position") val featuredPosition: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
    val tags: List<String> = emptyList(),
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("created_by") val createdBy: String? = null,
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("archived_at") val archivedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("placeholder_color") val placeholderColor: String = "",
    val categories: CategoryRefDto? = null,
)

@Serializable
data class CategoryRefDto(
    val name: String = "",
)

@Serializable
data class SimilarWallpapersPayload(
    @SerialName("p_wallpaper_id") val wallpaperId: String,
    @SerialName("p_limit") val limit: Int,
)

@Serializable
data class AppSettingDto(
    val key: String,
    val value: String = "",
)

@Serializable
data class CategoryDto(
    val id: String,
    val name: String = "",
    val position: Int = 0,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

@Serializable
data class TagCategoryDto(
    val tag: String = "",
    @SerialName("display_tag") val displayTag: String = "",
    @SerialName("category_id") val categoryId: String = "",
    val categories: CategoryRefDto? = null,
)

@Serializable
data class CollectionDto(
    val id: String,
    val name: String = "",
    val description: String = "",
    @SerialName("owner_id") val ownerId: String = "",
    @SerialName("owner_name") val ownerName: String = "",
    @SerialName("is_public") val isPublic: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class CollectionItemDto(
    @SerialName("collection_id") val collectionId: String,
    @SerialName("wallpaper_id") val wallpaperId: String,
    val position: Int = 0,
)

fun WallpaperDto.toWallpaper(baseUrl: String): Wallpaper = Wallpaper(
    id = id,
    title = title.ifBlank { "Sin título" },
    category = categories?.name?.takeIf { it.isNotBlank() }
        ?: category.ifBlank { "Abstracto" },
    imageUrl = publicObjectUrl(baseUrl, storagePath),
    author = author.ifBlank { "DannX" },
    width = width,
    height = height,
    featured = featured,
    featuredPosition = featuredPosition,
    createdAt = createdAt,
    // Una sola lista: antes se asignaba una y se filtraba en otra pasada por
    // cada fila de cada página.
    tags = tags.mapNotNull { tag -> tag.trim().takeIf { it.isNotEmpty() } },
    categoryId = categoryId,
    storagePath = storagePath,
    createdBy = createdBy.orEmpty(),
    updatedAt = updatedAt,
    archivedAt = archivedAt.orEmpty(),
    deletedAt = deletedAt.orEmpty(),
    placeholderColor = normalizePlaceholderColor(placeholderColor),
)

/**
 * Deja un color del servidor en el formato canónico `#rrggbb` o vacío si no
 * es válido. Evita una Regex y una copia intermedia de minúsculas por fila.
 */
private fun normalizePlaceholderColor(value: String): String {
    val trimmed = value.trim()
    if (trimmed.length != 7 || trimmed[0] != '#') return ""
    val out = CharArray(7)
    out[0] = '#'
    for (index in 1..6) {
        val char = trimmed[index]
        out[index] = when (char) {
            in '0'..'9' -> char
            in 'a'..'f' -> char
            in 'A'..'F' -> (char.code + 32).toChar()
            else -> return ""
        }
    }
    return String(out)
}

/**
 * URL pública de un objeto del bucket. Un storage_path con segmentos vacíos,
 * punto, backslash o delimitadores no debe escapar el prefijo público: en
 * ese caso la imagen queda vacía en vez de apuntar a otro objeto.
 */
private fun publicObjectUrl(baseUrl: String, storagePath: String): String {
    if (storagePath.isBlank()) return ""
    val segments = storagePath.split('/')
    for (segment in segments) {
        if (segment.isEmpty() || segment == "." || segment == ".." ||
            segment.any { it == '\\' || it == '?' || it == '#' || it == '%' }
        ) {
            return ""
        }
    }
    val encoded = segments.joinToString("/") { segment ->
        java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
    }
    return "$baseUrl/storage/v1/object/public/wallpapers/$encoded"
}

fun List<AppSettingDto>.toAppSettings(): AppSettings {
    val values = associate { it.key to it.value }
    return AppSettings(
        tagline = values[AppSettingsKeyTagline].orEmpty(),
        bannerText = values[AppSettingsKeyBannerText].orEmpty(),
        bannerEnabled = values[AppSettingsKeyBannerEnabled].toBoolean(),
    )
}

const val AppSettingsKeyTagline = "home_tagline"
const val AppSettingsKeyBannerText = "home_banner_text"
const val AppSettingsKeyBannerEnabled = "home_banner_enabled"

fun CategoryDto.toCategory(): WallpaperCategory = WallpaperCategory(
    id = id,
    name = name.ifBlank { "Sin categoría" },
    position = position,
)

fun TagCategoryDto.toTagCategory(): TagCategory = TagCategory(
    tag = tag,
    displayTag = displayTag.ifBlank { tag },
    categoryId = categoryId,
    categoryName = categories?.name.orEmpty(),
)

fun CollectionDto.toCollection(items: List<CollectionItemDto>): WallpaperCollection =
    WallpaperCollection(
        id = id,
        name = name.ifBlank { "Sin título" },
        description = description,
        ownerId = ownerId,
        ownerName = ownerName.ifBlank { "DannX" },
        isPublic = isPublic,
        createdAt = createdAt,
        wallpaperIds = items
            .sortedBy { it.position }
            .map { it.wallpaperId },
    )
