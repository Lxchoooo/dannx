package com.dannx.walls.ui.update

import com.dannx.walls.data.update.ReleaseInfo
import java.io.File

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val current: String) : UpdateState
    data class Available(val release: ReleaseInfo) : UpdateState
    data class Downloading(
        val progress: Int,
        val release: ReleaseInfo,
    ) : UpdateState
    data class Ready(val file: File, val release: ReleaseInfo) : UpdateState
    data class Permission(val file: File, val release: ReleaseInfo) : UpdateState
    data class Error(
        val message: String,
        val release: ReleaseInfo? = null,
        val retry: UpdateRetry? = null,
    ) : UpdateState
}

/** Acción que se puede reintentar desde el error sin volver a Ajustes. */
enum class UpdateRetry { CHECK, DOWNLOAD }
