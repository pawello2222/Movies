package com.tersacore.movies.data.local

import com.tersacore.movies.domain.model.CachedListing
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MoviePage

/** The on-device catalog cache. Failures surface as [com.tersacore.movies.domain.error.DataException]. */
internal interface MovieLocalDataSource {
    suspend fun listing(category: MovieCategory): CachedListing?

    /** Stores [page] of [category]. Page 1 replaces the category and marks the listing fetched at [fetchedAt]. */
    suspend fun savePage(category: MovieCategory, page: MoviePage, fetchedAt: Long)

    suspend fun movie(id: Int): Movie?

    /** Refreshes the snapshot of [movie] if it is cached (e.g. after loading its details). */
    suspend fun updateIfCached(movie: Movie)
}
