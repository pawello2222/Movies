package com.tersacore.movies.favorites

import com.tersacore.movies.common.ImageUrlResolver
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.util.UriComponentsBuilder
import java.util.UUID

@RestController
class FavoriteController(
    private val favoriteService: FavoriteService,
    private val imageUrls: ImageUrlResolver,
) : FavoriteApi {

    override fun listFavorites(userId: UUID): List<FavoriteDto> =
        favoriteService.favorites(userId).map { it.toDto() }

    override fun addFavorite(userId: UUID, request: AddFavoriteRequest): ResponseEntity<FavoriteDto> {
        val favorite = favoriteService.add(userId, request.movieId)
        val location = UriComponentsBuilder.fromPath("/api/v1/users/{userId}/favorites/{movieId}")
            .buildAndExpand(userId, favorite.id.movieId)
            .toUri()
        return ResponseEntity.created(location).body(favorite.toDto())
    }

    override fun removeFavorite(userId: UUID, movieId: Int) {
        favoriteService.remove(userId, movieId)
    }

    private fun Favorite.toDto(): FavoriteDto =
        FavoriteDto(
            movieId = id.movieId,
            title = title,
            posterUrl = imageUrls.posterUrl(posterPath),
            releaseDate = releaseDate,
            voteAverage = voteAverage,
            addedAt = createdAt,
        )
}
