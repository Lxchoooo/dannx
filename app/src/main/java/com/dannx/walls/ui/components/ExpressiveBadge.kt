package com.dannx.walls.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Forma festoneada de doce lóbulos que usa Material 3 Expressive para los
 * íconos de énfasis. Es la misma “cookie” que ya aparece en el onboarding,
 * centralizada para que el resto de la app la comparta.
 *
 * `toShape()` es una función composable que recuerda la ruta según el polígono,
 * así que la forma se pide dentro de la composición, no en una constante.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun scallopedBadgeShape(): Shape = MaterialShapes.Cookie12Sided.toShape()

/**
 * Ícono dentro de una insignia festoneada con color tonal. Reemplaza el cuadro
 * redondeado plano: el contorno orgánico separa el ícono del fondo sin sumar
 * bordes ni sombras.
 */
@Composable
fun ExpressiveIconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(scallopedBadgeShape())
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(iconSize),
        )
    }
}
