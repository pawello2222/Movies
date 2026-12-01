package com.tersacore.movies.presentation

import com.tersacore.movies.domain.model.DataError
import com.tersacore.movies.domain.model.DataException
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.repository.FavoritesRepository
import com.tersacore.movies.domain.repository.MovieRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

sealed interface DetailsStatus {
    data object Loading : DetailsStatus

    data class Loaded(val details: MovieDetails) : DetailsStatus

    data class Failed(val error: DataError) : DetailsStatus
}

data class MovieDetailsState(
    val movieId: Int,
    /** Shown immediately from the cache (list or favorites); `null` only when the movie was never seen. */
    val movie: Movie? = null,
    val status: DetailsStatus = DetailsStatus.Loading,
    val isFavorite: Boolean = false,
) {
    /** The best known version of the movie: fresh details first, then the cached snapshot. */
    val displayedMovie: Movie?
        get() = (status as? DetailsStatus.Loaded)?.details?.movie ?: movie

    val details: MovieDetails? get() = (status as? DetailsStatus.Loaded)?.details
}

sealed interface MovieDetailsIntent {
    data object Retry : MovieDetailsIntent

    data object ToggleFavorite : MovieDetailsIntent
}

sealed interface MovieDetailsEffect {
    data class FavoriteChanged(val isFavorite: Boolean) : MovieDetailsEffect
}

internal sealed interface MovieDetailsMutation {
    data class SnapshotLoaded(val movie: Movie?) : MovieDetailsMutation
    data object LoadStarted : MovieDetailsMutation
    data class Loaded(val details: MovieDetails) : MovieDetailsMutation
    data class Failed(val error: DataError) : MovieDetailsMutation
    data class FavoriteStatusChanged(val isFavorite: Boolean) : MovieDetailsMutation
}

internal object MovieDetailsReducer {
    fun reduce(state: MovieDetailsState, mutation: MovieDetailsMutation): MovieDetailsState = when (mutation) {
        is MovieDetailsMutation.SnapshotLoaded -> state.copy(movie = mutation.movie ?: state.movie)
        MovieDetailsMutation.LoadStarted -> state.copy(status = DetailsStatus.Loading)
        is MovieDetailsMutation.Loaded -> state.copy(movie = mutation.details.movie, status = DetailsStatus.Loaded(mutation.details))
        is MovieDetailsMutation.Failed -> state.copy(status = DetailsStatus.Failed(mutation.error))
        is MovieDetailsMutation.FavoriteStatusChanged -> state.copy(isFavorite = mutation.isFavorite)
    }
}

/** MVI store for the details screen: cached snapshot first, network details second, favorite toggle anytime. */
class MovieDetailsStore internal constructor(
    movieId: Int,
    private val movies: MovieRepository,
    private val favorites: FavoritesRepository,
    dispatcher: CoroutineDispatcher,
) {
    private val core = StoreCore<MovieDetailsState, MovieDetailsMutation, MovieDetailsEffect>(
        initialState = MovieDetailsState(movieId = movieId),
        dispatcher = dispatcher,
        reducer = MovieDetailsReducer::reduce,
    )
    private var loadJob: Job? = null

    val state: StateFlow<MovieDetailsState> = core.state
    val effects: Flow<MovieDetailsEffect> = core.effects

    init {
        favorites.favoriteIds
            .onEach { ids -> core.mutate(MovieDetailsMutation.FavoriteStatusChanged(movieId in ids)) }
            .launchIn(core.scope)
        core.scope.launch { core.mutate(MovieDetailsMutation.SnapshotLoaded(movies.cachedMovie(movieId))) }
        load()
    }

    fun dispatch(intent: MovieDetailsIntent) {
        when (intent) {
            MovieDetailsIntent.Retry -> if (core.currentState.status is DetailsStatus.Failed) load()
            MovieDetailsIntent.ToggleFavorite -> toggleFavorite()
        }
    }

    fun close() = core.close()

    private fun load() {
        loadJob?.cancel()
        loadJob = core.scope.launch {
            core.mutate(MovieDetailsMutation.LoadStarted)
            try {
                core.mutate(MovieDetailsMutation.Loaded(movies.fetchDetails(core.currentState.movieId)))
            } catch (e: DataException) {
                core.mutate(MovieDetailsMutation.Failed(e.error))
            }
        }
    }

    private fun toggleFavorite() {
        val movie = core.currentState.displayedMovie ?: return
        core.scope.launch {
            val isFavorite = favorites.toggle(movie)
            core.emit(MovieDetailsEffect.FavoriteChanged(isFavorite))
        }
    }
}
