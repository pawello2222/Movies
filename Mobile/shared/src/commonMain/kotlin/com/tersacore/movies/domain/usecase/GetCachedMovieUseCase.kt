package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.repository.MovieRepository

/** The movie as last seen in a list or favorites, so details can render instantly (and offline). */
internal class GetCachedMovieUseCase(private val movies: MovieRepository) {
    suspend operator fun invoke(id: Int): Movie? = try {
        movies.cachedMovie(id)
    } catch (e: DataException) {
        // No snapshot just means details wait for the network.
        null
    }
}
