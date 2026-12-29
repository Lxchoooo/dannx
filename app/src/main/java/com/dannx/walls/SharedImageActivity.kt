package com.dannx.walls

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.ui.components.ExpressiveFilterChip
import com.dannx.walls.ui.editor.WallpaperEditorScreen
import com.dannx.walls.ui.theme.DannXTheme
import com.dannx.walls.util.WallpaperFiles
import com.dannx.walls.util.WallpaperTarget
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Recibe una o varias imágenes desde el menú Compartir de Android. */
class SharedImageActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val imageUris = intent?.sharedImageUris().orEmpty()
        setContent {
            DannXTheme {
                SharedImageScreen(imageUris = imageUris, onClose = { finish() })
            }
        }
    }
}

private sealed interface ApplyResult {
    data class Done(val applied: Int, val total: Int) : ApplyResult
    data object Failed : ApplyResult
}

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
private fun SharedImageScreen(imageUris: List<Uri>, onClose: () -> Unit) {
    val context = LocalContext.current
    val files = remember(context) { WallpaperFiles(context) }
    val scope = rememberCoroutineScope()
    var target by rememberSaveable { mutableStateOf(WallpaperTarget.BOTH) }
    var applying by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ApplyResult?>(null) }
    // Un link https recién se descarga (vista previa o al aplicar) después
    // de que la persona confirma ver el anfitrión: abrir la pantalla no
    // debe pegarle al servidor de un tercero sin un toque explícito.
    var externalConfirmed by remember { mutableStateOf(false) }
    val hasExternal = imageUris.any { it.scheme == "https" }
    // Se guarda la ruta (String) y no el File: así el editor sobrevive a una
    // rotación o a que el sistema rehaga la Activity sin perder el temporal.
    var editorSourcePath by rememberSaveable { mutableStateOf<String?>(null) }
    var preparingEdit by remember { mutableStateOf(false) }
    val sharedTitle = stringResource(R.string.shared_image_title)
    val activity = LocalActivity.current

    fun closeEditor(file: File) {
        editorSourcePath = null
        scope.launch(Dispatchers.IO) { runCatching { file.delete() } }
    }

    val editingFile = editorSourcePath?.let(::File)
    if (editingFile != null && imageUris.isNotEmpty()) {
        DisposableEffect(editingFile) {
            onDispose {
                // En una rotación el editor vuelve a montarse con la misma
                // ruta: borrar acá dejaría el editor sin imagen.
                if (activity?.isChangingConfigurations != true) {
                    scope.launch(Dispatchers.IO) { runCatching { editingFile.delete() } }
                }
            }
        }
        val uri = imageUris.first()
        val synthetic = remember(uri) {
            Wallpaper(
                id = "shared-${uri.hashCode()}",
                title = sharedTitle,
                category = "",
                imageUrl = uri.toString(),
            )
        }
        // El editor aplica por su cuenta (con su selector de destino): al
        // volver solo queda cerrar esta pantalla.
        WallpaperEditorScreen(
            wallpaper = synthetic,
            preparedSource = editingFile,
            onBack = { closeEditor(editingFile) },
            onApplied = { _, _ ->
                closeEditor(editingFile)
                onClose()
            },
            onAppliedLive = {
                closeEditor(editingFile)
                onClose()
            },
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.shared_image_title),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        modifier = Modifier.semantics { heading() },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_cancel),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (imageUris.isEmpty()) {
                Text(
                    text = stringResource(R.string.shared_image_error),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                )
                Button(onClick = onClose) {
                    Text(stringResource(R.string.action_close))
                }
            } else {
                SharedImagePreview(
                    imageUris = imageUris,
                    externalConfirmed = externalConfirmed,
                    onConfirmExternal = { externalConfirmed = true },
                )
                Text(
                    text = if (imageUris.size > 1) {
                        stringResource(R.string.shared_image_body_many, imageUris.size)
                    } else {
                        stringResource(R.string.shared_image_body)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.apply_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    WallpaperTarget.entries.forEach { option ->
                        ExpressiveFilterChip(
                            selected = target == option,
                            onClick = { target = option },
                            label = { Text(stringResource(targetLabel(option))) },
                        )
                    }
                }
                if (imageUris.size == 1) {
                    // Editar antes de aplicar, con los ajustes del editor de
                    // la app. Solo una imagen: el editor trabaja de a una.
                    OutlinedButton(
                        onClick = {
                            preparingEdit = true
                            scope.launch {
                                try {
                                    editorSourcePath = files.copySharedImage(imageUris.first()).absolutePath
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (_: Exception) {
                                    result = ApplyResult.Failed
                                }
                                preparingEdit = false
                            }
                        },
                        enabled = !applying && !preparingEdit &&
                            (!hasExternal || externalConfirmed),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (preparingEdit) {
                            LoadingIndicator(Modifier.size(18.dp))
                            Text(
                                text = stringResource(R.string.shared_image_edit_preparing),
                                modifier = Modifier.padding(start = 10.dp),
                            )
                        } else {
                            Text(stringResource(R.string.shared_image_edit))
                        }
                    }
                }
                Button(
                    onClick = {
                        applying = true
                        result = null
                        scope.launch {
                            result = try {
                                ApplyResult.Done(files.setAsWallpaper(imageUris, target), imageUris.size)
                            } catch (error: CancellationException) {
                                // Cancelar la corrutina no es un fallo de aplicar
                                // el fondo: no se reporta como ApplyResult.Failed.
                                throw error
                            } catch (_: Throwable) {
                                ApplyResult.Failed
                            }
                            applying = false
                        }
                    },
                    enabled = !applying && (!hasExternal || externalConfirmed),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (applying) {
                        LoadingIndicator(Modifier.size(18.dp))
                        Text(
                            text = stringResource(R.string.shared_image_applying),
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    } else {
                        Text(stringResource(R.string.shared_image_apply))
                    }
                }
                result?.let { outcome ->
                    val success = outcome is ApplyResult.Done &&
                        outcome.applied == outcome.total
                    Text(
                        text = when (outcome) {
                            is ApplyResult.Done -> if (outcome.total > 1) {
                                stringResource(
                                    R.string.shared_image_applied_many,
                                    outcome.applied,
                                    outcome.total,
                                )
                            } else {
                                stringResource(R.string.shared_image_applied)
                            }
                            ApplyResult.Failed -> stringResource(R.string.shared_image_error)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (success) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SharedImagePreview(
    imageUris: List<Uri>,
    externalConfirmed: Boolean,
    onConfirmExternal: () -> Unit,
) {
    val description = stringResource(R.string.shared_image_preview)
    val context = LocalContext.current
    fun needsConfirmation(uri: Uri): Boolean =
        uri.scheme == "https" && !externalConfirmed
    if (imageUris.size == 1) {
        val uri = imageUris.first()
        if (needsConfirmation(uri)) {
            ExternalImagePlaceholder(
                uri = uri,
                onConfirm = onConfirmExternal,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(24.dp)),
            )
        } else {
            val model = remember(uri) {
                ImageRequest.Builder(context).data(uri).size(1080, 1920).build()
            }
            AsyncImage(
                model = model,
                contentDescription = description,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(24.dp)),
            )
        }
    } else {
        // Mostrar todas las imágenes que se van a aplicar: antes se veían
        // solo tres y una cuarta, invisible, terminaba siendo el fondo.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            imageUris.forEach { uri ->
                if (needsConfirmation(uri)) {
                    ExternalImagePlaceholder(
                        uri = uri,
                        onConfirm = null,
                        modifier = Modifier
                            .width(88.dp)
                            .aspectRatio(9f / 16f)
                            .clip(RoundedCornerShape(16.dp)),
                    )
                } else {
                    val model = remember(uri) {
                        ImageRequest.Builder(context).data(uri).size(264, 469).build()
                    }
                    AsyncImage(
                        model = model,
                        contentDescription = description,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(88.dp)
                            .aspectRatio(9f / 16f)
                            .clip(RoundedCornerShape(16.dp)),
                    )
                }
            }
        }
        if (imageUris.any { needsConfirmation(it) }) {
            Button(onClick = onConfirmExternal) {
                Text(stringResource(R.string.shared_image_external_load))
            }
        }
    }
}

/**
 * Marcador de un link externo sin confirmar: muestra solo el anfitrión.
 * Nada se descarga hasta el toque de confirmación.
 */
@Composable
private fun ExternalImagePlaceholder(
    uri: Uri,
    onConfirm: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val host = uri.host.orEmpty()
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Text(
                text = stringResource(R.string.shared_image_external_body, host),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (onConfirm != null) {
                Button(onClick = onConfirm) {
                    Text(stringResource(R.string.shared_image_external_load))
                }
            }
        }
    }
}

private fun targetLabel(target: WallpaperTarget): Int = when (target) {
    WallpaperTarget.SYSTEM -> R.string.apply_system
    WallpaperTarget.LOCK -> R.string.apply_lock
    WallpaperTarget.BOTH -> R.string.apply_both
}

// Un lote compartido no necesita más de diez fondos. Sin tope, compartir
// media galería deja la vista previa y la aplicación recorriendo cientos de
// imágenes una por una.
private const val MAX_SHARED_IMAGES = 10

private fun Intent.sharedImageUris(): List<Uri> {
    val uris = when (action) {
        Intent.ACTION_SEND -> listOfNotNull(streamUri())
        Intent.ACTION_SEND_MULTIPLE -> streamUris()
        Intent.ACTION_VIEW -> listOfNotNull(data)
        else -> emptyList()
    }
    // content:// (lo que comparte el sistema: MediaStore, FileProvider) y
    // https:// (un link de imagen directo compartido por otra app). El
    // https no se descarga hasta que la persona confirma el anfitrión en
    // pantalla. Todo lo demás queda fuera: file:// leería archivos
    // privados propios y http ya lo bloquea el cleartext del manifiesto.
    return uris
        .filter {
            it.scheme == ContentResolver.SCHEME_CONTENT || it.scheme == "https"
        }
        .distinct()
        .take(MAX_SHARED_IMAGES)
}

private fun Intent.streamUri(): Uri? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(Intent.EXTRA_STREAM)
    }

private fun Intent.streamUris(): List<Uri> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
    } else {
        @Suppress("DEPRECATION")
        getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
    }
