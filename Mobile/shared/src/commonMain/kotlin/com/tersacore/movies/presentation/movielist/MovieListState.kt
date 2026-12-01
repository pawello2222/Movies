package com.tersacore.movies.presentation.movielist

import com.tersacore.movies.domain.model.MovieCategory

/** Everything the Movies tab renders. */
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
