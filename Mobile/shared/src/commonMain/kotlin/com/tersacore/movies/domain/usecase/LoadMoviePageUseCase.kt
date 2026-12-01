package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MoviePage
import com.tersacore.movies.domain.repository.MovieRepository

/** Loads a later page of a category (infinite scrolling) and adds it to the cache. */
internal class LoadMoviePageUseCase(private val movies: MovieRepository) {
    suspend operator fun invoke(category: MovieCategory, page: Int): MoviePage = movies.fetchPage(category, page)
}
