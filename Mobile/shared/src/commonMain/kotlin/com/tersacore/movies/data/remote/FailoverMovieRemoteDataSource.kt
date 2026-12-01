package com.tersacore.movies.data.remote

import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage
import com.tersacore.movies.domain.service.ConnectivityMonitor

/**
 * Wraps the backend ([primary]) with a circuit breaker and, when a TMDB token is configured, a [fallback], so the app
 * never hard-depends on the backend.
 *
 * - Any primary error is retried on the fallback, so an incomplete backend (missing route, wrong payload) still works.
 *   If the fallback fails too, the primary's error wins when it was a definitive answer (e.g. 404).
 * - Only infrastructure errors ([tripsCircuit]) open the circuit; any other answer proves the backend is alive
 *   (see [BackendCircuitBreaker.recordError]).
 * - While offline nothing is recorded: both sources would fail and the backend is not to blame.
 * - [onBackendRecovered] fires when a request brings an unhealthy backend back (used to resume favorites sync).
 */
internal class FailoverMovieRemoteDataSource(
    private val primary: MovieRemoteDataSource,
    private val fallback: MovieRemoteDataSource?,
    private val circuitBreaker: BackendCircuitBreaker,
    private val connectivity: ConnectivityMonitor,
    private val onBackendRecovered: () -> Unit = {},
) : MovieRemoteDataSource {

    override suspend fun moviePage(category: MovieCategory, page: Int): MoviePage =
        withFailover { it.moviePage(category, page) }

    override suspend fun movieDetails(id: Int): MovieDetails = withFailover { it.movieDetails(id) }

    private suspend fun <T> withFailover(call: suspend (MovieRemoteDataSource) -> T): T {
        val fallback = fallback
        if (fallback != null && !circuitBreaker.shouldTryBackend()) return call(fallback)
        val primaryError = try {
            return call(primary).also { recordAlive() }
        } catch (e: DataException) {
            e
        }
        if (!connectivity.isOnline.value) {
            circuitBreaker.releaseProbe()
            throw primaryError
        }
        if (circuitBreaker.recordError(primaryError.error)) onBackendRecovered()
        if (fallback == null) throw primaryError
        return try {
            call(fallback)
        } catch (fallbackError: DataException) {
            throw if (primaryError.error.tripsCircuit) fallbackError else primaryError
        }
    }

    private fun recordAlive() {
        if (circuitBreaker.recordSuccess()) onBackendRecovered()
    }
}
