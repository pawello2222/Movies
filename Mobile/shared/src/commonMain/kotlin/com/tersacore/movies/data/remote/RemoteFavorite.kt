package com.tersacore.movies.data.remote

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
