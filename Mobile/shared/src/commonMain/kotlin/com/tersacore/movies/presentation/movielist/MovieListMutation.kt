package com.tersacore.movies.presentation.movielist

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.MovieCategory

internal sealed interface MovieListMutation {
    data class CategorySelected(val category: MovieCategory) : MovieListMutation

    data class ConnectivityChanged(val isOnline: Boolean) : MovieListMutation

    /** Every loading step names its category, so a result arriving after the user switched away is dropped. */
    sealed interface ForCategory : MovieListMutation {
        val category: MovieCategory
    }

    /** The cache emitted the listing of [category] (empty while nothing was ever fetched). */
    data class ListingChanged(
        override val category: MovieCategory,
        val items: List<MovieListItem>,
        val loadedPage: Int,
        val totalPages: Int,
    ) : ForCategory

    /** The cache couldn't be read. */
    data class ListingFailed(override val category: MovieCategory, val error: DataError) : ForCategory

    data class RefreshStarted(override val category: MovieCategory) : ForCategory

    /** The cache now shows a current listing (refreshed, or still fresh). */
    data class RefreshSucceeded(override val category: MovieCategory) : ForCategory

    data class RefreshFailed(override val category: MovieCategory, val error: DataError) : ForCategory

    data class NextPageStarted(override val category: MovieCategory) : ForCategory

    /** The next page is in the cache (or turned out not to follow on any more). */
    data class NextPageFinished(override val category: MovieCategory) : ForCategory

    data class NextPageFailed(override val category: MovieCategory, val error: DataError) : ForCategory
}
