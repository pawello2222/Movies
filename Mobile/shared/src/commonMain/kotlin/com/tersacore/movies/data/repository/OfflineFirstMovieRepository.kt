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
import com.tersacore.movies.domain.service.Clock
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** The catalog from the network, cached on device so lists and details stay available offline. */
internal class OfflineFirstMovieRepository(
    private val remote: MovieRemoteDataSource,
    private val local: MovieLocalDataSource,
    private val favorites: FavoritesLocalDataSource,
    private val clock: Clock,
) : MovieRepository {

    override fun listing(category: MovieCategory): Flow<CachedListing?> = local.listing(category)

    override suspend fun refresh(category: MovieCategory, pageCount: Int): Long {
        val first = remote.moviePage(category, page = 1)
        val lastPage = pageCount.coerceAtMost(first.totalPages)
        // Later pages load in parallel (a few at a time); any failure cancels the rest and leaves the cache as it was.
        val rest = if (lastPage < 2) {
            emptyList()
        } else {
            val permits = Semaphore(MAX_PARALLEL_PAGE_REQUESTS)
            coroutineScope {
                (2..lastPage).map { page ->
                    async { permits.withPermit { remote.moviePage(category, page) } }
                }.awaitAll()
            }
        }
        val fetchedAt = clock.nowEpochMillis()
        local.replaceListing(category, listOf(first) + rest, fetchedAt)
        return fetchedAt
    }

    override suspend fun loadNextPage(category: MovieCategory): Int? {
        val listing = local.listing(category).first()?.takeIf { it.hasMorePages } ?: return null
        val page: MoviePage = remote.moviePage(category, listing.lastPage + 1)
        return if (local.appendPage(category, page)) page.page else null
    }

    /** From any cached list first, then from favorites (which keep their own snapshot). */
    override suspend fun cachedMovie(id: Int): Movie? = local.movie(id) ?: favorites.favorite(id)

    override suspend fun fetchDetails(id: Int): MovieDetails {
        val details = remote.movieDetails(id)
        local.updateIfCached(details.movie)
        return details
    }

    private companion object {
        const val MAX_PARALLEL_PAGE_REQUESTS = 4
    }
}
