package com.tersacore.movies.data.remote

import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage

/** A swappable source of catalog data. Implementations throw [com.tersacore.movies.domain.error.DataException]. */
internal interface MovieRemoteDataSource {
    suspend fun moviePage(category: MovieCategory, page: Int): MoviePage

    suspend fun movieDetails(id: Int): MovieDetails
}
