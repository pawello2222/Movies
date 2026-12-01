package com.tersacore.movies.presentation

import com.tersacore.movies.domain.model.DataError
import com.tersacore.movies.domain.model.DataException
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.repository.FavoritesRepository
import com.tersacore.movies.domain.repository.MovieRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

data class MovieListItem(val movie: Movie, val isFavorite: Boolean)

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
    /** Page 1 couldn't be refreshed, so the items (or at least their start) come from the cache. */
    val isShowingCachedContent: Boolean = false,
    val favoriteIds: Set<Int> = emptySet(),
) {
    val hasMorePages: Boolean get() = loadedPage < totalPages

    /** Loaded successfully but the category has no movies. */
    val isEmpty: Boolean get() = items.isEmpty() && status == ListStatus.Idle

    /**
     * Page 1 is (re)loading. A [MovieListIntent.Refresh] sets this before `dispatch` returns, so a caller can await
     * the end of a refresh by waiting for it to turn `false`.
     */
    val isReloading: Boolean get() = status == ListStatus.LoadingFirstPage || status == ListStatus.Refreshing
}

sealed interface MovieListIntent {
    data class SelectCategory(val category: MovieCategory) : MovieListIntent

    /** Sent when the user nears the end of the list. Ignored while any load runs or when there are no more pages. */
    data object LoadNextPage : MovieListIntent

    /** Retries whatever failed last (first or next page). */
    data object Retry : MovieListIntent

    /** Reloads page 1 even if the cache is fresh (pull to refresh); see [MovieListState.isReloading]. */
    data object Refresh : MovieListIntent

    data class ToggleFavorite(val movieId: Int) : MovieListIntent
}

/** Every load result names its category, so a result that arrives after the user switched away is dropped. */
internal sealed interface MovieListMutation {
    data class CategorySelected(val category: MovieCategory) : MovieListMutation
    data class FirstPageStarted(val category: MovieCategory) : MovieListMutation
    data class CacheLoaded(
        val category: MovieCategory,
        val movies: List<Movie>,
        val lastPage: Int,
        val totalPages: Int,
        val isStale: Boolean,
    ) : MovieListMutation
    data class FirstPageLoaded(
        val category: MovieCategory,
        val movies: List<Movie>,
        val page: Int,
        val totalPages: Int,
    ) : MovieListMutation
    data class FirstPageFailed(val category: MovieCategory, val error: DataError) : MovieListMutation
    data class NextPageStarted(val category: MovieCategory) : MovieListMutation
    data class NextPageLoaded(
        val category: MovieCategory,
        val movies: List<Movie>,
        val page: Int,
        val totalPages: Int,
    ) : MovieListMutation
    data class NextPageFailed(val category: MovieCategory, val error: DataError) : MovieListMutation
    data class FavoritesChanged(val ids: Set<Int>) : MovieListMutation
}

/** Pure state transitions for the movie list. */
internal object MovieListReducer {
    fun reduce(state: MovieListState, mutation: MovieListMutation): MovieListState = when (mutation) {
        is MovieListMutation.CategorySelected ->
            MovieListState(category = mutation.category, favoriteIds = state.favoriteIds)

        is MovieListMutation.FavoritesChanged -> state.copy(
            favoriteIds = mutation.ids,
            items = state.items.map { it.copy(isFavorite = it.movie.id in mutation.ids) },
        )

        else -> if (mutation.category == state.category) reduceLoad(state, mutation) else state
    }

    private fun reduceLoad(state: MovieListState, mutation: MovieListMutation): MovieListState = when (mutation) {
        is MovieListMutation.FirstPageStarted -> state.copy(
            status = if (state.items.isEmpty()) ListStatus.LoadingFirstPage else ListStatus.Refreshing,
        )

        is MovieListMutation.CacheLoaded -> state.copy(
            items = mutation.movies.distinctById().toItems(state.favoriteIds),
            loadedPage = mutation.lastPage,
            totalPages = mutation.totalPages,
            status = if (mutation.isStale) ListStatus.Refreshing else ListStatus.Idle,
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

        is MovieListMutation.NextPageStarted -> state.copy(status = ListStatus.LoadingNextPage)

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

        is MovieListMutation.CategorySelected, is MovieListMutation.FavoritesChanged -> state
    }

    private val MovieListMutation.category: MovieCategory?
        get() = when (this) {
            is MovieListMutation.FirstPageStarted -> category
            is MovieListMutation.CacheLoaded -> category
            is MovieListMutation.FirstPageLoaded -> category
            is MovieListMutation.FirstPageFailed -> category
            is MovieListMutation.NextPageStarted -> category
            is MovieListMutation.NextPageLoaded -> category
            is MovieListMutation.NextPageFailed -> category
            is MovieListMutation.CategorySelected, is MovieListMutation.FavoritesChanged -> null
        }

    private fun List<Movie>.distinctById(): List<Movie> = distinctBy { it.id }

    private fun List<Movie>.toItems(favoriteIds: Set<Int>): List<MovieListItem> =
        map { MovieListItem(it, isFavorite = it.id in favoriteIds) }
}

/**
 * MVI store for the Movies tab: category filter, cache-then-network first page, and infinite scrolling.
 * At most one load runs at a time; a new first-page load supersedes (cancels) whatever was running.
 */
class MovieListStore internal constructor(
    private val movies: MovieRepository,
    private val favorites: FavoritesRepository,
    dispatcher: CoroutineDispatcher,
    initialCategory: MovieCategory = MovieCategory.NOW_PLAYING,
) {
    private val core = StoreCore(
        initialState = MovieListState(category = initialCategory),
        dispatcher = dispatcher,
        reducer = MovieListReducer::reduce,
    )
    private var loadJob: Job? = null

    val state: StateFlow<MovieListState> = core.state

    /** Starts observing favorites and loads the initial category. Idempotent. */
    fun start() = core.startOnce {
        favorites.favoriteIds
            .onEach { ids -> core.mutate(MovieListMutation.FavoritesChanged(ids)) }
            // Favorite badges simply stop updating if the local database fails; the list itself keeps working.
            .catch { }
            .launchIn(core.scope)
        loadCategory(core.currentState.category, forceRefresh = false)
    }

    fun dispatch(intent: MovieListIntent) {
        when (intent) {
            is MovieListIntent.SelectCategory -> if (intent.category != core.currentState.category) {
                core.mutate(MovieListMutation.CategorySelected(intent.category))
                loadCategory(intent.category, forceRefresh = false)
            }

            MovieListIntent.LoadNextPage -> loadNextPage(isRetry = false)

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
        // Marked synchronously, so no other load can slip in before the coroutine runs.
        core.mutate(MovieListMutation.FirstPageStarted(category))
        loadJob = core.scope.launch {
            val cached = try {
                movies.cachedListing(category)
            } catch (e: DataException) {
                null
            }
            val isFresh = cached != null && movies.isFresh(cached.fetchedAtEpochMillis)
            if (cached != null && core.currentState.items.isEmpty()) {
                core.mutate(
                    MovieListMutation.CacheLoaded(
                        category = category,
                        movies = cached.movies,
                        lastPage = cached.lastPage,
                        totalPages = cached.totalPages,
                        isStale = forceRefresh || !isFresh,
                    ),
                )
            }
            if (isFresh && !forceRefresh) return@launch
            try {
                val page = movies.fetchPage(category, page = 1)
                core.mutate(MovieListMutation.FirstPageLoaded(category, page.movies, page.page, page.totalPages))
            } catch (e: DataException) {
                core.mutate(MovieListMutation.FirstPageFailed(category, e.error))
            }
        }
    }

    private fun loadNextPage(isRetry: Boolean) {
        val state = core.currentState
        val statusAllows = state.status == ListStatus.Idle || (isRetry && state.status is ListStatus.NextPageFailed)
        if (loadJob?.isActive == true || !state.hasMorePages || !statusAllows) return
        val category = state.category
        core.mutate(MovieListMutation.NextPageStarted(category))
        loadJob = core.scope.launch {
            try {
                val page = movies.fetchPage(category, page = state.loadedPage + 1)
                core.mutate(MovieListMutation.NextPageLoaded(category, page.movies, page.page, page.totalPages))
            } catch (e: DataException) {
                core.mutate(MovieListMutation.NextPageFailed(category, e.error))
            }
        }
    }

    private fun toggleFavorite(movieId: Int) {
        val movie = core.currentState.items.firstOrNull { it.movie.id == movieId }?.movie ?: return
        // Undispatched: the write begins before this call returns, so closing the screen right after can't drop it.
        core.scope.launch(start = CoroutineStart.UNDISPATCHED) { runCatchingData { favorites.toggle(movie) } }
    }
}

/** Runs [block], ignoring a [DataException]: used for fire-and-forget writes whose result shows up via flows. */
internal suspend fun runCatchingData(block: suspend () -> Unit) {
    try {
        block()
    } catch (e: DataException) {
        // The favorites flow keeps showing the last committed state, which is the truth after a failed write.
    }
}
