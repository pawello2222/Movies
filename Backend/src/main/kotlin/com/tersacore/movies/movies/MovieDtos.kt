package com.tersacore.movies.movies

import com.fasterxml.jackson.annotation.JsonUnwrapped
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
import java.time.LocalDate

/**
 * Documentation shared by the movie fields of several DTOs (including favorites). Nullable fields are always
 * present in responses, so they are documented as required and nullable.
 */
object MovieFieldDocs {
    const val MOVIE_ID = "TMDB movie id."
    const val MOVIE_ID_EXAMPLE = "550"
    const val TITLE_EXAMPLE = "Fight Club"
    const val OVERVIEW = "Plot summary; empty when TMDB has none."
    const val OVERVIEW_EXAMPLE = "A ticking-time-bomb insomniac and a slippery soap salesman…"
    const val RELEASE_DATE = "Release date, or null when unknown."
    const val RELEASE_DATE_EXAMPLE = "1999-10-15"
    const val VOTE_AVERAGE = "Average rating from 0 to 10."
    const val VOTE_AVERAGE_EXAMPLE = "8.4"
    const val VOTE_COUNT = "Number of ratings."
    const val VOTE_COUNT_EXAMPLE = "30126"
    const val POSTER_URL = "Absolute poster URL (w500), or null when there is no poster."
    const val POSTER_URL_EXAMPLE = "https://image.tmdb.org/t/p/w500/pB8BM7pdSp6B6Ih7QZ4DrQ3PmJK.jpg"
    const val BACKDROP_URL = "Absolute backdrop URL (w1280), or null when there is no backdrop."
    const val BACKDROP_URL_EXAMPLE = "https://image.tmdb.org/t/p/w1280/hZkgoQYus5vegHoetLkCJzb17zJ.jpg"
    const val URI = "uri"
}

@Schema(description = "One page of a movie category.")
data class MoviePageDto(
    @Schema(description = "1-based page number.", example = "1")
    val page: Int,
    @Schema(description = "Number of pages a client can request, at most 500.", example = "42")
    val totalPages: Int,
    @Schema(
        description = "Number of movies a client can reach by paging, at most 10000 (500 pages of 20).",
        example = "836",
    )
    val totalResults: Int,
    @Schema(description = "Movies on this page, in TMDB order.")
    val results: List<MovieSummaryDto>,
)

@Schema(description = "A movie as shown in lists.")
data class MovieSummaryDto(
    @Schema(description = MovieFieldDocs.MOVIE_ID, example = MovieFieldDocs.MOVIE_ID_EXAMPLE)
    val id: Int,
    @Schema(example = MovieFieldDocs.TITLE_EXAMPLE)
    val title: String,
    @Schema(description = MovieFieldDocs.OVERVIEW, example = MovieFieldDocs.OVERVIEW_EXAMPLE)
    val overview: String,
    @Schema(
        description = MovieFieldDocs.RELEASE_DATE,
        example = MovieFieldDocs.RELEASE_DATE_EXAMPLE,
        requiredMode = REQUIRED,
    )
    val releaseDate: LocalDate?,
    @Schema(description = MovieFieldDocs.VOTE_AVERAGE, example = MovieFieldDocs.VOTE_AVERAGE_EXAMPLE)
    val voteAverage: Double,
    @Schema(description = MovieFieldDocs.VOTE_COUNT, example = MovieFieldDocs.VOTE_COUNT_EXAMPLE)
    val voteCount: Int,
    @Schema(
        description = MovieFieldDocs.POSTER_URL,
        format = MovieFieldDocs.URI,
        example = MovieFieldDocs.POSTER_URL_EXAMPLE,
        requiredMode = REQUIRED,
    )
    val posterUrl: String?,
    @Schema(
        description = MovieFieldDocs.BACKDROP_URL,
        format = MovieFieldDocs.URI,
        example = MovieFieldDocs.BACKDROP_URL_EXAMPLE,
        requiredMode = REQUIRED,
    )
    val backdropUrl: String?,
)

/** The summary fields are unwrapped, so details are a flat superset of [MovieSummaryDto]. */
@Schema(description = "Full details of one movie, including its best trailer.")
data class MovieDetailsDto(
    @get:JsonUnwrapped
    val summary: MovieSummaryDto,
    @Schema(description = "Runtime in minutes, or null when unknown.", example = "139", requiredMode = REQUIRED)
    val runtime: Int?,
    @Schema(description = "Genre names.", example = "[\"Drama\", \"Thriller\"]")
    val genres: List<String>,
    @Schema(
        description = "Tagline, or null when there is none.",
        example = "Mischief. Mayhem. Soap.",
        requiredMode = REQUIRED,
    )
    val tagline: String?,
    @Schema(description = "Best available trailer, or null when there is none.", requiredMode = REQUIRED)
    val trailer: TrailerDto?,
)

@Schema(description = "A playable trailer.")
data class TrailerDto(
    @Schema(example = "Fight Club | #TBT Trailer | 20th Century FOX")
    val name: String,
    @Schema(description = "Video host. Always YouTube today.", example = "YouTube")
    val site: String,
    @Schema(description = "Video id on the host.", example = "O-b2VfmmbyA")
    val key: String,
    @Schema(
        description = "Watch URL.",
        format = MovieFieldDocs.URI,
        example = "https://www.youtube.com/watch?v=O-b2VfmmbyA",
    )
    val url: String,
)
