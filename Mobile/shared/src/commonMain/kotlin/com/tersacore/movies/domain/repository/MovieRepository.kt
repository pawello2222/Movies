package com.tersacore.movies.domain.repository

import com.tersacore.movies.domain.model.CachedListing
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage

/**
 * The movie catalog: remote data with an on-device cache. Every failure surfaces as
 * [com.tersacore.movies.domain.error.DataException].
 */
internal interface MovieRepository {
    /** Everything cached for [category], or `null` when nothing is cached. */
    suspend fun cachedListing(category: MovieCategory): CachedListing?

    /** Fetches [page] of [category] from the network and caches it. Page 1 replaces the category's cache. */
    suspend fun fetchPage(category: MovieCategory, page: Int): MoviePage

    /** A cached movie snapshot, from any cached list or favorite. */
    suspend fun cachedMovie(id: Int): Movie?

    /** Fetches full details from the network. */
    suspend fun fetchDetails(id: Int): MovieDetails

    /** Whether a listing fetched at [fetchedAtEpochMillis] is still fresh enough to skip a refresh. */
    fun isFresh(fetchedAtEpochMillis: Long): Boolean
}
