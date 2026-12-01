package com.tersacore.movies.data.local

import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.model.Movie
import kotlinx.coroutines.flow.Flow

/** A favorite waiting to be pushed to the backend. */
internal data class PendingFavoriteChange(val movieId: Int, val state: SyncState)

/**
 * On-device favorites, the source of truth. Each write is atomic and records how it must be synced
 * ([SyncState]). Failures surface as [com.tersacore.movies.domain.error.DataException].
 */
internal interface FavoritesLocalDataSource {
    /** Visible favorites (tombstones excluded), newest first. */
    val favorites: Flow<List<FavoriteMovie>>

    val favoriteIds: Flow<Set<Int>>

    suspend fun favorite(id: Int): Movie?

    suspend fun isFavorite(movieId: Int): Boolean

    /** Makes [movie] a favorite (a no-op for an existing one, apart from refreshing its snapshot). */
    suspend fun add(movie: Movie, now: Long)

    suspend fun remove(movieId: Int)

    suspend fun pendingChanges(): List<PendingFavoriteChange>

    /** Records the backend's answer to a pending add, unless the user changed it meanwhile. */
    suspend fun resolvePendingAdd(movieId: Int, outcome: SyncState)

    /** Drops a tombstone once the backend confirmed the delete, unless the user re-added it meanwhile. */
    suspend fun resolvePendingDelete(movieId: Int)

    /**
     * Merges the backend's list, given as all ids it holds ([remoteIds]) and the favorites among them that can be
     * adopted with a complete snapshot ([adoptable]):
     * - adopts adoptable favorites this device doesn't know; a local row of any state, tombstones included, always
     *   wins, so a pending delete is never undone and a local snapshot is never overwritten;
     * - re-queues synced favorites the backend lost (e.g. its database was reset);
     * - marks rejected favorites that the backend does hold after all as synced.
     */
    suspend fun mergeRemote(remoteIds: Set<Int>, adoptable: List<FavoriteMovie>)

    /** Queues every favorite the backend rejected for another attempt. */
    suspend fun requeueRejected()
}
