package com.tersacore.movies.data.local

import com.tersacore.movies.domain.model.CachedListing
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MoviePage
import kotlinx.coroutines.flow.Flow

/** The on-device catalog cache. Failures surface as [com.tersacore.movies.domain.error.DataException]. */
internal interface MovieLocalDataSource {
    /** The listing of [category], re-emitted whenever it changes; `null` while the category was never fetched. */
    fun listing(category: MovieCategory): Flow<CachedListing?>

    /** Atomically replaces the listing of [category] with [pages] (1, 2, … in order), fetched at [fetchedAt]. */
    suspend fun replaceListing(category: MovieCategory, pages: List<MoviePage>, fetchedAt: Long)

    /**
     * Appends [page] to the listing of [category] if it directly follows the cached pages. Returns `false` (and
     * changes nothing) otherwise, e.g. when the listing was refreshed while the page loaded.
     */
    suspend fun appendPage(category: MovieCategory, page: MoviePage): Boolean

    suspend fun movie(id: Int): Movie?

    /** Refreshes the snapshot of [movie] if it is cached (e.g. after loading its details). */
    suspend fun updateIfCached(movie: Movie)
}
