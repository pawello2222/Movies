package com.tersacore.movies.data.repository

import com.tersacore.movies.data.local.SqlDelightFavoritesLocalDataSource
import com.tersacore.movies.data.local.SqlDelightMovieLocalDataSource
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.repository.OfflineFirstMovieRepository
import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.support.FakeMovieRemote
import com.tersacore.movies.support.TestClock
import com.tersacore.movies.support.createTestDriver
import com.tersacore.movies.support.details
import com.tersacore.movies.support.page
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.runTest

class OfflineFirstMovieRepositoryTest {
    private val clock = TestClock()
    private val remote = FakeMovieRemote()
    private val database = MoviesDatabase(createTestDriver())
    private val category = MovieCategory.UPCOMING

    private fun repository(dispatcher: TestDispatcher) = OfflineFirstMovieRepository(
        remote = remote,
        local = SqlDelightMovieLocalDataSource(database, dispatcher),
        favorites = SqlDelightFavoritesLocalDataSource(database, dispatcher),
        clock = clock,
        freshnessMillis = 1_000,
    )

    @Test
    fun cachesPagesInOrderAndDedupes() = runTest {
        val repo = repository(StandardTestDispatcher(testScheduler))
        remote.pages[category to 1] = page(1, 3, 1, 2)
        remote.pages[category to 2] = page(2, 3, 2, 3)

        repo.fetchPage(category, 1)
        repo.fetchPage(category, 2)

        val cached = repo.cachedListing(category)
        assertEquals(listOf(1, 2, 3), cached?.movies?.map { it.id })
        assertEquals(2, cached?.lastPage)
        assertEquals(3, cached?.totalPages)
    }

    @Test
    fun firstPageReplacesTheCategory() = runTest {
        val repo = repository(StandardTestDispatcher(testScheduler))
        remote.pages[category to 1] = page(1, 2, 1, 2)
        remote.pages[category to 2] = page(2, 2, 3)
        repo.fetchPage(category, 1)
        repo.fetchPage(category, 2)

        remote.pages[category to 1] = page(1, 2, 9)
        repo.fetchPage(category, 1)

        assertEquals(listOf(9), repo.cachedListing(category)?.movies?.map { it.id })
        assertNull(repo.cachedMovie(1), "movies no longer listed anywhere are pruned")
    }

    @Test
    fun categoriesAreCachedIndependently() = runTest {
        val repo = repository(StandardTestDispatcher(testScheduler))
        remote.pages[MovieCategory.UPCOMING to 1] = page(1, 1, 1)
        remote.pages[MovieCategory.TOP_RATED to 1] = page(1, 1, 2)

        repo.fetchPage(MovieCategory.UPCOMING, 1)
        repo.fetchPage(MovieCategory.TOP_RATED, 1)

        assertEquals(listOf(1), repo.cachedListing(MovieCategory.UPCOMING)?.movies?.map { it.id })
        assertEquals(listOf(2), repo.cachedListing(MovieCategory.TOP_RATED)?.movies?.map { it.id })
        assertNull(repo.cachedListing(MovieCategory.NOW_PLAYING))
    }

    @Test
    fun failedFetchLeavesCacheUntouched() = runTest {
        val repo = repository(StandardTestDispatcher(testScheduler))
        remote.pages[category to 1] = page(1, 1, 1)
        repo.fetchPage(category, 1)

        remote.failure = DataError.Network
        assertFailsWith<DataException> { repo.fetchPage(category, 1) }

        assertEquals(listOf(1), repo.cachedListing(category)?.movies?.map { it.id })
    }

    @Test
    fun freshnessFollowsTheClock() = runTest {
        val repo = repository(StandardTestDispatcher(testScheduler))
        remote.pages[category to 1] = page(1, 1, 1)
        repo.fetchPage(category, 1)
        val fetchedAt = repo.cachedListing(category)?.fetchedAtEpochMillis ?: error("expected a cache")

        assertTrue(repo.isFresh(fetchedAt))
        clock.advance(1_000)
        assertFalse(repo.isFresh(fetchedAt))
    }

    @Test
    fun laterPagesDontMakeTheListingFresher() = runTest {
        val repo = repository(StandardTestDispatcher(testScheduler))
        remote.pages[category to 1] = page(1, 3, 1)
        remote.pages[category to 2] = page(2, 3, 2)
        repo.fetchPage(category, 1)
        val firstFetch = repo.cachedListing(category)?.fetchedAtEpochMillis

        clock.advance(900)
        repo.fetchPage(category, 2)

        val listing = repo.cachedListing(category)
        assertEquals(firstFetch, listing?.fetchedAtEpochMillis)
        assertEquals(2, listing?.lastPage)
    }

    @Test
    fun detailsRefreshTheCachedSnapshot() = runTest {
        val repo = repository(StandardTestDispatcher(testScheduler))
        remote.pages[category to 1] = page(1, 1, 4)
        repo.fetchPage(category, 1)
        remote.details[4] = details(4).let { it.copy(movie = it.movie.copy(title = "Updated")) }

        repo.fetchDetails(4)

        assertEquals("Updated", repo.cachedMovie(4)?.title)
    }
}
