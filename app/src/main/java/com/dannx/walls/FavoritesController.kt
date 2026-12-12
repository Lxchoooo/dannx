package com.dannx.walls

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import com.dannx.walls.data.LocalStore
import com.dannx.walls.R
import com.dannx.walls.util.StringResolver
import com.dannx.walls.util.get

/**
 * Favoritos: marca, desmarca y quita fondos de la lista guardada. Es el
 * segundo bloque extraído de MainViewModel (docs/designs/main-viewmodel-split.md);
 * solo toca las preferencias y el estado, sin depender del feed.
 *
 * MainViewModel sigue exponiendo la misma API pública y delega acá. La carga
 * de favoritos que faltan en memoria (`loadMissingFavorites`) queda en el
 * ViewModel porque además toca la red y la caché del feed.
 */
class FavoritesController(
    private val state: MutableStateFlow<UiState>,
    private val prefs: LocalStore,
    private val strings: StringResolver,
) {
    /** Marca o desmarca un fondo como favorito. */
    fun toggleFavorite(id: String) {
        val favorites = prefs.toggleFavorite(id)
        state.update {
            it.copy(
                favorites = favorites,
                favoriteExtras = it.favoriteExtras.filter { wall -> wall.id in favorites },
            )
        }
    }

    /** Quita varios favoritos de una vez, con un solo aviso al terminar. */
    fun removeFavorites(ids: Set<String>) {
        if (ids.isEmpty()) return
        prefs.removeFavorites(ids)
        state.update {
            val favorites = it.favorites - ids
            it.copy(
                favorites = favorites,
                favoriteExtras = it.favoriteExtras.filter { wall -> wall.id in favorites },
                message = strings.get(R.string.msg_favorites_removed),
                messageAction = null,
            )
        }
    }
}
