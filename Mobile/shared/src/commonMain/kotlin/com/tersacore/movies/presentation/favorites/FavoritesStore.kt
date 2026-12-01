package com.tersacore.movies.presentation.favorites

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.usecase.ObserveFavoritesUseCase
import com.tersacore.movies.domain.usecase.RemoveFavoriteUseCase
import com.tersacore.movies.presentation.mvi.StoreCore
import com.tersacore.movies.presentation.mvi.ignoringDataErrors
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/** MVI store for the Favorites tab. Reads straight from the local store, so it works fully offline. */
class FavoritesStore internal constructor(
    private val observeFavorites: ObserveFavoritesUseCase,
    private val removeFavorite: RemoveFavoriteUseCase,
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
        observeFavorites()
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
                ignoringDataErrors { removeFavorite(intent.movieId) }
            }
        }
    }

    fun close() = core.close()
}
