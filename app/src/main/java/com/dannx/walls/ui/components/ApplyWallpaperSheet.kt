package com.dannx.walls.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dannx.walls.R
import com.dannx.walls.util.WallpaperTarget
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion

/** Selector de destino reutilizado por la ficha y por el editor. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApplyWallpaperSheet(
    onDismiss: () -> Unit,
    onPick: (WallpaperTarget) -> Unit,
    onPickLive: (() -> Unit)? = null,
) {
    BackdropGlass {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            containerColor = BottomSheetDefaults.ContainerColor.copy(
                alpha = GlassSheetAlpha,
            ),
            contentColor = MaterialTheme.colorScheme.onSurface,
            dragHandle = { ExpressiveSheetDragHandle() },
        ) {
            val reduceMotion = LocalReduceMotion.current
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = Motion.spatial(reduceMotion))
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Text(
                    text = stringResource(R.string.apply_sheet_title),
                    style = MaterialTheme.typography.headlineMediumEmphasized,
                )
                Spacer(Modifier.height(12.dp))
                ApplyOption(
                    icon = Icons.Rounded.Smartphone,
                    title = stringResource(R.string.apply_system),
                    hint = stringResource(R.string.apply_system_hint),
                    onClick = { onPick(WallpaperTarget.SYSTEM) },
                )
                Spacer(Modifier.height(8.dp))
                ApplyOption(
                    icon = Icons.Rounded.Lock,
                    title = stringResource(R.string.apply_lock),
                    hint = stringResource(R.string.apply_lock_hint),
                    onClick = { onPick(WallpaperTarget.LOCK) },
                )
                Spacer(Modifier.height(8.dp))
                ApplyOption(
                    icon = Icons.Rounded.Wallpaper,
                    title = stringResource(R.string.apply_both),
                    hint = stringResource(R.string.apply_both_hint),
                    onClick = { onPick(WallpaperTarget.BOTH) },
                )
                if (onPickLive != null) {
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = stringResource(R.string.apply_live_section),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    ApplyOption(
                        icon = Icons.Rounded.Animation,
                        title = stringResource(R.string.apply_live),
                        hint = stringResource(R.string.apply_live_hint),
                        onClick = onPickLive,
                    )
                }
            }
        }
    }
}

@Composable
private fun ApplyOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    hint: String,
    onClick: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    var pressed by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.97f else 1f,
        animationSpec = Motion.press(reduceMotion),
        label = "applyOptionPress",
    )
    val iconNudge by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 2f else 0f,
        animationSpec = Motion.spatial(reduceMotion),
        label = "applyOptionIconNudge",
    )
    val interactionSource = remember { MutableInteractionSource() }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> pressed = true
                is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
            }
        }
    }
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
        interactionSource = interactionSource,
        border = subtleCardBorder(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.graphicsLayer {
                    translationX = iconNudge.dp.toPx()
                },
            ) {
                ExpressiveIconBadge(
                    icon = icon,
                    size = 44.dp,
                    iconSize = 22.dp,
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMediumEmphasized)
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
