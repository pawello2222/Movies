package com.tersacore.movies.presentation

import com.tersacore.movies.domain.model.DataError
import com.tersacore.movies.domain.model.DataException
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.repository.FavoritesRepository
import com.tersacore.movies.domain.repository.MovieRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

data class MovieListItem(
    val movie: Movie,
    val isFavorite: Boolean,
)

sealed interface ListStatus {
    data object Idle : ListStatus

    /** Nothing to show yet. */
    data object LoadingFirstPage : ListStatus

    /** Cached items are shown while page 1 reloads. */
    data object Refreshing : ListStatus

    data object LoadingNextPage : ListStatus

    /** Nothing cached and page 1 failed. */
    data class FirstPageFailed(val error: DataError) : ListStatus

    data class NextPageFailed(val error: DataError) : ListStatus
}

data class MovieListState(
    val category: MovieCategory = MovieCategory.NOW_PLAYING,
    val items: List<MovieListItem> = emptyList(),
    val status: ListStatus = ListStatus.LoadingFirstPage,
    val loadedPage: Int = 0,
    val totalPages: Int = 0,
    /** Items come from the cache because the latest refresh failed. */
    val isShowingCachedContent: Boolean = false,
    val favoriteIds: Set<Int> = emptySet(),
) {
    val hasMorePages: Boolean get() = loadedPage < totalPages

    /** Loaded successfully but the category has no movies. */
    val isEmpty: Boolean get() = items.isEmpty() && status == ListStatus.Idle
}

sealed interface MovieListIntent {
    data class SelectCategory(val category: MovieCategory) : MovieListIntent

    /** Sent when the user nears the end of the list. Ignored while loading or when there are no more pages. */
    data object LoadNextPage : MovieListIntent

    /** Retries whatever failed last (first or next page). */
    data object Retry : MovieListIntent

    /** Pull to refresh: reloads page 1 even if the cache is fresh. */
    data object Refresh : MovieListIntent

    data class ToggleFavorite(val movieId: Int) : MovieListIntent
}

sealed interface MovieListEffect {
    /** A favorite was toggled from the list (for haptics and accessibility announcements). */
    data class FavoriteChanged(val movieId: Int, val isFavorite: Boolean) : MovieListEffect
}

internal sealed interface MovieListMutation {
    data class CategorySelected(val category: MovieCategory) : MovieListMutation
    data class CacheLoaded(val movies: List<Movie>, val lastPage: Int, val totalPages: Int, val isStale: Boolean) :
        MovieListMutation
    data object FirstPageStarted : MovieListMutation
    data class FirstPageLoaded(val movies: List<Movie>, val page: Int, val totalPages: Int) : MovieListMutation
    data class FirstPageFailed(val error: DataError) : MovieListMutation
    data object NextPageStarted : MovieListMutation
    data class NextPageLoaded(val movies: List<Movie>, val page: Int, val totalPages: Int) : MovieListMutation
    data class NextPageFailed(val error: DataError) : MovieListMutation
    data class FavoritesChanged(val ids: Set<Int>) : MovieListMutation
}

/** Pure state transitions for the movie list. */
internal object MovieListReducer {
    fun reduce(state: MovieListState, mutation: MovieListMutation): MovieListState =
        when (mutation) {
            is MovieListMutation.CategorySelected ->
                MovieListState(category = mutation.category, favoriteIds = state.favoriteIds)

            is MovieListMutation.CacheLoaded -> state.copy(
                items = mutation.movies.distinctById().toItems(state.favoriteIds),
                loadedPage = mutation.lastPage,
                totalPages = mutation.totalPages,
                status = if (mutation.isStale) ListStatus.Refreshing else ListStatus.Idle,
            )

            MovieListMutation.FirstPageStarted -> state.copy(
                status = if (state.items.isEmpty()) ListStatus.LoadingFirstPage else ListStatus.Refreshing,
            )

            is MovieListMutation.FirstPageLoaded -> state.copy(
                items = mutation.movies.distinctById().toItems(state.favoriteIds),
                loadedPage = mutation.page,
                totalPages = mutation.totalPages,
                status = ListStatus.Idle,
                isShowingCachedContent = false,
            )

            is MovieListMutation.FirstPageFailed -> if (state.items.isEmpty()) {
                state.copy(status = ListStatus.FirstPageFailed(mutation.error))
            } else {
                state.copy(status = ListStatus.Idle, isShowingCachedContent = true)
            }

            MovieListMutation.NextPageStarted -> state.copy(status = ListStatus.LoadingNextPage)

            is MovieListMutation.NextPageLoaded -> {
                val knownIds = state.items.mapTo(HashSet()) { it.movie.id }
                val newMovies = mutation.movies.distinctById().filter { it.id !in knownIds }
                state.copy(
                    items = state.items + newMovies.toItems(state.favoriteIds),
                    loadedPage = mutation.page,
                    totalPages = mutation.totalPages,
                    status = ListStatus.Idle,
                )
            }

            is MovieListMutation.NextPageFailed -> state.copy(status = ListStatus.NextPageFailed(mutation.error))

            is MovieListMutation.FavoritesChanged -> state.copy(
                favoriteIds = mutation.ids,
                items = state.items.map { it.copy(isFavorite = it.movie.id in mutation.ids) },
            )
        }

    private fun List<Movie>.distinctById(): List<Movie> = distinctBy { it.id }

    private fun List<Movie>.toItems(favoriteIds: Set<Int>): List<MovieListItem> =
        map { MovieListItem(it, isFavorite = it.id in favoriteIds) }
}

/** MVI store for the Movies tab: category filter, cache-then-network first page, and infinite scrolling. */
class MovieListStore internal constructor(
    private val movies: MovieRepository,
    private val favorites: FavoritesRepository,
    dispatcher: CoroutineDispatcher,
    initialCategory: MovieCategory = MovieCategory.NOW_PLAYING,
) {
    private val core = StoreCore<MovieListState, MovieListMutation, MovieListEffect>(
        initialState = MovieListState(category = initialCategory),
        dispatcher = dispatcher,
        reducer = MovieListReducer::reduce,
    )
    private var loadJob: Job? = null

    val state: StateFlow<MovieListState> = core.state
    val effects: Flow<MovieListEffect> = core.effects

    init {
        favorites.favoriteIds
            .onEach { ids -> core.mutate(MovieListMutation.FavoritesChanged(ids)) }
            .launchIn(core.scope)
        loadCategory(initialCategory, forceRefresh = false)
    }

    fun dispatch(intent: MovieListIntent) {
        when (intent) {
            is MovieListIntent.SelectCategory -> if (intent.category != core.currentState.category) {
                core.mutate(MovieListMutation.CategorySelected(intent.category))
                loadCategory(intent.category, forceRefresh = false)
            }
            MovieListIntent.LoadNextPage -> loadNextPage()
            MovieListIntent.Retry -> when (core.currentState.status) {
                is ListStatus.NextPageFailed -> loadNextPage(isRetry = true)
                else -> loadCategory(core.currentState.category, forceRefresh = true)
            }
            MovieListIntent.Refresh -> loadCategory(core.currentState.category, forceRefresh = true)
            is MovieListIntent.ToggleFavorite -> toggleFavorite(intent.movieId)
        }
    }

    fun close() = core.close()

    private fun loadCategory(category: MovieCategory, forceRefresh: Boolean) {
        loadJob?.cancel()
        loadJob = core.scope.launch {
            val cached = movies.cachedListing(category)
            val isFresh = cached != null && movies.isFresh(cached.fetchedAtEpochMillis)
            if (cached != null && core.currentState.items.isEmpty()) {
                core.mutate(
                    MovieListMutation.CacheLoaded(
                        movies = cached.movies,
                        lastPage = cached.lastPage,
                        totalPages = cached.totalPages,
                        isStale = forceRefresh || !isFresh,
                    ),
                )
            }
            if (isFresh && !forceRefresh) return@launch
            core.mutate(MovieListMutation.FirstPageStarted)
            try {
                val page = movies.fetchPage(category, page = 1)
                core.mutate(MovieListMutation.FirstPageLoaded(page.movies, page.page, page.totalPages))
            } catch (e: DataException) {
                core.mutate(MovieListMutation.FirstPageFailed(e.error))
            }
        }
    }

    private fun loadNextPage(isRetry: Boolean = false) {
        val state = core.currentState
        val canLoad = state.hasMorePages &&
            (state.status == ListStatus.Idle || (isRetry && state.status is ListStatus.NextPageFailed))
        if (!canLoad) return
        loadJob = core.scope.launch {
            core.mutate(MovieListMutation.NextPageStarted)
            try {
                val page = movies.fetchPage(state.category, page = state.loadedPage + 1)
                core.mutate(MovieListMutation.NextPageLoaded(page.movies, page.page, page.totalPages))
            } catch (e: DataException) {
                core.mutate(MovieListMutation.NextPageFailed(e.error))
            }
        }
    }

    private fun toggleFavorite(movieId: Int) {
        val movie = core.currentState.items.firstOrNull { it.movie.id == movieId }?.movie ?: return
        core.scope.launch {
            val isFavorite = favorites.toggle(movie)
            core.emit(MovieListEffect.FavoriteChanged(movieId, isFavorite))
        }
    }
}
