package com.tersacore.movies.data.remote

import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage

/** A swappable source of catalog data. Implementations throw [com.tersacore.movies.domain.model.DataException]. */
internal interface MovieRemoteDataSource {
    suspend fun moviePage(category: MovieCategory, page: Int): MoviePage

    suspend fun movieDetails(id: Int): MovieDetails
}

/** A favorite as stored by the backend. */
internal data class RemoteFavorite(
    val movieId: Int,
    val title: String,
    val overview: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val releaseDate: String?,
    val voteAverage: Double,
    val voteCount: Int,
    val addedAtEpochMillis: Long?,
)

/**
 * The backend's favorites API. Writes are idempotent from the caller's view: adding an existing favorite (409) and
 * removing a missing one (404) both succeed.
 */
internal interface FavoritesRemoteDataSource {
    suspend fun favorites(userId: String): List<RemoteFavorite>

    suspend fun add(userId: String, movieId: Int)

    suspend fun remove(userId: String, movieId: Int)
}
