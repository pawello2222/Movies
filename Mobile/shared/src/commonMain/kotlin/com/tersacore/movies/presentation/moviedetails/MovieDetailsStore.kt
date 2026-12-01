package com.tersacore.movies.presentation.moviedetails

import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.usecase.GetCachedMovieUseCase
import com.tersacore.movies.domain.usecase.GetMovieDetailsUseCase
import com.tersacore.movies.domain.usecase.ObserveFavoriteIdsUseCase
import com.tersacore.movies.domain.usecase.ToggleFavoriteUseCase
import com.tersacore.movies.presentation.mvi.StoreCore
import com.tersacore.movies.presentation.mvi.ignoringDataErrors
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/** MVI store for the details screen: cached snapshot first, network details second, favorite toggle anytime. */
class MovieDetailsStore internal constructor(
    movieId: Int,
    private val getCachedMovie: GetCachedMovieUseCase,
    private val getMovieDetails: GetMovieDetailsUseCase,
    private val observeFavoriteIds: ObserveFavoriteIdsUseCase,
    private val toggleFavorite: ToggleFavoriteUseCase,
    dispatcher: CoroutineDispatcher,
) {
    private val core = StoreCore(
        initialState = MovieDetailsState(movieId = movieId),
        dispatcher = dispatcher,
        reducer = MovieDetailsReducer::reduce,
    )
    private var loadJob: Job? = null

    val state: StateFlow<MovieDetailsState> = core.state

    /** Loads the cached snapshot, then the full details, and observes the favorite state. Idempotent. */
    fun start() = core.startOnce {
        val movieId = core.currentState.movieId
        observeFavoriteIds()
            .onEach { ids -> core.mutate(MovieDetailsMutation.FavoriteStatusChanged(movieId in ids)) }
            // The heart simply stops updating if the local database fails; details keep working.
            .catch { }
            .launchIn(core.scope)
        core.scope.launch { core.mutate(MovieDetailsMutation.SnapshotLoaded(getCachedMovie(movieId))) }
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
            try {
                core.mutate(MovieDetailsMutation.Loaded(getMovieDetails(core.currentState.movieId)))
            } catch (e: DataException) {
                core.mutate(MovieDetailsMutation.Failed(e.error))
            }
        }
    }

    private fun toggle() {
        val movie = core.currentState.displayedMovie ?: return
        core.scope.launch(start = CoroutineStart.UNDISPATCHED) { ignoringDataErrors { toggleFavorite(movie) } }
    }
}
