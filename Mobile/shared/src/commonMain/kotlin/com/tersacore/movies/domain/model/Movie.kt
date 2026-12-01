package com.tersacore.movies.domain.model

/** A movie as shown in lists and as the instant (offline-capable) part of the details screen. */
data class Movie(
    val id: Int,
    val title: String,
    val overview: String,
    val releaseDate: ReleaseDate?,
    val voteAverage: Double,
    val voteCount: Int,
    val posterUrl: String?,
    val backdropUrl: String?,
)

/** Extra details that only a network fetch provides. */
data class MovieDetails(
    val movie: Movie,
    val runtimeMinutes: Int?,
    val genres: List<String>,
    val tagline: String?,
    val trailer: Trailer?,
)

data class MoviePage(val page: Int, val totalPages: Int, val movies: List<Movie>)

data class FavoriteMovie(val movie: Movie, val addedAtEpochMillis: Long)
