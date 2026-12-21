package com.dannx.walls.ui.components

import androidx.compose.foundation.Image as FoundationImage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.dannx.walls.R
import com.dannx.walls.ui.theme.LocalLiteMode

private val PlaceholderHex = Regex("^#[0-9a-fA-F]{6}$")

private fun parsePlaceholderColor(value: String?): Color? {
    val clean = value?.trim() ?: return null
    if (!clean.matches(PlaceholderHex)) return null
    return Color(0xFF000000.toInt() or clean.substring(1).toLong(16).toInt())
}

/**
 * Imagen remota con estados explícitos: un indicador pequeño mientras carga y
 * un ícono marcado si la imagen falló, para no dejar un rectángulo vacío a
 * adivinar.
 *
 * Se usa `Image` con un painter en vez de `SubcomposeAsyncImage`: la versión
 * con subcomposición crea una composición aparte por cada tarjeta, y en una
 * grilla eso se paga al scrollear. Los estados se dibujan encima, con el mismo
 * aspecto de antes.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StatefulImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    /** Color dominante (#rrggbb) para cubrir el hueco mientras carga. */
    placeholderColor: String? = null,
    /**
     * Si el indicador de carga gira. En una grilla que se desplaza puede haber
     * muchas miniaturas cargando a la vez y cada indicador anima sin parar;
     * ahí conviene un fondo quieto y dejar el giro para imágenes grandes.
     */
    animateLoading: Boolean = true,
    /**
     * Duración del fundido al aparecer la imagen. En miniaturas de una grilla
     * conviene 0: al scrollear terminan varias cargas juntas y cada fundido
     * suma frames que compiten con el desplazamiento.
     */
    crossfadeMillis: Int = 220,
    /**
     * Se invoca si la carga falla. La grilla lo usa para reintentar con el
     * original cuando falta la variante WebP.
     */
    onError: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val lite = LocalLiteMode.current
    val fade = if (lite) 0 else crossfadeMillis
    val request = remember(model, lite, fade) {
        when (model) {
            is ImageRequest -> model.newBuilder().crossfade(fade).build()
            else -> ImageRequest.Builder(context)
                .data(model)
                .crossfade(fade)
                .build()
        }
    }
    val painter = rememberAsyncImagePainter(model = request)
    // En Coil 3 el estado del painter es un StateFlow: sin coleccionarlo, las
    // comparaciones de tipo nunca se cumplen. Empty es el primer frame, así
    // que cuenta como cargando igual que Loading.
    val painterState by painter.state.collectAsState()
    val currentOnError by rememberUpdatedState(onError)
    LaunchedEffect(painterState) {
        if (painterState is AsyncImagePainter.State.Error) currentOnError?.invoke()
    }
    val tint = remember(placeholderColor) { parsePlaceholderColor(placeholderColor) }
    Box(modifier = if (tint != null) modifier.background(tint) else modifier) {
        FoundationImage(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = Modifier.fillMaxSize(),
        )
        if (animateLoading) {
            // Solo una imagen grande (el hero): sí conviene ver el giro y el
            // error mientras carga en primer plano.
            when (painterState) {
                is AsyncImagePainter.State.Empty,
                is AsyncImagePainter.State.Loading -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingIndicator(Modifier.size(25.dp))
                }

                is AsyncImagePainter.State.Error -> ImageError()
                else -> Unit
            }
        } else {
            // En la grilla no hace falta recomponer la tarjeta cuando la
            // miniatura pasa de "cargando" a "lista": `Image` ya se redibuja
            // sola. Con `derivedStateOf` la composición solo se invalida si
            // aparece un error.
            val failed by remember(painter) {
                derivedStateOf { painterState is AsyncImagePainter.State.Error }
            }
            if (failed) ImageError()
        }
    }
}

@Composable
private fun ImageError() {
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Image,
            contentDescription = stringResource(
                R.string.image_load_error_description,
            ),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
