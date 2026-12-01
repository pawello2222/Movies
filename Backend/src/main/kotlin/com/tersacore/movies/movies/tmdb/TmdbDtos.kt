package com.tersacore.movies.movies.tmdb

import tools.jackson.databind.PropertyNamingStrategies
import tools.jackson.databind.annotation.JsonNaming

/*
 * The subset of TMDB's response shapes that this service reads. Unknown fields are ignored.
 * See https://developer.themoviedb.org/reference/movie-now-playing-list and /movie-details.
 *
 * Only the fields a response is useless without are required: a movie's id and title, and a page number.
 * Everything else is nullable with a default, so one odd value (a missing vote count, a video without a key)
 * degrades that value instead of failing the whole response.
 */

/** The movie fields shared by list entries and details. */
interface TmdbMovieFields {
    val id: Int
    val title: String
    val overview: String?
    val releaseDate: String?
    val voteAverage: Double?
    val voteCount: Int?
    val posterPath: String?
    val backdropPath: String?
}

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
data class TmdbMoviePage(
    val page: Int,
    val totalPages: Int? = null,
    val totalResults: Int? = null,
    val results: List<TmdbMovie> = emptyList(),
)

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
data class TmdbMovie(
    override val id: Int,
    override val title: String,
    override val overview: String? = null,
    override val releaseDate: String? = null,
    override val voteAverage: Double? = null,
    override val voteCount: Int? = null,
    override val posterPath: String? = null,
    override val backdropPath: String? = null,
) : TmdbMovieFields

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
data class TmdbMovieDetails(
    override val id: Int,
    override val title: String,
    override val overview: String? = null,
    override val releaseDate: String? = null,
    override val voteAverage: Double? = null,
    override val voteCount: Int? = null,
    override val posterPath: String? = null,
    override val backdropPath: String? = null,
    val runtime: Int? = null,
    val genres: List<TmdbGenre> = emptyList(),
    val tagline: String? = null,
    val videos: TmdbVideos? = null,
) : TmdbMovieFields

data class TmdbGenre(val name: String? = null)

data class TmdbVideos(val results: List<TmdbVideo> = emptyList())

data class TmdbVideo(
    val name: String? = null,
    val site: String? = null,
    val key: String? = null,
    val type: String? = null,
    val official: Boolean? = null,
)
