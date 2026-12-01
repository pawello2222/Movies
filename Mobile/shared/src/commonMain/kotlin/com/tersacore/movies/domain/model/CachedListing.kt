package com.tersacore.movies.domain.model

/** The cached pages of one category, in display order. */
internal data class CachedListing(
    val movies: List<Movie>,
    val lastPage: Int,
    val totalPages: Int,
    val fetchedAtEpochMillis: Long,
)
