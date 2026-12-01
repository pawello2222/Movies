package com.tersacore.movies.data.remote

import com.tersacore.movies.domain.model.DataError
import com.tersacore.movies.domain.model.DataException
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage
import com.tersacore.movies.platform.ConnectivityMonitor

/**
 * Wraps the backend ([primary]) with health tracking and, when a TMDB token is configured, a [fallback], so the app
 * never hard-depends on the backend.
 *
 * - Any primary error is retried on the fallback, so an incomplete backend (missing route, wrong payload) still works.
 *   If the fallback fails too, the primary's error wins when it was a definitive answer (e.g. 404).
 * - Only infrastructure errors ([tripsCircuit]) open the circuit; any other answer proves the backend is alive.
 * - While offline nothing is recorded: both sources would fail and the backend is not to blame.
 * - [onBackendRecovered] fires when a request brings an unhealthy backend back (used to resume favorites sync).
 */
internal class FailoverMovieDataSource(
    private val primary: MovieRemoteDataSource,
    private val fallback: MovieRemoteDataSource?,
    private val health: SourceHealthTracker,
    private val connectivity: ConnectivityMonitor,
    private val onBackendRecovered: () -> Unit = {},
) : MovieRemoteDataSource {

    override suspend fun moviePage(category: MovieCategory, page: Int): MoviePage =
        withFailover { it.moviePage(category, page) }

    override suspend fun movieDetails(id: Int): MovieDetails = withFailover { it.movieDetails(id) }

    private suspend fun <T> withFailover(call: suspend (MovieRemoteDataSource) -> T): T {
        val fallback = fallback
        if (fallback != null && !health.shouldTryBackend()) return call(fallback)
        val primaryError = try {
            return call(primary).also { recordAlive() }
        } catch (e: DataException) {
            e
        }
        if (!connectivity.isOnline.value) throw primaryError
        if (primaryError.error.tripsCircuit) health.recordFailure() else recordAlive()
        if (fallback == null) throw primaryError
        return try {
            call(fallback)
        } catch (fallbackError: DataException) {
            throw if (primaryError.error.tripsCircuit) fallbackError else primaryError
        }
    }

    private fun recordAlive() {
        if (health.recordSuccess()) onBackendRecovered()
    }
}

/** Errors that mean "the backend is unhealthy", as opposed to a valid (if negative) answer. */
internal val DataError.tripsCircuit: Boolean
    get() = when (this) {
        DataError.Network, DataError.Timeout, DataError.Serialization, is DataError.Server -> true

        DataError.NotFound,
        DataError.Unauthorized,
        DataError.NotConfigured,
        DataError.Storage,
        is DataError.Client,
        is DataError.Unknown,
        -> false
    }

/** Used when neither a backend URL nor a TMDB token is configured. */
internal object UnconfiguredMovieDataSource : MovieRemoteDataSource {
    override suspend fun moviePage(category: MovieCategory, page: Int): MoviePage =
        throw DataException(DataError.NotConfigured)

    override suspend fun movieDetails(id: Int): MovieDetails = throw DataException(DataError.NotConfigured)
}
