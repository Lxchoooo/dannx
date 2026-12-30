package com.dannx.walls.data

import java.text.Normalizer
import java.util.Locale

/**
 * Paleta del filtro por color del feed. No es el color exacto de cada fondo:
 * es una categoría lo bastante amplia para que el filtro sea útil.
 */
enum class WallpaperColor(val key: String) {
    RED("red"),
    ORANGE("orange"),
    YELLOW("yellow"),
    GREEN("green"),
    BLUE("blue"),
    PURPLE("purple"),
    PINK("pink"),
    BLACK("black"),
    GRAY("gray"),
    ;

    companion object {
        // Lookup O(1) en lugar de recorrer la lista de entries en cada tarjeta
        // filtrada o cada entrada de la caché de colores.
        private val byKey: Map<String, WallpaperColor> = entries.associateBy { it.key }

        fun fromKey(value: String?): WallpaperColor? =
            if (value == null) null else byKey[value]
    }
}

/**
 * Indica si el color dominante resuelto entra en el filtro elegido. Con
 * [similar] también acepta los vecinos del color (sin otro análisis de red:
 * se reutiliza el color dominante ya resuelto y cacheado).
 */
fun WallpaperColor.matchesColor(resolved: WallpaperColor?, similar: Boolean): Boolean {
    if (resolved == null) return false
    return if (similar) resolved in similarColors() else resolved == this
}

private val similarColorGroups: Map<WallpaperColor, Set<WallpaperColor>> = mapOf(
    WallpaperColor.RED to setOf(WallpaperColor.RED, WallpaperColor.ORANGE, WallpaperColor.PINK),
    WallpaperColor.ORANGE to setOf(WallpaperColor.ORANGE, WallpaperColor.RED, WallpaperColor.YELLOW),
    WallpaperColor.YELLOW to setOf(WallpaperColor.YELLOW, WallpaperColor.ORANGE, WallpaperColor.GREEN),
    WallpaperColor.GREEN to setOf(WallpaperColor.GREEN, WallpaperColor.YELLOW, WallpaperColor.BLUE),
    WallpaperColor.BLUE to setOf(WallpaperColor.BLUE, WallpaperColor.GREEN, WallpaperColor.PURPLE),
    WallpaperColor.PURPLE to setOf(WallpaperColor.PURPLE, WallpaperColor.BLUE, WallpaperColor.PINK),
    WallpaperColor.PINK to setOf(WallpaperColor.PINK, WallpaperColor.PURPLE, WallpaperColor.RED),
    WallpaperColor.BLACK to setOf(WallpaperColor.BLACK, WallpaperColor.GRAY),
    WallpaperColor.GRAY to setOf(WallpaperColor.GRAY, WallpaperColor.BLACK),
)

/** El propio color y sus vecinos inmediatos; los neutros comparten grupo. */
fun WallpaperColor.similarColors(): Set<WallpaperColor> =
    similarColorGroups.getValue(this)

private val accents = "\\p{M}+".toRegex()

private fun normalizeColorText(value: String): String {
    val lower = value.trim().lowercase(Locale.ROOT)
    // Los tags suelen ser ASCII; se evita NFD + regex salvo que haya acentos.
    if (lower.all { it.code < 0x80 }) return lower
    return Normalizer.normalize(lower, Normalizer.Form.NFD).replace(accents, "")
}

private val tagColors = mapOf(
    "rojo" to WallpaperColor.RED,
    "red" to WallpaperColor.RED,
    "granate" to WallpaperColor.RED,
    "carmesi" to WallpaperColor.RED,
    "naranja" to WallpaperColor.ORANGE,
    "orange" to WallpaperColor.ORANGE,
    "ambar" to WallpaperColor.ORANGE,
    "amarillo" to WallpaperColor.YELLOW,
    "yellow" to WallpaperColor.YELLOW,
    "dorado" to WallpaperColor.YELLOW,
    "gold" to WallpaperColor.YELLOW,
    "verde" to WallpaperColor.GREEN,
    "green" to WallpaperColor.GREEN,
    "esmeralda" to WallpaperColor.GREEN,
    "azul" to WallpaperColor.BLUE,
    "blue" to WallpaperColor.BLUE,
    "celeste" to WallpaperColor.BLUE,
    "marino" to WallpaperColor.BLUE,
    "morado" to WallpaperColor.PURPLE,
    "violeta" to WallpaperColor.PURPLE,
    "purple" to WallpaperColor.PURPLE,
    "lila" to WallpaperColor.PURPLE,
    "rosa" to WallpaperColor.PINK,
    "rosado" to WallpaperColor.PINK,
    "pink" to WallpaperColor.PINK,
    "magenta" to WallpaperColor.PINK,
    "negro" to WallpaperColor.BLACK,
    "black" to WallpaperColor.BLACK,
    "gris" to WallpaperColor.GRAY,
    "gray" to WallpaperColor.GRAY,
    "grey" to WallpaperColor.GRAY,
    "blanco" to WallpaperColor.GRAY,
    "white" to WallpaperColor.GRAY,
)

/**
 * Si el fondo ya trae un tag de color, ese manda y no hace falta analizar la
 * imagen. Así el filtro respeta la intención de quien lo subió. Se separan los
 * valores compuestos ("#rojo #noche") igual que en el resto de la app.
 */
fun colorFromTags(tags: List<String>): WallpaperColor? =
    allTags(tags).firstNotNullOfOrNull { tagColors[normalizeColorText(it)] }

/**
 * Color representativo de cada bucket de la paleta para usarlo como fondo
 * provisional cuando el servidor no guardó un color dominante. No pretende ser
 * el color exacto: solo evita el rectángulo gris mientras carga.
 */
fun WallpaperColor.placeholderHex(): String = when (this) {
    WallpaperColor.RED -> "#7a3b32"
    WallpaperColor.ORANGE -> "#8f5a32"
    WallpaperColor.YELLOW -> "#8f7434"
    WallpaperColor.GREEN -> "#3f6b4e"
    WallpaperColor.BLUE -> "#355a7a"
    WallpaperColor.PURPLE -> "#5c4a7a"
    WallpaperColor.PINK -> "#8a4d6a"
    WallpaperColor.BLACK -> "#1f2420"
    WallpaperColor.GRAY -> "#5c615c"
}

/**
 * Placeholder para la UI: prioriza el color dominante guardado en la base y,
 * si falta, cae al color local resuelto/en las etiquetas.
 */
fun Wallpaper.placeholderColorWith(dominantColor: WallpaperColor? = null): String =
    placeholderColor.ifBlank {
        dominantColor?.placeholderHex()
            ?: colorFromTags(tags)?.placeholderHex()
            ?: ""
    }

/** Clasifica un píxel ARGB en la paleta del filtro. */
fun colorBucketFor(argb: Int): WallpaperColor {
    val red = (argb shr 16 and 0xFF) / 255f
    val green = (argb shr 8 and 0xFF) / 255f
    val blue = (argb and 0xFF) / 255f

    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val delta = max - min

    // Los tonos muy oscuros se leen como negro aunque tengan algo de matiz.
    if (max <= 0.16f) return WallpaperColor.BLACK

    val saturation = if (max <= 0f) 0f else delta / max
    // Blancos, grises y tonos lavados comparten la misma categoría.
    if (saturation <= 0.14f) return WallpaperColor.GRAY

    val hue = when {
        delta <= 0f -> 0f
        max == red -> 60f * (((green - blue) / delta) % 6f)
        max == green -> 60f * (((blue - red) / delta) + 2f)
        else -> 60f * (((red - green) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }

    return when {
        hue < 12f || hue >= 350f -> WallpaperColor.RED
        hue < 40f -> WallpaperColor.ORANGE
        hue < 68f -> WallpaperColor.YELLOW
        hue < 165f -> WallpaperColor.GREEN
        hue < 260f -> WallpaperColor.BLUE
        hue < 300f -> WallpaperColor.PURPLE
        else -> WallpaperColor.PINK
    }
}

/**
 * Reduce una imagen a su color dominante. Agrupa los píxeles en cubos de 4 bits
 * por canal, elige el cubo con más presencia y promedia ese grupo: así una
 * fotografía con muchos matices no se convierte en un gris promedio.
 */
fun dominantColorBucket(pixels: IntArray): WallpaperColor? {
    if (pixels.isEmpty()) return null
    // 4 bits por canal = 4096 cubos. Un IntArray fijo evita un HashMap con
    // claves boxeadas y un LongArray por cubo en cada análisis.
    val counts = IntArray(BUCKET_COUNT)
    var visible = 0
    for (pixel in pixels) {
        if ((pixel ushr 24) < 128) continue
        counts[bucketKey(pixel)]++
        visible++
    }
    if (visible == 0) return null
    // Empate determinista: gana el cubo de menor clave.
    var bestKey = 0
    var bestCount = 0
    for (key in counts.indices) {
        val count = counts[key]
        if (count > bestCount) {
            bestCount = count
            bestKey = key
        }
    }
    // Segunda pasada: suma solo el cubo ganador, así no hacen falta tres
    // acumuladores más (ni riesgo de desbordar Int en imágenes grandes).
    var count = 0L
    var redSum = 0L
    var greenSum = 0L
    var blueSum = 0L
    for (pixel in pixels) {
        if ((pixel ushr 24) < 128 || bucketKey(pixel) != bestKey) continue
        count++
        redSum += pixel shr 16 and 0xFF
        greenSum += pixel shr 8 and 0xFF
        blueSum += pixel and 0xFF
    }
    val average = (0xFF shl 24) or
        ((redSum / count).toInt() shl 16) or
        ((greenSum / count).toInt() shl 8) or
        (blueSum / count).toInt()
    return colorBucketFor(average)
}

private const val BUCKET_COUNT = 4096

private fun bucketKey(pixel: Int): Int =
    ((pixel ushr 12) and 0xF00) or
        ((pixel shr 8) and 0xF0) or
        ((pixel ushr 4) and 0x0F)
