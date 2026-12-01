package com.tersacore.movies.favorites

import com.tersacore.movies.common.OpenApiConfig
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.headers.Header
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.Positive
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import java.util.UUID

private const val USER_ID_DESCRIPTION = "Anonymous user id (a UUID the app creates on first launch)."
private const val USER_ID_EXAMPLE = "3f0c2a8e-6a4e-4f7b-9a59-0c1d2e3f4a5b"

/** HTTP contract and documentation of a user's favorites. Implemented by [FavoriteController]. */
@Tag(name = OpenApiConfig.FAVORITES_TAG)
@RequestMapping("/api/v1/users/{userId}/favorites")
interface FavoriteApi {

    @Operation(summary = "List favorites", description = "Returns the user's favorites, newest first. Unknown users have none.")
    @ApiResponse(responseCode = "200", description = "The user's favorites.")
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @GetMapping
    fun listFavorites(
        @Parameter(description = USER_ID_DESCRIPTION, example = USER_ID_EXAMPLE)
        @PathVariable
        userId: UUID,
    ): List<FavoriteDto>

    @Operation(
        summary = "Add a favorite",
        description = "Adds a movie to the user's favorites, storing a snapshot of its title, poster, release date and " +
            "rating. Adding a movie twice is answered with 409, which clients can treat as success.",
    )
    @ApiResponse(
        responseCode = "201",
        description = "The movie was added.",
        headers = [
            Header(
                name = "Location",
                description = "Path of the new favorite.",
                schema = Schema(type = "string", format = "uri-reference"),
            ),
        ],
    )
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "404", ref = OpenApiConfig.MOVIE_NOT_FOUND)
    @ApiResponse(responseCode = "409", ref = OpenApiConfig.FAVORITE_CONFLICT)
    @ApiResponse(responseCode = "502", ref = OpenApiConfig.BAD_GATEWAY)
    @ApiResponse(responseCode = "504", ref = OpenApiConfig.GATEWAY_TIMEOUT)
    @PostMapping
    fun addFavorite(
        @Parameter(description = USER_ID_DESCRIPTION, example = USER_ID_EXAMPLE)
        @PathVariable
        userId: UUID,
        @Valid
        @RequestBody
        request: AddFavoriteRequest,
    ): ResponseEntity<FavoriteDto>

    @Operation(
        summary = "Remove a favorite",
        description = "Removes a movie from the user's favorites. Removing a movie that isn't a favorite is answered with 404.",
    )
    @ApiResponse(responseCode = "204", description = "The movie was removed.")
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "404", ref = OpenApiConfig.FAVORITE_NOT_FOUND)
    @DeleteMapping("/{movieId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun removeFavorite(
        @Parameter(description = USER_ID_DESCRIPTION, example = USER_ID_EXAMPLE)
        @PathVariable
        userId: UUID,
        @Parameter(description = "TMDB movie id.", example = "550")
        @PathVariable
        @Positive
        movieId: Int,
    )
}
