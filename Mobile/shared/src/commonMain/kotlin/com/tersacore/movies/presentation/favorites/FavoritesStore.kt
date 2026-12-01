package com.tersacore.movies.presentation.favorites

import com.tersacore.movies.domain.service.Clock
import com.tersacore.movies.domain.service.ErrorReporter
import com.tersacore.movies.domain.usecase.ObserveFavoritesUseCase
import com.tersacore.movies.domain.usecase.RemoveFavoriteUseCase
import com.tersacore.movies.presentation.mvi.StoreCore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** MVI store for the Favorites tab. Reads straight from the local store, so it works fully offline. */
class FavoritesStore internal constructor(
    private val observeFavorites: ObserveFavoritesUseCase,
    private val removeFavorite: RemoveFavoriteUseCase,
    private val clock: Clock,
    errorReporter: ErrorReporter,
    dispatcher: CoroutineDispatcher,
) {
    private val core = StoreCore(
        initialState = FavoritesState(),
        dispatcher = dispatcher,
        errorReporter = errorReporter,
        reducer = FavoritesReducer::reduce,
    )
    private var observation: Job? = null

    val state: StateFlow<FavoritesState> = core.state

    /** Starts observing favorites. Idempotent. */
    fun start() = core.startOnce { observe() }

    fun dispatch(intent: FavoritesIntent) {
        when (intent) {
            is FavoritesIntent.Remove -> core.launchWrite("favorites.remove") { removeFavorite(intent.movieId) }

            FavoritesIntent.Retry -> if (core.currentState.status is FavoritesStatus.Failed) {
                core.mutate(FavoritesMutation.LoadStarted)
                observe()
            }
        }
    }

    fun close() = core.close()

    private fun observe() {
        observation?.cancel()
        observation = core.scope.launch {
            core.attempt(
                operation = "favorites.observe",
                onFailure = { core.mutate(FavoritesMutation.Failed(it)) },
            ) {
                observeFavorites().collect { favorites ->
                    val today = clock.today()
                    val items = favorites.map {
                        FavoriteItem(it.movie, it.addedAtEpochMillis, isUnreleased = it.movie.isUnreleased(today))
                    }
                    core.mutate(FavoritesMutation.Loaded(items))
                }
            }
        }
    }
}
