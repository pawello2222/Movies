package com.tersacore.movies.presentation.movielist

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.MovieCategory

/** Everything the Movies tab renders. The items are always what the on-device cache holds for [category]. */
data class MovieListState(
    val category: MovieCategory = MovieCategory.NOW_PLAYING,
    val items: List<MovieListItem> = emptyList(),
    val status: ListStatus = ListStatus.LoadingFirstPage,
    val loadedPage: Int = 0,
    val totalPages: Int = 0,
    /** Why the items couldn't be refreshed, so they are cached ones that may be out of date; `null` when current. */
    val refreshError: DataError? = null,
    /** The device has no connection; failures are then best explained as being offline. */
    val isOffline: Boolean = false,
) {
    val hasMorePages: Boolean get() = loadedPage < totalPages

    /** Loaded successfully but the category has no movies. */
    val isEmpty: Boolean get() = items.isEmpty() && status == ListStatus.Idle

    /** Cached items are shown because the refresh failed (see [refreshError]). */
    val isShowingCachedContent: Boolean get() = refreshError != null

    /**
     * Page 1 is (re)loading. A [MovieListIntent.Refresh] sets this before `dispatch` returns, so a caller can await
     * the end of a refresh by waiting for it to turn `false`.
     */
    val isReloading: Boolean get() = status == ListStatus.LoadingFirstPage || status == ListStatus.Refreshing
}
