package com.tersacore.movies.favorites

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
