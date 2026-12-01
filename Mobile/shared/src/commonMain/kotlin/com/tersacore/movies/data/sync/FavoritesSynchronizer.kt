package com.tersacore.movies.data.sync

import com.tersacore.movies.data.local.FavoritesLocalDataSource
import com.tersacore.movies.data.local.InstallationIdLocalDataSource
import com.tersacore.movies.data.local.MovieLocalDataSource
import com.tersacore.movies.data.local.SyncState
import com.tersacore.movies.data.remote.AddFavoriteOutcome
import com.tersacore.movies.data.remote.BackendCircuitBreaker
import com.tersacore.movies.data.remote.FavoritesRemoteDataSource
import com.tersacore.movies.data.remote.RemoteFavorite
import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.ReleaseDate
import com.tersacore.movies.domain.service.Clock
import com.tersacore.movies.domain.service.ConnectivityMonitor
import com.tersacore.movies.domain.service.ErrorReporter
import kotlinx.coroutines.CancellationException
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
 * Push: pending adds and deletes are sent and resolved locally, but only on a definitive answer: an add is synced on
 * 201/409 and rejected (kept on device only) on 400/404/422; a delete is done on 204/404, and its tombstone stays until
 * then. Pull: backend favorites unknown locally are adopted; synced local rows missing remotely are re-queued, which
 * repairs a reset backend database.
 *
 * Any other failure stops the pass and leaves all work pending. Outages (network, timeouts, 5xx) also open the circuit,
 * and a retry is scheduled for when the cool-down ends. Answers like 401, 403 or 429 prove the backend is up, so they
 * don't open the circuit; the next trigger (a local change, reconnecting, app start, "Check Again") retries.
 *
 * Rejected favorites are re-queued once after each app start and backend recovery, never on every pass.
 */
internal class FavoritesSynchronizer(
    private val remote: FavoritesRemoteDataSource,
    private val local: FavoritesLocalDataSource,
    private val catalog: MovieLocalDataSource,
    private val installationId: InstallationIdLocalDataSource,
    private val connectivity: ConnectivityMonitor,
    private val circuitBreaker: BackendCircuitBreaker,
    private val clock: Clock,
    private val errorReporter: ErrorReporter,
) {
    private val mutex = Mutex()

    // Conflated, so a request made before `start` (or during a pass) is kept rather than dropped.
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private var isStarted = false

    // Guarded by `mutex`, except for the plain set in `onBackendRecovered` (a stale read only delays the retry a pass).
    private var shouldRetryRejected = false

    /** Asks for a sync soon; bursts of requests are coalesced. */
    fun requestSync() {
        requests.trySend(Unit)
    }

    /** The backend answered again after an outage: retry everything, including what it rejected meanwhile. */
    fun onBackendRecovered() {
        shouldRetryRejected = true
        requestSync()
    }

    /**
     * Syncs now (retrying rejected favorites once), after local changes (debounced), when connectivity returns, and
     * when a backend cool-down ends. Idempotent: later calls are ignored.
     */
    @OptIn(FlowPreview::class)
    fun start(scope: CoroutineScope) {
        if (isStarted) return
        isStarted = true
        shouldRetryRejected = true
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

    /**
     * Runs one push-pull-push pass. Returns `false` when it was skipped or stopped early on a failure (which is
     * reported). Never throws, except to propagate cancellation.
     */
    suspend fun syncNow(): Boolean = mutex.withLock {
        if (!connectivity.isOnline.value || !circuitBreaker.shouldTryBackend()) return@withLock false
        try {
            if (shouldRetryRejected) {
                local.requeueRejected()
                shouldRetryRejected = false
            }
            val userId = installationId.userId()
            push(userId)
            pull(userId)
            push(userId)
            if (circuitBreaker.recordSuccess()) shouldRetryRejected = true
            true
        } catch (e: CancellationException) {
            // A cancelled pass says nothing about the backend; don't keep others waiting for its probe window.
            circuitBreaker.releaseProbe()
            throw e
        } catch (e: DataException) {
            errorReporter.report(OPERATION, e.error, e)
            if (circuitBreaker.recordError(e.error)) shouldRetryRejected = true
            false
        } catch (e: Exception) {
            // Not expected (every layer maps failures to DataException), but sync must keep running afterwards.
            errorReporter.report(OPERATION, DataError.Unknown(e.message), e)
            circuitBreaker.releaseProbe()
            false
        }
    }

    private suspend fun push(userId: String) {
        for (change in local.pendingChanges()) {
            when (change.state) {
                SyncState.PENDING_ADD -> {
                    val outcome = when (remote.add(userId, change.movieId)) {
                        AddFavoriteOutcome.ADDED -> SyncState.SYNCED
                        AddFavoriteOutcome.REJECTED -> SyncState.LOCAL_ONLY
                    }
                    local.resolvePendingAdd(change.movieId, outcome)
                }

                SyncState.PENDING_DELETE -> {
                    remote.remove(userId, change.movieId)
                    local.resolvePendingDelete(change.movieId)
                }

                SyncState.SYNCED, SyncState.LOCAL_ONLY -> Unit
            }
        }
    }

    private suspend fun pull(userId: String) {
        val remoteFavorites = remote.favorites(userId)
        val adoptable = remoteFavorites.mapNotNull { favorite ->
            val cached = if (favorite.needsCatalogData) catalog.movie(favorite.movieId) else null
            favorite.toMovie(cached)?.let { FavoriteMovie(it, favorite.addedAtEpochMillis ?: clock.nowEpochMillis()) }
        }
        local.mergeRemote(remoteIds = remoteFavorites.mapTo(HashSet()) { it.movieId }, adoptable = adoptable)
    }

    private companion object {
        const val DEBOUNCE_MILLIS = 500L
        const val OPERATION = "favorites.sync"
    }
}

private val RemoteFavorite.needsCatalogData: Boolean
    get() = snapshotPending || overview.isEmpty() || posterUrl == null || backdropUrl == null || voteCount == 0

/**
 * The backend's snapshot with gaps (older rows, missing images) filled from the local catalog cache. A pending
 * snapshot is only placeholders, so it is adoptable only from the cache; `null` means "skip until it is filled in".
 */
private fun RemoteFavorite.toMovie(cached: Movie?): Movie? = when {
    snapshotPending -> cached

    else -> Movie(
        id = movieId,
        title = title,
        overview = overview.ifEmpty { cached?.overview.orEmpty() },
        releaseDate = ReleaseDate.parse(releaseDate) ?: cached?.releaseDate,
        voteAverage = voteAverage,
        voteCount = if (voteCount > 0) voteCount else cached?.voteCount ?: 0,
        posterUrl = posterUrl ?: cached?.posterUrl,
        backdropUrl = backdropUrl ?: cached?.backdropUrl,
    )
}
