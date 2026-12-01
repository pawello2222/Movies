package com.tersacore.movies.data.sync

import com.tersacore.movies.data.local.SyncState
import com.tersacore.movies.data.local.UserIdStore
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.local.syncState
import com.tersacore.movies.data.local.toFavorite
import com.tersacore.movies.data.remote.FavoritesRemoteDataSource
import com.tersacore.movies.data.remote.RemoteFavorite
import com.tersacore.movies.data.remote.SourceHealthTracker
import com.tersacore.movies.data.remote.tripsCircuit
import com.tersacore.movies.domain.model.DataException
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.ReleaseDate
import com.tersacore.movies.platform.Clock
import com.tersacore.movies.platform.ConnectivityMonitor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Keeps the backend's copy of favorites in step with the local, authoritative copy.
 *
 * Push: pending adds and deletes are sent (idempotent on the backend side) and marked synced on success.
 * Pull: backend favorites unknown locally are adopted; synced local rows missing remotely are re-queued, which
 * repairs a reset backend database. Infrastructure failures stop the pass and leave work pending for the next trigger.
 */
internal class FavoritesSyncer(
    private val remote: FavoritesRemoteDataSource,
    private val database: MoviesDatabase,
    private val userIdStore: UserIdStore,
    private val connectivity: ConnectivityMonitor,
    private val health: SourceHealthTracker,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
) {
    private val mutex = Mutex()
    private val requests = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Asks for a sync soon; bursts of requests are coalesced. */
    fun requestSync() {
        requests.tryEmit(Unit)
    }

    /** Syncs on start, after local changes (debounced), when connectivity returns, and when the backend recovers. */
    @OptIn(FlowPreview::class)
    fun start(scope: CoroutineScope) {
        val becameOnline = connectivity.isOnline.drop(1).filter { it }.map { }
        val backendRecovered = health.isBackendHealthy.drop(1).filter { it }.map { }
        merge(requests.debounce(DEBOUNCE_MILLIS), becameOnline, backendRecovered)
            .onEach { syncNow() }
            .launchIn(scope)
        requestSync()
    }

    /** Runs one push-then-pull pass. Returns `false` when it stopped early on a failure. */
    suspend fun syncNow(): Boolean = mutex.withLock {
        if (!connectivity.isOnline.value || !health.shouldTryBackend()) return@withLock false
        try {
            val userId = userIdStore.userId()
            push(userId)
            pull(userId)
            push(userId)
            health.recordSuccess()
            true
        } catch (e: DataException) {
            if (e.error.tripsCircuit) health.recordFailure()
            false
        }
    }

    private suspend fun push(userId: String) {
        val pending = withContext(ioDispatcher) { database.favoriteQueries.selectPending().executeAsList() }
        for (row in pending) {
            when (row.syncState) {
                SyncState.PENDING_ADD -> pushAdd(userId, row.movie_id)
                SyncState.PENDING_DELETE -> pushDelete(userId, row.movie_id)
                SyncState.SYNCED, SyncState.LOCAL_ONLY -> Unit
            }
        }
    }

    private suspend fun pushAdd(userId: String, movieId: Long) {
        val outcome = try {
            remote.add(userId, movieId.toInt())
            SyncState.SYNCED
        } catch (e: DataException) {
            // A movie the backend rejects outright will never succeed; keep it on device rather than retry forever.
            if (e.error.tripsCircuit) throw e
            SyncState.LOCAL_ONLY
        }
        withContext(ioDispatcher) { resolvePendingAdd(movieId, outcome) }
    }

    private suspend fun pushDelete(userId: String, movieId: Long) {
        try {
            remote.remove(userId, movieId.toInt())
        } catch (e: DataException) {
            if (e.error.tripsCircuit) throw e
        }
        withContext(ioDispatcher) { deleteIfStillPendingDelete(movieId) }
    }

    private fun deleteIfStillPendingDelete(movieId: Long) {
        database.transaction {
            val current = database.favoriteQueries.selectById(movieId).executeAsOneOrNull()
            if (current?.syncState == SyncState.PENDING_DELETE) database.favoriteQueries.delete(movieId)
        }
    }

    private fun resolvePendingAdd(movieId: Long, outcome: SyncState) {
        database.transaction {
            val current = database.favoriteQueries.selectById(movieId).executeAsOneOrNull()
            if (current?.syncState == SyncState.PENDING_ADD) {
                database.favoriteQueries.updateSyncState(outcome.dbValue, movieId)
            }
        }
    }

    private suspend fun pull(userId: String) {
        val remoteFavorites = remote.favorites(userId)
        withContext(ioDispatcher) { mergeRemote(remoteFavorites) }
    }

    private fun mergeRemote(remoteFavorites: List<RemoteFavorite>) {
        val remoteIds = remoteFavorites.map { it.movieId.toLong() }.toSet()
        database.transaction {
            val local = database.favoriteQueries.selectAll().executeAsList().associateBy { it.movie_id }
            remoteFavorites.filter { it.movieId.toLong() !in local }.forEach { favorite ->
                database.favoriteQueries.upsert(
                    favorite.toMovie().toFavorite(
                        addedAtEpochMillis = favorite.addedAtEpochMillis ?: clock.nowEpochMillis(),
                        syncState = SyncState.SYNCED,
                    ),
                )
            }
            local.values
                .filter { it.syncState == SyncState.SYNCED && it.movie_id !in remoteIds }
                .forEach { database.favoriteQueries.updateSyncState(SyncState.PENDING_ADD.dbValue, it.movie_id) }
        }
    }

    private companion object {
        const val DEBOUNCE_MILLIS = 500L
    }
}

private fun RemoteFavorite.toMovie(): Movie = Movie(
    id = movieId,
    title = title,
    overview = "",
    releaseDate = ReleaseDate.parse(releaseDate),
    voteAverage = voteAverage,
    voteCount = 0,
    posterUrl = posterUrl,
    backdropUrl = null,
)
