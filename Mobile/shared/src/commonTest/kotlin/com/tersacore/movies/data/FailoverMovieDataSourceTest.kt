package com.tersacore.movies.data

import com.tersacore.movies.data.remote.FailoverMovieDataSource
import com.tersacore.movies.data.remote.SourceHealthTracker
import com.tersacore.movies.domain.model.DataError
import com.tersacore.movies.domain.model.DataException
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.platform.PushConnectivityMonitor
import com.tersacore.movies.support.FakeMovieRemote
import com.tersacore.movies.support.TestClock
import com.tersacore.movies.support.details
import com.tersacore.movies.support.page
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FailoverMovieDataSourceTest {
    private val clock = TestClock()
    private val health = SourceHealthTracker(clock, baseCooldownMillis = 1_000, maxCooldownMillis = 8_000)
    private val connectivity = PushConnectivityMonitor()
    private val primary = FakeMovieRemote()
    private val fallback = FakeMovieRemote()
    private val source = FailoverMovieDataSource(primary, fallback, health, connectivity)
    private val category = MovieCategory.NOW_PLAYING

    @Test
    fun usesPrimaryWhenHealthy() = runTest {
        primary.pages[category to 1] = page(1, 1, 1)

        source.moviePage(category, 1)

        assertEquals(1, primary.pageRequests.size)
        assertTrue(fallback.pageRequests.isEmpty())
        assertTrue(health.isBackendHealthy.value)
    }

    @Test
    fun fallsBackAndOpensCircuitOnInfrastructureError() = runTest {
        primary.failure = DataError.Network
        fallback.pages[category to 1] = page(1, 1, 2)

        val result = source.moviePage(category, 1)
        source.moviePage(category, 1)

        assertEquals(2, result.movies.single().id)
        assertEquals(1, primary.pageRequests.size, "circuit is open, so the second call skips the backend")
        assertEquals(2, fallback.pageRequests.size)
        assertFalse(health.isBackendHealthy.value)
    }

    @Test
    fun probesBackendAgainAfterCooldownAndRecovers() = runTest {
        primary.failure = DataError.Server(503)
        fallback.pages[category to 1] = page(1, 1, 2)
        source.moviePage(category, 1)

        primary.failure = null
        primary.pages[category to 1] = page(1, 1, 1)
        clock.advance(1_000)
        val result = source.moviePage(category, 1)

        assertEquals(1, result.movies.single().id)
        assertTrue(health.isBackendHealthy.value)
    }

    @Test
    fun notFoundTriesFallbackWithoutTrippingCircuit() = runTest {
        fallback.details[5] = details(5)

        val result = source.movieDetails(5)

        assertEquals(5, result.movie.id)
        assertTrue(health.isBackendHealthy.value)
        assertTrue(health.shouldTryBackend())
    }

    @Test
    fun offlineFailsFastWithoutBlamingBackend() = runTest {
        connectivity.update(isOnline = false)
        primary.failure = DataError.Network

        val error = assertFailsWith<DataException> { source.moviePage(category, 1) }

        assertEquals(DataError.Network, error.error)
        assertTrue(fallback.pageRequests.isEmpty())
        assertTrue(health.isBackendHealthy.value)
    }
}
