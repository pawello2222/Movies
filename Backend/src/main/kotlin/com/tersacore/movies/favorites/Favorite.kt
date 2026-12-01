package com.tersacore.movies.favorites

import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import org.springframework.data.annotation.Id
import org.springframework.data.relational.core.mapping.Table

/**
 * A movie in a user's favorites, with a snapshot of the movie taken when it was added,
 * so listing favorites needs no TMDB calls.
 */
@Table("favorite")
data class Favorite(
    @Id
    val id: FavoriteId,
    val title: String,
    val overview: String,
    val posterPath: String?,
    val backdropPath: String?,
    val releaseDate: LocalDate?,
    val voteAverage: Double,
    val voteCount: Int,
    val createdAt: Instant,
)

/** Composite key, mapped to the `(user_id, movie_id)` primary key. */
data class FavoriteId(val userId: UUID, val movieId: Int)
