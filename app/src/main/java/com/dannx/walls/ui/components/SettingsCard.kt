package com.dannx.walls.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion

/**
 * Color del contorno fino que comparten las tarjetas de Ajustes, del Estudio y
 * del resto de la app. Se memoriza por color del tema para no copiar el color
 * en cada recomposición (la tarjeta destacada lo consulta en cada frame de su
 * animación de selección).
 */
@Composable
internal fun subtleCardColor(): Color {
    val color = MaterialTheme.colorScheme.outlineVariant
    return remember(color) {
        color.copy(alpha = 0.6f)
    }
}

/**
 * Contorno fino compartido por las tarjetas de Ajustes y del Estudio. Antes
 * cada tarjeta creaba su propio `BorderStroke` y una copia del color en cada
 * recomposición.
 */
@Composable
internal fun subtleCardBorder(): BorderStroke {
    val color = subtleCardColor()
    return remember(color) {
        BorderStroke(1.dp, color)
    }
}

/** Tarjeta de Ajustes con el contorno fino que comparten las del resto de la app. */
@Composable
fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = subtleCardBorder(),
        content = content,
    )
}

/** Contenedor redondeado del ícono que encabeza una tarjeta de Ajustes. */
@Composable
fun SettingsIcon(icon: ImageVector) {
    ExpressiveIconBadge(
        icon = icon,
        size = 42.dp,
        iconSize = 21.dp,
    )
}

/**
 * Fila estándar de Ajustes: ícono, título, pista y un control al final.
 *
 * Con `checked` la fila entera es el interruptor (el toque en cualquier punto
 * conmuta) y el [Switch] va decorativo al final; sin `checked`, el control es
 * el contenido de `trailing` (un botón de acción, por ejemplo). `extra` agrega
 * líneas bajo la pista, como el uso de caché.
 */
@Composable
fun SettingsRow(
    icon: ImageVector,
    title: String,
    hint: String,
    modifier: Modifier = Modifier,
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    extra: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val toggleModifier = if (checked != null) {
        Modifier.toggleable(
            value = checked,
            role = Role.Switch,
            onValueChange = { onCheckedChange?.invoke(it) },
        )
    } else {
        Modifier
    }
    // El ícono confirma el estado con un paso corto: al activar, la insignia
    // se agranda levemente con rebote; al desactivar vuelve al reposo. En
    // movimiento reducido no hay escala.
    val reduceMotion = LocalReduceMotion.current
    val iconScale by animateFloatAsState(
        targetValue = if (checked == true && !reduceMotion) 1.12f else 1f,
        animationSpec = Motion.bouncy(reduceMotion),
        label = "settingsIconScale",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(toggleModifier)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
            },
        ) {
            SettingsIcon(icon)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            extra?.invoke()
        }
        if (checked != null || trailing != null) {
            Spacer(Modifier.width(12.dp))
        }
        if (checked != null) {
            Switch(checked = checked, onCheckedChange = null)
        } else {
            trailing?.invoke()
        }
    }
}

/** Título y descripción de una tarjeta, junto a su ícono. */
@Composable
fun SettingsCardHeader(
    icon: ImageVector,
    title: String,
    hint: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIcon(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
            Text(
                hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
