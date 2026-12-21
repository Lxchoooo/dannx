package com.dannx.walls.data

import androidx.compose.runtime.Immutable
import java.text.Normalizer
import java.util.Locale
import kotlinx.serialization.Serializable

/** Valor interno del chip “Todos”. No se muestra tal cual en la interfaz. */
const val CategoryAll = "__all__"

/** Valor interno del chip “Destacados”. No se muestra tal cual en la interfaz. */
const val CategoryFeatured = "__featured__"

/** Tamaño de miniatura del feed: coincide con el decode de `WallpaperCard`. */
const val WallpaperThumbWidth = 540
const val WallpaperThumbHeight = 960

/** Variantes WebP que la app genera y sube junto al original. */
const val WallpaperThumbFolder = "thumbs"
const val WallpaperDisplayFolder = "display"
const val WallpaperVariantExtension = "webp"

/**
 * Ruta del objeto de una variante a partir del `storage_path` original:
 * `uuid.jpg` -> `thumbs/uuid.webp`. Conserva las subcarpetas del original.
 * Devuelve `null` si la ruta no sirve para derivar una variante.
 */
fun wallpaperVariantObjectName(storagePath: String, folder: String): String? {
    val path = storagePath.trim().substringBefore('?').substringBefore('#')
    if (path.isBlank() || folder.isBlank()) return null
    if (path.split('/').any { it.isEmpty() || it == "." || it == ".." }) return null
    val slash = path.lastIndexOf('/')
    val dot = path.lastIndexOf('.')
    val withoutExtension = if (dot > slash) path.substring(0, dot) else path
    if (withoutExtension.isBlank() || withoutExtension.endsWith('/')) return null
    return "$folder/$withoutExtension.$WallpaperVariantExtension"
}

/**
 * URL pública de la variante derivada de la URL pública del original. Es la
 * misma convención que usa la subida; para demo, locales u otros hosts
 * devuelve `null` y el caller cae al original sin romper nada.
 */
fun wallpaperVariantUrl(imageUrl: String, folder: String): String? {
    val marker = "/storage/v1/object/public/wallpapers/"
    val index = imageUrl.indexOf(marker)
    if (index < 0) return null
    val base = imageUrl.substring(0, index)
    val path = imageUrl.substring(index + marker.length).substringBefore('?')
    val variant = wallpaperVariantObjectName(path, folder) ?: return null
    return "$base$marker$variant"
}

@Immutable
data class Wallpaper(
    val id: String,
    val title: String,
    val category: String,
    val imageUrl: String,
    val thumbUrl: String = "",
    val author: String = "DannX",
    val width: Int = 0,
    val height: Int = 0,
    val featured: Boolean = false,
    val featuredPosition: Int = 0,
    val createdAt: String = "",
    val tags: List<String> = emptyList(),
    val categoryId: String? = null,
    val storagePath: String = "",
    val createdBy: String = "",
    val updatedAt: String = "",
    val archivedAt: String = "",
    val deletedAt: String = "",
    val placeholderColor: String = "",
) {
    /**
     * Miniatura derivada de la variante `thumbs/` que sube la app. Si no hay
     * URL de producción (demo, local) o no se puede derivar, usa `thumbUrl` y
     * por último el original.
     */
    val thumbnailUrl: String = thumbUrl.ifBlank {
        wallpaperVariantUrl(imageUrl, WallpaperThumbFolder) ?: imageUrl
    }

    /**
     * Variante de pantalla para hero/detalle. El original queda reservado para
     * aplicar/descargar y para el editor.
     */
    val displayUrl: String = wallpaperVariantUrl(imageUrl, WallpaperDisplayFolder) ?: imageUrl

    val isArchived: Boolean
        get() = archivedAt.isNotBlank()

    val isDeleted: Boolean
        get() = deletedAt.isNotBlank()

    /**
     * Texto ya normalizado para las búsquedas locales. Se calcula una sola vez
     * por fondo: escribir en el buscador vuelve a filtrar toda la lista en cada
     * tecla y normalizar título, categoría, autor y etiquetas es lo más caro.
     */
    internal val searchBlob: String by lazy {
        buildString {
            // Separar los campos con NUL conserva el comportamiento anterior
            // (la consulta nunca cruza de un campo a otro), cosa que un espacio
            // no garantiza.
            append(normalizeSearch(title))
            append('\u0000')
            append(normalizeSearch(category))
            append('\u0000')
            append(normalizeSearch(author))
            tags.forEach { tag ->
                append('\u0000')
                append(normalizeSearch(tag))
            }
        }
    }

    /** Etiquetas ya separadas (los valores compuestos se abren una sola vez). */
    internal val allTagValues: List<String> by lazy { allTags(tags) }

    /** Etiquetas separadas y en minúsculas, listas para comparar filtros. */
    internal val lowerTags: List<String> by lazy {
        allTagValues.map { it.lowercase(Locale.ROOT) }
    }

    /** Categoría normalizada, para comparar filtros sin `equals(ignoreCase)`. */
    internal val lowerCategory: String by lazy {
        category.trim().lowercase(Locale.ROOT)
    }

    /**
     * Autor ya normalizado para las sugerencias de búsqueda. El estado se
     * copia en cada tecla, pero los fondos son los mismos objetos: gracias a
     * este cache, escribir no vuelve a aplicar NFD a todos los autores.
     */
    internal val searchAuthor: String by lazy { normalizeSearch(author) }
}

@Immutable
data class WallpaperCategory(
    val id: String,
    val name: String,
    val position: Int = 0,
)

/**
 * Regla guardada entre una etiqueta y una categoría. `tag` va en minúsculas y
 * sin almohadilla; `displayTag` conserva el texto tal como se escribió.
 */
@Immutable
data class TagCategory(
    val tag: String,
    val displayTag: String,
    val categoryId: String,
    val categoryName: String = "",
)

/**
 * Contenido editable de la portada. Si un texto queda vacío, la app usa el
 * valor localizado de siempre.
 */
@Immutable
data class AppSettings(
    val tagline: String = "",
    val bannerText: String = "",
    val bannerEnabled: Boolean = false,
) {
    fun normalized(): AppSettings {
        val cleanBanner = bannerText.trim().take(240)
        return copy(
            tagline = tagline.trim().take(120),
            bannerText = cleanBanner,
            bannerEnabled = bannerEnabled && cleanBanner.isNotBlank(),
        )
    }
}

@Immutable
data class AdminSession(
    val email: String,
    val token: String,
    val userId: String = "",
)

@Immutable
@Serializable
data class WallpaperCollection(
    val id: String,
    val name: String,
    val description: String = "",
    val ownerId: String = "",
    val ownerName: String = "DannX",
    val isPublic: Boolean = false,
    val createdAt: String = "",
    val wallpaperIds: List<String> = emptyList(),
)

/** Dueño reservado para las colecciones que solo viven en el teléfono. */
const val LOCAL_COLLECTION_OWNER = "local"
const val LOCAL_COLLECTION_PREFIX = "local-"

/** Una colección local no depende de la cuenta ni del servidor. */
val WallpaperCollection.isLocal: Boolean
    get() = ownerId == LOCAL_COLLECTION_OWNER || id.startsWith(LOCAL_COLLECTION_PREFIX)

val DefaultCategories = listOf(
    "Naturaleza",
    "Abstracto",
    "Minimalista",
    "Ciudad",
    "Espacio",
    "Texturas",
)

private val accents = "\\p{M}+".toRegex()

internal fun normalizeSearch(value: String): String {
    val lower = value.trim().lowercase(Locale.ROOT)
    // La mayoría de títulos, autores y etiquetas son ASCII. NFD + regex solo
    // cuando hace falta: en el caso común esto corre al construir la caché de
    // cada fondo y al teclear en el buscador.
    if (lower.all { it.code < 0x80 }) return lower
    return Normalizer.normalize(lower, Normalizer.Form.NFD).replace(accents, "")
}

private val adjacentHashtags = Regex("\\s+(?=#)")

/**
 * Separa un valor guardado que junta varios hashtags ("#playa #sol") en
 * etiquetas individuales. No corta nombres con espacios que no son hashtags.
 */
fun splitTagValue(value: String): List<String> {
    val cleaned = value.trim().trimStart('#').trim()
    if (cleaned.isEmpty()) return emptyList()
    // El caso común es un solo hashtag. Sin otro '#' no hay nada que separar,
    // así que se evita el regex (esto corre por cada etiqueta de cada fondo).
    if (cleaned.indexOf('#') < 0) return listOf(cleaned)
    return value.split(adjacentHashtags)
        .map { it.trim().trimStart('#').trim() }
        .filter { it.isNotEmpty() }
}

/** Todas las etiquetas de un fondo, con los valores compuestos ya separados. */
fun allTags(tags: List<String>): List<String> =
    tags.flatMap(::splitTagValue)
        .distinctBy { it.lowercase(Locale.ROOT) }

fun parseTags(value: String): List<String> =
    value.split(',', ';', '\n')
        .flatMap(::splitTagValue)
        .distinctBy { it.lowercase(Locale.ROOT) }
        .take(12)

private val nextHashtag = Regex("\\s+#")

/**
 * Etiqueta principal de un fondo. Si un tag guardado junta varios hashtags
 * ("#playa #sol"), toma solo el primero. No corta nombres con espacios que no
 * son hashtags ("Dragon Ball").
 */
fun primaryTag(tags: List<String>): String? {
    val first = tags.asSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() }
        ?: return null
    // Casi todas las etiquetas son un solo valor. Si no hay otro '#' después
    // del primero, el regex no puede encontrar nada: se evita el escaneo.
    val value = if (first.indexOf('#', startIndex = 1) < 0) {
        first
    } else {
        val boundary = nextHashtag.find(first)
        if (boundary == null) first else first.take(boundary.range.first)
    }
    return value.trimStart('#').trim().takeIf { it.isNotEmpty() }
}

/**
 * Etiquetas de la fila de Inicio: solo el primer tag de cada fondo (el principal),
 * sin repetir y ordenadas de más a menos usadas; el desempate es alfabético.
 * Los fondos sin tags no aportan etiqueta. Los demás tags solo guardan y se
 * usan para buscar, no aparecen acá.
 */
fun collectTags(items: List<Wallpaper>): List<String> {
    val counts = linkedMapOf<String, Pair<String, Int>>()
    items.forEach { wallpaper ->
        val primary = primaryTag(wallpaper.tags) ?: return@forEach
        val key = primary.lowercase(Locale.ROOT)
        val previous = counts[key]
        counts[key] = if (previous == null) {
            primary to 1
        } else {
            previous.first to previous.second + 1
        }
    }
    return counts.entries
        .sortedWith(
            // La clave del mapa ya está en minúsculas: ordenar por ella evita
            // repetir `lowercase` en cada comparación.
            compareByDescending<Map.Entry<String, Pair<String, Int>>> { it.value.second }
                .thenBy { it.key },
        )
        .map { it.value.first }
}

/**
 * Valor completo del primer tag de cada fondo, sin repetir etiqueta y ordenado
 * por uso. Conserva el texto original para que el filtro del servidor siga
 * encontrando los tags viejos que guardan varios hashtags juntos.
 */
fun collectTagValues(items: List<Wallpaper>): List<String> {
    val counts = linkedMapOf<String, Pair<String, Int>>()
    items.forEach { wallpaper ->
        val raw = wallpaper.tags.asSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: return@forEach
        val label = primaryTag(listOf(raw)) ?: return@forEach
        val key = label.lowercase(Locale.ROOT)
        val previous = counts[key]
        counts[key] = if (previous == null) {
            raw to 1
        } else {
            previous.first to previous.second + 1
        }
    }
    return counts.entries
        .sortedWith(
            compareByDescending<Map.Entry<String, Pair<String, Int>>> { it.value.second }
                .thenBy { it.key },
        )
        .map { it.value.first }
}

/**
 * Suma al catálogo las etiquetas nuevas que trajo una página o un filtro, sin
 * quitar las que ya estaban: así la fila de Inicio no pierde chips cuando el
 * feed se reduce a una sola etiqueta.
 */
fun mergeTagCatalog(catalog: List<String>, items: List<Wallpaper>): List<String> {
    val merged = catalog.toMutableList()
    val labels = merged
        .mapNotNull { primaryTag(listOf(it))?.lowercase(Locale.ROOT) }
        .toMutableSet()
    // Una sola pasada sobre el feed. Antes se armaba `collectTagValues` (mapa
    // de conteos + orden por uso) y se volvía a recorrer solo para agregar las
    // etiquetas que faltaban; el orden de las nuevas no depende del conteo, así
    // que ese ordenamiento era trabajo descartado en cada página.
    items.forEach { wallpaper ->
        val raw = wallpaper.tags.asSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: return@forEach
        val label = primaryTag(listOf(raw))?.lowercase(Locale.ROOT) ?: return@forEach
        if (labels.add(label)) merged += raw
    }
    return merged
}

/**
 * Etiquetas del Estudio con cuántos fondos las usan, ordenadas alfabéticamente
 * por su clave normalizada. El panel de etiquetas las muestra en este orden, así
 * que se resuelve una sola vez acá: antes el panel volvía a ordenar toda la
 * lista con una minúscula por comparación.
 */
fun collectAllTags(items: List<Wallpaper>): List<Pair<String, Int>> {
    val counts = linkedMapOf<String, Pair<String, Int>>()
    items.forEach { wallpaper ->
        wallpaper.allTagValues.forEach { tag ->
            val key = tag.lowercase(Locale.ROOT)
            val previous = counts[key]
            counts[key] = if (previous == null) {
                tag to 1
            } else {
                previous.first to previous.second + 1
            }
        }
    }
    return counts.entries
        .sortedBy { it.key }
        .map { it.value }
}

fun filterWallpapers(
    items: List<Wallpaper>,
    query: String,
    category: String?,
    tag: String? = null,
    tags: List<String> = emptyList(),
): List<Wallpaper> {
    val term = normalizeSearch(query)
    // Las chips guardan el valor completo de la etiqueta (que en datos viejos
    // puede juntar varios hashtags). Se compara por su etiqueta principal,
    // igual que se muestra en Inicio, para que ese filtro siga encontrando el
    // fondo en vez de descartarlo.
    val wantedTags = tags
        .mapNotNull { primaryTag(listOf(it))?.lowercase(Locale.ROOT) }
        .filter { it.isNotBlank() }
        .toSet()
    // La categoría se normaliza una vez; antes cada fondo pagaba un
    // `equals(ignoreCase = true)` carácter por carácter.
    val wantedCategory = category?.trim()?.lowercase(Locale.ROOT)
    // Sin consulta ni filtros el resultado es la misma lista: devolverla sin
    // copiarla evita recorrer y asignar el feed completo en cada arranque y al
    // limpiar la búsqueda. Los llamadores no mutan el resultado.
    val unfiltered = term.isBlank() &&
        wantedTags.isEmpty() &&
        tag == null &&
        (category == null || category == CategoryAll || category == "Todos")
    if (unfiltered) return items
    return items.filter { wallpaper ->
        val matchesCategory = when (category) {
            null, CategoryAll, "Todos" -> true
            CategoryFeatured, "Destacados" -> wallpaper.featured
            else -> wallpaper.lowerCategory == wantedCategory
        }
        if (!matchesCategory) return@filter false
        // Las etiquetas de cada fondo se separan y normalizan una sola vez por
        // instancia; el filtro solo compara valores ya en minúsculas. El
        // conjunto evita recorrer la lista de etiquetas elegidas por cada tag.
        val matchesTag = if (wantedTags.isNotEmpty()) {
            wallpaper.lowerTags.any { it in wantedTags }
        } else {
            tag == null ||
                wallpaper.tags.firstOrNull()?.equals(tag, ignoreCase = true) == true
        }
        if (!matchesTag) return@filter false
        // El texto de búsqueda también vive cacheado en el fondo, así las
        // teclas siguientes no repiten NFD + regex sobre la misma lista.
        term.isBlank() || wallpaper.searchBlob.contains(term)
    }
}

/**
 * Une dos listas conservando la primera aparición de cada clave, con la misma
 * semántica que `(first + second).distinctBy(key)` pero sin materializar la
 * lista concatenada ni recorrer dos veces los elementos ya vistos. Se usa en
 * las fusiones del feed y de colecciones, donde la lista puede ser larga y el
 * par se rearma al llegar cada página.
 */
fun <T, K> mergeDistinctBy(
    first: List<T>,
    second: List<T>,
    key: (T) -> K,
): List<T> {
    val seen = HashSet<K>(first.size + second.size)
    return buildList(first.size + second.size) {
        first.forEach { item ->
            if (seen.add(key(item))) add(item)
        }
        second.forEach { item ->
            if (seen.add(key(item))) add(item)
        }
    }
}
