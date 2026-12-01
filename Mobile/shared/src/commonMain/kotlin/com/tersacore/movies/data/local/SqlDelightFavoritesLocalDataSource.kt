package com.tersacore.movies.data.local

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.tersacore.movies.data.local.db.Favorite
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.local.mapper.syncState
import com.tersacore.movies.data.local.mapper.toDomain
import com.tersacore.movies.data.local.mapper.toDomainMovie
import com.tersacore.movies.data.local.mapper.toFavorite
import com.tersacore.movies.data.remote.RemoteFavorite
import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.ReleaseDate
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
        queries.selectById(id.toLong()).executeAsOneOrNull()?.toDomainMovie()
    }

    override suspend fun toggle(movie: Movie, now: Long): Boolean = safeStorageCall(ioDispatcher) {
        database.transactionWithResult {
            val existing = row(movie.id)
            if (existing == null || existing.syncState == SyncState.PENDING_DELETE) {
                add(movie, existing, now)
                true
            } else {
                remove(existing)
                false
            }
        }
    }

    override suspend fun remove(movieId: Int) = safeStorageCall(ioDispatcher) {
        database.transaction { row(movieId)?.let(::remove) }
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

    override suspend fun mergeRemote(remote: List<RemoteFavorite>, now: Long) = safeStorageCall(ioDispatcher) {
        val remoteIds = remote.map { it.movieId.toLong() }.toSet()
        database.transaction {
            val local = queries.selectAll().executeAsList().associateBy(Favorite::movie_id)
            remote.filter { it.movieId.toLong() !in local }.forEach { favorite ->
                val cached = database.cachedMovieQueries.selectById(favorite.movieId.toLong()).executeAsOneOrNull()
                val movie = favorite.toMovie(cached = cached?.toDomain())
                queries.upsert(movie.toFavorite(favorite.addedAtEpochMillis ?: now, SyncState.SYNCED))
            }
            local.values
                .filter { it.syncState == SyncState.SYNCED && it.movie_id !in remoteIds }
                .forEach { queries.updateSyncState(SyncState.PENDING_ADD.dbValue, it.movie_id) }
        }
    }

    private fun row(movieId: Int): Favorite? = queries.selectById(movieId.toLong()).executeAsOneOrNull()

    private fun add(movie: Movie, existing: Favorite?, now: Long) {
        val (state, addedAt) = when (existing?.syncState) {
            // The backend still has it; cancelling the pending delete is enough. It's a fresh add for the user.
            SyncState.PENDING_DELETE -> SyncState.SYNCED to now

            SyncState.SYNCED, SyncState.PENDING_ADD, SyncState.LOCAL_ONLY -> existing.syncState to existing.added_at

            null -> SyncState.PENDING_ADD to now
        }
        queries.upsert(movie.toFavorite(addedAtEpochMillis = addedAt, syncState = state))
    }

    private fun remove(existing: Favorite) {
        when (existing.syncState) {
            // The backend never accepted it, so there is nothing to undo remotely.
            SyncState.LOCAL_ONLY -> queries.delete(existing.movie_id)

            // A pending add may already have reached the backend (in flight, or the response was lost), so even it
            // needs a tombstone; deleting a favorite the backend doesn't have counts as success.
            SyncState.PENDING_ADD, SyncState.SYNCED, SyncState.PENDING_DELETE ->
                queries.updateSyncState(SyncState.PENDING_DELETE.dbValue, existing.movie_id)
        }
    }
}

/** The backend's snapshot, with gaps (older rows, missing images) filled from the local catalog cache. */
private fun RemoteFavorite.toMovie(cached: Movie?): Movie = Movie(
    id = movieId,
    title = title,
    overview = overview.ifEmpty { cached?.overview.orEmpty() },
    releaseDate = ReleaseDate.parse(releaseDate) ?: cached?.releaseDate,
    voteAverage = voteAverage,
    voteCount = if (voteCount > 0) voteCount else cached?.voteCount ?: 0,
    posterUrl = posterUrl ?: cached?.posterUrl,
    backdropUrl = backdropUrl ?: cached?.backdropUrl,
)
