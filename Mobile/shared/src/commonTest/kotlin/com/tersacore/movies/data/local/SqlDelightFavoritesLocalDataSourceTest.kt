package com.tersacore.movies.data.local

import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.support.createTestDriver
import com.tersacore.movies.support.movie
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** The favorites sync state machine (see ARCHITECTURE.md, "Favorites sync"), one transition per test. */
class SqlDelightFavoritesLocalDataSourceTest {
    private val database = MoviesDatabase(createTestDriver())

    private fun TestScope.source() = SqlDelightFavoritesLocalDataSource(database, StandardTestDispatcher(testScheduler))

    private suspend fun FavoritesLocalDataSource.states() = pendingChanges().associate { it.movieId to it.state }

    private fun syncState(id: Int): SyncState? = database.favoriteQueries.selectById(id.toLong()).executeAsOneOrNull()
        ?.let { SyncState.from(it.sync_state) }

    private suspend fun FavoritesLocalDataSource.synced(id: Int) {
        add(movie(id), now = 1)
        resolvePendingAdd(id, SyncState.SYNCED)
    }

    @Test
    fun aNewFavoriteIsAPendingAdd() = runTest {
        val local = source()

        local.add(movie(1), now = 1)

        assertEquals(mapOf(1 to SyncState.PENDING_ADD), local.states())
        assertTrue(local.isFavorite(1))
    }

    @Test
    fun pendingAddResolvesToSyncedOrLocalOnly() = runTest {
        val local = source()
        local.add(movie(1), now = 1)
        local.add(movie(2), now = 1)

        local.resolvePendingAdd(1, SyncState.SYNCED)
        local.resolvePendingAdd(2, SyncState.LOCAL_ONLY)

        assertEquals(SyncState.SYNCED, syncState(1))
        assertEquals(SyncState.LOCAL_ONLY, syncState(2))
        assertTrue(local.states().isEmpty(), "nothing left to push")
    }

    @Test
    fun removingASyncedFavoriteLeavesATombstoneUntilConfirmed() = runTest {
        val local = source()
        local.synced(1)

        local.remove(1)
        assertEquals(SyncState.PENDING_DELETE, syncState(1))
        assertFalse(local.isFavorite(1))
        assertEquals(emptySet(), local.favoriteIds.first())

        local.resolvePendingDelete(1)
        assertEquals(null, syncState(1))
    }

    @Test
    fun removingAPendingAddAlsoLeavesATombstone() = runTest {
        val local = source()
        local.add(movie(1), now = 1)

        local.remove(1)

        assertEquals(SyncState.PENDING_DELETE, syncState(1), "the add may already have reached the backend")
    }

    @Test
    fun removingALocalOnlyFavoriteDeletesItOutright() = runTest {
        val local = source()
        local.add(movie(1), now = 1)
        local.resolvePendingAdd(1, SyncState.LOCAL_ONLY)

        local.remove(1)

        assertEquals(null, syncState(1))
    }

    @Test
    fun reAddingDuringAPendingDeleteMakesItSyncedAgain() = runTest {
        val local = source()
        local.synced(1)
        local.remove(1)

        local.add(movie(1), now = 2)

        assertEquals(SyncState.SYNCED, syncState(1))
    }

    @Test
    fun answersForChangesTheUserOverrodeMeanwhileAreIgnored() = runTest {
        val local = source()
        local.add(movie(1), now = 1)
        local.remove(1)

        local.resolvePendingAdd(1, SyncState.SYNCED)
        assertEquals(SyncState.PENDING_DELETE, syncState(1))

        local.add(movie(1), now = 2)
        local.resolvePendingDelete(1)
        assertEquals(SyncState.SYNCED, syncState(1))
    }

    @Test
    fun mergeNeverUndoesAPendingDelete() = runTest {
        val local = source()
        local.synced(1)
        local.remove(1)

        local.mergeRemote(remoteIds = setOf(1), adoptable = listOf(FavoriteMovie(movie(1), 1)))

        assertEquals(SyncState.PENDING_DELETE, syncState(1))
        assertEquals(emptySet(), local.favoriteIds.first())
    }

    @Test
    fun mergeAdoptsUnknownFavoritesAndKeepsLocalSnapshots() = runTest {
        val local = source()
        local.synced(1)

        local.mergeRemote(
            remoteIds = setOf(1, 2),
            adoptable = listOf(FavoriteMovie(movie(1, title = "Server"), 1), FavoriteMovie(movie(2), 1)),
        )

        assertEquals(SyncState.SYNCED, syncState(2))
        assertEquals("Movie 1", local.favorite(1)?.title)
    }

    @Test
    fun mergeRequeuesSyncedFavoritesTheBackendLost() = runTest {
        val local = source()
        local.synced(1)

        local.mergeRemote(remoteIds = emptySet(), adoptable = emptyList())

        assertEquals(SyncState.PENDING_ADD, syncState(1))
    }

    @Test
    fun mergeMarksARejectedFavoriteTheBackendHoldsAsSynced() = runTest {
        val local = source()
        local.add(movie(1), now = 1)
        local.resolvePendingAdd(1, SyncState.LOCAL_ONLY)

        local.mergeRemote(remoteIds = setOf(1), adoptable = emptyList())

        assertEquals(SyncState.SYNCED, syncState(1))
    }

    @Test
    fun rejectedFavoritesCanBeQueuedAgain() = runTest {
        val local = source()
        local.add(movie(1), now = 1)
        local.resolvePendingAdd(1, SyncState.LOCAL_ONLY)

        local.requeueRejected()

        assertEquals(mapOf(1 to SyncState.PENDING_ADD), local.states())
    }
}
