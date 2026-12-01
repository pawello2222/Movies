package com.tersacore.movies.domain.model

/** The cached pages of one category, in display order. */
internal data class CachedListing(
    val movies: List<Movie>,
    /** The last page loaded; pages 1 through this one are cached. */
    val lastPage: Int,
    val totalPages: Int,
    /** When page 1 (and every page refreshed with it) was fetched. Later pages don't make the listing fresher. */
    val fetchedAtEpochMillis: Long,
) {
    val hasMorePages: Boolean get() = lastPage < totalPages
}
