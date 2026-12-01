package com.tersacore.movies.data.repository

import app.cash.turbine.test
import com.tersacore.movies.data.local.SqlDelightFavoritesLocalDataSource
import com.tersacore.movies.data.local.SqlDelightMovieLocalDataSource
import com.tersacore.movies.data.local.db.MoviesDatabase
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
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

class OfflineFirstMovieRepositoryTest {
    private val clock = TestClock()
    private val remote = FakeMovieRemote()
    private val database = MoviesDatabase(createTestDriver())
    private val category = MovieCategory.UPCOMING

    private fun TestScope.repository(): OfflineFirstMovieRepository {
        val dispatcher = StandardTestDispatcher(testScheduler)
        return OfflineFirstMovieRepository(
            remote = remote,
            local = SqlDelightMovieLocalDataSource(database, dispatcher),
            favorites = SqlDelightFavoritesLocalDataSource(database, dispatcher),
            clock = clock,
        )
    }

    private suspend fun OfflineFirstMovieRepository.ids(
        category: MovieCategory = this@OfflineFirstMovieRepositoryTest.category,
    ) = listing(category).first()?.movies?.map { it.id }

    @Test
    fun cachesPagesInOrderAndDedupes() = runTest {
        val repo = repository()
        remote.pages[category to 1] = page(1, 3, 1, 2)
        remote.pages[category to 2] = page(2, 3, 2, 3)

        repo.refresh(category, pageCount = 1)
        assertEquals(2, repo.loadNextPage(category))

        val cached = repo.listing(category).first()
        assertEquals(listOf(1, 2, 3), cached?.movies?.map { it.id })
        assertEquals(2, cached?.lastPage)
        assertEquals(3, cached?.totalPages)
    }

    @Test
    fun refreshReloadsTheRequestedPagesAndReplacesTheCategoryAtOnce() = runTest {
        val repo = repository()
        remote.pages[category to 1] = page(1, 2, 1, 2)
        remote.pages[category to 2] = page(2, 2, 3)
        repo.refresh(category, pageCount = 1)
        repo.loadNextPage(category)
        remote.pages[category to 1] = page(1, 2, 9)
        remote.pages[category to 2] = page(2, 2, 8)

        repo.listing(category).test {
            assertEquals(listOf(1, 2, 3), awaitItem()?.movies?.map { it.id })
            repo.refresh(category, pageCount = 2)
            assertEquals(listOf(9, 8), awaitItem()?.movies?.map { it.id }, "no intermediate, truncated listing")
            cancelAndIgnoreRemainingEvents()
        }
        assertNull(repo.cachedMovie(1), "movies no longer listed anywhere are pruned")
    }

    @Test
    fun refreshNeverAsksForPagesBeyondTheEnd() = runTest {
        val repo = repository()
        remote.pages[category to 1] = page(1, 1, 1)

        repo.refresh(category, pageCount = 5)

        assertEquals(listOf(category to 1), remote.pageRequests)
    }

    @Test
    fun aFailingPageLeavesTheWholeCacheUntouched() = runTest {
        val repo = repository()
        remote.pages[category to 1] = page(1, 2, 1)
        remote.pages[category to 2] = page(2, 2, 2)
        repo.refresh(category, pageCount = 2)
        remote.pages[category to 1] = page(1, 2, 9)
        remote.pages.remove(category to 2)

        assertFailsWith<DataException> { repo.refresh(category, pageCount = 2) }

        assertEquals(listOf(1, 2), repo.ids())
    }

    @Test
    fun aPageThatNoLongerFollowsTheCacheIsDiscarded() = runTest {
        val local = SqlDelightMovieLocalDataSource(database, StandardTestDispatcher(testScheduler))
        val repo = repository()
        remote.pages[category to 1] = page(1, 3, 1)
        repo.refresh(category, pageCount = 1)

        val appended = local.appendPage(category, page(3, 3, 3))

        assertEquals(false, appended)
        assertEquals(listOf(1), repo.ids())
        assertEquals(1, repo.listing(category).first()?.lastPage)
    }

    @Test
    fun noNextPageAfterTheLast() = runTest {
        val repo = repository()
        remote.pages[category to 1] = page(1, 1, 1)
        repo.refresh(category, pageCount = 1)

        assertNull(repo.loadNextPage(category))
        assertEquals(1, remote.pageRequests.size)
    }

    @Test
    fun categoriesAreCachedIndependently() = runTest {
        val repo = repository()
        remote.pages[MovieCategory.UPCOMING to 1] = page(1, 1, 1)
        remote.pages[MovieCategory.TOP_RATED to 1] = page(1, 1, 2)

        repo.refresh(MovieCategory.UPCOMING, 1)
        repo.refresh(MovieCategory.TOP_RATED, 1)

        assertEquals(listOf(1), repo.ids(MovieCategory.UPCOMING))
        assertEquals(listOf(2), repo.ids(MovieCategory.TOP_RATED))
        assertNull(repo.listing(MovieCategory.NOW_PLAYING).first())
    }

    @Test
    fun failedFetchLeavesCacheUntouched() = runTest {
        val repo = repository()
        remote.pages[category to 1] = page(1, 1, 1)
        repo.refresh(category, 1)

        remote.failure = DataError.Network
        assertFailsWith<DataException> { repo.refresh(category, 1) }

        assertEquals(listOf(1), repo.ids())
    }

    @Test
    fun laterPagesDontMakeTheListingFresher() = runTest {
        val repo = repository()
        remote.pages[category to 1] = page(1, 3, 1)
        remote.pages[category to 2] = page(2, 3, 2)
        val fetchedAt = repo.refresh(category, 1)

        clock.advance(900)
        repo.loadNextPage(category)

        val listing = repo.listing(category).first()
        assertEquals(fetchedAt, listing?.fetchedAtEpochMillis)
        assertEquals(2, listing?.lastPage)
    }

    @Test
    fun detailsRefreshTheCachedSnapshot() = runTest {
        val repo = repository()
        remote.pages[category to 1] = page(1, 1, 4)
        repo.refresh(category, 1)
        remote.details[4] = details(4).let { it.copy(movie = it.movie.copy(title = "Updated")) }

        repo.fetchDetails(4)

        assertEquals("Updated", repo.cachedMovie(4)?.title)
    }
}
