package com.tersacore.movies.domain.usecase

import com.tersacore.movies.data.local.SqlDelightFavoritesLocalDataSource
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.repository.LocalFirstFavoritesRepository
import com.tersacore.movies.domain.repository.FavoritesRepository
import com.tersacore.movies.support.FakeBackendStatus
import com.tersacore.movies.support.TestClock
import com.tersacore.movies.support.createTestDriver
import com.tersacore.movies.support.movie
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

class FavoriteUseCasesTest {
    private fun TestScope.repository() = LocalFirstFavoritesRepository(
        SqlDelightFavoritesLocalDataSource(MoviesDatabase(createTestDriver()), StandardTestDispatcher(testScheduler)),
        TestClock(),
        synchronizer = null,
    )

    @Test
    fun toggleAddsThenRemoves() = runTest {
        val favorites = repository()
        val toggle = ToggleFavoriteUseCase(favorites)

        assertTrue(toggle(movie(1)))
        assertEquals(setOf(1), favorites.favoriteIds.first())
        assertFalse(toggle(movie(1)))
        assertEquals(emptySet(), favorites.favoriteIds.first())
    }

    @Test
    fun concurrentTogglesAlternate() = runTest {
        val favorites = repository()
        val toggle = ToggleFavoriteUseCase(favorites)

        val results = List(3) { async { toggle(movie(1)) } }.awaitAll()

        assertEquals(listOf(true, false, true), results)
        assertEquals(setOf(1), favorites.favoriteIds.first())
    }

    @Test
    fun checkAgainProbesTheBackendAndSyncs() = runTest {
        val backend = FakeBackendStatus()
        var syncRequests = 0
        val favorites = object : FavoritesRepository by repository() {
            override fun requestSync() {
                syncRequests++
            }
        }

        RetryBackendUseCase(backend, favorites)()

        assertEquals(1, backend.cooldownResets)
        assertEquals(1, syncRequests)
    }
}
