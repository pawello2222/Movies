package com.tersacore.movies.favorites

import com.tersacore.movies.common.OpenApiConfig
import com.tersacore.movies.movies.MovieFieldDocs
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.headers.Header
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.Positive
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus

private const val USER_ID_DESCRIPTION = "Anonymous user id (a UUID the app creates on first launch)."
private const val USER_ID_EXAMPLE = "3f0c2a8e-6a4e-4f7b-9a59-0c1d2e3f4a5b"

/** HTTP contract and documentation of a user's favorites. Implemented by [FavoriteController]. */
@Tag(name = OpenApiConfig.FAVORITES_TAG)
@RequestMapping("/api/v1/users/{userId}/favorites")
interface FavoriteApi {

    @Operation(
        summary = "List favorites",
        description = "Returns the user's favorites, newest first. Unknown users have none.",
    )
    @ApiResponse(responseCode = "200", description = "The user's favorites.")
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @GetMapping
    fun listFavorites(
        @Parameter(description = USER_ID_DESCRIPTION, example = USER_ID_EXAMPLE)
        @PathVariable
        userId: UUID,
    ): List<FavoriteDto>

    @Operation(
        summary = "Get a favorite",
        description = "Returns one of the user's favorites. This is where the `Location` of a new favorite points.",
    )
    @ApiResponse(responseCode = "200", description = "The favorite.")
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "404", ref = OpenApiConfig.FAVORITE_NOT_FOUND)
    @GetMapping("/{movieId}")
    fun getFavorite(
        @Parameter(description = USER_ID_DESCRIPTION, example = USER_ID_EXAMPLE)
        @PathVariable
        userId: UUID,
        @Parameter(description = MovieFieldDocs.MOVIE_ID, example = MovieFieldDocs.MOVIE_ID_EXAMPLE)
        @PathVariable
        @Positive
        movieId: Int,
    ): FavoriteDto

    @Operation(
        summary = "Add a favorite",
        description = "Adds a movie to the user's favorites, storing a snapshot of its title, overview, images, " +
            "release date and rating. Adding a movie twice is answered with 409, which clients can treat as success. " +
            "Adding doesn't depend on TMDB being up: when TMDB is unavailable the movie is still added, with " +
            "`snapshotPending: true`, and its details are filled in later. If TMDB then doesn't know the movie, " +
            "the favorite is removed.",
    )
    @ApiResponse(
        responseCode = "201",
        description = "The movie was added.",
        headers = [
            Header(
                name = "Location",
                description = "URL of the new favorite.",
                schema = Schema(type = "string", format = "uri"),
            ),
        ],
    )
    @ApiResponse(responseCode = "400", ref = OpenApiConfig.BAD_REQUEST)
    @ApiResponse(responseCode = "404", ref = OpenApiConfig.MOVIE_NOT_FOUND)
    @ApiResponse(responseCode = "409", ref = OpenApiConfig.FAVORITE_CONFLICT)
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
        description = "Removes a movie from the user's favorites. " +
            "Removing a movie that isn't a favorite is answered with 404.",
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
        @Parameter(description = MovieFieldDocs.MOVIE_ID, example = MovieFieldDocs.MOVIE_ID_EXAMPLE)
        @PathVariable
        @Positive
        movieId: Int,
    )
}
