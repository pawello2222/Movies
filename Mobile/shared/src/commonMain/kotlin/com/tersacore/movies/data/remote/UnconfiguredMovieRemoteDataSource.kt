package com.tersacore.movies.data.remote

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage

/** Used when neither a backend URL nor a TMDB token is configured. */
internal object UnconfiguredMovieRemoteDataSource : MovieRemoteDataSource {
    override suspend fun moviePage(category: MovieCategory, page: Int): MoviePage =
        throw DataException(DataError.NotConfigured)

    override suspend fun movieDetails(id: Int): MovieDetails = throw DataException(DataError.NotConfigured)
}
