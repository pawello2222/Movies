package com.tersacore.movies.data.sync

import com.tersacore.movies.data.local.SyncState
import com.tersacore.movies.data.local.UserIdStore
import com.tersacore.movies.data.local.db.Favorite
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.local.storageCall
import com.tersacore.movies.data.local.syncState
import com.tersacore.movies.data.local.toDomain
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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps the backend's copy of favorites in step with the local, authoritative copy.
 *
 * Push: pending adds and deletes are sent (the backend's 409/404 count as success) and resolved locally.
 * Pull: backend favorites unknown locally are adopted; synced local rows missing remotely are re-queued, which
 * repairs a reset backend database. Infrastructure failures stop the pass, leave work pending and open the circuit;
 * a retry is scheduled for when the cool-down ends. Permanent rejections (4xx) never block the queue.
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

    // Conflated, so a request made before `start` (or during a pass) is kept rather than dropped.
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private var isStarted = false

    /** Asks for a sync soon; bursts of requests are coalesced. */
    fun requestSync() {
        requests.trySend(Unit)
    }

    /**
     * Syncs now, after local changes (debounced), when connectivity returns, and when a backend cool-down ends.
     * Idempotent: later calls are ignored.
     */
    @OptIn(FlowPreview::class)
    fun start(scope: CoroutineScope) {
        if (isStarted) return
        isStarted = true
        requests.receiveAsFlow()
            .debounce(DEBOUNCE_MILLIS)
            .onEach { syncNow() }
            .launchIn(scope)
        connectivity.isOnline.drop(1).filter { it }
            .onEach {
                // The outage may have been ours rather than the backend's; probe it again straight away.
                health.resetCooldown()
                requestSync()
            }
            .launchIn(scope)
        scope.launch {
            health.cooldownEndsAt.filterNotNull().collectLatest { endsAt ->
                delay((endsAt - clock.nowEpochMillis()).coerceAtLeast(0))
                requestSync()
            }
        }
        requestSync()
    }

    /** Runs one push-pull-push pass. Returns `false` when it was skipped or stopped early on a failure. */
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
        val pending = storageCall(ioDispatcher) { database.favoriteQueries.selectPending().executeAsList() }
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
            // A request the backend rejects outright (unknown movie, invalid input) will never succeed.
            if (e.error.tripsCircuit) throw e
            SyncState.LOCAL_ONLY
        }
        storageCall(ioDispatcher) { resolvePendingAdd(movieId, outcome) }
    }

    private suspend fun pushDelete(userId: String, movieId: Long) {
        try {
            remote.remove(userId, movieId.toInt())
        } catch (e: DataException) {
            // Rejected outright: retrying can't help, and locally the favorite is already gone.
            if (e.error.tripsCircuit) throw e
        }
        storageCall(ioDispatcher) { deleteIfStillPendingDelete(movieId) }
    }

    private fun resolvePendingAdd(movieId: Long, outcome: SyncState) {
        database.transaction {
            val current = database.favoriteQueries.selectById(movieId).executeAsOneOrNull()
            if (current?.syncState == SyncState.PENDING_ADD) {
                database.favoriteQueries.updateSyncState(outcome.dbValue, movieId)
            }
        }
    }

    private fun deleteIfStillPendingDelete(movieId: Long) {
        database.transaction {
            val current = database.favoriteQueries.selectById(movieId).executeAsOneOrNull()
            if (current?.syncState == SyncState.PENDING_DELETE) database.favoriteQueries.delete(movieId)
        }
    }

    private suspend fun pull(userId: String) {
        val remoteFavorites = remote.favorites(userId)
        storageCall(ioDispatcher) { mergeRemote(remoteFavorites) }
    }

    private fun mergeRemote(remoteFavorites: List<RemoteFavorite>) {
        val remoteIds = remoteFavorites.map { it.movieId.toLong() }.toSet()
        database.transaction {
            val local = database.favoriteQueries.selectAll().executeAsList().associateBy(Favorite::movie_id)
            remoteFavorites.filter { it.movieId.toLong() !in local }.forEach { favorite ->
                val movie = favorite.toMovie(cached = cachedMovie(favorite.movieId.toLong()))
                val addedAt = favorite.addedAtEpochMillis ?: clock.nowEpochMillis()
                database.favoriteQueries.upsert(movie.toFavorite(addedAt, SyncState.SYNCED))
            }
            local.values
                .filter { it.syncState == SyncState.SYNCED && it.movie_id !in remoteIds }
                .forEach { database.favoriteQueries.updateSyncState(SyncState.PENDING_ADD.dbValue, it.movie_id) }
        }
    }

    private fun cachedMovie(id: Long): Movie? =
        database.cachedMovieQueries.selectById(id).executeAsOneOrNull()?.toDomain()

    private companion object {
        const val DEBOUNCE_MILLIS = 500L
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
