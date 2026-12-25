package com.dannx.walls.ui.components

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import coil3.request.ImageRequest
import coil3.request.allowRgb565
import com.dannx.walls.R
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallpaperColor
import com.dannx.walls.data.placeholderColorWith
import com.dannx.walls.ui.theme.LocalLiteMode
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion
import com.dannx.walls.ui.theme.MotionDuration
import com.dannx.walls.util.DannXHaptic
import com.dannx.walls.util.perform
import java.util.Locale

internal const val ThumbWidth = com.dannx.walls.data.WallpaperThumbWidth
internal const val ThumbHeight = com.dannx.walls.data.WallpaperThumbHeight

/**
 * Modo lite: una miniatura de 360x640 en RGB_565 ocupa ~4 veces menos memoria
 * que la de 540x960 en ARGB_8888, que es lo que más pesa en gama baja.
 */
private const val LiteThumbWidth = 360
private const val LiteThumbHeight = 640

/**
 * Altura del hero en el feed. Se comparte con la pantalla que lo dibuja para
 * pedir la imagen con el tamaño exacto y no decodificar de más.
 */
internal val HeroHeight = 400.dp

/**
 * Ancho de una página del carrusel en relación con su alto. Se comparte con la
 * petición de imagen para decodificar solo los píxeles que se ven.
 */
internal const val HeroWidthRatio = 0.72f

// Los velos bajo el texto son los mismos en todas las tarjetas: se comparten
// en vez de crear un pincel por tarjeta visible en la grilla o el carrusel.
private val CardBottomScrim = Brush.verticalGradient(
    colors = listOf(
        Color.Transparent,
        Color.Black.copy(alpha = 0.15f),
        Color.Black.copy(alpha = 0.78f),
    ),
)

private val FeaturedBottomScrim = Brush.verticalGradient(
    colors = listOf(
        Color.Transparent,
        Color.Black.copy(alpha = 0.12f),
        Color.Black.copy(alpha = 0.82f),
    ),
)

/**
 * Calcula el tamaño en píxeles de la foto del hero a partir del tamaño real de
 * su página en el carrusel, no del ancho de la ventana. El margen cubre el
 * zoom del parallax para que el detalle no se vea blando.
 */
@Composable
private fun heroImageSize(width: Dp, height: Dp): IntSize {
    val density = LocalDensity.current
    val reduceMotion = LocalReduceMotion.current
    val overscan = if (reduceMotion) 1f else HeroParallaxScale
    return remember(width, height, density, overscan) {
        val widthPx = with(density) { width.toPx() } * overscan
        val heightPx = with(density) { height.toPx() } * overscan
        IntSize(widthPx.toInt(), heightPx.toInt())
    }
}

/**
 * Recorta la tarjeta destacada, la escala al presionarla y dibuja su contorno
 * estático en una sola pasada. Antes encadenaba tres nodos de dibujo (presión,
 * recorte y borde); ahora el `Path` se calcula una vez por tamaño y forma y el
 * toque no rearma el modificador. El borde se dibuja fuera del recorte para que
 * conserve el mismo grosor visible que el `border` anterior.
 */
private fun Modifier.cardShell(
    shape: Shape,
    press: State<Float>,
    borderColor: Color,
): Modifier = drawWithCache {
    val clip = Path().apply {
        addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
    }
    val stroke = Stroke(1.dp.toPx())
    onDrawWithContent {
        val pressed = press.value
        if (pressed == 1f) {
            clipPath(clip) { this@onDrawWithContent.drawContent() }
            drawPath(clip, borderColor, style = stroke)
        } else {
            scale(pressed, pressed) {
                clipPath(clip) { this@onDrawWithContent.drawContent() }
                drawPath(clip, borderColor, style = stroke)
            }
        }
    }
}

/**
 * Recorta la tarjeta, la escala al presionarla y dibuja su contorno en una sola
 * pasada. La presión y la selección se leen en la fase de dibujo: sus
 * animaciones siguen viéndose, pero la tarjeta y su contenido ya no se
 * recomponen por frame.
 */
private fun Modifier.cardSurface(
    shape: Shape,
    cornerRadius: CornerSize,
    press: State<Float>,
    selection: State<Float>,
    baseColor: Color,
    selectedColor: Color,
): Modifier = drawWithCache {
    val clip = Path().apply {
        addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
    }
    val cornerRadiusPx = cornerRadius.toPx(size, this@drawWithCache)
    // Caso estable con selección completa y sin presión: morph fijo de 0.25,
    // cacheado para no reconstruir el Path en cada redraw del scroll.
    val selectedClip = Path().apply {
        addRoundRect(
            RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height,
                cornerRadius = CornerRadius(cornerRadiusPx * 0.75f),
            ),
        )
    }
    onDrawWithContent {
        val pressed = press.value
        // Morph de esquina en la fase de dibujo: la presión encoge apenas el
        // radio (la escala anima de 1 a 0.97) y la selección un poco más. En
        // reposo se usa el Path cacheado; el Path redondo solo se arma
        // mientras dura la animación, así el scroll no paga nada.
        val morph = (
            ((1f - pressed) / 0.03f).coerceIn(0f, 1f) * 0.35f +
                selection.value * 0.25f
            ).coerceAtMost(0.6f)
        val activeClip = if (morph <= 0.001f) {
            clip
        } else if (pressed == 1f && selection.value >= 0.999f) {
            selectedClip
        } else {
            Path().apply {
                addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = 0f,
                        right = this@onDrawWithContent.size.width,
                        bottom = this@onDrawWithContent.size.height,
                        cornerRadius = CornerRadius(cornerRadiusPx * (1f - morph)),
                    ),
                )
            }
        }
        if (pressed == 1f) {
            clipPath(activeClip) {
                this@onDrawWithContent.drawContent()
                drawSelectionBorder(activeClip, selection, baseColor, selectedColor)
            }
        } else {
            scale(pressed, pressed) {
                clipPath(activeClip) {
                    this@onDrawWithContent.drawContent()
                    drawSelectionBorder(activeClip, selection, baseColor, selectedColor)
                }
            }
        }
    }
}

private fun DrawScope.drawSelectionBorder(
    path: Path,
    selection: State<Float>,
    baseColor: Color,
    selectedColor: Color,
) {
    val progress = selection.value
    drawPath(
        path = path,
        color = lerpColor(baseColor, selectedColor, progress),
        style = Stroke(width = lerpDp(1.dp, 3.dp, progress).toPx()),
    )
}

/**
 * Mueve la foto del hero detrás de su contenido mientras se desliza el
 * carrusel. También se resuelve en la fase de dibujo: una página en reposo no
 * deja una capa extra y el desplazamiento no recompone la tarjeta.
 */
private fun Modifier.heroParallax(offset: () -> Float): Modifier = drawWithContent {
    val shift = -offset() * size.width * HeroParallaxShift
    translate(left = shift) {
        scale(HeroParallaxScale, HeroParallaxScale) {
            this@drawWithContent.drawContent()
        }
    }
}

/**
 * RGB_565 usa la mitad de memoria (2 bytes por pixel) y decodifica mas rapido,
 * a costa de perder precision de color: se ven bandas en degradados y
 * degradaciones de color en cielos y piel.
 *
 * En una pantalla de 720 px las miniaturas se ven bien, pero en el hero y en
 * las fotos con degradados se nota. Por eso queda como opcion y no se aplica
 * por defecto: se puede activar con USE_RGB565_FOR_THUMBS.
 */
private const val USE_RGB565_FOR_THUMBS = false

internal fun wallpaperThumbRequest(
    context: Context,
    wallpaper: Wallpaper,
    lite: Boolean = false,
): ImageRequest =
    ImageRequest.Builder(context)
        .data(wallpaper.thumbnailUrl)
        .size(
            if (lite) LiteThumbWidth else ThumbWidth,
            if (lite) LiteThumbHeight else ThumbHeight,
        )
        // La grilla y el Detalle comparten esta clave para que la miniatura
        // cacheada se pueda mostrar al instante como imagen provisoria. En
        // lite va aparte: así al cambiar de modo no se reusan las pesadas.
        .memoryCacheKey(
            if (lite) "dannx-thumb-lite:${wallpaper.id}" else "dannx-thumb:${wallpaper.id}",
        )
        .apply {
            if (lite || USE_RGB565_FOR_THUMBS) {
                allowRgb565(true)
            }
        }
        .build()

/**
 * Respaldo cuando la variante WebP no existe (por ejemplo, un fondo viejo
 * antes del backfill): misma medida de decodificación, pero con el original.
 * Clave de memoria aparte para no ensuciar la de la miniatura buena.
 */
private fun wallpaperOriginalThumbRequest(
    context: Context,
    wallpaper: Wallpaper,
    lite: Boolean = false,
): ImageRequest =
    ImageRequest.Builder(context)
        .data(wallpaper.imageUrl)
        .size(
            if (lite) LiteThumbWidth else ThumbWidth,
            if (lite) LiteThumbHeight else ThumbHeight,
        )
        .memoryCacheKey(
            if (lite) "dannx-thumb-orig-lite:${wallpaper.id}"
            else "dannx-thumb-orig:${wallpaper.id}",
        )
        .apply {
            if (lite || USE_RGB565_FOR_THUMBS) {
                allowRgb565(true)
            }
        }
        .build()

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WallpaperCard(
    wallpaper: Wallpaper,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    showFavorite: Boolean = true,
    highlightQuery: String? = null,
    /** Color local ya resuelto para tapar el hueco si falta el del servidor. */
    dominantColor: WallpaperColor? = null,
    /** Tamaño reducido para filas horizontales, como la de relacionados. */
    compact: Boolean = false,
    /**
     * Si la foto puede viajar al detalle. Se apaga mientras la grilla se
     * desplaza: el seguimiento de la transición compartida actualiza límites
     * en cada frame y compite con el scroll. Al detenerse vuelve a activarse,
     * así el toque en reposo sigue abriendo el detalle con la animación.
     */
    shareImage: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val reduceMotion = LocalReduceMotion.current
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale = animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.97f else 1f,
        animationSpec = Motion.press(reduceMotion),
        label = "cardPress",
    )
    // Un solo progreso anima el contorno de selección: ancho y color comparten
    // la misma curva, así se ahorra un `Animatable` por tarjeta. Se guarda el
    // `State` y se lee en el dibujo de la tarjeta para no recomponer su
    // contenido en cada frame de la animación.
    val selectionProgress = animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
        label = "cardSelection",
    )
    val borderBaseColor = subtleCardColor()
    val borderSelectedColor = MaterialTheme.colorScheme.primary
    // El texto de accesibilidad se formatea una vez por fondo. La tarjeta se
    // recompone al tocar el corazón, al presionarla o al cambiar la selección,
    // y antes cada pasada volvía a resolver y formatear el recurso.
    // `LocalResources` cambia con la configuración, así que el idioma o la
    // escala de fuente siguen refrescando el texto.
    val resources = LocalResources.current
    val description = remember(
        resources,
        wallpaper.title,
        wallpaper.category,
        wallpaper.author,
    ) {
        resources.getString(
            R.string.wallpaper_card_description,
            wallpaper.title,
            wallpaper.category,
            wallpaper.author,
        )
    }
    val longClickLabel = stringResource(R.string.selection_long_press)
    // `uppercase` recorre la cadena y depende del locale: se cachea por
    // categoría para no repetirlo cuando la tarjeta recomponse por el estado
    // de favorito o la animación de presión.
    val categoryLabel = remember(wallpaper.category) {
        wallpaper.category.uppercase(Locale.ROOT)
    }
    val title = remember(wallpaper.title, highlightQuery) {
        buildAnnotatedString {
            val query = highlightQuery?.trim().orEmpty()
            val start = if (query.isBlank()) -1 else {
                wallpaper.title.indexOf(query, ignoreCase = true)
            }
            if (start < 0) {
                append(wallpaper.title)
            } else {
                append(wallpaper.title.substring(0, start))
                withStyle(
                    SpanStyle(
                        color = Color.Black,
                        background = Color(0xFFFFD54F),
                        fontWeight = FontWeight.Bold,
                    ),
                ) {
                    append(wallpaper.title.substring(start, start + query.length))
                }
                append(wallpaper.title.substring(start + query.length))
            }
        }
    }
    // La etiqueta de prueba se arma una vez por tarjeta: antes se concatenaba
    // en cada recomposición (favorito, presión, selección).
    val testTagValue = remember(wallpaper.id) { "wallpaper-${wallpaper.id}" }
    // El recorte y la escala van en el dibujo, no en un `graphicsLayer`:
    // mantienen las esquinas redondeadas y la respuesta al tacto sin crear un
    // RenderNode por tarjeta visible.
    val cardShape = MaterialTheme.shapes.extraLarge
    // Los callbacks cambian de identidad en cada pasada de la grilla (por
    // ejemplo al marcar un favorito), así que se leen desde el estado más
    // reciente: el modificador de clic se arma una vez por tarjeta en vez de
    // rehacerse en cada recomposición.
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val clickModifier = remember(
        interactionSource,
        onLongClick != null,
        longClickLabel,
    ) {
        if (onLongClick != null) {
            Modifier.combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { currentOnClick() },
                onLongClick = { currentOnLongClick?.invoke() },
                onLongClickLabel = longClickLabel,
            )
        } else {
            Modifier.clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { currentOnClick() },
            )
        }
    }
    Box(
        modifier = modifier
            .cardSurface(
                shape = cardShape,
                cornerRadius = (cardShape as? RoundedCornerShape)?.topStart ?: CornerSize(38.dp),
                press = pressScale,
                selection = selectionProgress,
                baseColor = borderBaseColor,
                selectedColor = borderSelectedColor,
            )
            // Una sola frase para TalkBack en cada tarjeta, en vez de leer
            // piezas sueltas.
            .semantics(mergeDescendants = true) {
                contentDescription = description
                role = Role.Button
                this.selected = selected
            }
            .testTag(testTagValue)
            .then(clickModifier),
    ) {
        WallpaperImage(
            wallpaper,
            isHero = false,
            share = shareImage && !compact,
            dominantColor = dominantColor,
        )
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .fillMaxHeight(0.42f)
                .background(CardBottomScrim),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(if (compact) 8.dp else 12.dp),
        ) {
            Text(
                text = categoryLabel,
                style = MaterialTheme.typography.labelSmallEmphasized,
                color = Color.White.copy(alpha = 0.78f),
            )
            Text(
                text = title,
                style = if (compact) {
                    MaterialTheme.typography.titleSmall
                } else {
                    MaterialTheme.typography.titleMedium
                },
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(52.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(38.dp),
                )
            }
        }
        if (showFavorite) {
            FavoriteButton(
                isFavorite = isFavorite,
                onClick = onToggleFavorite,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
            )
        }
    }
}

@Composable
fun FeaturedCard(
    wallpaper: Wallpaper,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    /**
     * Qué tan lejos está esta página del centro del carrusel: 0 en reposo y
     * ±1 al llegar al borde. Se pasa como función para leer el estado en la
     * fase de dibujo: mover el carrusel no recompone toda la tarjeta.
     */
    pageOffset: () -> Float = { 0f },
    modifier: Modifier = Modifier,
    heroHeight: Dp = HeroHeight,
    /** Ancho real de la página en el carrusel, para pedir la foto a su medida. */
    heroWidth: Dp = heroHeight * HeroWidthRatio,
    dominantColor: WallpaperColor? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val reduceMotion = LocalReduceMotion.current
    val pressed by interactionSource.collectIsPressedAsState()
    // Se entrega el `State`: el dibujo lo lee en su fase y la página no
    // recompone su contenido en cada frame del resorte.
    val pressScale = animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.975f else 1f,
        animationSpec = Motion.press(reduceMotion),
        label = "featuredPress",
    )
    // Igual que la tarjeta normal: una sola resolución por fondo y no en cada
    // recomposición del carrusel o del botón de favorito.
    val resources = LocalResources.current
    val description = remember(
        resources,
        wallpaper.title,
        wallpaper.category,
        wallpaper.author,
    ) {
        resources.getString(
            R.string.wallpaper_featured_description,
            wallpaper.title,
            wallpaper.category,
            wallpaper.author,
        )
    }
    val categoryLabel = remember(wallpaper.category) {
        wallpaper.category.uppercase(Locale.ROOT)
    }
    val authorInitial = remember(wallpaper.author) {
        wallpaper.author.take(1).uppercase(Locale.ROOT)
    }
    val cardShape = MaterialTheme.shapes.extraLarge
    Box(
        modifier = modifier
            .cardShell(
                shape = cardShape,
                press = pressScale,
                borderColor = subtleCardColor(),
            )
            .semantics(mergeDescendants = true) {
                contentDescription = description
                role = Role.Button
            }
            .clickable(interactionSource = interactionSource, indication = null) {
                onClick()
            },
    ) {
        // Parallax: la foto se retrasa respecto al desplazamiento del carrusel
        // y queda detrás de las capas superpuestas. La transformación se
        // dibuja en la misma pasada, sin un RenderNode por página.
        Box(
            Modifier
                .fillMaxSize()
                .then(if (reduceMotion) Modifier else Modifier.heroParallax(pageOffset)),
        ) {
            WallpaperImage(
                wallpaper,
                isHero = true,
                heroHeight = heroHeight,
                heroWidth = heroWidth,
                dominantColor = dominantColor,
            )
        }
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .fillMaxHeight(0.5f)
                .background(FeaturedBottomScrim),
        )
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp),
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.22f),
        ) {
            Text(
                text = stringResource(R.string.wallpaper_featured_badge),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
        FavoriteButton(
            isFavorite = isFavorite,
            onClick = onToggleFavorite,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(20.dp),
        ) {
            Text(
                text = categoryLabel,
                style = MaterialTheme.typography.labelMediumEmphasized,
                color = Color.White.copy(alpha = 0.8f),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = wallpaper.title,
                style = MaterialTheme.typography.headlineLargeEmphasized,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.2f),
                ) {
                    Text(
                        text = authorInitial,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = wallpaper.author,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.9f),
                )
            }
        }
    }
}

@Composable
private fun WallpaperImage(
    wallpaper: Wallpaper,
    isHero: Boolean,
    share: Boolean = true,
    heroHeight: Dp = HeroHeight,
    heroWidth: Dp = heroHeight * HeroWidthRatio,
    dominantColor: WallpaperColor? = null,
) {
    val context = LocalContext.current
    val lite = LocalLiteMode.current
    val placeholderColor = remember(wallpaper.placeholderColor, wallpaper.tags, dominantColor) {
        wallpaper.placeholderColorWith(dominantColor)
    }
    // La tarjeta normal comparte su foto con el detalle; el hero y las filas
    // compactas no, porque pueden convivir con otra copia del mismo fondo.
    // `sharedWallpaperImage` es composable (crea el estado compartido), así que
    // se resuelve en composición y no dentro de un `remember`.
    val sharedModifier = if (isHero || !share) {
        Modifier
    } else {
        Modifier.sharedWallpaperImage(wallpaper.id)
    }
    val heroSize = if (isHero) heroImageSize(heroWidth, heroHeight) else null
    var thumbFallback by remember(
        wallpaper.id,
        wallpaper.thumbnailUrl,
        wallpaper.imageUrl,
    ) { mutableStateOf(false) }
    val thumbSource = if (thumbFallback) wallpaper.imageUrl else wallpaper.thumbnailUrl
    val thumbModel = remember(wallpaper.id, thumbSource, lite) {
        if (thumbSource == wallpaper.thumbnailUrl) {
            wallpaperThumbRequest(context, wallpaper, lite)
        } else {
            wallpaperOriginalThumbRequest(context, wallpaper, lite)
        }
    }
    var heroFallback by remember(
        wallpaper.id,
        wallpaper.displayUrl,
        wallpaper.imageUrl,
    ) { mutableStateOf(false) }
    val heroSource = if (heroFallback) wallpaper.imageUrl else wallpaper.displayUrl
    val heroModel = remember(wallpaper.id, heroSource, heroSize, lite) {
        if (heroSize != null) {
            // El hero es la imagen más grande del feed: en lite se pide más
            // chica y en RGB_565, que es donde más se nota el ahorro.
            val scale = if (lite) 0.6f else 1f
            ImageRequest.Builder(context)
                .data(heroSource)
                .size((heroSize.width * scale).toInt(), (heroSize.height * scale).toInt())
                .apply {
                    if (lite) allowRgb565(true)
                }
                .build()
        } else {
            null
        }
    }
    Box(
        modifier = sharedModifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (!isHero) {
            StatefulImage(
                model = thumbModel,
                // El tile ya describe el contenido por el texto superpuesto.
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholderColor = placeholderColor,
                // En la grilla se muestran muchas tarjetas cargando a la vez: el
                // giro y el fundido se reservan para el hero, que es una sola
                // imagen grande.
                animateLoading = false,
                crossfadeMillis = 0,
                onError = if (thumbSource != wallpaper.imageUrl) {
                    { thumbFallback = true }
                } else {
                    null
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // El hero usa la variante de pantalla; la miniatura queda debajo
            // como adelanto liviano mientras llega la completa.
            val showThumbPlaceholder =
                thumbSource != heroSource && thumbSource != wallpaper.imageUrl
            if (showThumbPlaceholder) {
                StatefulImage(
                    model = thumbModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    placeholderColor = placeholderColor,
                    animateLoading = true,
                    crossfadeMillis = 220,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (heroModel != null) {
                StatefulImage(
                    model = heroModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    placeholderColor = placeholderColor,
                    animateLoading = !showThumbPlaceholder,
                    crossfadeMillis = 220,
                    onError = if (heroSource != wallpaper.imageUrl) {
                        { heroFallback = true }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun FavoriteButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val heartScale = rememberFavoriteBounce(isFavorite)
    // El contenedor se tiñe al marcar: sin favoritos el fondo es neutro y al
    // activar se vuelve rojo de corazón. La forma muta de círculo a gota
    // (cookie de 12 lados) para que el estado se lea también por el contorno,
    // no solo por el color.
    val favoriteContainer by animateColorAsState(
        targetValue = if (isFavorite) {
            Color(0xFFD32F2F).copy(alpha = 0.88f)
        } else {
            Color.Black.copy(alpha = 0.32f)
        },
        animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
        label = "favoriteContainer",
    )
    val favoriteShape = if (isFavorite) {
        scallopedBadgeShape()
    } else {
        CircleShape
    }
    val favoriteState = if (isFavorite) {
        stringResource(R.string.favorite_state_on)
    } else {
        stringResource(R.string.favorite_state_off)
    }
    FilledIconButton(
        onClick = {
            haptics.perform(if (isFavorite) DannXHaptic.Reject else DannXHaptic.Confirm)
            onClick()
        },
        // Mínimo 48 dp para que el dedo acierte y TalkBack lo tome como botón.
        modifier = modifier
            .size(48.dp)
            .semantics { stateDescription = favoriteState },
        shape = favoriteShape,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = favoriteContainer,
            contentColor = Color.White,
        ),
    ) {
        Icon(
            imageVector = if (isFavorite) {
                Icons.Rounded.Favorite
            } else {
                Icons.Rounded.FavoriteBorder
            },
            contentDescription = if (isFavorite) {
                stringResource(R.string.action_remove_favorite)
            } else {
                stringResource(R.string.action_add_favorite)
            },
            modifier = Modifier.graphicsLayer {
                val scale = heartScale()
                scaleX = scale
                scaleY = scale
            },
        )
    }
}
