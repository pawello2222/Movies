package com.tersacore.movies.favorites

import com.tersacore.movies.movies.tmdb.ImageUrlResolver
import java.util.UUID
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.servlet.support.ServletUriComponentsBuilder

@RestController
class FavoriteController(private val favoriteService: FavoriteService, private val imageUrls: ImageUrlResolver) :
    FavoriteApi {

    override fun listFavorites(userId: UUID): List<FavoriteDto> = favoriteService.favorites(userId).map { it.toDto() }

    override fun getFavorite(userId: UUID, movieId: Int): FavoriteDto =
        favoriteService.favorite(userId, movieId).toDto()

    override fun addFavorite(userId: UUID, request: AddFavoriteRequest): ResponseEntity<FavoriteDto> {
        val favorite = favoriteService.add(userId, request.validMovieId)
        // The new favorite lives below the collection that was posted to.
        val location = ServletUriComponentsBuilder.fromCurrentRequestUri()
            .path("/{movieId}")
            .buildAndExpand(favorite.id.movieId)
            .toUri()
        return ResponseEntity.created(location).body(favorite.toDto())
    }

    override fun removeFavorite(userId: UUID, movieId: Int) {
        favoriteService.remove(userId, movieId)
    }

    private fun Favorite.toDto(): FavoriteDto = FavoriteDto(
        movieId = id.movieId,
        title = title,
        overview = overview,
        posterUrl = imageUrls.posterUrl(posterPath),
        backdropUrl = imageUrls.backdropUrl(backdropPath),
        releaseDate = releaseDate,
        voteAverage = voteAverage,
        voteCount = voteCount,
        addedAt = createdAt,
    )
}
