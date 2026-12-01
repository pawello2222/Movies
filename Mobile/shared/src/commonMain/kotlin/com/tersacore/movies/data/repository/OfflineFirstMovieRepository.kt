package com.tersacore.movies.data.repository

import com.tersacore.movies.data.local.FavoritesLocalDataSource
import com.tersacore.movies.data.local.MovieLocalDataSource
import com.tersacore.movies.data.remote.MovieRemoteDataSource
import com.tersacore.movies.domain.model.CachedListing
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage
import com.tersacore.movies.domain.repository.MovieRepository
import com.tersacore.movies.platform.Clock

/** The catalog from the network, cached on device so lists and details stay available offline. */
internal class OfflineFirstMovieRepository(
    private val remote: MovieRemoteDataSource,
    private val local: MovieLocalDataSource,
    private val favorites: FavoritesLocalDataSource,
    private val clock: Clock,
    private val freshnessMillis: Long = DEFAULT_FRESHNESS_MILLIS,
) : MovieRepository {

    override suspend fun cachedListing(category: MovieCategory): CachedListing? = local.listing(category)

    override suspend fun fetchPage(category: MovieCategory, page: Int): MoviePage {
        val result = remote.moviePage(category, page)
        local.savePage(category, result, fetchedAt = clock.nowEpochMillis())
        return result
    }

    /** From any cached list first, then from favorites (which keep their own snapshot). */
    override suspend fun cachedMovie(id: Int): Movie? = local.movie(id) ?: favorites.favorite(id)

    override suspend fun fetchDetails(id: Int): MovieDetails {
        val details = remote.movieDetails(id)
        local.updateIfCached(details.movie)
        return details
    }

    override fun isFresh(fetchedAtEpochMillis: Long): Boolean =
        clock.nowEpochMillis() - fetchedAtEpochMillis < freshnessMillis

    companion object {
        const val DEFAULT_FRESHNESS_MILLIS: Long = 60 * 60 * 1000
    }
}
