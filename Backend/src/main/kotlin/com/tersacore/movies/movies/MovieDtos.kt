package com.tersacore.movies.movies

import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDate

@Schema(description = "One page of a movie category.")
data class MoviePageDto(
    @Schema(description = "1-based page number.", example = "1")
    val page: Int,
    @Schema(description = "Number of pages available, at most 500.", example = "42")
    val totalPages: Int,
    @Schema(description = "Number of movies in the category.", example = "836")
    val totalResults: Int,
    @Schema(description = "Movies on this page, in TMDB order.")
    val results: List<MovieSummaryDto>,
)

@Schema(description = "A movie as shown in lists.")
data class MovieSummaryDto(
    @Schema(description = "TMDB movie id.", example = "550")
    val id: Int,
    @Schema(example = "Fight Club")
    val title: String,
    @Schema(description = "Plot summary; empty when TMDB has none.", example = "A ticking-time-bomb insomniac and a slippery soap salesman…")
    val overview: String,
    @Schema(description = "Release date, or null when unknown.", example = "1999-10-15")
    val releaseDate: LocalDate?,
    @Schema(description = "Average rating from 0 to 10.", example = "8.4")
    val voteAverage: Double,
    @Schema(description = "Number of ratings.", example = "30126")
    val voteCount: Int,
    @Schema(
        description = "Absolute poster URL (w500), or null when there is no poster.",
        format = "uri",
        example = "https://image.tmdb.org/t/p/w500/pB8BM7pdSp6B6Ih7QZ4DrQ3PmJK.jpg",
    )
    val posterUrl: String?,
    @Schema(
        description = "Absolute backdrop URL (w1280), or null when there is no backdrop.",
        format = "uri",
        example = "https://image.tmdb.org/t/p/w1280/hZkgoQYus5vegHoetLkCJzb17zJ.jpg",
    )
    val backdropUrl: String?,
)

@Schema(description = "Full details of one movie, including its best trailer.")
data class MovieDetailsDto(
    @Schema(description = "TMDB movie id.", example = "550")
    val id: Int,
    @Schema(example = "Fight Club")
    val title: String,
    @Schema(description = "Plot summary; empty when TMDB has none.", example = "A ticking-time-bomb insomniac and a slippery soap salesman…")
    val overview: String,
    @Schema(description = "Release date, or null when unknown.", example = "1999-10-15")
    val releaseDate: LocalDate?,
    @Schema(description = "Average rating from 0 to 10.", example = "8.4")
    val voteAverage: Double,
    @Schema(description = "Number of ratings.", example = "30126")
    val voteCount: Int,
    @Schema(
        description = "Absolute poster URL (w500), or null when there is no poster.",
        format = "uri",
        example = "https://image.tmdb.org/t/p/w500/pB8BM7pdSp6B6Ih7QZ4DrQ3PmJK.jpg",
    )
    val posterUrl: String?,
    @Schema(
        description = "Absolute backdrop URL (w1280), or null when there is no backdrop.",
        format = "uri",
        example = "https://image.tmdb.org/t/p/w1280/hZkgoQYus5vegHoetLkCJzb17zJ.jpg",
    )
    val backdropUrl: String?,
    @Schema(description = "Runtime in minutes, or null when unknown.", example = "139")
    val runtime: Int?,
    @Schema(description = "Genre names.", example = "[\"Drama\", \"Thriller\"]")
    val genres: List<String>,
    @Schema(description = "Tagline, or null when there is none.", example = "Mischief. Mayhem. Soap.")
    val tagline: String?,
    @Schema(description = "Best available trailer, or null when there is none.")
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
    @Schema(description = "Watch URL.", format = "uri", example = "https://www.youtube.com/watch?v=O-b2VfmmbyA")
    val url: String,
)
