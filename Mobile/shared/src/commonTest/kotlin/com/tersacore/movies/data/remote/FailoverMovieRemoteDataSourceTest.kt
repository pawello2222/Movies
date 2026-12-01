package com.tersacore.movies.data.remote

import com.tersacore.movies.data.remote.BackendCircuitBreaker
import com.tersacore.movies.data.remote.FailoverMovieRemoteDataSource
import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.platform.PushConnectivityMonitor
import com.tersacore.movies.support.FakeMovieRemote
import com.tersacore.movies.support.TestClock
import com.tersacore.movies.support.details
import com.tersacore.movies.support.page
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class FailoverMovieRemoteDataSourceTest {
    private val clock = TestClock()
    private val circuitBreaker = BackendCircuitBreaker(clock, baseCooldownMillis = 1_000, maxCooldownMillis = 8_000)
    private val connectivity = PushConnectivityMonitor()
    private val primary = FakeMovieRemote()
    private val fallback = FakeMovieRemote()
    private var recoveries = 0
    private val source = FailoverMovieRemoteDataSource(primary, fallback, circuitBreaker, connectivity) { recoveries++ }
    private val category = MovieCategory.NOW_PLAYING

    @Test
    fun usesPrimaryWhenHealthy() = runTest {
        primary.pages[category to 1] = page(1, 1, 1)

        source.moviePage(category, 1)

        assertEquals(1, primary.pageRequests.size)
        assertTrue(fallback.pageRequests.isEmpty())
        assertTrue(circuitBreaker.isBackendHealthy.value)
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
        assertFalse(circuitBreaker.isBackendHealthy.value)
    }

    @Test
    fun probesBackendAgainAfterCooldownAndReportsRecovery() = runTest {
        primary.failure = DataError.Server(503)
        fallback.pages[category to 1] = page(1, 1, 2)
        source.moviePage(category, 1)

        primary.failure = null
        primary.pages[category to 1] = page(1, 1, 1)
        clock.advance(1_000)
        val result = source.moviePage(category, 1)

        assertEquals(1, result.movies.single().id)
        assertTrue(circuitBreaker.isBackendHealthy.value)
        assertEquals(1, recoveries)
    }

    @Test
    fun notFoundTriesFallbackWithoutTrippingCircuit() = runTest {
        fallback.details[5] = details(5)

        val result = source.movieDetails(5)

        assertEquals(1, primary.detailRequests, "the backend was asked first")
        assertEquals(5, result.movie.id)
        assertTrue(circuitBreaker.isBackendHealthy.value)
        assertTrue(circuitBreaker.shouldTryBackend())
    }

    @Test
    fun definitiveAnswerFromBackendWinsWhenFallbackAlsoFails() = runTest {
        fallback.failure = DataError.Unauthorized

        val error = assertFailsWith<DataException> { source.movieDetails(42) }

        assertEquals(DataError.NotFound, error.error)
    }

    @Test
    fun aBackendAnswerProvesItIsAliveAgain() = runTest {
        circuitBreaker.recordFailure()
        clock.advance(1_000)
        fallback.details[5] = details(5)

        source.movieDetails(5)

        assertTrue(circuitBreaker.isBackendHealthy.value, "a 404 from the backend still means it's up")
    }

    @Test
    fun clientErrorsDontTripTheCircuit() = runTest {
        primary.failure = DataError.Client(400)
        fallback.pages[category to 1] = page(1, 1, 2)

        source.moviePage(category, 1)

        assertTrue(circuitBreaker.isBackendHealthy.value)
    }

    @Test
    fun offlineFailsFastWithoutBlamingBackend() = runTest {
        connectivity.update(isOnline = false)
        primary.failure = DataError.Network

        val error = assertFailsWith<DataException> { source.moviePage(category, 1) }

        assertEquals(DataError.Network, error.error)
        assertTrue(fallback.pageRequests.isEmpty())
        assertTrue(circuitBreaker.isBackendHealthy.value)
    }

    @Test
    fun backendOnlyModeStillTracksHealth() = runTest {
        val backendOnly =
            FailoverMovieRemoteDataSource(
                primary,
                fallback = null,
                circuitBreaker = circuitBreaker,
                connectivity = connectivity,
            )
        primary.failure = DataError.Timeout

        assertFailsWith<DataException> { backendOnly.moviePage(category, 1) }

        assertFalse(circuitBreaker.isBackendHealthy.value)
    }
}
