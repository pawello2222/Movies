package com.tersacore.movies.data.repository

import com.tersacore.movies.data.local.SqlDelightFavoritesLocalDataSource
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.support.TestClock
import com.tersacore.movies.support.createTestDriver
import com.tersacore.movies.support.movie
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

class LocalFirstFavoritesRepositoryTest {
    private val clock = TestClock()

    private fun TestScope.repository() = LocalFirstFavoritesRepository(
        SqlDelightFavoritesLocalDataSource(MoviesDatabase(createTestDriver()), StandardTestDispatcher(testScheduler)),
        clock,
        synchronizer = null,
    )

    @Test
    fun addAndRemoveAreVisibleAtOnce() = runTest {
        val favorites = repository()

        favorites.add(movie(1))
        assertTrue(favorites.isFavorite(1))
        assertEquals(setOf(1), favorites.favoriteIds.first())

        favorites.remove(1)
        assertFalse(favorites.isFavorite(1))
        assertEquals(emptyList(), favorites.favorites.first())
    }

    @Test
    fun addingAgainKeepsTheOriginalPosition() = runTest {
        val favorites = repository()
        favorites.add(movie(1))
        clock.advance(1)
        favorites.add(movie(2))
        clock.advance(1)

        favorites.add(movie(1))

        assertEquals(listOf(2, 1), favorites.favorites.first().map { it.movie.id })
    }

    @Test
    fun aWriteCompletesEvenIfTheCallerIsCancelled() = runTest {
        val favorites = repository()

        val job = launch(start = CoroutineStart.UNDISPATCHED) { favorites.add(movie(1)) }
        job.cancel()
        advanceUntilIdle()

        assertTrue(favorites.isFavorite(1))
    }

    @Test
    fun removingSomethingThatIsNoFavoriteDoesNothing() = runTest {
        val favorites = repository()

        favorites.remove(42)

        assertEquals(emptySet(), favorites.favoriteIds.first())
    }
}
