package com.tersacore.movies.favorites

import java.time.LocalDate
import java.util.UUID
import org.springframework.data.jdbc.core.JdbcAggregateOperations
import org.springframework.data.jdbc.repository.query.Modifying
import org.springframework.data.jdbc.repository.query.Query
import org.springframework.data.repository.Repository

interface FavoriteRepository :
    Repository<Favorite, FavoriteId>,
    FavoriteInserts {

    fun existsById(id: FavoriteId): Boolean

    fun findById(id: FavoriteId): Favorite?

    @Query("SELECT * FROM favorite WHERE user_id = :userId ORDER BY created_at DESC, movie_id DESC")
    fun findAllByUserIdNewestFirst(userId: UUID): List<Favorite>

    @Modifying
    @Query("DELETE FROM favorite WHERE user_id = :userId AND movie_id = :movieId")
    fun deleteByUserIdAndMovieId(userId: UUID, movieId: Int): Boolean

    /** Movies that some favorites still need a snapshot of, those waiting longest first. */
    @Query(
        "SELECT movie_id FROM favorite WHERE title IS NULL GROUP BY movie_id ORDER BY MIN(created_at), movie_id " +
            "LIMIT :limit",
    )
    fun findMovieIdsWithPendingSnapshot(limit: Int): List<Int>

    /** Fills in the snapshot of every favorite of [movieId] that is still pending. Returns how many were filled. */
    @Modifying
    @Query(
        """
        UPDATE favorite
        SET title = :title, overview = :overview, poster_path = :posterPath, backdrop_path = :backdropPath,
            release_date = :releaseDate, vote_average = :voteAverage, vote_count = :voteCount
        WHERE movie_id = :movieId AND title IS NULL
        """,
    )
    fun fillPendingSnapshots(
        movieId: Int,
        title: String,
        overview: String,
        posterPath: String?,
        backdropPath: String?,
        releaseDate: LocalDate?,
        voteAverage: Double,
        voteCount: Int,
    ): Int

    /** Deletes the favorites of [movieId] still waiting for a snapshot. Returns how many were deleted. */
    @Modifying
    @Query("DELETE FROM favorite WHERE movie_id = :movieId AND title IS NULL")
    fun deletePendingSnapshots(movieId: Int): Int
}

/**
 * Explicit inserts. The id of a [Favorite] is assigned by the caller, so `save` would treat every
 * favorite as existing and issue an UPDATE.
 */
interface FavoriteInserts {
    fun insert(favorite: Favorite): Favorite
}

class FavoriteInsertsImpl(private val aggregates: JdbcAggregateOperations) : FavoriteInserts {
    override fun insert(favorite: Favorite): Favorite = aggregates.insert(favorite)
}
