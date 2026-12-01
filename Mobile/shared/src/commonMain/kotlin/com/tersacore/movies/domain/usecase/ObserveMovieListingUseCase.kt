package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.model.CachedListing
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.repository.MovieRepository
import kotlinx.coroutines.flow.Flow

/** The cached listing of a category as the list shows it, updated whenever a refresh or a next page is saved. */
internal class ObserveMovieListingUseCase(private val movies: MovieRepository) {
    operator fun invoke(category: MovieCategory): Flow<CachedListing?> = movies.listing(category)
}
