package com.tersacore.movies.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.tersacore.movies.data.local.SyncState
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.local.syncState
import com.tersacore.movies.data.local.toDomain
import com.tersacore.movies.data.local.toFavorite
import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.repository.FavoritesRepository
import com.tersacore.movies.platform.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Favorites persisted in SQLDelight. Every write lands locally first and is marked pending; [onLocalChange] asks the
 * syncer to push it to the backend when possible. Removals of synced rows become tombstones until confirmed.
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

    override val favoriteIds: Flow<Set<Int>> =
        database.favoriteQueries.selectVisibleIds().asFlow().mapToList(ioDispatcher)
            .map { ids -> ids.map(Long::toInt).toSet() }
            .distinctUntilChanged()

    override suspend fun add(movie: Movie) {
        withContext(ioDispatcher) { addLocally(movie) }
        onLocalChange()
    }

    override suspend fun remove(movieId: Int) {
        withContext(ioDispatcher) { removeLocally(movieId) }
        onLocalChange()
    }

    override suspend fun toggle(movie: Movie): Boolean {
        val isFavorite = withContext(ioDispatcher) {
            database.transactionWithResult {
                val existing = database.favoriteQueries.selectById(movie.id.toLong()).executeAsOneOrNull()
                if (existing == null || existing.syncState == SyncState.PENDING_DELETE) {
                    addLocally(movie)
                    true
                } else {
                    removeLocally(movie.id)
                    false
                }
            }
        }
        onLocalChange()
        return isFavorite
    }

    private fun addLocally(movie: Movie) {
        val existing = database.favoriteQueries.selectById(movie.id.toLong()).executeAsOneOrNull()
        val state = when (existing?.syncState) {
            // The backend still has it; cancelling the pending delete is enough.
            SyncState.PENDING_DELETE, SyncState.SYNCED -> SyncState.SYNCED
            SyncState.PENDING_ADD, SyncState.LOCAL_ONLY, null -> SyncState.PENDING_ADD
        }
        database.favoriteQueries.upsert(movie.toFavorite(addedAtEpochMillis = clock.nowEpochMillis(), syncState = state))
    }

    private fun removeLocally(movieId: Int) {
        val existing = database.favoriteQueries.selectById(movieId.toLong()).executeAsOneOrNull() ?: return
        when (existing.syncState) {
            // Never reached the backend: forget it entirely.
            SyncState.PENDING_ADD, SyncState.LOCAL_ONLY -> database.favoriteQueries.delete(movieId.toLong())
            SyncState.SYNCED, SyncState.PENDING_DELETE ->
                database.favoriteQueries.updateSyncState(SyncState.PENDING_DELETE.dbValue, movieId.toLong())
        }
    }
}
