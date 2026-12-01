package com.tersacore.movies.data.local

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.tersacore.movies.data.local.db.Favorite
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.local.mapper.syncState
import com.tersacore.movies.data.local.mapper.toDomain
import com.tersacore.movies.data.local.mapper.toDomainMovie
import com.tersacore.movies.data.local.mapper.toFavorite
import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.model.Movie
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * [FavoritesLocalDataSource] over SQLDelight. Removing a favorite that may already have reached the backend leaves a
 * tombstone (`pending_delete`) until the backend confirms; a favorite the backend never accepted is simply deleted.
 */
internal class SqlDelightFavoritesLocalDataSource(
    private val database: MoviesDatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : FavoritesLocalDataSource {
    private val queries get() = database.favoriteQueries

    override val favorites: Flow<List<FavoriteMovie>> =
        queries.selectVisible().asFlow().mapToList(ioDispatcher)
            .map { rows -> rows.map { it.toDomain() } }
            .distinctUntilChanged()
            .catch { throw DataException(DataError.Storage, it) }

    override val favoriteIds: Flow<Set<Int>> =
        queries.selectVisibleIds().asFlow().mapToList(ioDispatcher)
            .map { ids -> ids.map(Long::toInt).toSet() }
            .distinctUntilChanged()
            .catch { throw DataException(DataError.Storage, it) }

    override suspend fun favorite(id: Int): Movie? = safeStorageCall(ioDispatcher) {
        // Even a tombstone's snapshot is a valid picture of the movie.
        row(id)?.toDomainMovie()
    }

    override suspend fun isFavorite(movieId: Int): Boolean = safeStorageCall(ioDispatcher) {
        row(movieId)?.let { it.syncState != SyncState.PENDING_DELETE } ?: false
    }

    override suspend fun add(movie: Movie, now: Long) = safeStorageCall(ioDispatcher) {
        database.transaction {
            val existing = row(movie.id)
            val (state, addedAt) = when (existing?.syncState) {
                // The backend still has it; cancelling the pending delete is enough. It's a fresh add for the user.
                SyncState.PENDING_DELETE -> SyncState.SYNCED to now

                SyncState.SYNCED, SyncState.PENDING_ADD, SyncState.LOCAL_ONLY -> existing.syncState to existing.added_at

                null -> SyncState.PENDING_ADD to now
            }
            queries.upsert(movie.toFavorite(addedAtEpochMillis = addedAt, syncState = state))
        }
    }

    override suspend fun remove(movieId: Int) = safeStorageCall(ioDispatcher) {
        database.transaction {
            val existing = row(movieId) ?: return@transaction
            when (existing.syncState) {
                // The backend never accepted it, so there is nothing to undo remotely.
                SyncState.LOCAL_ONLY -> queries.delete(existing.movie_id)

                // A pending add may already have reached the backend (in flight, or the response was lost), so even
                // it needs a tombstone; deleting a favorite the backend doesn't have counts as success.
                SyncState.PENDING_ADD, SyncState.SYNCED, SyncState.PENDING_DELETE ->
                    queries.updateSyncState(SyncState.PENDING_DELETE.dbValue, existing.movie_id)
            }
        }
    }

    override suspend fun pendingChanges(): List<PendingFavoriteChange> = safeStorageCall(ioDispatcher) {
        queries.selectPending().executeAsList().map { PendingFavoriteChange(it.movie_id.toInt(), it.syncState) }
    }

    override suspend fun resolvePendingAdd(movieId: Int, outcome: SyncState) = safeStorageCall(ioDispatcher) {
        database.transaction {
            if (row(movieId)?.syncState == SyncState.PENDING_ADD) {
                queries.updateSyncState(outcome.dbValue, movieId.toLong())
            }
        }
    }

    override suspend fun resolvePendingDelete(movieId: Int) = safeStorageCall(ioDispatcher) {
        database.transaction {
            if (row(movieId)?.syncState == SyncState.PENDING_DELETE) queries.delete(movieId.toLong())
        }
    }

    override suspend fun mergeRemote(remoteIds: Set<Int>, adoptable: List<FavoriteMovie>) =
        safeStorageCall(ioDispatcher) {
            database.transaction {
                val local = queries.selectAll().executeAsList().associateBy { it.movie_id.toInt() }
                adoptable.filter { it.movie.id !in local }.forEach { favorite ->
                    queries.upsert(favorite.movie.toFavorite(favorite.addedAtEpochMillis, SyncState.SYNCED))
                }
                local.values.forEach { row ->
                    val isRemote = row.movie_id.toInt() in remoteIds
                    when (row.syncState) {
                        SyncState.SYNCED -> if (!isRemote) {
                            queries.updateSyncState(SyncState.PENDING_ADD.dbValue, row.movie_id)
                        }

                        SyncState.LOCAL_ONLY -> if (isRemote) {
                            queries.updateSyncState(SyncState.SYNCED.dbValue, row.movie_id)
                        }

                        // Pending changes are pushed before and after every merge.
                        SyncState.PENDING_ADD, SyncState.PENDING_DELETE -> Unit
                    }
                }
            }
        }

    override suspend fun requeueRejected() = safeStorageCall(ioDispatcher) {
        queries.requeueLocalOnly()
        Unit
    }

    private fun row(movieId: Int): Favorite? = queries.selectById(movieId.toLong()).executeAsOneOrNull()
}
