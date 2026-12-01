package com.tersacore.movies.presentation.movielist

import com.tersacore.movies.domain.model.MovieCategory

/** What the user can do on the Movies tab. */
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
