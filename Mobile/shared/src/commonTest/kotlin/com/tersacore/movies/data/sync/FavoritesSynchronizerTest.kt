package com.tersacore.movies.data.sync

import app.cash.turbine.test
import com.tersacore.movies.data.local.InstallationIdLocalDataSource
import com.tersacore.movies.data.local.SqlDelightFavoritesLocalDataSource
import com.tersacore.movies.data.local.SqlDelightMovieLocalDataSource
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.remote.BackendCircuitBreaker
import com.tersacore.movies.data.repository.LocalFirstFavoritesRepository
import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.platform.PushConnectivityMonitor
import com.tersacore.movies.support.FakeFavoritesRemote
import com.tersacore.movies.support.RecordingErrorReporter
import com.tersacore.movies.support.TestClock
import com.tersacore.movies.support.createTestDriver
import com.tersacore.movies.support.movie
import com.tersacore.movies.support.page
import com.tersacore.movies.support.pendingRemoteFavorite
import com.tersacore.movies.support.remoteFavorite
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class FavoritesSynchronizerTest {
    private val clock = TestClock()
    private val database = MoviesDatabase(createTestDriver())
    private val remote = FakeFavoritesRemote()
    private val connectivity = PushConnectivityMonitor()
    private val circuitBreaker = BackendCircuitBreaker(clock, baseCooldownMillis = 1_000)
    private val errors = RecordingErrorReporter()

    /** Errors that aren't a definitive answer to a favorite write, but don't mean the backend is down either. */
    private val nonDefinitiveErrors = listOf(
        DataError.Unauthorized,
        DataError.Client(429),
        DataError.Client(405),
        DataError.NotFound,
        DataError.Unknown("unexpected"),
    )

    private class Subject(
        val repository: LocalFirstFavoritesRepository,
        val synchronizer: FavoritesSynchronizer,
        val catalog: SqlDelightMovieLocalDataSource,
    )

    private fun TestScope.subject(): Subject {
        val io = StandardTestDispatcher(testScheduler)
        val local = SqlDelightFavoritesLocalDataSource(database, io)
        val catalog = SqlDelightMovieLocalDataSource(database, io)
        val synchronizer = FavoritesSynchronizer(
            remote = remote,
            local = local,
            catalog = catalog,
            installationId = InstallationIdLocalDataSource(database, io),
            connectivity = connectivity,
            circuitBreaker = circuitBreaker,
            clock = clock,
            errorReporter = errors,
        )
        return Subject(LocalFirstFavoritesRepository(local, clock, synchronizer), synchronizer, catalog)
    }

    private suspend fun Subject.ids() = repository.favoriteIds.first()

    /** Runs [block] with the synchronizer's background work in a child scope that is cancelled afterwards. */
    private suspend fun TestScope.withSynchronizerStarted(subject: Subject, block: suspend TestScope.() -> Unit) {
        val job = Job()
        subject.synchronizer.start(CoroutineScope(coroutineContext + job))
        try {
            block()
        } finally {
            job.cancel()
        }
    }

    @Test
    fun favoritesAreAvailableLocallyBeforeAnySync() = runTest {
        val s = subject()
        connectivity.update(isOnline = false)

        s.repository.add(movie(1))
        clock.advance(1)
        s.repository.add(movie(2))

        assertEquals(listOf(2, 1), s.repository.favorites.first().map { it.movie.id }, "newest first")
        assertTrue(remote.calls.isEmpty())
    }

    @Test
    fun removingAndReAddingMovesTheFavoriteToTheTop() = runTest {
        val s = subject()
        s.repository.add(movie(1))
        clock.advance(1)
        s.repository.add(movie(2))
        s.synchronizer.syncNow()

        clock.advance(1)
        s.repository.remove(1)
        s.repository.add(movie(1))

        assertEquals(listOf(1, 2), s.repository.favorites.first().map { it.movie.id })
    }

    @Test
    fun syncPushesPendingAddsAndDeletes() = runTest {
        val s = subject()
        s.repository.add(movie(1))
        s.repository.add(movie(2))
        assertTrue(s.synchronizer.syncNow())

        s.repository.remove(1)
        assertEquals(setOf(2), s.ids(), "removal is visible immediately")
        assertTrue(s.synchronizer.syncNow())

        assertEquals(setOf(2), remote.stored.keys)
        assertEquals(setOf(2), s.ids())
    }

    @Test
    fun removingAnUnsyncedFavoriteOnlySendsAHarmlessDelete() = runTest {
        val s = subject()
        connectivity.update(isOnline = false)
        s.repository.add(movie(1))
        s.repository.remove(1)

        connectivity.update(isOnline = true)
        s.synchronizer.syncNow()

        assertTrue(remote.calls.none { it.startsWith("add") })
        assertEquals(emptySet(), s.ids())
        assertTrue(remote.stored.isEmpty())
    }

    @Test
    fun removingDuringAnInFlightAddDoesNotResurrectTheFavorite() = runTest {
        val s = subject()
        s.repository.add(movie(1))
        // The user removes it while the POST is on the wire and the server has already committed it.
        remote.afterAddStored = { s.repository.remove(1) }

        s.synchronizer.syncNow()
        s.synchronizer.syncNow()

        assertEquals(emptySet(), s.ids())
        assertTrue(remote.stored.isEmpty(), "the tombstone deleted it on the server too")
    }

    @Test
    fun outageKeepsChangesPendingAndOpensTheCircuit() = runTest {
        val s = subject()
        s.repository.add(movie(1))
        remote.failure = DataError.Server(503)

        assertFalse(s.synchronizer.syncNow())
        assertFalse(circuitBreaker.isHealthy)
        assertEquals(
            listOf<Pair<String, DataError>>("favorites.sync" to DataError.Server(503)),
            errors.reports,
            "reported, not swallowed",
        )

        remote.failure = null
        clock.advance(60_000)
        assertTrue(s.synchronizer.syncNow())
        assertEquals(setOf(1), remote.stored.keys)
        assertTrue(circuitBreaker.isHealthy)
    }

    @Test
    fun nonDefinitiveAnswersToAnAddKeepItPendingWithoutTrippingTheCircuit() = runTest {
        val s = subject()
        s.repository.add(movie(1))
        for (error in nonDefinitiveErrors) {
            remote.addFailure = error

            assertFalse(s.synchronizer.syncNow(), "$error stops the pass")
            assertTrue(circuitBreaker.isHealthy, "$error doesn't mean the backend is down")
        }

        remote.addFailure = null
        assertTrue(s.synchronizer.syncNow())

        assertEquals(setOf(1), remote.stored.keys, "the add was never given up")
    }

    @Test
    fun nonDefinitiveAnswersToADeleteKeepTheTombstoneSoTheFavoriteNeverComesBack() = runTest {
        val s = subject()
        s.repository.add(movie(1))
        s.synchronizer.syncNow()
        s.repository.remove(1)
        for (error in nonDefinitiveErrors) {
            remote.removeFailure = error

            assertFalse(s.synchronizer.syncNow(), "$error stops the pass")
            assertEquals(emptySet(), s.ids(), "$error: the server still has it, but it stays removed here")
        }

        remote.removeFailure = null
        assertTrue(s.synchronizer.syncNow())

        assertTrue(remote.stored.isEmpty())
        assertEquals(emptySet(), s.ids())
    }

    @Test
    fun aPassThatTookTheProbeAndGotAnAnswerClosesTheCircuit() = runTest {
        val s = subject()
        s.repository.add(movie(1))
        circuitBreaker.recordFailure()
        clock.advance(1_000)
        remote.addFailure = DataError.Unauthorized

        assertFalse(s.synchronizer.syncNow())

        assertTrue(circuitBreaker.isHealthy, "a 401 proves the backend answers")
    }

    @Test
    fun aPassThatTookTheProbeAndFailedLocallyFreesIt() = runTest {
        val s = subject()
        s.repository.add(movie(1))
        circuitBreaker.recordFailure()
        clock.advance(1_000)
        remote.addFailure = DataError.Unknown("unexpected")

        assertFalse(s.synchronizer.syncNow())

        assertFalse(circuitBreaker.isHealthy)
        assertTrue(circuitBreaker.shouldTryBackend(), "the next request may probe without waiting for the window")
    }

    @Test
    fun skipsSyncWhileOffline() = runTest {
        val s = subject()
        connectivity.update(isOnline = false)
        s.repository.add(movie(1))

        assertFalse(s.synchronizer.syncNow())
        assertTrue(remote.calls.isEmpty())
    }

    @Test
    fun pullAdoptsRemoteFavoritesAndRepairsMissingOnes() = runTest {
        val s = subject()
        s.repository.add(movie(1))
        s.synchronizer.syncNow()
        remote.stored.clear() // backend database was reset
        remote.stored[7] = remoteFavorite(7, addedAtEpochMillis = 5)

        s.synchronizer.syncNow()

        assertEquals(setOf(1, 7), s.ids())
        assertEquals(setOf(1, 7), remote.stored.keys, "the locally known favorite was pushed again")
        val adopted = s.repository.favorites.first().first { it.movie.id == 7 }.movie
        assertEquals("Remote overview 7", adopted.overview, "adopted favorites keep their overview")
        assertEquals(10, adopted.voteCount)
    }

    @Test
    fun aPendingServerSnapshotIsNotAdoptedWithoutACachedMovie() = runTest {
        val s = subject()
        remote.stored[7] = pendingRemoteFavorite(7)

        assertTrue(s.synchronizer.syncNow())

        assertEquals(emptySet(), s.ids(), "skipped until the backend fills it in")
        assertEquals(setOf(7), remote.stored.keys)
    }

    @Test
    fun aPendingServerSnapshotIsAdoptedFromTheCatalogCache() = runTest {
        val s = subject()
        s.catalog.replaceListing(MovieCategory.NOW_PLAYING, listOf(page(1, 1, 7)), fetchedAt = 0)
        remote.stored[7] = pendingRemoteFavorite(7)

        s.synchronizer.syncNow()

        assertEquals(listOf(movie(7)), s.repository.favorites.first().map { it.movie })
    }

    @Test
    fun aPendingServerSnapshotNeverOverwritesTheLocalOne() = runTest {
        val s = subject()
        s.repository.add(movie(7))
        s.synchronizer.syncNow()
        remote.stored[7] = pendingRemoteFavorite(7)

        s.synchronizer.syncNow()

        assertEquals(listOf(movie(7)), s.repository.favorites.first().map { it.movie })
    }

    @Test
    fun rejectedAddIsKeptLocallyWithoutEndlessRetries() = runTest {
        val s = subject()
        remote.rejectAdds = true
        s.repository.add(movie(1))

        assertTrue(s.synchronizer.syncNow())
        remote.calls.clear()
        s.synchronizer.syncNow()

        assertEquals(setOf(1), s.ids())
        assertTrue(remote.calls.none { it.startsWith("add") })
        assertTrue(circuitBreaker.isHealthy)
    }

    @Test
    fun rejectedAddsGetOneMoreChanceAfterAnAppStart() = runTest {
        val previous = subject()
        remote.rejectAdds = true
        previous.repository.add(movie(1))
        previous.synchronizer.syncNow()
        remote.rejectAdds = false

        val s = subject()
        withSynchronizerStarted(s) { advanceUntilIdle() }

        assertEquals(setOf(1), remote.stored.keys)
    }

    @Test
    fun rejectedAddsGetOneMoreChanceAfterTheBackendRecovers() = runTest {
        val s = subject()
        remote.rejectAdds = true
        s.repository.add(movie(1))
        s.synchronizer.syncNow()
        remote.rejectAdds = false

        s.synchronizer.onBackendRecovered()
        s.synchronizer.syncNow()

        assertEquals(setOf(1), remote.stored.keys)
    }

    @Test
    fun reAddingDuringPendingDeleteCancelsTheDelete() = runTest {
        val s = subject()
        s.repository.add(movie(1))
        s.synchronizer.syncNow()

        s.repository.remove(1)
        s.repository.add(movie(1))
        remote.calls.clear()
        s.synchronizer.syncNow()

        assertEquals(setOf(1), remote.stored.keys)
        assertTrue(remote.calls.none { it.startsWith("remove") })
    }

    @Test
    fun startSyncsChangesLeftFromThePreviousSession() = runTest {
        val previous = subject()
        connectivity.update(isOnline = false)
        previous.repository.add(movie(1))
        connectivity.update(isOnline = true)

        val s = subject()
        withSynchronizerStarted(s) { advanceUntilIdle() }

        assertEquals(setOf(1), remote.stored.keys)
    }

    @Test
    fun startRetriesWhenTheCooldownEnds() = runTest {
        val s = subject()
        remote.failure = DataError.Network
        s.repository.add(movie(1))
        withSynchronizerStarted(s) {
            advanceTimeBy(600)
            runCurrent()
            assertTrue(remote.stored.isEmpty())

            remote.failure = null
            clock.advance(1_000)
            advanceTimeBy(1_600)
            runCurrent()
        }

        assertEquals(setOf(1), remote.stored.keys)
        assertTrue(circuitBreaker.isHealthy)
    }

    @Test
    fun localChangesTriggerADebouncedSync() = runTest {
        val s = subject()
        withSynchronizerStarted(s) {
            advanceUntilIdle()
            remote.calls.clear()

            s.repository.add(movie(1))
            s.repository.add(movie(2))
            advanceUntilIdle()
        }

        assertEquals(setOf(1, 2), remote.stored.keys)
        assertEquals(1, remote.calls.count { it == "list" }, "two quick changes, one pass")
    }

    @Test
    fun favoriteIdsFlowEmitsOnChange() = runTest {
        val s = subject()
        s.repository.favoriteIds.test {
            assertEquals(emptySet(), awaitItem())
            s.repository.add(movie(3))
            assertEquals(setOf(3), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun userIdIsStable() = runTest {
        val store = InstallationIdLocalDataSource(database, StandardTestDispatcher(testScheduler))

        assertEquals(store.userId(), store.userId())
    }
}
