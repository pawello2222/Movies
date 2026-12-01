package com.tersacore.movies.presentation.moviedetails

import com.tersacore.movies.domain.service.Clock
import com.tersacore.movies.domain.service.ErrorReporter
import com.tersacore.movies.domain.usecase.GetCachedMovieUseCase
import com.tersacore.movies.domain.usecase.GetMovieDetailsUseCase
import com.tersacore.movies.domain.usecase.ObserveConnectivityUseCase
import com.tersacore.movies.domain.usecase.ObserveFavoriteIdsUseCase
import com.tersacore.movies.domain.usecase.ToggleFavoriteUseCase
import com.tersacore.movies.presentation.mvi.StoreCore
import com.tersacore.movies.presentation.mvi.resubscribingOnFailure
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * MVI store for the details screen: cached snapshot first, network details second, favorite toggle anytime. Details
 * that failed to load are retried when the connection comes back.
 */
class MovieDetailsStore internal constructor(
    movieId: Int,
    private val getCachedMovie: GetCachedMovieUseCase,
    private val getMovieDetails: GetMovieDetailsUseCase,
    private val observeFavoriteIds: ObserveFavoriteIdsUseCase,
    private val toggleFavorite: ToggleFavoriteUseCase,
    private val observeConnectivity: ObserveConnectivityUseCase,
    private val clock: Clock,
    errorReporter: ErrorReporter,
    dispatcher: CoroutineDispatcher,
) {
    private val core = StoreCore(
        initialState = MovieDetailsState(movieId = movieId),
        dispatcher = dispatcher,
        errorReporter = errorReporter,
        reducer = MovieDetailsReducer::reduce,
    )
    private var loadJob: Job? = null

    val state: StateFlow<MovieDetailsState> = core.state

    /** Loads the cached snapshot, then the full details, and observes the favorite state. Idempotent. */
    fun start() = core.startOnce {
        val movieId = core.currentState.movieId
        observeFavoriteIds()
            .resubscribingOnFailure("details.observeFavorites", core.errorReporter)
            .onEach { ids -> core.mutate(MovieDetailsMutation.FavoriteStatusChanged(movieId in ids)) }
            .launchIn(core.scope)
        core.scope.launch {
            getCachedMovie(movieId)?.let {
                core.mutate(MovieDetailsMutation.SnapshotLoaded(it, it.isUnreleased(clock.today())))
            }
        }
        var wasOnline: Boolean? = null
        observeConnectivity()
            .onEach { isOnline ->
                if (wasOnline == false && isOnline && core.currentState.status is DetailsStatus.Failed) load()
                wasOnline = isOnline
            }
            .launchIn(core.scope)
        load()
    }

    fun dispatch(intent: MovieDetailsIntent) {
        when (intent) {
            MovieDetailsIntent.Retry -> if (core.currentState.status is DetailsStatus.Failed) load()
            MovieDetailsIntent.ToggleFavorite -> toggle()
        }
    }

    fun close() = core.close()

    private fun load() {
        loadJob?.cancel()
        loadJob = core.scope.launch {
            core.mutate(MovieDetailsMutation.LoadStarted)
            core.attempt(
                operation = "details.load",
                onFailure = { core.mutate(MovieDetailsMutation.Failed(it)) },
            ) {
                val details = getMovieDetails(core.currentState.movieId)
                core.mutate(MovieDetailsMutation.Loaded(details, details.movie.isUnreleased(clock.today())))
            }
        }
    }

    private fun toggle() {
        val movie = core.currentState.displayedMovie ?: return
        core.launchWrite("favorites.toggle") { toggleFavorite(movie) }
    }
}
