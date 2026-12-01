package com.tersacore.movies.presentation.movielist

import com.tersacore.movies.domain.model.MovieCategory

/** What the user can do on the Movies tab, plus the lifecycle events the screen forwards. */
sealed interface MovieListIntent {
    data class SelectCategory(val category: MovieCategory) : MovieListIntent

    /**
     * Sent when the user nears the end of the list. Ignored when there are no more pages, while a page is loading, or
     * after a failed page (see [Retry]); during a refresh it is remembered and runs once the refresh is done.
     */
    data object LoadNextPage : MovieListIntent

    /** Retries whatever failed last (first or next page, or the refresh behind cached content). */
    data object Retry : MovieListIntent

    /** Reloads from page 1 even if the cache is fresh (pull to refresh); see [MovieListState.isReloading]. */
    data object Refresh : MovieListIntent

    data class ToggleFavorite(val movieId: Int) : MovieListIntent

    /** The app returned to the foreground: refreshes the list if its cache went stale meanwhile. */
    data object AppBecameActive : MovieListIntent
}
