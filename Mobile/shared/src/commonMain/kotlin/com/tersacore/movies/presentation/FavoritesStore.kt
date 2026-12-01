package com.tersacore.movies.presentation

import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.repository.FavoritesRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

data class FavoritesState(
    val favorites: List<FavoriteMovie> = emptyList(),
    val isLoading: Boolean = true,
) {
    val isEmpty: Boolean get() = !isLoading && favorites.isEmpty()
}

sealed interface FavoritesIntent {
    data class Remove(val movieId: Int) : FavoritesIntent
}

internal sealed interface FavoritesMutation {
    data class Loaded(val favorites: List<FavoriteMovie>) : FavoritesMutation
}

internal object FavoritesReducer {
    fun reduce(state: FavoritesState, mutation: FavoritesMutation): FavoritesState = when (mutation) {
        is FavoritesMutation.Loaded -> state.copy(favorites = mutation.favorites, isLoading = false)
    }
}

/** MVI store for the Favorites tab. Reads straight from the local store, so it works fully offline. */
class FavoritesStore internal constructor(
    private val favorites: FavoritesRepository,
    dispatcher: CoroutineDispatcher,
) {
    private val core = StoreCore<FavoritesState, FavoritesMutation, Nothing>(
        initialState = FavoritesState(),
        dispatcher = dispatcher,
        reducer = FavoritesReducer::reduce,
    )

    val state: StateFlow<FavoritesState> = core.state

    init {
        favorites.favorites
            .onEach { core.mutate(FavoritesMutation.Loaded(it)) }
            .launchIn(core.scope)
    }

    fun dispatch(intent: FavoritesIntent) {
        when (intent) {
            is FavoritesIntent.Remove -> core.scope.launch { favorites.remove(intent.movieId) }
        }
    }

    fun close() = core.close()
}
