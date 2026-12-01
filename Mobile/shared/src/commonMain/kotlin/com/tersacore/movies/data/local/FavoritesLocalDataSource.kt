package com.tersacore.movies.data.local

import com.tersacore.movies.data.remote.RemoteFavorite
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

    /** Adds or removes [movie]; returns `true` when it is now a favorite. */
    suspend fun toggle(movie: Movie, now: Long): Boolean

    suspend fun remove(movieId: Int)

    suspend fun pendingChanges(): List<PendingFavoriteChange>

    /** Records the backend's answer to a pending add, unless the user changed it meanwhile. */
    suspend fun resolvePendingAdd(movieId: Int, outcome: SyncState)

    /** Drops a tombstone once the backend confirmed the delete, unless the user re-added it meanwhile. */
    suspend fun resolvePendingDelete(movieId: Int)

    /**
     * Merges the backend's list: adopts favorites unknown on this device and re-queues synced ones the backend lost.
     */
    suspend fun mergeRemote(remote: List<RemoteFavorite>, now: Long)
}
