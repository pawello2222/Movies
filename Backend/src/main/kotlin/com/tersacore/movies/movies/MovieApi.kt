package com.tersacore.movies.movies

import com.tersacore.movies.common.OpenApiConfig
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.Positive
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam

private const val LANGUAGE_DESCRIPTION =
    "TMDB language: an ISO 639-1 language, optionally with an ISO 3166-1 region. Case-insensitive; normalised to " +
        "the canonical form (for example `EN-us` becomes `en-US`). Unknown codes are rejected."

/** HTTP contract and documentation of the movie catalog. Implemented by [MovieController]. */
@Tag(name = OpenApiConfig.MOVIES_TAG)
@RequestMapping("/api/v1/movies")
interface MovieApi {

    @Operation(
        summary = "List movies in a category",
        description = "Returns one page of a TMDB category. " +
            "Responses are cached for 10 minutes per category, page and language.",
    )
    @ApiResponse(responseCode = "200", description = "The requested page.")
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "502", ref = OpenApiConfig.BAD_GATEWAY)
    @ApiResponse(responseCode = "503", ref = OpenApiConfig.SERVICE_UNAVAILABLE)
    @ApiResponse(responseCode = "504", ref = OpenApiConfig.GATEWAY_TIMEOUT)
    @GetMapping
    fun listMovies(
        @Parameter(description = "Movie category, case-insensitive.", example = "now_playing")
        @RequestParam
        category: MovieCategory,
        @Parameter(description = "1-based page number, up to 500.", example = "1")
        @RequestParam(defaultValue = "1")
        @Min(1)
        @Max(MAX_PAGE.toLong())
        page: Int,
        @Parameter(
            description = LANGUAGE_DESCRIPTION,
            schema = Schema(type = "string", pattern = LANGUAGE_PATTERN, defaultValue = DEFAULT_LANGUAGE),
            example = DEFAULT_LANGUAGE,
        )
        @RequestParam(defaultValue = DEFAULT_LANGUAGE)
        language: Language,
    ): MoviePageDto

    @Operation(
        summary = "Get movie details",
        description = "Returns one movie with runtime, genres, tagline and its best YouTube trailer " +
            "(an official trailer, then any trailer, then a teaser). Cached for 1 hour per movie and language; " +
            "unknown ids are remembered for 10 minutes.",
    )
    @ApiResponse(responseCode = "200", description = "The movie.")
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "404", ref = OpenApiConfig.MOVIE_NOT_FOUND)
    @ApiResponse(responseCode = "502", ref = OpenApiConfig.BAD_GATEWAY)
    @ApiResponse(responseCode = "503", ref = OpenApiConfig.SERVICE_UNAVAILABLE)
    @ApiResponse(responseCode = "504", ref = OpenApiConfig.GATEWAY_TIMEOUT)
    @GetMapping("/{movieId}")
    fun getMovie(
        @Parameter(description = MovieFieldDocs.MOVIE_ID, example = MovieFieldDocs.MOVIE_ID_EXAMPLE)
        @PathVariable
        @Positive
        movieId: Int,
        @Parameter(
            description = LANGUAGE_DESCRIPTION,
            schema = Schema(type = "string", pattern = LANGUAGE_PATTERN, defaultValue = DEFAULT_LANGUAGE),
            example = DEFAULT_LANGUAGE,
        )
        @RequestParam(defaultValue = DEFAULT_LANGUAGE)
        language: Language,
    ): MovieDetailsDto
}
