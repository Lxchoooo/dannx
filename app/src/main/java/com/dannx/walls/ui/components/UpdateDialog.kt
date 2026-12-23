package com.dannx.walls.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.dannx.walls.R
import com.dannx.walls.data.update.ReleaseInfo
import com.dannx.walls.ui.theme.LocalReduceMotion
import com.dannx.walls.ui.theme.Motion
import com.dannx.walls.ui.update.UpdateState

/**
 * Diálogo único del actualizador: comprobar, descargar, verificar e instalar.
 * También es el aviso global al abrir la app con una versión nueva.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UpdateDialog(
    state: UpdateState,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onRetry: () -> Unit,
    onInstall: () -> Unit,
    onOpenRelease: (ReleaseInfo) -> Unit,
) {
    val title = when (state) {
        UpdateState.Idle -> return
        UpdateState.Checking -> stringResource(R.string.update_checking_title)
        is UpdateState.UpToDate -> stringResource(R.string.update_up_to_date_title)
        is UpdateState.Available -> stringResource(
            R.string.update_available_title,
            state.release.version,
        )
        is UpdateState.Downloading -> stringResource(
            R.string.update_downloading_title,
            state.release.version,
        )
        is UpdateState.Ready -> stringResource(
            R.string.update_ready_title,
            state.release.version,
        )
        is UpdateState.Permission -> stringResource(R.string.update_permission_title)
        is UpdateState.Error -> stringResource(R.string.update_error_title)
    }
    AlertDialog(
        onDismissRequest = when (state) {
            is UpdateState.Downloading -> onCancelDownload
            else -> onDismiss
        },
        title = { Text(title, modifier = Modifier.semantics { heading() }) },
        text = {
            val reduceMotion = LocalReduceMotion.current
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .animateContentSize(animationSpec = Motion.spatial(reduceMotion))
                    .verticalScroll(rememberScrollState()),
            ) {
                when (state) {
                    UpdateState.Idle, UpdateState.Checking -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(22.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(text = stringResource(R.string.update_checking))
                        }
                    }

                    is UpdateState.UpToDate -> Text(
                        text = stringResource(R.string.update_up_to_date, state.current),
                    )

                    is UpdateState.Available -> {
                        Text(text = stringResource(R.string.update_available_body))
                        val notes = remember(state.release.notes) {
                            state.release.notes.toPlainReleaseNotes()
                        }
                        if (notes.isNotBlank()) {
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.update_notes),
                                style = MaterialTheme.typography.titleSmallEmphasized,
                                modifier = Modifier.semantics { heading() },
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = notes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    is UpdateState.Downloading -> {
                        Text(
                            text = stringResource(
                                R.string.update_downloading,
                                state.progress,
                            ),
                            style = MaterialTheme.typography.titleMediumEmphasized,
                        )
                        Spacer(Modifier.height(10.dp))
                        LinearWavyProgressIndicator(
                            progress = { state.progress.coerceIn(0, 100) / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics {
                                    stateDescription = "${state.progress.coerceIn(0, 100)}%"
                                },
                        )
                    }

                    is UpdateState.Ready -> Text(
                        text = stringResource(R.string.update_ready),
                    )

                    is UpdateState.Permission -> Text(
                        text = stringResource(R.string.update_permission),
                    )

                    is UpdateState.Error -> {
                        Text(text = state.message)
                        val release = state.release
                        if (release != null) {
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = { onOpenRelease(release) }) {
                                Text(stringResource(R.string.update_open_github))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateState.Available -> TextButton(onClick = onDownload) {
                    Text(stringResource(R.string.update_download))
                }

                is UpdateState.Downloading -> TextButton(onClick = onCancelDownload) {
                    Text(stringResource(R.string.action_cancel))
                }

                is UpdateState.Ready -> TextButton(onClick = onInstall) {
                    Text(stringResource(R.string.update_install))
                }

                is UpdateState.Permission -> TextButton(onClick = onInstall) {
                    Text(stringResource(R.string.update_permission_action))
                }

                is UpdateState.Error -> {
                    if (state.retry != null) {
                        TextButton(onClick = onRetry) {
                            Text(stringResource(R.string.update_retry))
                        }
                    } else {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.update_close))
                        }
                    }
                }

                UpdateState.Idle, UpdateState.Checking, is UpdateState.UpToDate -> {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.update_close))
                    }
                }
            }
        },
        dismissButton = {
            when (state) {
                is UpdateState.Available -> TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.update_later))
                }

                is UpdateState.Downloading -> Unit

                is UpdateState.Ready,
                is UpdateState.Permission -> TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.update_close))
                }

                is UpdateState.Error -> if (state.retry != null) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.update_close))
                    }
                }

                UpdateState.Idle, UpdateState.Checking, is UpdateState.UpToDate -> Unit
            }
        },
    )
}

private val MarkdownImageRegex = Regex("!\\[([^\\]]*)]\\([^)]*\\)")
private val MarkdownLinkRegex = Regex("\\[([^\\]]+)]\\([^)]*\\)")
private val MarkdownCodeRegex = Regex("`([^`]+)`")
private val MarkdownBoldRegex = Regex("\\*\\*(.*?)\\*\\*")
private val MarkdownHeadingRegex = Regex("^#{1,6}\\s*", RegexOption.MULTILINE)
private val MarkdownListRegex = Regex("^[-*]\\s+", RegexOption.MULTILINE)
private val MarkdownBlankLinesRegex = Regex("\\n{3,}")

private fun String.toPlainReleaseNotes(): String = this
    .replace(MarkdownImageRegex, "\$1")
    .replace(MarkdownLinkRegex, "\$1")
    .replace(MarkdownCodeRegex, "\$1")
    .replace(MarkdownBoldRegex, "\$1")
    .replace(MarkdownHeadingRegex, "")
    .replace(MarkdownListRegex, "• ")
    .replace(MarkdownBlankLinesRegex, "\n\n")
    .trim()
