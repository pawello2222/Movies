package com.tersacore.movies.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.tersacore.movies.data.local.SyncState
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.local.storageCall
import com.tersacore.movies.data.local.syncState
import com.tersacore.movies.data.local.toDomain
import com.tersacore.movies.data.local.toFavorite
import com.tersacore.movies.domain.model.DataError
import com.tersacore.movies.domain.model.DataException
import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.repository.FavoritesRepository
import com.tersacore.movies.platform.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Favorites persisted in SQLDelight. Every write lands locally first, marked pending; [onLocalChange] asks the syncer
 * to push it. Removals become tombstones until the backend confirms them. Writes are non-cancellable: once the user
 * taps the heart, closing the screen can't lose the change.
 */
internal class LocalFirstFavoritesRepository(
    private val database: MoviesDatabase,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
    private val onLocalChange: () -> Unit,
) : FavoritesRepository {

    override val favorites: Flow<List<FavoriteMovie>> =
        database.favoriteQueries.selectVisible().asFlow().mapToList(ioDispatcher)
            .map { rows -> rows.map { it.toDomain() } }
            .distinctUntilChanged()
            .catch { throw DataException(DataError.Storage, it) }

    override val favoriteIds: Flow<Set<Int>> =
        database.favoriteQueries.selectVisibleIds().asFlow().mapToList(ioDispatcher)
            .map { ids -> ids.map(Long::toInt).toSet() }
            .distinctUntilChanged()
            .catch { throw DataException(DataError.Storage, it) }

    override suspend fun remove(movieId: Int) {
        write { removeLocally(movieId) }
    }

    override suspend fun toggle(movie: Movie): Boolean = write {
        val existing = database.favoriteQueries.selectById(movie.id.toLong()).executeAsOneOrNull()
        if (existing == null || existing.syncState == SyncState.PENDING_DELETE) {
            addLocally(movie)
            true
        } else {
            removeLocally(movie.id)
            false
        }
    }

    private suspend fun <T> write(block: () -> T): T = withContext(NonCancellable) {
        storageCall(ioDispatcher) { database.transactionWithResult { block() } }.also { onLocalChange() }
    }

    private fun addLocally(movie: Movie) {
        val existing = database.favoriteQueries.selectById(movie.id.toLong()).executeAsOneOrNull()
        val (state, addedAt) = when (existing?.syncState) {
            // The backend still has it; cancelling the pending delete is enough. It's a fresh add for the user.
            SyncState.PENDING_DELETE -> SyncState.SYNCED to clock.nowEpochMillis()

            SyncState.SYNCED -> SyncState.SYNCED to existing.added_at

            SyncState.PENDING_ADD, SyncState.LOCAL_ONLY -> existing.syncState to existing.added_at

            null -> SyncState.PENDING_ADD to clock.nowEpochMillis()
        }
        database.favoriteQueries.upsert(movie.toFavorite(addedAtEpochMillis = addedAt, syncState = state))
    }

    private fun removeLocally(movieId: Int) {
        val existing = database.favoriteQueries.selectById(movieId.toLong()).executeAsOneOrNull() ?: return
        when (existing.syncState) {
            // The backend never accepted it, so there is nothing to undo remotely.
            SyncState.LOCAL_ONLY -> database.favoriteQueries.delete(movieId.toLong())

            // A pending add may already have reached the backend (in flight, or the response was lost), so even it
            // needs a tombstone; deleting a favorite the backend doesn't have counts as success.
            SyncState.PENDING_ADD, SyncState.SYNCED, SyncState.PENDING_DELETE ->
                database.favoriteQueries.updateSyncState(SyncState.PENDING_DELETE.dbValue, movieId.toLong())
        }
    }
}
