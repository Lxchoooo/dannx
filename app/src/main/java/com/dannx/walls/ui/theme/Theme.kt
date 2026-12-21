package com.dannx.walls.ui.theme

import android.animation.ValueAnimator
import android.app.WallpaperManager
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalTonalElevationEnabled
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dannx.walls.data.ColorContrast
import com.dannx.walls.data.ColorPaletteStyle
import com.dannx.walls.data.WALLPAPER_COLOR_SEED
import com.dannx.walls.data.currentSystemWallpaperId

internal val DannXShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(30.dp),
    extraLarge = RoundedCornerShape(38.dp),
)

// El esquema de movimiento no depende del tema: se arma una vez. Durante una
// transición de paleta el tema se recompone en cada frame y antes creaba un
// `MotionScheme` nuevo cada vez.
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val StandardMotionScheme = MotionScheme.standard()

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val ExpressiveMotionScheme = MotionScheme.expressive()

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DannXTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    liteMode: Boolean = false,
    colorSeed: String = WALLPAPER_COLOR_SEED,
    paletteStyle: ColorPaletteStyle = ColorPaletteStyle.TONAL_SPOT,
    contrastLevel: ColorContrast = ColorContrast.STANDARD,
    amoled: Boolean = false,
    syncWithWallpaper: Boolean = true,
    activeWallpaperColor: String = "",
    activeSystemWallpaperId: Int = -1,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    // Con color del sistema y sin un fondo aplicado desde DannX no hace falta
    // volver a generar nada: Android ya calculó el esquema que el usuario
    // espera. Si hay un fondo aplicado desde la app, se usa su color guardado
    // (validado contra el fondo actual) para que el tema lo siga al instante.
    val hasActiveWallpaper = activeWallpaperColor.isNotBlank() &&
        activeSystemWallpaperId >= 0
    val useSystemScheme = dynamicColor &&
        syncWithWallpaper &&
        colorSeed.isBlank() &&
        !hasActiveWallpaper &&
        paletteStyle == ColorPaletteStyle.TONAL_SPOT &&
        contrastLevel == ColorContrast.STANDARD &&
        !amoled &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    // Leer el color del fondo de pantalla es una llamada al sistema: solo se
    // hace cuando de verdad se usa como semilla.
    val seed = if (!dynamicColor || useSystemScheme) DefaultSeed else {
        rememberSeedColor(
            colorSeed = colorSeed,
            darkTheme = darkTheme,
            activeWallpaperColor = activeWallpaperColor,
            activeSystemWallpaperId = activeSystemWallpaperId,
        )
    }
    val target = remember(
        dynamicColor,
        darkTheme,
        seed,
        paletteStyle,
        contrastLevel,
        amoled,
        useSystemScheme,
    ) {
        when {
            !dynamicColor -> if (darkTheme) DarkColors else LightColors
            useSystemScheme -> if (darkTheme) {
                dynamicDarkColorScheme(context)
            } else {
                dynamicLightColorScheme(context)
            }

            else -> materialScheme(
                seed = seed,
                dark = darkTheme,
                style = paletteStyle,
                contrast = contrastLevel,
                amoled = amoled,
            )
        }
    }
    // Lite o "quitar animaciones" del sistema: los dos apagan los resortes. Se
    // vuelve a leer al reanudar para tomar el cambio sin reiniciar la app.
    var systemAnimations by remember { mutableStateOf(animatorsEnabled()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) systemAnimations = animatorsEnabled()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val reduceMotion = liteMode || !systemAnimations
    val colors = rememberAnimatedScheme(target, enabled = !reduceMotion)
    // En negro puro el tinte de elevación volvería a iluminar el fondo.
    CompositionLocalProvider(
        LocalLiteMode provides liteMode,
        LocalReduceMotion provides reduceMotion,
        LocalTonalElevationEnabled provides !amoled,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colors,
            motionScheme = if (reduceMotion) StandardMotionScheme else ExpressiveMotionScheme,
            typography = DannXTypography,
            shapes = DannXShapes,
        ) {
            // El texto sin estilo hereda el default de material3, que no trae
            // familia: se dibujaba con la fuente del sistema en vez de con
            // Google Sans Flex. Con este valor por defecto toda la app escribe
            // con la misma tipografía aunque un Text no pida estilo.
            CompositionLocalProvider(
                LocalTextStyle provides MaterialTheme.typography.bodyMedium,
            ) {
                content()
            }
        }
    }
}

/**
 * Resuelve de dónde sale el color semilla: un preset guardado, el fondo
 * aplicado desde DannX (el activo) o, como último recurso, el fondo del
 * sistema y su acento. Devuelve null si no hay ningún color válido.
 */
internal fun resolveSeedColor(
    colorSeed: String,
    activeWallpaperColor: String,
    activeWallpaperMatches: Boolean,
    wallpaperColor: Color?,
): Color? =
    parseSeedColor(colorSeed)
        ?: parseSeedColor(activeWallpaperColor).takeIf { activeWallpaperMatches }
        ?: wallpaperColor

@Composable
internal fun rememberSeedColor(
    colorSeed: String,
    darkTheme: Boolean,
    activeWallpaperColor: String = "",
    activeSystemWallpaperId: Int = -1,
): Color {
    // Un preset explícito no depende del fondo del sistema: devolverlo antes
    // de registrar el listener y de leer WallpaperManager evita trabajo en el
    // arranque y en cada cambio de fondo ajeno a la app.
    parseSeedColor(colorSeed)?.let { return it }
    val context = LocalContext.current
    // Recompute when the system wallpaper changes outside the app, so the
    // palette follows without restarting. Reads stay on the main thread via
    // the listener callback; no work is done during composition beyond the
    // cached lookup.
    var wallpaperTick by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val manager = WallpaperManager.getInstance(context)
        val listener = WallpaperManager.OnColorsChangedListener { _, _ ->
            wallpaperTick += 1
        }
        manager.addOnColorsChangedListener(listener, android.os.Handler(android.os.Looper.getMainLooper()))
        onDispose { manager.removeOnColorsChangedListener(listener) }
    }
    @Suppress("UNUSED_EXPRESSION")
    wallpaperTick
    return remember(
        context,
        darkTheme,
        activeWallpaperColor,
        activeSystemWallpaperId,
        wallpaperTick,
    ) {
        val activeMatches = parseSeedColor(activeWallpaperColor) != null &&
            activeSystemWallpaperId >= 0 &&
            currentSystemWallpaperId(context) == activeSystemWallpaperId
        resolveSeedColor(
            colorSeed = "",
            activeWallpaperColor = activeWallpaperColor,
            activeWallpaperMatches = activeMatches,
            wallpaperColor = if (activeMatches) null else wallpaperSeed(context),
        ) ?: systemSeed(context, darkTheme)
    }
}

/** Escala de animaciones del sistema; en versiones viejas se asume activa. */
private fun animatorsEnabled(): Boolean =
    runCatching { ValueAnimator.areAnimatorsEnabled() }.getOrDefault(true)

private fun wallpaperSeed(context: android.content.Context): Color? =
    runCatching {
        WallpaperManager.getInstance(context)
            .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            ?.primaryColor
    }.getOrNull()?.let { Color(it.toArgb()) }

private fun systemSeed(context: android.content.Context, darkTheme: Boolean): Color {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return DefaultSeed
    return if (darkTheme) dynamicDarkColorScheme(context).primary else {
        dynamicLightColorScheme(context).primary
    }
}

/**
 * Cambia los colores con un spring corto. En Lite se devuelve el esquema
 * destino sin animar para no gastar frames.
 */
@Composable
private fun rememberAnimatedScheme(target: ColorScheme, enabled: Boolean): ColorScheme {
    if (!enabled) return target
    var previous by remember { mutableStateOf(target) }
    var current by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(target) {
        if (current != target) {
            previous = current
            current = target
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }
    val fraction = progress.value
    return if (fraction >= 1f) current else interpolateScheme(previous, current, fraction)
}
