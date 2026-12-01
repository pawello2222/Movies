package com.tersacore.movies.movies

import tools.jackson.databind.PropertyNamingStrategies
import tools.jackson.databind.annotation.JsonNaming

/*
 * The subset of TMDB's response shapes that this service reads. Unknown fields are ignored.
 * See https://developer.themoviedb.org/reference/movie-now-playing-list and /movie-details.
 */

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
data class TmdbMoviePage(
    val page: Int,
    val totalPages: Int,
    val totalResults: Int,
    val results: List<TmdbMovie> = emptyList(),
)

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
data class TmdbMovie(
    val id: Int,
    val title: String,
    val overview: String? = null,
    val releaseDate: String? = null,
    val voteAverage: Double = 0.0,
    val voteCount: Int = 0,
    val posterPath: String? = null,
    val backdropPath: String? = null,
)

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
data class TmdbMovieDetails(
    val id: Int,
    val title: String,
    val overview: String? = null,
    val releaseDate: String? = null,
    val voteAverage: Double = 0.0,
    val voteCount: Int = 0,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val runtime: Int? = null,
    val genres: List<TmdbGenre> = emptyList(),
    val tagline: String? = null,
    val videos: TmdbVideos? = null,
)

data class TmdbGenre(val id: Int, val name: String)

data class TmdbVideos(val results: List<TmdbVideo> = emptyList())

data class TmdbVideo(
    val name: String,
    val site: String,
    val key: String,
    val type: String,
    val official: Boolean = false,
)
