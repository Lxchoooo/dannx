package com.dannx.walls.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.dannx.walls.UiState
import com.dannx.walls.data.Wallpaper

/**
 * Lista del Estudio cacheada por las listas que la componen.
 *
 * `UiState.studioWallpapers` es `lazy`, pero cada `copy` del estado crea una
 * instancia nueva: leerla directamente en cada composición reconstruye la
 * fusión del modo demo aunque solo haya cambiado un aviso o el progreso. Con
 * `remember` sobre las fuentes reales (demo, feed y panel admin) la lista se
 * reutiliza mientras esos datos no cambien.
 *
 * Debe llamarse desde composición; los paneles que reciben la lista ya
 * resuelta no necesitan volver a leer el estado.
 */
@Composable
internal fun rememberStudioWallpapers(state: UiState): List<Wallpaper> =
    remember(state.isDemo, state.wallpapers, state.adminWallpapers) {
        state.studioWallpapers
    }
