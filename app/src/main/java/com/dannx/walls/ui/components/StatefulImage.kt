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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.dannx.walls.R
import com.dannx.walls.ui.theme.LocalLiteMode
import kotlinx.coroutines.flow.collect

private fun parsePlaceholderColor(value: String?): Color? {
    val clean = value?.trim() ?: return null
    if (clean.length != 7 || clean[0] != '#') return null
    // Parseo manual sin Regex ni substring por cada tarjeta compuesta.
    var rgb = 0
    for (index in 1..6) {
        val char = clean[index]
        val digit = when (char) {
            in '0'..'9' -> char - '0'
            in 'a'..'f' -> char - 'a' + 10
            in 'A'..'F' -> char - 'A' + 10
            else -> return null
        }
        rgb = (rgb shl 4) or digit
    }
    return Color(0xFF000000.toInt() or rgb)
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
    val currentOnError by rememberUpdatedState(onError)
    val tint = remember(placeholderColor) { parsePlaceholderColor(placeholderColor) }
    Box(modifier = if (tint != null) modifier.background(tint) else modifier) {
        FoundationImage(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = Modifier.fillMaxSize(),
        )
        if (animateLoading) {
            // En Coil 3 el estado del painter es un StateFlow. Solo las
            // imágenes grandes lo leen en composición para mostrar el giro y
            // el error mientras cargan en primer plano.
            val painterState by painter.state.collectAsStateWithLifecycle()
            LaunchedEffect(painterState) {
                if (painterState is AsyncImagePainter.State.Error) currentOnError?.invoke()
            }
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
            // En la grilla no se observa el estado en composición: `Image`
            // ya se redibuja sola al llegar la miniatura. Antes cada tarjeta
            // se recomponía dos veces (cargando y lista) aunque no hubiera
            // nada visual que cambiar. El flujo solo toca el estado local si
            // aparece o desaparece un error.
            var failed by remember(painter) { mutableStateOf(false) }
            LaunchedEffect(painter) {
                painter.state.collect { state ->
                    val error = state is AsyncImagePainter.State.Error
                    if (failed != error) failed = error
                    if (error) currentOnError?.invoke()
                }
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
