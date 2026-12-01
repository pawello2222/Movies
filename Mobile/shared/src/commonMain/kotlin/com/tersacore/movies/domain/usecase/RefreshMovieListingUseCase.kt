package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.repository.MovieRepository
import kotlinx.coroutines.flow.first

/**
 * Reloads a category from the network into the cache.
 *
 * A revalidation (stale cache, retry, reconnect, returning to the app) reloads every page already loaded, so the list
 * keeps its length and the user's scroll position while its content is swapped atomically. A pull-to-refresh starts
 * over from page 1: the user is at the top of the list, and older pages would only be stale.
 */
internal class RefreshMovieListingUseCase(private val movies: MovieRepository) {
    /** Returns the refreshed listing's fetch time, so callers can tell when the cache shows it. */
    suspend operator fun invoke(category: MovieCategory, keepLoadedPages: Boolean): Long {
        val pageCount = if (keepLoadedPages) movies.listing(category).first()?.lastPage ?: 1 else 1
        return movies.refresh(category, pageCount.coerceAtLeast(1))
    }
}
