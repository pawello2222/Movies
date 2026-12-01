package com.tersacore.movies.data

import app.cash.turbine.test
import com.tersacore.movies.data.local.UserIdStore
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.remote.RemoteFavorite
import com.tersacore.movies.data.remote.SourceHealthTracker
import com.tersacore.movies.data.repository.LocalFirstFavoritesRepository
import com.tersacore.movies.data.sync.FavoritesSyncer
import com.tersacore.movies.domain.model.DataError
import com.tersacore.movies.platform.PushConnectivityMonitor
import com.tersacore.movies.support.FakeFavoritesRemote
import com.tersacore.movies.support.TestClock
import com.tersacore.movies.support.createTestDriver
import com.tersacore.movies.support.movie
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FavoritesSyncTest {
    private val clock = TestClock()
    private val database = MoviesDatabase(createTestDriver())
    private val remote = FakeFavoritesRemote()
    private val connectivity = PushConnectivityMonitor()
    private val health = SourceHealthTracker(clock)

    private class Subject(val repository: LocalFirstFavoritesRepository, val syncer: FavoritesSyncer)

    private fun TestScope.subject(): Subject {
        val io = StandardTestDispatcher(testScheduler)
        val syncer = FavoritesSyncer(remote, database, UserIdStore(database, io), connectivity, health, clock, io)
        val repository = LocalFirstFavoritesRepository(database, clock, io, onLocalChange = syncer::requestSync)
        return Subject(repository, syncer)
    }

    private suspend fun Subject.ids() = repository.favoriteIds.first()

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
    fun toggleAddsThenRemoves() = runTest {
        val s = subject()

        assertTrue(s.repository.toggle(movie(1)))
        assertEquals(setOf(1), s.ids())
        assertFalse(s.repository.toggle(movie(1)))
        assertEquals(emptySet(), s.ids())
    }

    @Test
    fun syncPushesPendingAddsAndDeletes() = runTest {
        val s = subject()
        s.repository.add(movie(1))
        s.repository.add(movie(2))
        assertTrue(s.syncer.syncNow())

        s.repository.remove(1)
        assertEquals(setOf(2), s.ids(), "removal is visible immediately")
        assertTrue(s.syncer.syncNow())

        assertEquals(setOf(2), remote.stored.keys)
        assertEquals(setOf(2), s.ids())
    }

    @Test
    fun removingAnUnsyncedFavoriteNeverReachesTheBackend() = runTest {
        val s = subject()
        connectivity.update(isOnline = false)
        s.repository.add(movie(1))
        s.repository.remove(1)

        connectivity.update(isOnline = true)
        s.syncer.syncNow()

        assertTrue(remote.calls.none { it.startsWith("add") || it.startsWith("remove") })
    }

    @Test
    fun failedSyncKeepsChangesPendingAndRetriesLater() = runTest {
        val s = subject()
        s.repository.add(movie(1))
        remote.failure = DataError.Server(503)

        assertFalse(s.syncer.syncNow())
        assertFalse(health.isBackendHealthy.value)

        remote.failure = null
        clock.advance(60_000)
        assertTrue(s.syncer.syncNow())
        assertEquals(setOf(1), remote.stored.keys)
        assertTrue(health.isBackendHealthy.value)
    }

    @Test
    fun skipsSyncWhileOffline() = runTest {
        val s = subject()
        connectivity.update(isOnline = false)
        s.repository.add(movie(1))

        assertFalse(s.syncer.syncNow())
        assertTrue(remote.calls.isEmpty())
    }

    @Test
    fun pullAdoptsRemoteFavoritesAndRepairsMissingOnes() = runTest {
        val s = subject()
        s.repository.add(movie(1))
        s.syncer.syncNow()
        remote.stored.clear() // backend database was reset
        remote.stored[7] = RemoteFavorite(7, "Seven", null, "2026-01-01", 8.0, addedAtEpochMillis = 5)

        s.syncer.syncNow()

        assertEquals(setOf(1, 7), s.ids())
        assertEquals(setOf(1, 7), remote.stored.keys, "the locally known favorite was pushed again")
    }

    @Test
    fun rejectedAddIsKeptLocallyWithoutEndlessRetries() = runTest {
        val s = subject()
        remote.rejectAddWith = DataError.NotFound
        s.repository.add(movie(1))

        assertTrue(s.syncer.syncNow())
        remote.calls.clear()
        s.syncer.syncNow()

        assertEquals(setOf(1), s.ids())
        assertTrue(remote.calls.none { it.startsWith("add") })
    }

    @Test
    fun reAddingDuringPendingDeleteCancelsTheDelete() = runTest {
        val s = subject()
        s.repository.add(movie(1))
        s.syncer.syncNow()

        s.repository.remove(1)
        s.repository.add(movie(1))
        remote.calls.clear()
        s.syncer.syncNow()

        assertEquals(setOf(1), remote.stored.keys)
        assertTrue(remote.calls.none { it.startsWith("remove") })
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
        val store = UserIdStore(database, StandardTestDispatcher(testScheduler))

        assertEquals(store.userId(), store.userId())
    }
}
