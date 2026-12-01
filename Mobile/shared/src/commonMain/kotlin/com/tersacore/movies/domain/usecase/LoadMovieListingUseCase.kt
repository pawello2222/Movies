package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.model.CachedListing
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MoviePage
import com.tersacore.movies.domain.repository.MovieRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** What loading the first page of a category produced, in order: the cache (if any), then the network result. */
internal sealed interface ListingUpdate {
    data class Cached(val listing: CachedListing, val isStale: Boolean) : ListingUpdate

    data class Fetched(val page: MoviePage) : ListingUpdate

    data class Failed(val error: DataError) : ListingUpdate
}

/**
 * Cache-then-network loading of a category's first page (stale-while-revalidate): cached movies are emitted at once;
 * the network is only asked when the cache is stale, missing, or a refresh is forced.
 */
internal class LoadMovieListingUseCase(private val movies: MovieRepository) {
    operator fun invoke(category: MovieCategory, forceRefresh: Boolean): Flow<ListingUpdate> = flow {
        val cached = try {
            movies.cachedListing(category)
        } catch (e: DataException) {
            // An unreadable cache only means there's nothing to show early; the network decides.
            null
        }
        val isFresh = cached != null && movies.isFresh(cached.fetchedAtEpochMillis)
        if (cached != null) emit(ListingUpdate.Cached(cached, isStale = forceRefresh || !isFresh))
        if (isFresh && !forceRefresh) return@flow
        try {
            emit(ListingUpdate.Fetched(movies.fetchPage(category, page = 1)))
        } catch (e: DataException) {
            emit(ListingUpdate.Failed(e.error))
        }
    }
}
