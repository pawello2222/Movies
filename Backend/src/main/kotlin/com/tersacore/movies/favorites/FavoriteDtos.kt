package com.tersacore.movies.favorites

import com.fasterxml.jackson.annotation.JsonIgnore
import com.tersacore.movies.common.REQUIRED_MESSAGE
import com.tersacore.movies.movies.MovieFieldDocs
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Positive
import java.time.Instant
import java.time.LocalDate

/**
 * [movieId] is nullable only so that a missing or `null` id reaches Bean Validation and is reported as "is required"
 * (Jackson would fail a primitive with a type error instead). The contract documents it as a non-null integer;
 * read it through [validMovieId] after validation.
 */
@Schema(description = "Adds a movie to the user's favorites.")
data class AddFavoriteRequest(
    @Schema(description = MovieFieldDocs.MOVIE_ID, example = MovieFieldDocs.MOVIE_ID_EXAMPLE, requiredMode = REQUIRED)
    @field:NotNull(message = REQUIRED_MESSAGE)
    @field:Positive
    val movieId: Int?,
) {
    @get:JsonIgnore
    val validMovieId: Int
        get() = checkNotNull(movieId) { "movieId is validated as @NotNull before use" }
}

@Schema(description = "A favorite movie, with the movie details captured when it was added.")
data class FavoriteDto(
    @Schema(description = MovieFieldDocs.MOVIE_ID, example = MovieFieldDocs.MOVIE_ID_EXAMPLE)
    val movieId: Int,
    @Schema(example = MovieFieldDocs.TITLE_EXAMPLE)
    val title: String,
    @Schema(description = MovieFieldDocs.OVERVIEW, example = MovieFieldDocs.OVERVIEW_EXAMPLE)
    val overview: String,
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
    @Schema(description = "When the movie was added.", example = "2026-12-01T10:15:30.123456Z")
    val addedAt: Instant,
)
