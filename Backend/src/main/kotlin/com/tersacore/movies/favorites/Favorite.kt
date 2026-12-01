package com.tersacore.movies.favorites

import com.tersacore.movies.movies.MovieSummary
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import org.springframework.data.annotation.Id
import org.springframework.data.relational.core.mapping.Embedded
import org.springframework.data.relational.core.mapping.Table

/**
 * A movie in a user's favorites, with a [snapshot] of the movie, so listing favorites needs no TMDB calls.
 *
 * [snapshot] is `null` while it is pending: the favorite was added while TMDB was unavailable, and
 * [FavoriteSnapshotFiller] fills it in once TMDB answers again.
 */
@Table("favorite")
data class Favorite(
    @Id
    val id: FavoriteId,
    @Embedded.Nullable
    val snapshot: MovieSnapshot?,
    val createdAt: Instant,
)

/** Composite key, mapped to the `(user_id, movie_id)` primary key. */
data class FavoriteId(val userId: UUID, val movieId: Int)

/** The movie as TMDB described it when the snapshot was taken. */
data class MovieSnapshot(
    val title: String,
    val overview: String,
    val posterPath: String?,
    val backdropPath: String?,
    val releaseDate: LocalDate?,
    val voteAverage: Double,
    val voteCount: Int,
) {
    companion object {
        fun of(movie: MovieSummary) = MovieSnapshot(
            title = movie.title,
            overview = movie.overview,
            posterPath = movie.posterPath,
            backdropPath = movie.backdropPath,
            releaseDate = movie.releaseDate,
            voteAverage = movie.voteAverage,
            voteCount = movie.voteCount,
        )
    }
}
