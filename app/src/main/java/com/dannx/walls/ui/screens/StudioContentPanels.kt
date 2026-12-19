package com.dannx.walls.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.dannx.walls.R
import com.dannx.walls.UiState

@Composable
internal fun ContentPanel(
    state: UiState,
    onSave: (String, String, Boolean) -> Unit,
) {
    var tagline by rememberSaveable(state.appSettings.tagline) {
        mutableStateOf(state.appSettings.tagline)
    }
    var bannerText by rememberSaveable(state.appSettings.bannerText) {
        mutableStateOf(state.appSettings.bannerText)
    }
    var bannerEnabled by rememberSaveable(state.appSettings.bannerEnabled) {
        mutableStateOf(state.appSettings.bannerEnabled)
    }

    Text(
        stringResource(R.string.studio_content),
        style = MaterialTheme.typography.headlineMediumEmphasized,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.studio_content_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(14.dp))
    OutlinedTextField(
        value = tagline,
        onValueChange = { tagline = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.studio_tagline)) },
        supportingText = { Text(stringResource(R.string.studio_tagline_hint)) },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
    )
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(
        value = bannerText,
        onValueChange = { bannerText = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.studio_banner_text)) },
        supportingText = { Text(stringResource(R.string.studio_banner_hint)) },
        minLines = 3,
        maxLines = 5,
        shape = MaterialTheme.shapes.medium,
    )
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.studio_banner_enabled),
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = bannerEnabled,
            onCheckedChange = { bannerEnabled = it },
        )
    }
    Spacer(Modifier.height(18.dp))
    ContentPreview(
        state = state,
        tagline = tagline,
        bannerText = bannerText,
        bannerEnabled = bannerEnabled,
    )
    Spacer(Modifier.height(14.dp))
    Button(
        onClick = { onSave(tagline, bannerText, bannerEnabled) },
        enabled = !state.studioBusy,
        shape = CircleShape,
    ) {
        Text(stringResource(R.string.studio_save_content))
    }
}

@Composable
private fun ContentPreview(
    state: UiState,
    tagline: String,
    bannerText: String,
    bannerEnabled: Boolean,
) {
    val previewTagline = tagline.ifBlank { stringResource(R.string.home_tagline) }
    val featured = remember(state.wallpapers) { state.featured.take(3) }

    Text(
        text = stringResource(R.string.studio_content_preview),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text = stringResource(R.string.studio_content_preview_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = previewTagline,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            if (bannerEnabled && bannerText.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                ) {
                    Text(
                        text = bannerText,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
            if (featured.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    featured.forEach { wallpaper ->
                        AsyncImage(
                            model = wallpaper.thumbnailUrl,
                            contentDescription = wallpaper.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .height(110.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun FeaturedOrderPanel(
    state: UiState,
    onMove: (String, Int) -> Unit,
) {
    val studioWalls = rememberStudioWallpapers(state)
    val featured = remember(studioWalls) {
        studioWalls
            .filter { it.featured && !it.isArchived }
            .sortedBy { it.featuredPosition }
    }

    Text(
        stringResource(R.string.studio_featured_order),
        style = MaterialTheme.typography.headlineMediumEmphasized,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.studio_featured_order_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(12.dp))
    if (featured.isEmpty()) {
        Text(
            text = stringResource(R.string.studio_featured_order_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    featured.forEachIndexed { index, wallpaper ->
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(24.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = wallpaper.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.categoryNameFor(wallpaper),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = { onMove(wallpaper.id, -1) },
                    enabled = index > 0 && !state.studioBusy,
                ) {
                    Icon(
                        Icons.Rounded.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.studio_move_up),
                    )
                }
                IconButton(
                    onClick = { onMove(wallpaper.id, 1) },
                    enabled = index < featured.lastIndex && !state.studioBusy,
                ) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.studio_move_down),
                    )
                }
            }
        }
    }
}
