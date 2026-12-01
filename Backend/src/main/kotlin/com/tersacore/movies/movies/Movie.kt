package com.tersacore.movies.movies

import java.time.LocalDate

/** TMDB serves at most 500 pages of any list. */
const val MAX_PAGE = 500

/** Language used when the client doesn't ask for one, and for favorite snapshots. */
const val DEFAULT_LANGUAGE = "en-US"

/** An IETF language tag in the form TMDB accepts, such as `en` or `en-US`. */
const val LANGUAGE_PATTERN = "^[a-z]{2}(-[A-Z]{2})?$"

data class MovieSummary(
    val id: Int,
    val title: String,
    val overview: String,
    val releaseDate: LocalDate?,
    val voteAverage: Double,
    val voteCount: Int,
    val posterPath: String?,
    val backdropPath: String?,
)

data class MoviePage(
    val page: Int,
    val totalPages: Int,
    val totalResults: Int,
    val results: List<MovieSummary>,
)

data class MovieDetails(
    val summary: MovieSummary,
    val runtime: Int?,
    val genres: List<String>,
    val tagline: String?,
    val trailer: Trailer?,
)

data class Trailer(
    val name: String,
    val site: String,
    val key: String,
)
