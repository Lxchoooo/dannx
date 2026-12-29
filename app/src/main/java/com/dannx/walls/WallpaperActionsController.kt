package com.dannx.walls

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.dannx.walls.data.LocalStore
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallpaperActions
import com.dannx.walls.R
import com.dannx.walls.util.StringResolver
import com.dannx.walls.util.WallpaperTarget
import com.dannx.walls.util.get

/**
 * Acciones sobre fondos: descargar, compartir y aplicar. Es el tercer bloque
 * extraído de MainViewModel (docs/designs/main-viewmodel-split.md): conserva
 * el token de acción que evita que el cierre tardío de una descarga
 * cancelada borre el progreso de la que la reemplazó.
 *
 * MainViewModel sigue exponiendo la misma API pública y delega acá. El mapa
 * de errores legibles y la búsqueda por id viven en el ViewModel porque los
 * comparten otros bloques; se pasan como lambdas.
 */
class WallpaperActionsController(
    private val scope: CoroutineScope,
    private val state: MutableStateFlow<UiState>,
    private val actionState: MutableStateFlow<ActionState>,
    private val prefs: LocalStore,
    private val actions: WallpaperActions,
    private val strings: StringResolver,
    private val wallpaperById: (String) -> Wallpaper?,
    private val userMessage: (Throwable) -> String,
    private val onWallpaperApplied: (Wallpaper, WallpaperTarget) -> Unit = { _, _ -> },
) {
    private var actionJob: Job? = null
    private var actionToken = 0

    /**
     * Marca el inicio de una acción y descarta cualquier acción anterior. El
     * token evita que el cierre tardío de una descarga cancelada borre el
     * progreso de la acción que la reemplazó.
     */
    private fun beginAction(action: UiAction, progress: Int? = null): Int {
        actionToken += 1
        actionJob?.cancel()
        actionJob = null
        actionState.value = ActionState(active = action, progress = progress)
        state.update { it.copy(message = null, messageAction = null) }
        return actionToken
    }

    private fun finishAction(token: Int) {
        if (token != actionToken) return
        actionJob = null
        actionState.value = ActionState()
    }

    fun download(wallpaper: Wallpaper) {
        val known = prefs.downloadedUri(wallpaper.id)
        if (known != null && actions.exists(known)) {
            state.update { it.copy(downloadPrompt = DownloadPrompt(wallpaper.id, known)) }
            return
        }
        startDownload(wallpaper)
    }

    fun dismissDownloadPrompt() {
        state.update { it.copy(downloadPrompt = null) }
    }

    fun downloadAgain(wallpaperId: String) {
        val wallpaper = wallpaperById(wallpaperId)
        state.update { it.copy(downloadPrompt = null) }
        if (wallpaper != null) {
            startDownload(wallpaper)
        }
    }

    private fun startDownload(wallpaper: Wallpaper) {
        val token = beginAction(UiAction.DOWNLOAD, progress = 0)
        actionJob = scope.launch {
            try {
                val uri = actions.saveToGallery(wallpaper) { done, total ->
                    val percent = if (total > 0) {
                        ((done * 100) / total).toInt().coerceIn(0, 100)
                    } else {
                        0
                    }
                    if (token == actionToken) {
                        actionState.update { it.copy(progress = percent) }
                    }
                }
                if (token != actionToken) return@launch
                prefs.rememberDownload(wallpaper.id, uri)
                finishAction(token)
                state.update {
                    it.copy(
                        downloadedIds = it.downloadedIds + wallpaper.id,
                        downloadedExtras = listOf(wallpaper) +
                            it.downloadedExtras.filterNot { wall -> wall.id == wallpaper.id },
                        message = strings.get(R.string.msg_saved_gallery),
                        messageAction = MessageAction.OpenFile(
                            label = strings.get(R.string.action_open),
                            uri = uri,
                        ),
                    )
                }
            } catch (error: CancellationException) {
                finishAction(token)
                throw error
            } catch (error: Exception) {
                finishAction(token)
                if (token == actionToken) {
                    state.update {
                        it.copy(
                            message = strings.get(R.string.msg_download_failed),
                            messageAction = MessageAction.RetryDownload(
                                label = strings.get(R.string.action_retry),
                                wallpaperId = wallpaper.id,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun downloadMany(wallpapers: List<Wallpaper>) {
        if (wallpapers.isEmpty()) return
        val token = beginAction(UiAction.DOWNLOAD, progress = 0)
        actionJob = scope.launch {
            var saved = 0
            var failed = 0
            try {
                wallpapers.forEachIndexed { index, wallpaper ->
                    try {
                        val uri = actions.saveToGallery(wallpaper) { done, total ->
                            val itemProgress = if (total > 0) {
                                done.toFloat() / total
                            } else {
                                0f
                            }
                            val percent = (((index + itemProgress) / wallpapers.size) * 100)
                                .toInt()
                                .coerceIn(0, 100)
                            if (token == actionToken) {
                                actionState.update { it.copy(progress = percent) }
                            }
                        }
                        prefs.rememberDownload(wallpaper.id, uri)
                        // Se publica por fondo: si la acción se cancela a mitad
                        // del lote, la UI ya refleja lo que quedó guardado.
                        state.update {
                            it.copy(
                                downloadedIds = it.downloadedIds + wallpaper.id,
                                downloadedExtras = listOf(wallpaper) +
                                    it.downloadedExtras.filterNot { wall ->
                                        wall.id == wallpaper.id
                                    },
                            )
                        }
                        saved += 1
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        failed += 1
                    }
                }
                if (token != actionToken) return@launch
                finishAction(token)
                state.update {
                    it.copy(
                        message = strings.get(R.string.msg_saved_many, saved, failed),
                        messageAction = null,
                    )
                }
            } catch (error: CancellationException) {
                finishAction(token)
                throw error
            }
        }
    }

    fun shareMany(wallpapers: List<Wallpaper>) {
        if (wallpapers.isEmpty()) return
        val token = beginAction(UiAction.SHARE)
        actionJob = scope.launch {
            try {
                val images = actions.prepareShareMany(wallpapers)
                actions.shareMany(images, strings.get(R.string.selection_share))
                finishAction(token)
            } catch (error: CancellationException) {
                finishAction(token)
                throw error
            } catch (_: Exception) {
                finishAction(token)
                if (token == actionToken) {
                    state.update {
                        it.copy(
                            message = strings.get(R.string.msg_share_many_failed),
                            messageAction = null,
                        )
                    }
                }
            }
        }
    }

    fun setWallpaper(wallpaper: Wallpaper, target: WallpaperTarget) {
        val token = beginAction(UiAction.APPLY)
        actionJob = scope.launch {
            try {
                val applied = actions.setAsWallpaper(wallpaper, target)
                if (token != actionToken) return@launch
                onWallpaperApplied(wallpaper, applied)
                finishAction(token)
                state.update {
                    it.copy(
                        message = appliedMessage(applied),
                        messageAction = null,
                        applyTick = it.applyTick + 1,
                    )
                }
            } catch (error: CancellationException) {
                finishAction(token)
                throw error
            } catch (error: Exception) {
                finishAction(token)
                if (token == actionToken) {
                    state.update {
                        it.copy(
                            message = strings.get(R.string.msg_apply_failed),
                            messageAction = null,
                        )
                    }
                }
            }
        }
    }

    /**
     * Deja lista la foto del fondo animado. El selector del sistema se abre
     * desde la ficha, que es la única que puede lanzar una actividad.
     */
    fun prepareLiveWallpaper(wallpaper: Wallpaper) {
        val token = beginAction(UiAction.APPLY)
        actionJob = scope.launch {
            try {
                actions.prepareLiveWallpaper(wallpaper)
                if (token != actionToken) return@launch
                finishAction(token)
                state.update { it.copy(liveReadyTick = it.liveReadyTick + 1) }
            } catch (error: CancellationException) {
                finishAction(token)
                throw error
            } catch (error: Exception) {
                finishAction(token)
                if (token == actionToken) {
                    state.update {
                        it.copy(
                            message = strings.get(R.string.msg_apply_failed),
                            messageAction = null,
                        )
                    }
                }
            }
        }
    }

    /**
     * El editor aplica la imagen por su cuenta y avisa acá para mostrar el
     * mismo mensaje que el flujo anterior.
     */
    fun onWallpaperApplied(target: WallpaperTarget) {
        state.update {
            it.copy(
                message = appliedMessage(target),
                messageAction = null,
                applyTick = it.applyTick + 1,
            )
        }
    }

    /** El editor dejó activo el fondo animado del sistema. */
    fun onLiveWallpaperApplied() {
        state.update {
            it.copy(
                message = strings.get(R.string.msg_applied_live),
                messageAction = null,
                applyTick = it.applyTick + 1,
            )
        }
    }

    private fun appliedMessage(target: WallpaperTarget): String = when (target) {
        WallpaperTarget.SYSTEM -> strings.get(R.string.msg_applied_system)
        WallpaperTarget.LOCK -> strings.get(R.string.msg_applied_lock)
        WallpaperTarget.BOTH -> strings.get(R.string.msg_applied_both)
    }

    fun cancelAction() {
        val active = actionState.value.active ?: return
        actionToken += 1
        actionJob?.cancel()
        actionJob = null
        actionState.value = ActionState()
        val message = when (active) {
            UiAction.DOWNLOAD -> strings.get(R.string.msg_download_cancelled)
            UiAction.APPLY -> strings.get(R.string.msg_apply_cancelled)
            UiAction.SHARE -> strings.get(R.string.msg_action_cancelled)
        }
        state.update { it.copy(message = message, messageAction = null) }
    }

    fun share(wallpaper: Wallpaper) {
        val token = beginAction(UiAction.SHARE)
        actionJob = scope.launch {
            try {
                val image = actions.prepareShare(wallpaper)
                actions.share(image, wallpaper.title)
                finishAction(token)
            } catch (error: CancellationException) {
                finishAction(token)
                throw error
            } catch (error: Exception) {
                finishAction(token)
                if (token == actionToken) {
                    state.update {
                        it.copy(
                            message = strings.get(R.string.msg_share_failed),
                            messageAction = null,
                        )
                    }
                }
            }
        }
    }
}
