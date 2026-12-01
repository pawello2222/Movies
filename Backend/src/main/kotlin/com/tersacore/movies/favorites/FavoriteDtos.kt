package com.tersacore.movies.favorites

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.Positive
import java.time.Instant
import java.time.LocalDate

@Schema(description = "Adds a movie to the user's favorites.")
data class AddFavoriteRequest(
    @Schema(description = "TMDB movie id.", example = "550")
    @Positive
    val movieId: Int,
)

@Schema(description = "A favorite movie, with the movie details captured when it was added.")
data class FavoriteDto(
    @Schema(description = "TMDB movie id.", example = "550")
    val movieId: Int,
    @Schema(example = "Fight Club")
    val title: String,
    @Schema(
        description = "Absolute poster URL (w500), or null when there is no poster.",
        format = "uri",
        example = "https://image.tmdb.org/t/p/w500/pB8BM7pdSp6B6Ih7QZ4DrQ3PmJK.jpg",
    )
    val posterUrl: String?,
    @Schema(description = "Release date, or null when unknown.", example = "1999-10-15")
    val releaseDate: LocalDate?,
    @Schema(description = "Average rating from 0 to 10.", example = "8.4")
    val voteAverage: Double,
    @Schema(description = "When the movie was added.", example = "2026-12-01T10:15:30.123456Z")
    val addedAt: Instant,
)
