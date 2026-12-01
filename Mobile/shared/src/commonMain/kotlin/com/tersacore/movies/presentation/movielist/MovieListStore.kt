package com.tersacore.movies.presentation.movielist

import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.usecase.ListingUpdate
import com.tersacore.movies.domain.usecase.LoadMovieListingUseCase
import com.tersacore.movies.domain.usecase.LoadMoviePageUseCase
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

/**
 * MVI store for the Movies tab: category filter, cache-then-network first page, and infinite scrolling.
 * At most one load runs at a time; a new first-page load supersedes (cancels) whatever was running.
 */
class MovieListStore internal constructor(
    private val loadListing: LoadMovieListingUseCase,
    private val loadPage: LoadMoviePageUseCase,
    private val observeFavoriteIds: ObserveFavoriteIdsUseCase,
    private val toggleFavorite: ToggleFavoriteUseCase,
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
        observeFavoriteIds()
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

            is MovieListIntent.ToggleFavorite -> toggle(intent.movieId)
        }
    }

    fun close() = core.close()

    private fun loadCategory(category: MovieCategory, forceRefresh: Boolean) {
        loadJob?.cancel()
        // Marked synchronously, so no other load can slip in before the coroutine runs.
        core.mutate(MovieListMutation.FirstPageStarted(category))
        loadJob = core.scope.launch {
            loadListing(category, forceRefresh).collect { update -> update.toMutation(category)?.let(core::mutate) }
        }
    }

    /** Cached results only seed an empty list; while refreshing, the items on screen stay until page 1 arrives. */
    private fun ListingUpdate.toMutation(category: MovieCategory): MovieListMutation? = when (this) {
        is ListingUpdate.Cached -> if (core.currentState.items.isEmpty()) {
            MovieListMutation.CacheLoaded(
                category = category,
                movies = listing.movies,
                lastPage = listing.lastPage,
                totalPages = listing.totalPages,
                isStale = isStale,
            )
        } else {
            null
        }

        is ListingUpdate.Fetched -> MovieListMutation.FirstPageLoaded(category, page.movies, page.page, page.totalPages)

        is ListingUpdate.Failed -> MovieListMutation.FirstPageFailed(category, error)
    }

    private fun loadNextPage(isRetry: Boolean) {
        val state = core.currentState
        val statusAllows = state.status == ListStatus.Idle || (isRetry && state.status is ListStatus.NextPageFailed)
        if (loadJob?.isActive == true || !state.hasMorePages || !statusAllows) return
        val category = state.category
        core.mutate(MovieListMutation.NextPageStarted(category))
        loadJob = core.scope.launch {
            try {
                val page = loadPage(category, page = state.loadedPage + 1)
                core.mutate(MovieListMutation.NextPageLoaded(category, page.movies, page.page, page.totalPages))
            } catch (e: DataException) {
                core.mutate(MovieListMutation.NextPageFailed(category, e.error))
            }
        }
    }

    private fun toggle(movieId: Int) {
        val movie = core.currentState.items.firstOrNull { it.movie.id == movieId }?.movie ?: return
        // Undispatched: the write begins before this call returns, so closing the screen right after can't drop it.
        core.scope.launch(start = CoroutineStart.UNDISPATCHED) { ignoringDataErrors { toggleFavorite(movie) } }
    }
}
