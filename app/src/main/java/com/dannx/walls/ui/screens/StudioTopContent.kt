package com.dannx.walls.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dannx.walls.R
import com.dannx.walls.UiState

@Composable
internal fun StudioHeader(
    state: UiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSignOutRequest: () -> Unit,
) {
    val session = state.session
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_back), style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.weight(1f))
            if (session != null) {
                Text(
                    text = session.email,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 8.dp),
                )
                FilledTonalIconButton(onClick = onRefresh) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.studio_refresh),
                    )
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalIconButton(onClick = onSignOutRequest) {
                    Icon(
                        Icons.Rounded.Logout,
                        contentDescription = stringResource(R.string.settings_sign_out),
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.studio_title),
            style = MaterialTheme.typography.displayMediumEmphasized,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = if (session == null) {
                stringResource(R.string.studio_subtitle)
            } else {
                stringResource(R.string.studio_subtitle_admin)
            },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(18.dp))
    }
}

internal fun LazyListScope.studioOverviewItem(
    state: UiState,
    onOpenPublish: () -> Unit,
    onOpenArchived: () -> Unit,
    onOpenFeatured: () -> Unit,
    onOpenFeaturedOrder: () -> Unit,
    onOpenTrash: () -> Unit,
) {
    item(key = "studio-overview") {
        Column {
            StudioOverview(
                state = state,
                onOpenPublish = onOpenPublish,
                onOpenArchived = onOpenArchived,
                onOpenFeatured = onOpenFeatured,
                onOpenFeaturedOrder = onOpenFeaturedOrder,
                onOpenTrash = onOpenTrash,
            )
            Spacer(Modifier.height(14.dp))
        }
    }
}

internal fun LazyListScope.studioTabsItem(
    selected: StudioSection,
    onSelect: (StudioSection) -> Unit,
) {
    item(key = "studio-tabs") {
        Column {
            StudioTabs(
                selected = selected,
                onSelect = onSelect,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

internal fun LazyListScope.studioBusyItem() {
    item(key = "studio-busy") {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.studio_saving),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
