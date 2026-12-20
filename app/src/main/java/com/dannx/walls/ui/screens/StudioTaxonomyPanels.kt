package com.dannx.walls.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dannx.walls.R
import com.dannx.walls.UiState
import com.dannx.walls.data.WallpaperCategory
import com.dannx.walls.data.WallpaperCollection
import com.dannx.walls.data.collectAllTags
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion
import com.dannx.walls.ui.theme.MotionDuration
import java.util.Locale

/**
 * Flecha de reordenar del Estudio: al presionarla se achica un toque y, al
 * soltar, da un paso corto en su dirección. En movimiento reducido el icono
 * queda quieto y solo responde el botón.
 */
@Composable
internal fun ReorderArrowButton(
    up: Boolean,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceMotion) 0.88f else 1f,
        animationSpec = Motion.press(reduceMotion),
        label = "reorderArrowPress",
    )
    val nudge by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceMotion) {
            if (up) -2f else 2f
        } else {
            0f
        },
        animationSpec = Motion.spatial(reduceMotion),
        label = "reorderArrowNudge",
    )
    IconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
    ) {
        Icon(
            imageVector = if (up) {
                Icons.Rounded.KeyboardArrowUp
            } else {
                Icons.Rounded.KeyboardArrowDown
            },
            contentDescription = contentDescription,
            tint = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            },
            modifier = Modifier.graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                translationY = nudge.dp.toPx()
            },
        )
    }
}

@Composable
internal fun CategoriesPanel(
    state: UiState,
    onCreate: (String) -> Unit,
    onEdit: (WallpaperCategory) -> Unit,
    onMove: (String, Int) -> Unit,
    onDelete: (WallpaperCategory) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    val studioWalls = rememberStudioWallpapers(state)
    val counts = remember(studioWalls) {
        buildMap<String, Int> {
            studioWalls.forEach { wallpaper ->
                val id = wallpaper.categoryId ?: return@forEach
                this[id] = (this[id] ?: 0) + 1
            }
        }
    }
    Text(
        stringResource(R.string.studio_categories),
        style = MaterialTheme.typography.headlineMediumEmphasized,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.studio_categories_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.weight(1f),
            label = { Text(stringResource(R.string.studio_new_category)) },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
        )
        Spacer(Modifier.width(8.dp))
        IconButton(
            onClick = {
                onCreate(name)
                name = ""
            },
            enabled = name.isNotBlank() && !state.studioBusy,
        ) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = stringResource(R.string.studio_create_category),
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    if (state.categories.isEmpty()) {
        Text(
            text = stringResource(R.string.studio_categories_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    state.categories.forEachIndexed { index, category ->
        val count = counts[category.id] ?: 0
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Category,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(category.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = pluralStringResource(R.plurals.wallpapers_count, count, count),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ReorderArrowButton(
                up = true,
                contentDescription = stringResource(R.string.studio_move_up),
                enabled = index > 0 && !state.studioBusy,
                onClick = { onMove(category.id, -1) },
            )
            ReorderArrowButton(
                up = false,
                contentDescription = stringResource(R.string.studio_move_down),
                enabled = index < state.categories.lastIndex && !state.studioBusy,
                onClick = { onMove(category.id, 1) },
            )
            IconButton(onClick = { onEdit(category) }) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.studio_rename),
                )
            }
            IconButton(onClick = { onDelete(category) }) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
        HorizontalDivider()
    }
}

/**
 * Vista previa de los tags cargados en un formulario. El primero queda
 * destacado porque es el principal: es el que aparece en la fila de Inicio.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagPreviewChips(tags: List<String>) {
    if (tags.isEmpty()) return
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tags.forEachIndexed { index, tag ->
            val primary = index == 0
            // El chip principal se funde a primaryContainer sin saltos; el
            // resto queda en surfaceVariant. En movimiento reducido salta.
            val reduceMotion = LocalReduceMotion.current
            val chipColor by animateColorAsState(
                targetValue = if (primary) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
                label = "tagPreviewColor",
            )
            val chipContent by animateColorAsState(
                targetValue = if (primary) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = Motion.fade(reduceMotion, MotionDuration.Medium),
                label = "tagPreviewContent",
            )
            Surface(
                shape = CircleShape,
                color = chipColor,
                contentColor = chipContent,
            ) {
                Text(
                    text = "#$tag",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (primary) FontWeight.Bold else null,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
internal fun TagsPanel(
    state: UiState,
    onCreate: () -> Unit,
    onEdit: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClearRule: (String) -> Unit,
) {
    val studioWalls = rememberStudioWallpapers(state)
    val counts = remember(studioWalls) {
        collectAllTags(studioWalls)
    }
    // Las reglas y los tags huérfanos se dibujan en el mismo panel: un solo
    // índice de nombres evita recorrer `state.categories` por cada fila.
    val categoryNamesById = remember(state.categories) {
        buildMap<String, String> {
            state.categories.forEach { category ->
                if (category.id !in this) this[category.id] = category.name
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.studio_section_tags),
            style = MaterialTheme.typography.headlineMediumEmphasized,
            modifier = Modifier.weight(1f),
        )
        Button(onClick = onCreate, shape = CircleShape) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.studio_create_tag))
        }
    }
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.studio_tags_help_section),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(12.dp))
    if (counts.isEmpty() && state.tagCategories.isEmpty()) {
        Text(
            text = stringResource(R.string.studio_tags_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    var tagQuery by rememberSaveable { mutableStateOf("") }
    // `collectAllTags` ya entrega el catálogo ordenado por su clave
    // normalizada: no hay que reordenarlo ni volver a pasar cada etiqueta a
    // minúsculas. Cada tecla solo filtra la lista ya ordenada.
    val visibleTags = remember(counts, tagQuery) {
        val term = tagQuery.trim()
        if (term.isEmpty()) {
            counts
        } else {
            // `contains(ignoreCase = true)` compara carácter a carácter sin
            // crear una minúscula nueva por etiqueta y por tecla.
            counts.filter { it.first.contains(term, ignoreCase = true) }
        }
    }
    OutlinedTextField(
        value = tagQuery,
        onValueChange = { tagQuery = it },
        label = { Text(stringResource(R.string.studio_tags_search)) },
        leadingIcon = {
            Icon(Icons.Rounded.Search, contentDescription = null)
        },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    if (visibleTags.isEmpty()) {
        Text(
            text = stringResource(R.string.studio_tags_search_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    visibleTags.forEach { (tag, count) ->
        val ruleName = state.tagCategory(tag)?.let { rule ->
            rule.categoryName.takeIf { it.isNotBlank() }
                ?: categoryNamesById[rule.categoryId]
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.LocalOffer,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(tag, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = pluralStringResource(R.plurals.wallpapers_count, count, count),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (ruleName != null) {
                    Text(
                        text = stringResource(R.string.studio_tag_rule_badge, ruleName),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            IconButton(onClick = { onEdit(tag) }) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.studio_edit_tag),
                )
            }
            IconButton(onClick = { onDelete(tag) }) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
        HorizontalDivider()
    }

    // Reglas que quedaron apuntando a etiquetas que ya no usa ningún fondo.
    // El conjunto de claves se arma una vez y evita comparar cada regla con
    // todos los tags del estudio.
    val countKeys = remember(counts) {
        counts.mapTo(hashSetOf()) { it.first.lowercase(Locale.ROOT) }
    }
    val orphanRules = remember(state.tagCategories, countKeys) {
        state.tagCategories.filter { rule ->
            rule.displayTag.lowercase(Locale.ROOT) !in countKeys
        }
    }
    if (orphanRules.isNotEmpty()) {
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.studio_tag_rules_orphans),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.studio_tag_rules_orphans_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        orphanRules.forEach { rule ->
            val categoryName = rule.categoryName.takeIf { it.isNotBlank() }
                ?: categoryNamesById[rule.categoryId]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(rule.displayTag, style = MaterialTheme.typography.bodyLarge)
                    if (categoryName != null) {
                        Text(
                            text = stringResource(R.string.studio_tag_rule_badge, categoryName),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextButton(onClick = { onClearRule(rule.displayTag) }) {
                    Text(stringResource(R.string.studio_tag_rule_clear))
                }
            }
        }
    }
}

@Composable
internal fun CollectionsPanel(
    state: UiState,
    onCreate: () -> Unit,
    onEdit: (WallpaperCollection) -> Unit,
    onDelete: (WallpaperCollection) -> Unit,
    onManageWalls: (WallpaperCollection) -> Unit,
    onOrder: (WallpaperCollection) -> Unit,
    onOpen: (WallpaperCollection) -> Unit,
) {
    val myCollections = remember(
        state.isDemo,
        state.collectionItems,
        state.session,
    ) { state.myCollections }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.studio_collections),
            style = MaterialTheme.typography.headlineMediumEmphasized,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        Button(onClick = onCreate, shape = CircleShape) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_create))
        }
    }
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.studio_collections_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(12.dp))
    if (myCollections.isEmpty()) {
        Text(
            text = stringResource(R.string.studio_collections_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    myCollections.forEach { collection ->
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(collection.name, style = MaterialTheme.typography.titleMedium)
                        val visibility = if (collection.isPublic) {
                            stringResource(R.string.collection_public)
                        } else {
                            stringResource(R.string.collection_private_badge)
                        }
                        Text(
                            text = pluralStringResource(
                                R.plurals.collection_meta,
                                collection.wallpaperIds.size,
                                collection.wallpaperIds.size,
                                visibility,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onEdit(collection) }) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.studio_edit),
                        )
                    }
                    IconButton(onClick = { onDelete(collection) }) {
                        Icon(
                            Icons.Rounded.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                if (collection.description.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = collection.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onManageWalls(collection) }) {
                        Text(stringResource(R.string.studio_walls))
                    }
                    OutlinedButton(onClick = { onOrder(collection) }) {
                        Text(stringResource(R.string.studio_order))
                    }
                    OutlinedButton(onClick = { onOpen(collection) }) {
                        Text(stringResource(R.string.studio_open))
                    }
                }
            }
        }
    }
}
