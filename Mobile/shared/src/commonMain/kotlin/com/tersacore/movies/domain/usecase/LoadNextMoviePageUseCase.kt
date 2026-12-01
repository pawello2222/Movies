package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.repository.MovieRepository

/** Infinite scrolling: appends the page after the cached ones. Returns that page, or `null` if nothing was added. */
internal class LoadNextMoviePageUseCase(private val movies: MovieRepository) {
    suspend operator fun invoke(category: MovieCategory): Int? = movies.loadNextPage(category)
}
