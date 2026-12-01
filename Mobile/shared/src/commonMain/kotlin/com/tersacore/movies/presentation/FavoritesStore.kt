package com.tersacore.movies.presentation

import com.tersacore.movies.domain.model.DataError
import com.tersacore.movies.domain.model.DataException
import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.repository.FavoritesRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

data class FavoritesState(
    val favorites: List<FavoriteMovie> = emptyList(),
    val isLoading: Boolean = true,
    /** The local database couldn't be read. */
    val error: DataError? = null,
) {
    val isEmpty: Boolean get() = !isLoading && error == null && favorites.isEmpty()
}

sealed interface FavoritesIntent {
    data class Remove(val movieId: Int) : FavoritesIntent
}

internal sealed interface FavoritesMutation {
    data class Loaded(val favorites: List<FavoriteMovie>) : FavoritesMutation
    data class Failed(val error: DataError) : FavoritesMutation
}

internal object FavoritesReducer {
    fun reduce(state: FavoritesState, mutation: FavoritesMutation): FavoritesState = when (mutation) {
        is FavoritesMutation.Loaded -> state.copy(favorites = mutation.favorites, isLoading = false, error = null)
        is FavoritesMutation.Failed -> state.copy(isLoading = false, error = mutation.error)
    }
}

/** MVI store for the Favorites tab. Reads straight from the local store, so it works fully offline. */
class FavoritesStore internal constructor(
    private val favorites: FavoritesRepository,
    dispatcher: CoroutineDispatcher,
) {
    private val core = StoreCore(
        initialState = FavoritesState(),
        dispatcher = dispatcher,
        reducer = FavoritesReducer::reduce,
    )

    val state: StateFlow<FavoritesState> = core.state

    /** Starts observing favorites. Idempotent. */
    fun start() = core.startOnce {
        favorites.favorites
            .onEach { core.mutate(FavoritesMutation.Loaded(it)) }
            .catch { error ->
                val dataError = (error as? DataException)?.error ?: DataError.Storage
                core.mutate(FavoritesMutation.Failed(dataError))
            }
            .launchIn(core.scope)
    }

    fun dispatch(intent: FavoritesIntent) {
        when (intent) {
            is FavoritesIntent.Remove -> core.scope.launch(start = CoroutineStart.UNDISPATCHED) {
                runCatchingData { favorites.remove(intent.movieId) }
            }
        }
    }

    fun close() = core.close()
}
