package com.tersacore.movies.data.sync

import com.tersacore.movies.data.local.FavoritesLocalDataSource
import com.tersacore.movies.data.local.InstallationIdLocalDataSource
import com.tersacore.movies.data.local.SyncState
import com.tersacore.movies.data.remote.BackendCircuitBreaker
import com.tersacore.movies.data.remote.FavoritesRemoteDataSource
import com.tersacore.movies.data.remote.tripsCircuit
import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.platform.Clock
import com.tersacore.movies.platform.ConnectivityMonitor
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
internal class FavoritesSynchronizer(
    private val remote: FavoritesRemoteDataSource,
    private val local: FavoritesLocalDataSource,
    private val installationId: InstallationIdLocalDataSource,
    private val connectivity: ConnectivityMonitor,
    private val circuitBreaker: BackendCircuitBreaker,
    private val clock: Clock,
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
                circuitBreaker.resetCooldown()
                requestSync()
            }
            .launchIn(scope)
        scope.launch {
            circuitBreaker.cooldownEndsAt.filterNotNull().collectLatest { endsAt ->
                delay((endsAt - clock.nowEpochMillis()).coerceAtLeast(0))
                requestSync()
            }
        }
        requestSync()
    }

    /** Runs one push-pull-push pass. Returns `false` when it was skipped or stopped early on a failure. */
    suspend fun syncNow(): Boolean = mutex.withLock {
        if (!connectivity.isOnline.value || !circuitBreaker.shouldTryBackend()) return@withLock false
        try {
            val userId = installationId.userId()
            push(userId)
            local.mergeRemote(remote.favorites(userId), now = clock.nowEpochMillis())
            push(userId)
            circuitBreaker.recordSuccess()
            true
        } catch (e: DataException) {
            if (e.error.tripsCircuit) circuitBreaker.recordFailure()
            false
        }
    }

    private suspend fun push(userId: String) {
        for (change in local.pendingChanges()) {
            when (change.state) {
                SyncState.PENDING_ADD -> pushAdd(userId, change.movieId)
                SyncState.PENDING_DELETE -> pushDelete(userId, change.movieId)
                SyncState.SYNCED, SyncState.LOCAL_ONLY -> Unit
            }
        }
    }

    private suspend fun pushAdd(userId: String, movieId: Int) {
        val outcome = try {
            remote.add(userId, movieId)
            SyncState.SYNCED
        } catch (e: DataException) {
            // A request the backend rejects outright (unknown movie, invalid input) will never succeed.
            if (e.error.tripsCircuit) throw e
            SyncState.LOCAL_ONLY
        }
        local.resolvePendingAdd(movieId, outcome)
    }

    private suspend fun pushDelete(userId: String, movieId: Int) {
        try {
            remote.remove(userId, movieId)
        } catch (e: DataException) {
            // Rejected outright: retrying can't help, and locally the favorite is already gone.
            if (e.error.tripsCircuit) throw e
        }
        local.resolvePendingDelete(movieId)
    }

    private companion object {
        const val DEBOUNCE_MILLIS = 500L
    }
}
