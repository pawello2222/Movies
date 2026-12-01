package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.repository.MovieRepository

/** Full details (runtime, genres, trailer) from the network. */
internal class GetMovieDetailsUseCase(private val movies: MovieRepository) {
    suspend operator fun invoke(id: Int): MovieDetails = movies.fetchDetails(id)
}
