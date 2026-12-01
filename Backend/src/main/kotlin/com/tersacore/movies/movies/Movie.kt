package com.tersacore.movies.movies

import java.time.LocalDate

/** TMDB serves at most 500 pages of any list. */
const val MAX_PAGE = 500

/** TMDB list pages hold 20 movies. */
const val PAGE_SIZE = 20

/** The most movies a client can reach through [MAX_PAGE] pages. */
const val MAX_RESULTS = MAX_PAGE * PAGE_SIZE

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

data class MoviePage(val page: Int, val totalPages: Int, val totalResults: Int, val results: List<MovieSummary>)

data class MovieDetails(
    val summary: MovieSummary,
    val runtime: Int?,
    val genres: List<String>,
    val tagline: String?,
    val trailer: Trailer?,
)

data class Trailer(val name: String, val site: String, val key: String)
