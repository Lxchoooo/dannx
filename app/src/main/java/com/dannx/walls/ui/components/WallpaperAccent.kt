package com.dannx.walls.ui.components

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmapOrNull
import androidx.core.graphics.get
import coil3.SingletonImageLoader
import coil3.asDrawable
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.SuccessResult
import com.dannx.walls.data.supabaseImageTransformUrl
import com.dannx.walls.ui.theme.LocalLiteMode
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion
import com.dannx.walls.ui.theme.MotionDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * Último acento resuelto, compartido por encima del NavHost. Vive en un scope
 * exterior para que, al pasar de un fondo a otro, la pantalla nueva arranque
 * desde el color anterior y lo transforme en el suyo en vez de volver al color
 * del tema: eso es lo que hace que el color se funda con la foto.
 */
val LocalLastAccent = staticCompositionLocalOf<MutableState<Color?>> { mutableStateOf(null) }

/**
 * Últimos acentos resueltos, por URL. Volver a un fondo (detalle -> atrás ->
 * detalle, o abrir un relacionado y regresar) ya no vuelve a decodificar la
 * miniatura ni a promediar sus píxeles. Son colores, no bitmaps: 64 entradas
 * ocupan unos pocos KB y el tope mantiene el costo acotado.
 */
private const val ACCENT_CACHE_SIZE = 64
private val accentCache = object : LinkedHashMap<String, Color>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Color>): Boolean =
        size > ACCENT_CACHE_SIZE
}

private fun cachedAccent(url: String): Color? = synchronized(accentCache) {
    accentCache[url]
}

private fun storeAccent(url: String, color: Color) {
    synchronized(accentCache) { accentCache[url] = color }
}

/**
 * Saca un color representativo de la pared para teñir detalles de la pantalla.
 * Se calcula una sola vez por imagen y el resultado se anima, así el botón, el
 * favorito y el degradado cambian de color junto con el fondo y no de golpe.
 */
@Composable
fun rememberWallpaperAccent(url: String, fallback: Color): Color {
    val context = LocalContext.current
    val lite = LocalLiteMode.current
    val reduceMotion = LocalReduceMotion.current
    val lastAccent = LocalLastAccent.current
    // Un acierto de caché arranca con el color correcto: sin destello del
    // acento anterior al volver a una pantalla ya visitada.
    var accent by remember(url) {
        val cached = if (lite) null else cachedAccent(url)
        mutableStateOf(cached ?: if (lite) fallback else (lastAccent.value ?: fallback))
    }
    LaunchedEffect(url, lite) {
        // En lite no se decodifica la imagen solo para sacar un color: es
        // trabajo y memoria que en gama baja pesa más que el detalle visual.
        if (lite) {
            accent = fallback
            return@LaunchedEffect
        }
        cachedAccent(url)?.let { cached ->
            accent = cached
            lastAccent.value = cached
            return@LaunchedEffect
        }
        // Si la foto no se puede analizar se conserva el color anterior: el
        // acento nunca debe caer al del tema en medio de un cambio.
        val resolved = extractAccent(context, url)
        if (resolved != null) {
            storeAccent(url, resolved)
            accent = resolved
            lastAccent.value = resolved
        }
    }
    return animateColorAsState(
        targetValue = accent,
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Slow),
        label = "wallpaperAccent",
    ).value
}

private suspend fun extractAccent(context: Context, url: String): Color? {
    if (url.isBlank()) return null
    // Muestreo: pedir 64px al servidor evita descargar la miniatura de 540px
    // solo para promediarla. URLs no-Supabase caen a la URL original.
    val sampleUrl = supabaseImageTransformUrl(url, width = 64, height = 64, quality = 40) ?: url
    val request = ImageRequest.Builder(context)
        .data(sampleUrl)
        .size(64)
        .allowHardware(false)
        .build()
    val result = runCatching { SingletonImageLoader.get(context).execute(request) }.getOrNull()
    val bitmap = (result as? SuccessResult)?.image?.asDrawable(context.resources)?.toBitmapOrNull() ?: return null
    return withContext(Dispatchers.Default) { averageColor(bitmap) }
}

private fun averageColor(bitmap: Bitmap): Color {
    var red = 0.0
    var green = 0.0
    var blue = 0.0
    var samples = 0
    val stepX = max(1, bitmap.width / 24)
    val stepY = max(1, bitmap.height / 24)
    var y = stepY / 2
    while (y < bitmap.height) {
        var x = stepX / 2
        while (x < bitmap.width) {
            val pixel = bitmap[x, y]
            val alpha = (pixel ushr 24) and 0xFF
            if (alpha > 40) {
                red += (pixel shr 16) and 0xFF
                green += (pixel shr 8) and 0xFF
                blue += pixel and 0xFF
                samples++
            }
            x += stepX
        }
        y += stepY
    }
    if (samples == 0) return Color(0xFF4C5BD4)

    val base = Color(
        red = (red / samples / 255.0).toFloat(),
        green = (green / samples / 255.0).toFloat(),
        blue = (blue / samples / 255.0).toFloat(),
    )
    // Se sube el color para que se note sobre la foto sin perder legibilidad.
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(base.toArgbInt(), hsv)
    hsv[1] = max(hsv[1], 0.45f)
    hsv[2] = hsv[2].coerceIn(0.55f, 0.85f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

private fun Color.toArgbInt(): Int =
    android.graphics.Color.argb(
        (alpha * 255).toInt(),
        (red * 255).toInt(),
        (green * 255).toInt(),
        (blue * 255).toInt(),
    )
