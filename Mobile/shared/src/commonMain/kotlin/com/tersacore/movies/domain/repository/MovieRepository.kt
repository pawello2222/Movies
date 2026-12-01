package com.tersacore.movies.domain.repository

import com.tersacore.movies.domain.model.CachedListing
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import kotlinx.coroutines.flow.Flow

/**
 * The movie catalog: remote data with an on-device cache that is the single source of truth for lists. Commands
 * write to the cache and the [listing] flow shows the result. Every failure surfaces as
 * [com.tersacore.movies.domain.error.DataException].
 */
internal interface MovieRepository {
    /** The cached listing of [category], re-emitted on every change; `null` while nothing is cached. */
    fun listing(category: MovieCategory): Flow<CachedListing?>

    /**
     * Fetches pages 1 through [pageCount] of [category] (fewer if the category has fewer) and atomically replaces its
     * cached listing with them. Nothing changes if any page fails. Returns the new listing's fetch time.
     */
    suspend fun refresh(category: MovieCategory, pageCount: Int): Long

    /**
     * Fetches the page after the cached ones and appends it. Returns the page appended, or `null` when there is no
     * further page or the cached listing changed while it loaded (the page no longer follows on).
     */
    suspend fun loadNextPage(category: MovieCategory): Int?

    /** A cached movie snapshot, from any cached list or favorite. */
    suspend fun cachedMovie(id: Int): Movie?

    /** Fetches full details from the network. */
    suspend fun fetchDetails(id: Int): MovieDetails
}
