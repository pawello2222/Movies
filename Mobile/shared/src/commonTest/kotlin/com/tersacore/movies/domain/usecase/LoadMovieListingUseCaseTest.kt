package com.tersacore.movies.domain.usecase

import com.tersacore.movies.data.local.SqlDelightFavoritesLocalDataSource
import com.tersacore.movies.data.local.SqlDelightMovieLocalDataSource
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.repository.OfflineFirstMovieRepository
import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.support.FakeMovieRemote
import com.tersacore.movies.support.TestClock
import com.tersacore.movies.support.createTestDriver
import com.tersacore.movies.support.page
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class LoadMovieListingUseCaseTest {
    private val category = MovieCategory.NOW_PLAYING
    private val clock = TestClock()
    private val remote = FakeMovieRemote()
    private val database = MoviesDatabase(createTestDriver())

    private fun TestScope.useCase(): LoadMovieListingUseCase {
        val io = UnconfinedTestDispatcher(testScheduler)
        val repository = OfflineFirstMovieRepository(
            remote = remote,
            local = SqlDelightMovieLocalDataSource(database, io),
            favorites = SqlDelightFavoritesLocalDataSource(database, io),
            clock = clock,
            freshnessMillis = 1_000,
        )
        return LoadMovieListingUseCase(repository)
    }

    @Test
    fun withoutCacheItFetches() = runTest {
        remote.pages[category to 1] = page(1, 1, 1)

        val updates = useCase()(category, forceRefresh = false).toList()

        assertIs<ListingUpdate.Fetched>(updates.single())
    }

    @Test
    fun freshCacheIsEnough() = runTest {
        remote.pages[category to 1] = page(1, 1, 1)
        useCase()(category, forceRefresh = false).toList()

        val updates = useCase()(category, forceRefresh = false).toList()

        assertEquals(ListingUpdate.Cached::class, updates.single()::class)
        assertEquals(false, (updates.single() as ListingUpdate.Cached).isStale)
        assertEquals(1, remote.pageRequests.size)
    }

    @Test
    fun staleCacheIsShownThenRefreshed() = runTest {
        remote.pages[category to 1] = page(1, 1, 1)
        useCase()(category, forceRefresh = false).toList()
        clock.advance(1_000)

        val updates = useCase()(category, forceRefresh = false).toList()

        assertEquals(true, (updates[0] as ListingUpdate.Cached).isStale)
        assertIs<ListingUpdate.Fetched>(updates[1])
    }

    @Test
    fun failureAfterCacheReportsTheError() = runTest {
        remote.pages[category to 1] = page(1, 1, 1)
        useCase()(category, forceRefresh = false).toList()
        remote.failure = DataError.Network

        val updates = useCase()(category, forceRefresh = true).toList()

        assertIs<ListingUpdate.Cached>(updates[0])
        assertEquals(ListingUpdate.Failed(DataError.Network), updates[1])
    }
}
