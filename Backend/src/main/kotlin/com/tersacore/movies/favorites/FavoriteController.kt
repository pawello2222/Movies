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

    /**
     * A pending snapshot renders as an empty title and overview, no images or date and no votes, flagged by
     * `snapshotPending`, so the DTO keeps its non-null fields.
     */
    private fun Favorite.toDto(): FavoriteDto = FavoriteDto(
        movieId = id.movieId,
        title = snapshot?.title.orEmpty(),
        overview = snapshot?.overview.orEmpty(),
        posterUrl = imageUrls.posterUrl(snapshot?.posterPath),
        backdropUrl = imageUrls.backdropUrl(snapshot?.backdropPath),
        releaseDate = snapshot?.releaseDate,
        voteAverage = snapshot?.voteAverage ?: 0.0,
        voteCount = snapshot?.voteCount ?: 0,
        snapshotPending = snapshot == null,
        addedAt = createdAt,
    )
}
