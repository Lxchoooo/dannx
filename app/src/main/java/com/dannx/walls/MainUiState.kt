package com.dannx.walls

import androidx.compose.runtime.Immutable
import com.dannx.walls.data.AdminSession
import com.dannx.walls.data.AppSettings
import com.dannx.walls.data.CategoryFeatured
import com.dannx.walls.data.ColorContrast
import com.dannx.walls.data.ColorPaletteStyle
import com.dannx.walls.data.LiveMotion
import com.dannx.walls.data.TagCategory
import com.dannx.walls.data.ThemeMode
import com.dannx.walls.data.RotationSettings
import com.dannx.walls.data.WidgetSettings
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallpaperCategory
import com.dannx.walls.data.WallpaperCollection
import com.dannx.walls.data.WallpaperColor
import com.dannx.walls.data.collectTags
import com.dannx.walls.data.filterWallpapers
import com.dannx.walls.data.isLocal
import com.dannx.walls.data.matchesColor
import com.dannx.walls.data.mergeDistinctBy
import com.dannx.walls.data.normalizeSearch
import com.dannx.walls.data.primaryTag
import java.util.Locale

/** Entrada del índice de etiquetas: texto visible y valor completo a filtrar. */
private data class TagIndexEntry(val label: String, val filterValue: String)

enum class UiAction {
    DOWNLOAD,
    APPLY,
    SHARE,
}

sealed interface MessageAction {
    val label: String

    data class OpenFile(override val label: String, val uri: String) : MessageAction

    data class RetryDownload(
        override val label: String,
        val wallpaperId: String,
    ) : MessageAction
}

data class DownloadPrompt(
    val wallpaperId: String,
    val uri: String,
)

/**
 * Colección resuelta para su pantalla de detalle, con sus fondos completos.
 */
@Immutable
data class CollectionDetailData(
    val collection: WallpaperCollection,
    val wallpapers: List<Wallpaper>,
)

/**
 * Cierre de una edición de tags en bloque: el tag tocado, si fue alta o baja,
 * cuántos fondos quedaron bien y lista de los que fallaron para reintentos.
 */
data class BulkTagResult(
    val tag: String,
    val add: Boolean,
    val saved: Int,
    val failed: List<String>,
)

/**
 * Estado de una fuente de datos remota: cargando, con contenido, vacía o con
 * error. Reemplaza los booleanos sueltos de carga y error.
 */
sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Content<T>(val data: T) : LoadState<T>
    data object Empty : LoadState<Nothing>
    data class Error(val message: String, val kind: ErrorKind) : LoadState<Nothing>
}

enum class ErrorKind {
    OFFLINE,
    SERVER,
    SESSION,
    PERMISSION,
    UNEXPECTED,
}

/**
 * Estado de las acciones en curso (descargar, aplicar, compartir). Vive
 * aparte del estado general para que el progreso no recomponga toda la app.
 */
@Immutable
data class ActionState(
    val active: UiAction? = null,
    val progress: Int? = null,
)

@Immutable
data class UiState(
    val feed: LoadState<List<Wallpaper>> = LoadState.Loading,
    val collections: LoadState<List<WallpaperCollection>> = LoadState.Loading,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val loadMoreError: String? = null,
    val wallpapers: List<Wallpaper> = emptyList(),
    val adminWallpapers: List<Wallpaper> = emptyList(),
    val trashWallpapers: List<Wallpaper> = emptyList(),
    val categories: List<WallpaperCategory> = emptyList(),
    val collectionItems: List<WallpaperCollection> = emptyList(),
    val detailWallpaperId: String? = null,
    val detailWallpaper: LoadState<Wallpaper>? = null,
    /** Fondos parecidos al del detalle, ya ordenados y sin el actual. */
    val detailRelated: List<Wallpaper> = emptyList(),
    val detailCollectionId: String? = null,
    val detailCollection: LoadState<CollectionDetailData>? = null,
    /** Recarga del detalle en curso sin vaciar la grilla (gesto de actualizar). */
    val detailCollectionRefreshing: Boolean = false,
    val query: String = "",
    val recentSearches: List<String> = emptyList(),
    val category: String? = null,
    /** Etiquetas elegidas en Inicio. Se combinan por unión. */
    val tags: Set<String> = emptySet(),
    /**
     * Etiquetas ya vistas en el feed, con su valor completo. Se conservan al
     * filtrar para que la fila de Inicio no pierda chips.
     */
    val tagCatalog: List<String> = emptyList(),
    /** Reglas guardadas entre etiqueta y categoría. */
    val tagCategories: List<TagCategory> = emptyList(),
    /** Color elegido en el feed; null = sin filtro de color. */
    val color: WallpaperColor? = null,
    /** Incluye vecinos del color elegido (mismo círculo cromático). */
    val similarColors: Boolean = false,
    /** Color resuelto por fondo. Se completa al usar el filtro. */
    val wallpaperColors: Map<String, WallpaperColor> = emptyMap(),
    val classifyingColors: Boolean = false,
    val favorites: Set<String> = emptySet(),
    /**
     * Favoritos que no están en el feed actual, pedidos por id. Se guardan
     * aparte para mostrarlos en Favoritos sin mezclarlos con Inicio.
     */
    val favoriteExtras: List<Wallpaper> = emptyList(),
    /** Hay una consulta de favoritos fuera del feed en curso. */
    val loadingFavorites: Boolean = false,
    val session: AdminSession? = null,
    /** La sesión guardada ya pasó por refreshSession; habilita datos privados cacheados. */
    val sessionValidated: Boolean = false,
    /** La sesión guardada se está leyendo/validando en segundo plano. */
    val sessionRestoring: Boolean = false,
    val isDemo: Boolean = true,
    val uploading: Boolean = false,
    val onboardingDone: Boolean = false,
    val collectionBusy: Boolean = false,
    val studioBusy: Boolean = false,
    /** Fondo elegido para hoy en este teléfono; null = tarjeta oculta. */
    val dailyWallpaper: Wallpaper? = null,
    /**
     * Contadores que avisan una sola vez que una acción terminó bien, para el
     * tacto de confirmación (aplicar fondo, crear colección).
     */
    val applyTick: Int = 0,
    /** Sube cuando la foto del fondo animado está lista para el selector del sistema. */
    val liveReadyTick: Int = 0,
    val collectionCreatedTick: Int = 0,
    /** Edición en bloque de tags: (fondos editados, total). */
    val bulkProgress: Pair<Int, Int>? = null,
    val bulkResult: BulkTagResult? = null,
    val uploadSuccessCount: Int = 0,
    val authBusy: Boolean = false,
    val message: String? = null,
    val messageAction: MessageAction? = null,
    val downloadedIds: Set<String> = emptySet(),
    /**
     * Fondos descargados ya resueltos a objeto, de lo último bajado a lo
     * primero. Incluye los que están en el feed y los que solo se pidieron
     * por id; es la lista canónica de la fila de descargas de Inicio.
     */
    val downloadedExtras: List<Wallpaper> = emptyList(),
    val downloadPrompt: DownloadPrompt? = null,
    val offline: Boolean = false,
    val selectedUploadUri: String? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val liteMode: Boolean = false,
    val liveMotion: LiveMotion = LiveMotion.NORMAL,
    val openEditorOnApply: Boolean = true,
    /** Semilla del color; vacío = color del fondo de pantalla. */
    val colorSeed: String = "",
    val paletteStyle: ColorPaletteStyle = ColorPaletteStyle.TONAL_SPOT,
    val contrastLevel: ColorContrast = ColorContrast.STANDARD,
    val amoled: Boolean = false,
    /** Espacio que ocupa la caché local, en bytes. */
    val cacheSizeBytes: Long = 0L,
    val appSettings: AppSettings = AppSettings(),
    val rotation: RotationSettings = RotationSettings(),
    val widgetSettings: WidgetSettings = WidgetSettings.DEFAULT,
    val syncWithWallpaper: Boolean = true,
) {
    // Las listas derivadas se calculan una sola vez por instancia de estado.
    // Antes eran getters: cada lectura volvía a filtrar y ordenar, y los
    // `remember` que las usan como clave se invalidaban al recibir una lista
    // nueva aunque los datos no hubieran cambiado. `lazy` mantiene el costo
    // fuera de la composición y lo paga solo quien realmente usa la lista.
    val filtered: List<Wallpaper> by lazy {
        val matched = filterWallpapers(wallpapers, query, category, tag, tags.toList())
        // El descarte de borrados y el filtro de color van en una sola pasada:
        // antes se materializaba una lista descartando borrados y otra entera
        // para aplicar el color, incluso cuando no había color elegido.
        val chosenColor = color
        val visible = when {
            chosenColor != null ->
                matched.filter { wallpaper ->
                    !wallpaper.isDeleted &&
                        chosenColor.matchesColor(wallpaperColors[wallpaper.id], similarColors)
                }
            // `filterWallpapers` devuelve el mismo feed cuando no hay consulta
            // ni filtros; si además no quedó ningún borrado se reutiliza tal
            // cual, sin una segunda copia de toda la lista.
            matched === wallpapers && wallpapers.none { it.isDeleted } -> wallpapers
            else -> matched.filterNot { it.isDeleted }
        }
        if (category == CategoryFeatured) {
            visible.sortedBy { it.featuredPosition }
        } else {
            visible
        }
    }

    val featured: List<Wallpaper> by lazy {
        wallpapers
            .filter { it.featured && !it.isDeleted }
            .sortedBy { it.featuredPosition }
    }

    val favoriteWallpapers: List<Wallpaper> by lazy {
        // Una sola pasada: `seen` conserva la semántica de `distinctBy` (gana
        // la primera aparición, aunque sea el objeto viejo del feed) y el
        // filtro de favorito/borrado se resuelve en el mismo recorrido, sin
        // concatenar las dos listas ni materializar dos intermedias.
        val seen = HashSet<String>(wallpapers.size + favoriteExtras.size)
        buildList(favorites.size) {
            wallpapers.forEach { wallpaper ->
                if (seen.add(wallpaper.id) &&
                    wallpaper.id in favorites &&
                    !wallpaper.isDeleted
                ) {
                    add(wallpaper)
                }
            }
            favoriteExtras.forEach { wallpaper ->
                if (seen.add(wallpaper.id) &&
                    wallpaper.id in favorites &&
                    !wallpaper.isDeleted
                ) {
                    add(wallpaper)
                }
            }
        }
    }

    val downloadedWallpapers: List<Wallpaper> by lazy {
        // `downloadedExtras` ya viene ordenado de lo último bajado a lo
        // primero (lo arma `loadMissingDownloads` y las descargas nuevas se
        // anteponen); el feed solo aporta los que el extras todavía no tenga.
        val seen = HashSet<String>(downloadedExtras.size + wallpapers.size)
        buildList(downloadedIds.size) {
            downloadedExtras.forEach { wallpaper ->
                if (seen.add(wallpaper.id) &&
                    wallpaper.id in downloadedIds &&
                    !wallpaper.isDeleted
                ) {
                    add(wallpaper)
                }
            }
            wallpapers.forEach { wallpaper ->
                if (seen.add(wallpaper.id) &&
                    wallpaper.id in downloadedIds &&
                    !wallpaper.isDeleted
                ) {
                    add(wallpaper)
                }
            }
        }
    }

    val availableTags: List<String> by lazy {
        catalogTagIndex.values
            .map { it.label }
            .ifEmpty { collectTags(wallpapers) }
    }

    // Grupos normalizados y sugerencias resultantes, cacheados por instancia.
    // Inicio los recuerda por catálogo/feed para que teclear no vuelva a
    // normalizar; esta ruta mantiene la misma API para quien lea el estado.
    private val searchableTags: List<Pair<String, String>> by lazy {
        normalizedTagSuggestions(availableTags)
    }

    private val searchableAuthors: List<Pair<String, String>> by lazy {
        normalizedAuthorSuggestions(wallpapers)
    }

    val searchSuggestions: List<String> by lazy {
        matchingSearchSuggestions(query, searchableTags, searchableAuthors)
    }

    /** Nombre corto de la etiqueta elegida, aunque guarde varios hashtags. */
    val selectedTag: String?
        get() = tag?.let { primaryTag(listOf(it)) }

    /** Primera etiqueta del conjunto; se conserva para quien espera una sola. */
    val tag: String?
        get() = tags.firstOrNull()

    // Índices de etiquetas preparados una sola vez por instancia. La fila de
    // Inicio llama a estos helpers por cada chip en cada recomposición; antes
    // cada llamada volvía a normalizar con `primaryTag` el catálogo completo o
    // recorría todos los fondos. También se reutilizan para sugerencias, donde
    // escribir una letra ya no repite NFD sobre las mismas etiquetas.
    private val catalogTagIndex: Map<String, TagIndexEntry> by lazy {
        val index = linkedMapOf<String, TagIndexEntry>()
        tagCatalog.forEach { raw ->
            val label = primaryTag(listOf(raw)) ?: return@forEach
            val key = label.lowercase(Locale.ROOT)
            if (key !in index) index[key] = TagIndexEntry(label, raw)
        }
        index
    }

    private val feedTagIndex: Map<String, TagIndexEntry> by lazy {
        val index = linkedMapOf<String, TagIndexEntry>()
        wallpapers.forEach { wallpaper ->
            val raw = wallpaper.tags.firstOrNull()?.trim().orEmpty()
            val label = primaryTag(listOf(raw)) ?: return@forEach
            val key = label.lowercase(Locale.ROOT)
            if (key !in index) index[key] = TagIndexEntry(label, raw)
        }
        index
    }

    private val selectedTagKeys: Set<String> by lazy {
        tags.mapNotNullTo(linkedSetOf()) {
            primaryTag(listOf(it))?.lowercase(Locale.ROOT)
        }
    }

    /**
     * Clave normalizada por etiqueta visible. La fila de Inicio lee
     * `isTagSelected` una vez por chip y por recomposición; antes cada lectura
     * volvía a separar y bajar a minúsculas la misma etiqueta. El índice se
     * arma una vez por estado, sobre el mismo catálogo que ya se muestra.
     */
    private val labelTagKeys: Map<String, String> by lazy {
        val index = HashMap<String, String>(availableTags.size * 2)
        availableTags.forEach { label ->
            primaryTag(listOf(label))?.lowercase(Locale.ROOT)?.let { key ->
                index.putIfAbsent(label, key)
            }
        }
        index
    }

    private fun labelKey(label: String): String? =
        labelTagKeys[label] ?: primaryTag(listOf(label))?.lowercase(Locale.ROOT)

    private val tagCategoriesByKey: Map<String, TagCategory> by lazy {
        val index = linkedMapOf<String, TagCategory>()
        tagCategories.forEach { rule ->
            val tagKey = rule.tag.lowercase(Locale.ROOT)
            if (tagKey !in index) index[tagKey] = rule
            val displayKey = rule.displayTag.lowercase(Locale.ROOT)
            if (displayKey !in index) index[displayKey] = rule
        }
        index
    }

    private val categoriesById: Map<String, WallpaperCategory> by lazy {
        val index = linkedMapOf<String, WallpaperCategory>()
        categories.forEach { category ->
            if (category.id !in index) index[category.id] = category
        }
        index
    }

    /** Si una etiqueta del inicio está dentro del filtro actual. */
    fun isTagSelected(label: String): Boolean {
        val key = labelKey(label) ?: return false
        return key in selectedTagKeys
    }

    /**
     * Valor completo del primer tag que corresponde a una etiqueta del inicio.
     * Se usa al filtrar para no romper las etiquetas que ya guardan varios
     * hashtags juntos.
     */
    fun tagFilterValue(label: String): String? {
        val key = labelKey(label) ?: return null
        return catalogTagIndex[key]?.filterValue ?: feedTagIndex[key]?.filterValue
    }

    /** Regla guardada para una etiqueta del inicio, si tiene una. */
    fun tagCategory(label: String): TagCategory? {
        val key = labelKey(label) ?: return null
        return tagCategoriesByKey[key]
    }

    /** Categoría que propone la regla de la etiqueta principal de un fondo. */
    fun categoryForTags(tags: List<String>): WallpaperCategory? {
        val rule = tags.asSequence()
            .mapNotNull { primaryTag(listOf(it))?.lowercase(Locale.ROOT) }
            .mapNotNull { tagCategoriesByKey[it] }
            .firstOrNull()
            ?: return null
        return categoriesById[rule.categoryId]
    }

    val myCollections: List<WallpaperCollection> by lazy {
        if (isDemo) {
            collectionItems
        } else {
            val id = session?.userId.orEmpty()
            collectionItems.filter { it.isLocal || (id.isNotBlank() && it.ownerId == id) }
        }
    }

    // Antes se calculaba en el constructor: cada `copy` del estado (incluidos
    // los cambios de progreso) recorría el feed completo aunque el Estudio no
    // estuviera abierto. Ahora se paga solo cuando alguien lo pide.
    val studioWallpapers: List<Wallpaper> by lazy {
        if (isDemo) {
            // El modo demo es el de fábrica: el Estudio se arma con el feed y
            // los fondos del panel. Fusionar en una pasada evita la lista
            // concatenada intermedia cada vez que cambia el estado.
            mergeDistinctBy(wallpapers, adminWallpapers) { it.id }
        } else {
            adminWallpapers
        }
    }

    val categoryOptions: List<WallpaperCategory> by lazy {
        categories.ifEmpty {
            // Un mapa conserva el primer nombre por clave normalizada en una
            // sola pasada: antes `map`, `filter`, `distinctBy` y `mapIndexed`
            // recorrían el feed cuatro veces y dejaban tres listas intermedias.
            val names = LinkedHashMap<String, String>()
            wallpapers.forEach { wallpaper ->
                val name = wallpaper.category
                if (name.isNotBlank()) {
                    names.putIfAbsent(name.lowercase(Locale.ROOT), name)
                }
            }
            names.values.mapIndexed { index, name ->
                WallpaperCategory(id = "", name = name, position = index)
            }
        }
    }

    val categoryNames: List<String> by lazy {
        // Misma fusión para los nombres visibles: descarte de borrados, mapa y
        // deduplicación en un recorrido, conservando el primer texto por clave
        // y ordenando solo el resultado final.
        val names = LinkedHashMap<String, String>()
        wallpapers.forEach { wallpaper ->
            if (!wallpaper.isDeleted) {
                val name = categoryNameFor(wallpaper)
                if (name.isNotBlank()) {
                    names.putIfAbsent(name.lowercase(Locale.ROOT), name)
                }
            }
        }
        names.values.sorted()
    }

    fun categoryNameFor(wallpaper: Wallpaper): String =
        wallpaper.categoryId?.let(categoriesById::get)?.name
            ?: wallpaper.category

    fun canEdit(collection: WallpaperCollection): Boolean =
        isDemo || collection.isLocal ||
            (session != null && session.userId == collection.ownerId)

}

/**
 * Etiquetas listas para sugerencias: par (texto normalizado, texto visible).
 * Inicio las recuerda mientras el catálogo no cambie, así teclear solo compara
 * strings ya normalizados y no repite NFD sobre cada etiqueta.
 */
internal fun normalizedTagSuggestions(tags: List<String>): List<Pair<String, String>> =
    tags.map { normalizeSearch(it) to it }

/**
 * Autores únicos listos para sugerencias. `Wallpaper.searchAuthor` cachea la
 * normalización en el propio fondo, que sobrevive a los `copy` del estado, así
 * escribir no vuelve a pasar cientos de autores por NFD.
 */
internal fun normalizedAuthorSuggestions(items: List<Wallpaper>): List<Pair<String, String>> {
    val seen = hashSetOf<String>()
    return items.mapNotNull { wallpaper ->
        val author = wallpaper.author.trim()
        if (author.isBlank() || !seen.add(wallpaper.searchAuthor)) {
            null
        } else {
            wallpaper.searchAuthor to author
        }
    }
}

/** Cruza los grupos ya normalizados con la consulta actual y deja seis ideas. */
internal fun matchingSearchSuggestions(
    query: String,
    tags: List<Pair<String, String>>,
    authors: List<Pair<String, String>>,
): List<String> {
    val term = normalizeSearch(query)
    if (term.length < 2) return emptyList()
    return (tags.asSequence().filter { it.first.contains(term) } +
        authors.asSequence().filter { it.first.contains(term) })
        .distinctBy { it.first }
        .take(6)
        .map { it.second }
        .toList()
}
